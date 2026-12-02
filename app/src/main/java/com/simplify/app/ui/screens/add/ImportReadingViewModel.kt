package com.simplify.app.ui.screens.add

import android.app.Application
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.ai.AiApiProvider
import com.simplify.app.data.ai.AiException
import com.simplify.app.data.ai.AiUploads
import com.simplify.app.data.fake.FakePaymentRepository
import com.simplify.app.ui.components.StepState
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
) {
    fun stateOf(step: ReadStep): StepState = when {
        finished -> StepState.Done
        step.ordinal < current.ordinal -> StepState.Done
        step == current -> StepState.Now
        else -> StepState.Waiting
    }
}

sealed interface ReadingEvent {
    data object Review : ReadingEvent
    data object Failed : ReadingEvent
}

/**
 * Reads the picked PDF: counts pages on the phone, sends the file to Simplify AI
 * (/parse-statement), cleans the result, then drops the file. Steps advance as each part
 * really finishes; the percent creeps forward while the AI works.
 */
class ImportReadingViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(ReadingUiState())
    val state: StateFlow<ReadingUiState> = _state.asStateFlow()
    val events = OneShotEvents<ReadingEvent>()

    private val job = viewModelScope.launch { run(ImportSession.pendingUri) }

    private suspend fun run(uri: Uri?) {
        val resolver = getApplication<Application>().contentResolver
        if (uri == null) return fail("")
        val name = withContext(Dispatchers.IO) {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } ?: "statement.pdf"
        _state.update { it.copy(fileName = name) }

        // 1. Read the pages (on the phone).
        var pdf: ByteArray? = withContext(Dispatchers.IO) { runCatching { resolver.openInputStream(uri)?.use { AiUploads.read(it) } }.getOrNull() }
        val pages = withContext(Dispatchers.IO) {
            runCatching { resolver.openFileDescriptor(uri, "r")?.use { PdfRenderer(it).use { r -> r.pageCount } } }.getOrNull()
        }
        if (pdf == null || pages == null || pages == 0) return fail(name)
        _state.update { it.copy(pages = pages, percent = 15) }
        delay(400)

        // 2. Find transactions (Simplify AI). Percent creeps towards 80 while waiting.
        _state.update { it.copy(current = ReadStep.Find) }
        val response = try {
            coroutineScope {
                val call = async { AiApiProvider.api.parseStatement(pdf!!, name) }
                while (call.isActive) {
                    delay(120)
                    _state.update { it.copy(percent = (it.percent + maxOf(1, (80 - it.percent) / 8)).coerceAtMost(80)) }
                }
                call.await()
            }
        } catch (e: AiException) {
            return fail(name)
        }

        // 3. Sort by category, 4. strip wallet ID / phone number, 5. drop the PDF.
        _state.update { it.copy(current = ReadStep.Sort, percent = 86) }
        val plan = ImportPlanner.plan(response, FakePaymentRepository.payments.value, name)
        delay(350)
        _state.update { it.copy(current = ReadStep.Privacy, percent = 93) } // Privacy.cleanMerchant ran in plan()
        delay(350)
        _state.update { it.copy(current = ReadStep.DeletePdf, percent = 97) }
        pdf = null // never written to storage; this was the only copy
        ImportSession.pendingUri = null
        delay(300)
        _state.update { it.copy(finished = true, percent = 100) }
        ImportSession.plan = plan
        events.send(ReadingEvent.Review)
    }

    private fun fail(name: String) {
        ImportSession.pendingUri = null
        ImportSession.failedFile = name
        ImportSession.failedKind = ImportSession.Kind.Statement
        events.send(ReadingEvent.Failed)
    }

    /** Cancel import: stop reading and the AI call; nothing is saved. */
    fun cancel() {
        job.cancel()
        ImportSession.pendingUri = null
    }
}
