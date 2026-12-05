package com.simplify.app.data.ai

import androidx.annotation.Keep
import com.simplify.app.BuildConfig

/*
 * Simplify AI API v0 — see API.md in the repo root. Field names match the JSON.
 * The backend is stateless; the app sends only what each call needs and never
 * wallet ID, phone number or notification text.
 */

@Keep
data class CategorySpendDto(val category: String, val spent: Double, val limit: Double, val limit_set: Boolean = true)
@Keep
data class TransactionDto(val date: String, val merchant: String, val amount: Double, val category: String)
@Keep
data class CategoryOptionDto(val id: String, val name: String, val enabled: Boolean = true)
fun currentCategoryOptions(): List<CategoryOptionDto> = runCatching {
    com.simplify.app.data.repo.Accounts.current.categories.value.map { CategoryOptionDto(it.id, it.title, !it.archived) }
}.getOrDefault(emptyList())

@Keep
data class AskRequest(
    val question: String,
    val month: String,
    val budget: Double,
    val spent: Double,
    val days_left: Int,
    val by_category: List<CategorySpendDto>,
    val recent: List<TransactionDto>,
    val budget_set: Boolean = true,
    val categories: List<CategoryOptionDto> = currentCategoryOptions(),
    val facts: String? = null,
    val records: Int? = null,
)
@Keep
data class TableRowDto(val label: String, val value: Double)
@Keep
data class AskResponse(val answer: String, val highlight: String?, val table: List<TableRowDto>, val based_on: Int,
    val context: LedgerContext? = null, val changePreview: Boolean = false, val changeStatus: String? = null)

@Keep
data class InsightsRequest(val week_start: String, val transactions: List<TransactionDto>, val categories: List<CategoryOptionDto> = currentCategoryOptions(),
    val comparison: WeekComparison? = null)
@Keep
data class InsightNoteDto(val category: String, val text: String)
@Keep
data class InsightsResponse(val notes: List<InsightNoteDto>)

@Keep
data class NeedsReviewDto(val date: String, val merchant: String, val amount: Double, val reason: String)
@Keep
data class ParseStatementResponse(val transactions: List<TransactionDto>, val needs_review: List<NeedsReviewDto>)

@Keep
data class ParseStatementRequest(val text: String, val categories: List<CategoryOptionDto> = currentCategoryOptions())

@Keep
data class ParseReceiptResponse(val date: String?, val merchant: String?, val amount: Double?, val category: String?)

@Keep
data class QuickAddRequest(val text: String, val now: String, val categories: List<CategoryOptionDto> = currentCategoryOptions(), val batch: Boolean? = null)
@Keep
data class QuickAddResponse(
    val amount: Double?,
    val merchant: String?,
    val `when`: String?,
    val category: String?,
    val note: String?,
    val missing: List<String>,
    val kind: String = "Expense",
)

/** HTTP 4xx/5xx or no connection. Screens show "Couldn't reach Simplify AI" / "Couldn't read file". */
class AiException(message: String, cause: Throwable? = null) : Exception(message, cause)

@Keep data class QuickBatch(val items: List<QuickAddResponse>)

@Keep data class AskStreamEvent(val type: String, val text: String? = null, val response: AskResponse? = null)
interface StreamingAskApi {
    fun streamAsk(request: AskRequest): kotlinx.coroutines.flow.Flow<AskStreamEvent>
}

interface BatchQuickAdd {
    suspend fun drafts(request: QuickAddRequest): List<QuickAddResponse>
}

interface AiApi {
    suspend fun intent(input: IntentInput): QueryScope? = null
    suspend fun ask(request: AskRequest): AskResponse
    suspend fun insights(request: InsightsRequest): InsightsResponse
    /**
     * /parse-statement with JSON {"text": ...}: the phone opens (and unlocks) the PDF itself and
     * sends only the transaction lines, with name, wallet ID and phone number removed
     * (StatementText). The PDF and its password never leave the phone.
     */
    suspend fun parseStatement(text: String, fileName: String): ParseStatementResponse
    suspend fun parseReceipt(image: ByteArray, fileName: String): ParseReceiptResponse
    suspend fun quickAdd(request: QuickAddRequest): QuickAddResponse
}

/** Production backend by default; -PuseFakeAi=true builds the offline demo. */
object AiApiProvider {
    /** The demo backend. Settings › Demo data can make it fail ("AI offline"). */
    val fake: FakeAiApi by lazy { FakeAiApi() }
    private val real: AiApi by lazy { RealAiApi(BuildConfig.AI_BASE_URL, offline = { fake.alwaysFail }) }
    /** Tests only: what every screen gets instead, so unit tests never call the live backend. */
    @androidx.annotation.VisibleForTesting
    @Volatile var testOverride: AiApi? = null
    val api: AiApi get() = testOverride ?: if (BuildConfig.USE_FAKE_AI) fake else real
}
