package com.simplify.app.ui.screens.add

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.ai.AiApiProvider
import com.simplify.app.data.ai.AiException
import com.simplify.app.data.ai.AiDates
import com.simplify.app.data.ai.AiUploads
import com.simplify.app.data.fake.FakeLogStatus
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.model.Category
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.io.IOException

data class AddUiState(
    val autoLogOn: Boolean = FakeLogStatus.autoLogOn.value,
    val caught: Int = FakeLogStatus.CAUGHT,
    val lastCaughtMinutes: Int = FakeLogStatus.LAST_CAUGHT_MINUTES_AGO,
    val widgetAdded: Boolean = FakeLogStatus.WIDGET_ADDED,
    val readingScreenshot: Boolean = false,
)

sealed interface AddEvent {
    data object OpenReading : AddEvent
    data object OpenQuickAdd : AddEvent
    data object OpenFailed : AddEvent
}

/** Requests from other screens to the Add tab ("Try a screenshot" on Couldn't read). One-shot. */
object AddRequests {
    enum class Request { PickPdf, PickScreenshot }
    val events = OneShotEvents<Request>()
}

class AddViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Accounts.current
    private val _state = MutableStateFlow(AddUiState())
    val state: StateFlow<AddUiState> = _state.asStateFlow()
    val events = OneShotEvents<AddEvent>()

    init {
        viewModelScope.launch { FakeLogStatus.autoLogOn.collect { enabled -> _state.value = _state.value.copy(autoLogOn = enabled) } }
    }

    /** A statement PDF was picked: Reading takes it from here. */
    fun onStatementPicked(uri: Uri) {
        ImportSession.pendingUri = uri
        events.send(AddEvent.OpenReading)
    }

    /** A screenshot was picked: read it, then open Quick add filled in (or Couldn't read). */
    fun onScreenshotPicked(uri: Uri) {
        if (_state.value.readingScreenshot) return
        _state.value = _state.value.copy(readingScreenshot = true)
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val name = withContext(Dispatchers.IO) { displayName(uri) }
            try {
                val bytes = withContext(Dispatchers.IO) { resolver.openInputStream(uri)?.use { AiUploads.read(it) } } ?: ByteArray(0)
                val r = AiApiProvider.api.parseReceipt(bytes, name)
                QuickAddPrefill.set(
                    QuickAddPrefill.Prefill(
                        merchant = Privacy.cleanMerchant(r.merchant.orEmpty()),
                        amountSen = r.amount?.let { BigDecimal(it.toString()).movePointRight(2).toLong() },
                        category = repo.categoryRuleFor(Privacy.cleanMerchant(r.merchant.orEmpty()))
                            ?: r.category?.let { c -> Category.entries.firstOrNull { it.name == c } },
                        time = r.date?.let(AiDates::receiptTime),
                    )
                )
                events.send(AddEvent.OpenQuickAdd)
            } catch (e: AiException) {
                ImportSession.failedFile = name
                ImportSession.failedKind = ImportSession.Kind.Screenshot
                events.send(AddEvent.OpenFailed)
            } catch (e: IOException) {
                ImportSession.failedFile = name
                ImportSession.failedKind = ImportSession.Kind.Screenshot
                events.send(AddEvent.OpenFailed)
            } catch (e: SecurityException) {
                ImportSession.failedFile = name
                ImportSession.failedKind = ImportSession.Kind.Screenshot
                events.send(AddEvent.OpenFailed)
            } finally {
                _state.value = _state.value.copy(readingScreenshot = false)
            }
        }
    }

    private fun displayName(uri: Uri): String =
        getApplication<Application>().contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "screenshot"
}
