package com.simplify.app

import android.app.Application
import android.content.*
import android.database.Cursor
import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.ui.screens.add.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FileAccessFailureTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val store = ViewModelStore()
    private val denied = Uri.parse("content://denied/audit-file")

    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        Accounts.initForTests { Room.inMemoryDatabaseBuilder(app, AccountDatabase::class.java).build() }
        SessionStore.start(object : SessionStorage {
            override fun read() = Session(SessionMode.None)
            override fun write(s: Session) = Unit
        })
        SessionStore.startDemo()
        ShadowContentResolver.registerProviderInternal("denied", object : ContentProvider() {
            override fun onCreate() = true
            override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = throw SecurityException("Permission revoked")
            override fun getType(uri: Uri) = "application/pdf"
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        })
    }
    @After fun cleanup() { store.clear(); SessionStore.signOut(); Accounts.closeCurrent(); Dispatchers.resetMain() }

    @Test fun screenshotMetadataPermissionFailureNavigatesToRecoveryAndStopsSpinner() = runBlocking {
        val vm = AddViewModel(app).also { store.put("screenshot", it) }
        vm.onScreenshotPicked(denied)
        assertEquals(AddEvent.OpenFailed, withTimeout(5_000) { vm.events.flow.first() })
        withTimeout(5_000) { vm.state.first { !it.readingScreenshot } }
        assertEquals(ImportSession.Kind.Screenshot, ImportSession.failedKind)
    }

    @Test fun statementMetadataPermissionFailureNavigatesToRecoveryInsteadOfCrashing() = runBlocking {
        ImportSession.pendingUri = denied
        val vm = ImportReadingViewModel(app).also { store.put("statement", it) }
        assertEquals(ReadingEvent.Failed, withTimeout(5_000) { vm.events.flow.first() })
        assertNull(ImportSession.pendingUri)
        assertEquals(ImportSession.Kind.Statement, ImportSession.failedKind)
    }
}
