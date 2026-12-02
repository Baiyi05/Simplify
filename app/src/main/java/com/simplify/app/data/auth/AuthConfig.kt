package com.simplify.app.data.auth

import com.simplify.app.BuildConfig
import java.security.MessageDigest
import java.util.UUID

object AuthConfig {
    val configured: Boolean get() = BuildConfig.SUPABASE_URL.startsWith("https://") &&
        BuildConfig.SUPABASE_PUBLISHABLE_KEY.startsWith("sb_publishable_") &&
        BuildConfig.GOOGLE_WEB_CLIENT_ID.endsWith(".apps.googleusercontent.com")

    fun nonceHash(raw: String): String = MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    fun requireUserId(id: String): String = UUID.fromString(id).toString().also {
        require(it.equals(id, ignoreCase = true)) { "Invalid Supabase user ID" }
    }
}
