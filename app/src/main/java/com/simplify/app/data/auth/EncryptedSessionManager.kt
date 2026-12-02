package com.simplify.app.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Tokens are encrypted with a device-bound key and excluded from cloud/device backups. */
internal class EncryptedSessionManager(context: Context, private val keyProvider: (() -> SecretKey)? = null) : SessionManager {
    private val project = AuthConfig.nonceHash(com.simplify.app.BuildConfig.SUPABASE_URL).take(16)
    private val file = AtomicFile(File(context.noBackupFilesDir, "supabase-session-$project.enc"))
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val alias = "simplify.supabase.session.v1.$project"

    private fun key(): SecretKey {
        keyProvider?.let { return it() }
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    override suspend fun saveSession(session: UserSession) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
            val encrypted = cipher.doFinal(json.encodeToString(UserSession.serializer(), session).toByteArray(Charsets.UTF_8))
            val stream = file.startWrite()
            try {
                stream.write(cipher.iv.size)
                stream.write(cipher.iv)
                stream.write(encrypted)
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
        }
    }

    override suspend fun loadSession(): UserSession? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!file.baseFile.exists()) return@withLock null
            try {
                val data = file.readFully()
                val size = data.first().toInt() and 255
                require(size == 12 && data.size > 1 + size + 16)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data.copyOfRange(1, 1 + size)))
                }
                json.decodeFromString(UserSession.serializer(), cipher.doFinal(data.copyOfRange(1 + size, data.size)).toString(Charsets.UTF_8))
            } catch (_: Exception) {
                // Corruption or a missing device key requires sign-in again; never use the Room row as proof.
                file.delete()
                null
            }
        }
    }

    override suspend fun deleteSession() = withContext(Dispatchers.IO) { mutex.withLock { file.delete() } }
}
