package com.simplify.app.ui.screens.add

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.ai.AiApiProvider
import com.simplify.app.data.ai.AiException
import com.simplify.app.data.ai.AiUploads
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import com.simplify.app.data.statement.PdfOpen
import com.simplify.app.data.statement.StatementPassword
import com.simplify.app.data.statement.StatementPdf
import com.simplify.app.data.statement.StatementText
import com.simplify.app.ui.components.StepState
import com.simplify.app.ui.motion.Motion
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The five steps on Reading statement, in order. */
enum class ReadStep { Pages, Find, Sort, Privacy, DeletePdf }

data class ReadingUiState(
    val fileName: String = "",
    val pages: Int = 0,
    val percent: Int = 0,
    val current: ReadStep = ReadStep.Pages,
    val finished: Boolean = false,
    /** Non-null while the "This statement is locked" sheet is up. */
    val lock: LockState? = null,
) {
    fun stateOf(step: ReadStep): StepState = when {
        finished -> StepState.Done
        step.ordinal < current.ordinal -> StepState.Done
        step == current -> StepState.Now
        else -> StepState.Waiting
    }
}

/** The password sheet. The password itself is never part of any state. */
data class LockState(val wrongPassword: Boolean = false, val checking: Boolean = false)

sealed interface ReadingEvent {
    data object Review : ReadingEvent
    data object Failed : ReadingEvent
}

/**
 * Reads the picked PDF on the phone: opens it (asking for the password when it is locked,
 * as TNG statements are), takes out the transaction lines without name, wallet ID or phone
 * number, sends only that text to Simplify AI (/parse-statement), then drops the file.
 * Steps advance as each part really finishes; the percent creeps forward while the AI works.
 *
 * The password goes straight from [unlock] to PdfBox: never kept in state, saved or logged.
 */
class ImportReadingViewModel(app: Application) : AndroidViewModel(app) {
    private val ownerGeneration = SessionStore.generation
    private val repo = Accounts.current

    private val _state = MutableStateFlow(ReadingUiState())
    val state: StateFlow<ReadingUiState> = _state.asStateFlow()
    val events = OneShotEvents<ReadingEvent>()

    /** Passwords typed on the sheet, taken one at a time by [run]. */
    private val passwords = Channel<String>(Channel.CONFLATED)

    private val job = viewModelScope.launch {
        try {
            StatementPdf.init(app)
            run(ImportSession.pendingUri)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { fail(_state.value.fileName) }
    }

    /** Unlock: try the typed mobile number (normalised first, then as typed). */
    fun unlock(typed: String) {
        if (typed.isBlank() || _state.value.lock?.checking != false) return
        _state.update { it.copy(lock = LockState(checking = true)) }
        passwords.trySend(typed)
    }

    /** Typing again clears "Wrong password". */
    fun onPasswordEdited() {
        _state.update { s -> s.lock?.takeIf { it.wrongPassword }?.let { s.copy(lock = it.copy(wrongPassword = false)) } ?: s }
    }

    private suspend fun run(uri: Uri?) {
        val resolver = getApplication<Application>().contentResolver
        if (uri == null) return fail("")
        val name = withContext(Dispatchers.IO) {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } ?: "statement.pdf"
        _state.update { it.copy(fileName = name) }

        // 1. Open the PDF and read the pages (on the phone), unlocking it if needed.
        var pdf: ByteArray? = withContext(Dispatchers.IO) { runCatching { resolver.openInputStream(uri)?.use { AiUploads.read(it) } }.getOrNull() }
        if (pdf == null) return fail(name)
        var opened = withContext(Dispatchers.Default) { StatementPdf.open(pdf!!, null) }
        if (opened == PdfOpen.Locked) {
            _state.update { it.copy(percent = 5, lock = LockState()) }
            while (opened !is PdfOpen.Opened) {
                val typed = passwords.receive()
                opened = withContext(Dispatchers.Default) { StatementPassword.unlock(pdf!!, typed) }
                when (opened) {
                    PdfOpen.WrongPassword -> _state.update { it.copy(lock = LockState(wrongPassword = true)) }
                    PdfOpen.Locked, PdfOpen.Unreadable -> return fail(name)
                    is PdfOpen.Opened -> _state.update { it.copy(lock = null) }
                }
            }
        }
        val doc = opened as? PdfOpen.Opened ?: return fail(name)
        // Only the transaction lines, without name / wallet ID / phone number. None: not a
        // readable TNG statement (e.g. a scanned image) -> Couldn't read file.
        val session = SessionStore.session.value
        val text = withContext(Dispatchers.Default) {
            StatementText.prepare(doc.pages, if (session.mode == SessionMode.Google) listOf(session.name) else emptyList())
        } ?: return fail(name)
        val pages = doc.pages.size
        _state.update { it.copy(pages = pages, percent = 15) }
        delay(Motion.READ_STEP_LONG)

        // 2. Find transactions (Simplify AI). Percent creeps towards 80 while waiting.
        _state.update { it.copy(current = ReadStep.Find) }
        val response = try {
            coroutineScope {
                val call = async { AiApiProvider.api.parseStatement(text, name) }
                while (call.isActive) {
                    delay(Motion.READ_PERCENT_TICK)
                    _state.update { it.copy(percent = (it.percent + maxOf(1, (80 - it.percent) / 8)).coerceAtMost(80)) }
                }
                call.await()
            }
        } catch (e: AiException) {
            return fail(name)
        }

        // 3. Sort by category, 4. strip wallet ID / phone number, 5. drop the PDF.
        SessionStore.requireGeneration(ownerGeneration)
        _state.update { it.copy(current = ReadStep.Sort, percent = 86) }
        val plan = ImportPlanner.plan(response, repo.payments.value, name, repo::categoryRuleFor)
        delay(Motion.READ_STEP)
        _state.update { it.copy(current = ReadStep.Privacy, percent = 93) } // Privacy.cleanMerchant ran in plan()
        delay(Motion.READ_STEP)
        _state.update { it.copy(current = ReadStep.DeletePdf, percent = 97) }
        pdf = null // never written to storage; this was the only copy
        SessionStore.requireGeneration(ownerGeneration)
        ImportSession.pendingUri = null
        delay(Motion.READ_STEP_SHORT)
        _state.update { it.copy(finished = true, percent = 100) }
        SessionStore.requireGeneration(ownerGeneration)
        ImportSession.plan = plan
        events.send(ReadingEvent.Review)
    }

    private fun fail(name: String) {
        SessionStore.requireGeneration(ownerGeneration)
        ImportSession.pendingUri = null
        ImportSession.failedFile = name
        ImportSession.failedKind = ImportSession.Kind.Statement
        events.send(ReadingEvent.Failed)
    }

    /** Cancel import: stop reading and the AI call; nothing is saved. */
    fun cancel() {
        job.cancel()
        passwords.close()
        if (ownerGeneration == SessionStore.generation) ImportSession.pendingUri = null
    }
}
