package com.simplify.app.data.ai

/*
 * Simplify AI API v0 — see API.md in the repo root. Field names match the JSON.
 * The backend is stateless; the app sends only what each call needs and never
 * wallet ID, phone number or notification text.
 */

data class CategorySpendDto(val category: String, val spent: Double, val limit: Double)
data class TransactionDto(val date: String, val merchant: String, val amount: Double, val category: String)

data class AskRequest(
    val question: String,
    val month: String,
    val budget: Double,
    val spent: Double,
    val days_left: Int,
    val by_category: List<CategorySpendDto>,
    val recent: List<TransactionDto>,
)
data class TableRowDto(val label: String, val value: Double)
data class AskResponse(val answer: String, val highlight: String?, val table: List<TableRowDto>, val based_on: Int)

data class InsightsRequest(val week_start: String, val transactions: List<TransactionDto>)
data class InsightNoteDto(val category: String, val text: String)
data class InsightsResponse(val notes: List<InsightNoteDto>)

data class NeedsReviewDto(val date: String, val merchant: String, val amount: Double, val reason: String)
data class ParseStatementResponse(val transactions: List<TransactionDto>, val needs_review: List<NeedsReviewDto>)

data class ParseReceiptResponse(val date: String?, val merchant: String?, val amount: Double?, val category: String?)

data class QuickAddRequest(val text: String, val now: String)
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
    /**
     * /parse-statement with JSON {"text": ...}: the phone opens (and unlocks) the PDF itself and
     * sends only the transaction lines, with name, wallet ID and phone number removed
     * (StatementText). The PDF and its password never leave the phone.
     */
    suspend fun parseStatement(text: String, fileName: String): ParseStatementResponse
    suspend fun parseReceipt(image: ByteArray, fileName: String): ParseReceiptResponse
    suspend fun quickAdd(request: QuickAddRequest): QuickAddResponse
}

/** The one place that picks the implementation. Batch D adds RealAiApi behind a BuildConfig flag. */
object AiApiProvider {
    /** The demo backend. Settings › Demo data can make it fail ("AI offline"). */
    val fake: FakeAiApi by lazy { FakeAiApi() }
    val api: AiApi get() = fake
}
