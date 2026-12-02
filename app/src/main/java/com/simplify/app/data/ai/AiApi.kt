package com.simplify.app.data.ai

import androidx.annotation.Keep
import com.simplify.app.BuildConfig

/*
 * Simplify AI API v0 — see API.md in the repo root. Field names match the JSON.
 * The backend is stateless; the app sends only what each call needs and never
 * wallet ID, phone number or notification text.
 */

@Keep
data class CategorySpendDto(val category: String, val spent: Double, val limit: Double)
@Keep
data class TransactionDto(val date: String, val merchant: String, val amount: Double, val category: String)

@Keep
data class AskRequest(
    val question: String,
    val month: String,
    val budget: Double,
    val spent: Double,
    val days_left: Int,
    val by_category: List<CategorySpendDto>,
    val recent: List<TransactionDto>,
)
@Keep
data class TableRowDto(val label: String, val value: Double)
@Keep
data class AskResponse(val answer: String, val highlight: String?, val table: List<TableRowDto>, val based_on: Int)

@Keep
data class InsightsRequest(val week_start: String, val transactions: List<TransactionDto>)
@Keep
data class InsightNoteDto(val category: String, val text: String)
@Keep
data class InsightsResponse(val notes: List<InsightNoteDto>)

@Keep
data class NeedsReviewDto(val date: String, val merchant: String, val amount: Double, val reason: String)
@Keep
data class ParseStatementResponse(val transactions: List<TransactionDto>, val needs_review: List<NeedsReviewDto>)

@Keep
data class ParseReceiptResponse(val date: String?, val merchant: String?, val amount: Double?, val category: String?)

@Keep
data class QuickAddRequest(val text: String, val now: String)
@Keep
data class QuickAddResponse(
    val amount: Double?,
    val merchant: String?,
    val `when`: String?,
    val category: String?,
    val note: String?,
    val missing: List<String>,
)

/** HTTP 4xx/5xx or no connection. Screens show "Couldn't reach Simplify AI" / "Couldn't read file". */
class AiException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface AiApi {
    suspend fun ask(request: AskRequest): AskResponse
    suspend fun insights(request: InsightsRequest): InsightsResponse
    suspend fun parseStatement(pdf: ByteArray, fileName: String): ParseStatementResponse
    suspend fun parseReceipt(image: ByteArray, fileName: String): ParseReceiptResponse
    suspend fun quickAdd(request: QuickAddRequest): QuickAddResponse
}

/** Production backend by default; -PuseFakeAi=true builds the offline demo. */
object AiApiProvider {
    /** The demo backend. Settings › Demo data can make it fail ("AI offline"). */
    val fake: FakeAiApi by lazy { FakeAiApi() }
    private val real: AiApi by lazy { RealAiApi(BuildConfig.AI_BASE_URL, offline = { fake.alwaysFail }) }
    val api: AiApi get() = if (BuildConfig.USE_FAKE_AI) fake else real
}
