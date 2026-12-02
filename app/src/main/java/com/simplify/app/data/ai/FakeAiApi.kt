package com.simplify.app.data.ai

import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Stand-in for the backend: answers after [delayMs] with the sample responses from API.md.
 * Set [failNext] (or [alwaysFail]) to show the error screens.
 *
 * /quick-add actually reads the sentence (amount, "at <merchant>", time words, category
 * keywords) so typing in Quick add behaves like the real thing in the demo.
 */
class FakeAiApi(private val delayMs: Long = 1_500) : AiApi {
    @Volatile var failNext: Boolean = false
    @Volatile var alwaysFail: Boolean = false

    private suspend fun respond() {
        delay(delayMs)
        if (alwaysFail || failNext) {
            failNext = false
            throw AiException("Simulated: couldn't reach Simplify AI")
        }
    }

    override suspend fun ask(request: AskRequest): AskResponse {
        respond()
        return AskResponse(
            answer = "Tight, but yes. RM 357.40 left for 6 days, and you usually spend about RM 190 in 6 days. You would end with about RM 17. Skipping Grab this week makes it comfortable.",
            highlight = "about RM 17",
            table = listOf(TableRowDto("Food & mamak", 312.40)),
            based_on = 46,
        )
    }

    override suspend fun insights(request: InsightsRequest): InsightsResponse {
        respond()
        return InsightsResponse(listOf(InsightNoteDto("Toll", "Toll on 20 Nov: RM 28.80")))
    }

    /**
     * The demo statement: October 2026, 12 payments — the design's Review import board moved
     * to October so it doesn't duplicate the demo account's November payments.
     * Anything that isn't a PDF fails like the backend would ("Couldn't read this file").
     */
    override suspend fun parseStatement(pdf: ByteArray, fileName: String): ParseStatementResponse {
        respond()
        if (!(pdf.size > 4 && String(pdf, 0, 4, Charsets.US_ASCII) == "%PDF")) throw AiException("Not a readable PDF")
        return ParseStatementResponse(
            transactions = listOf(
                TransactionDto("2026-10-18", "Grab", 16.50, "Transport"), // already auto-logged
                TransactionDto("2026-10-19", "7-Eleven Jalan SS15", 8.90, "Food"),
                TransactionDto("2026-10-20", "PLUS Toll", 23.80, "Toll"),
                TransactionDto("2026-10-21", "Shopee", 42.00, "Shopping"),
                TransactionDto("2026-10-22", "Mamak Ali Corner", 7.20, "Food"),
                TransactionDto("2026-10-23", "LRT Reload", 20.00, "Transport"),
                TransactionDto("2026-10-24", "Kopitiam Lim", 11.00, "Food"),
                TransactionDto("2026-10-26", "TNB", 86.40, "Bills"),
                TransactionDto("2026-10-27", "Restoran Mamak Bistro", 15.80, "Food"),
                TransactionDto("2026-10-28", "Parking Mid Valley", 5.00, "Toll"),
                TransactionDto("2026-10-29", "Tealive SS15", 10.90, "Food"),
            ),
            needs_review = listOf(NeedsReviewDto("2026-10-20", "DUITNOW QR 88213", 35.00, "merchant_unclear")),
        )
    }

    /** A TNG payment receipt screenshot: today's teh tarik at Mamak Ali Corner. */
    override suspend fun parseReceipt(image: ByteArray, fileName: String): ParseReceiptResponse {
        respond()
        if (image.isEmpty()) throw AiException("Empty image")
        return ParseReceiptResponse("2026-11-24T08:42:00+08:00", "Mamak Ali Corner", 6.50, "Food")
    }

    override suspend fun quickAdd(request: QuickAddRequest): QuickAddResponse {
        respond()
        return QuickAddParser.parse(request.text, OffsetDateTime.parse(request.now).toLocalDateTime())
    }
}

/** The fake's reading of "teh tarik + roti canai 6.50 at mamak this morning". */
internal object QuickAddParser {
    // A number not glued to letters or dashes ("7-Eleven"), and not a clock time ("8am", "8:30").
    private val amount = Regex("""(?i)(?<![\w-])(?:rm\s*)?(\d{1,5}(?:\.\d{1,2})?)(?![\w-]|\s*(?:am|pm|:))""")
    private val merchant = Regex("""(?i)\bat\s+([a-z0-9&'\- ]+?)(?=\s+(?:this|last|yesterday|today|tonight|for|on)\b|[,.]|$)""")
    private val times = listOf(
        "this morning" to (8 to 42), "breakfast" to (8 to 30), "lunch" to (12 to 30),
        "this afternoon" to (15 to 0), "this evening" to (19 to 30), "dinner" to (19 to 30),
        "tonight" to (21 to 0), "last night" to (21 to 0), "yesterday" to null,
    )
    private val keywords = listOf(
        "Food" to listOf("teh", "kopi", "roti", "nasi", "mamak", "makan", "lunch", "dinner", "breakfast", "kopitiam", "mee", "tealive", "coffee"),
        "Transport" to listOf("grab", "lrt", "mrt", "bus", "petrol", "petronas", "shell", "taxi", "train", "touch n go reload"),
        "Toll" to listOf("toll", "plus", "smart tunnel", "parking", "ldp"),
        "Shopping" to listOf("shopee", "lazada", "aeon", "uniqlo", "mr diy", "watsons", "shirt", "shoes"),
        "Bills" to listOf("unifi", "tnb", "bill", "astro", "maxis", "celcom", "water"),
    )

    fun parse(text: String, now: LocalDateTime): QuickAddResponse {
        val lower = text.lowercase()
        val amountMatch = amount.find(text)
        val merchantMatch = merchant.find(text)
        val merchantName = merchantMatch?.groupValues?.get(1)?.trim()?.split(' ')
            ?.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

        val timeHit = times.firstOrNull { lower.contains(it.first) }
        val whenTime = when {
            timeHit == null -> now
            timeHit.second == null -> now.minusDays(1) // "yesterday"
            else -> now.toLocalDate().atTime(timeHit.second!!.first, timeHit.second!!.second)
                .let { if (timeHit.first == "last night") it.minusDays(1) else it }
        }

        val category = keywords.firstOrNull { (_, words) -> words.any { lower.contains(it) } }?.first ?: "Other"

        var note = text
        amountMatch?.let { note = note.replace(it.value, " ") }
        merchantMatch?.let { note = note.replace(it.value, " ") }
        timeHit?.let { note = note.replace(Regex("(?i)" + Regex.escape(it.first)), " ") }
        note = note.replace(Regex("\\s+"), " ").trim().trimEnd('+', ',', '.').trim()

        return QuickAddResponse(
            amount = amountMatch?.groupValues?.get(1)?.toDouble(),
            merchant = merchantName,
            `when` = whenTime.atOffset(MYT).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            category = category,
            note = note.ifBlank { null },
            missing = buildList { if (amountMatch == null) add("amount") },
        )
    }

    val MYT: ZoneOffset = ZoneOffset.ofHours(8)
}
