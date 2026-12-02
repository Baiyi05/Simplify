package com.simplify.app.data.autolog

import java.math.BigDecimal
import java.security.MessageDigest

data class TngExpense(val amountSen: Long, val merchant: String, val transfer: Boolean)

/** Strict local extraction. Unknown templates stay unrecorded rather than inventing a purchase. */
object TngNotificationParser {
    const val PACKAGE = "my.com.tngdigital.ewallet"
    private const val amount = "((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d{2})?)"
    private val rejected = Regex("\\b(failed|unsuccessful|pending|declined|cancelled|canceled|refund|refunded|received|credited|cashback|otp|verification|processing|request|reload)\\b|top[ -]?up", RegexOption.IGNORE_CASE)
    private val paid = Regex("\\byou\\s+(?:have\\s+)?(?:successfully\\s+)?(paid|transferred)\\s+(?:RM|MYR)\\s*$amount(?![\\d.])\\s+(?:to|at)\\s+(.+)", RegexOption.IGNORE_CASE)
    private val payment = Regex("\\bpayment\\s+of\\s+(?:RM|MYR)\\s*$amount(?![\\d.])\\s+to\\s+(.+?)\\s+(?:was|is)\\s+successful[!.]?$", RegexOption.IGNORE_CASE)
    private val money = Regex("(?:RM|MYR)\\s*\\d", RegexOption.IGNORE_CASE)

    fun parse(packageName: String, title: String, body: String, groupSummary: Boolean = false): TngExpense? {
        if (packageName != PACKAGE || groupSummary || body.length > 8000) return null
        val text = body.replace(Regex("\\s+"), " ").trim()
        if (rejected.containsMatchIn("$title $text")) return null
        val match = paid.find(text)
        val fallback = if (match == null) payment.find(text) else null
        val rawAmount = match?.groupValues?.get(2) ?: fallback?.groupValues?.get(1) ?: return null
        var merchant = match?.groupValues?.get(3) ?: fallback!!.groupValues[2]
        merchant = merchant.replace(Regex("\\s+(?:your\\s+)?(?:available\\s+)?balance\\b.*|\\s+(?:ref(?:erence)?|transaction\\s+id)\\s*[:#].*", RegexOption.IGNORE_CASE), "")
            .trim().trimEnd('.', '!').trim()
        if (merchant.length !in 2..180 || money.containsMatchIn(merchant)) return null
        // Do not retain phone/account identifiers even when the source puts one in the payee field.
        merchant = merchant.replace(Regex("(?:\\+?6?01\\d[- ]?\\d{3,4}[- ]?\\d{4})|\\b\\d{10,}\\b"), "").trim()
        if (merchant.length < 2 || merchant.none(Char::isLetter)) return null
        val sen = runCatching { BigDecimal(rawAmount.replace(",", "")).movePointRight(2).longValueExact() }.getOrNull() ?: return null
        if (sen !in 1..99_999_999L) return null
        return TngExpense(sen, merchant, match?.groupValues?.get(1)?.equals("transferred", true) == true)
    }

    fun fingerprint(notificationKey: String, eventTime: Long, expense: TngExpense): String =
        MessageDigest.getInstance("SHA-256").digest("$notificationKey|$eventTime|${expense.amountSen}|${expense.merchant.lowercase()}|${expense.transfer}".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
