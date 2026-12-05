package com.simplify.app.data.autolog

import com.simplify.app.data.model.Category
import java.math.BigDecimal
import java.security.MessageDigest

data class TngExpense(val amountSen: Long, val merchant: String, val transfer: Boolean)

/**
 * Strict local extraction of money the user SPENT, from TNG eWallet notifications.
 * Only known templates are read; anything unknown, ambiguous, incoming (refunds, cashback,
 * money received, cash in, points, promotions) returns null rather than inventing a payment.
 *
 * Known spending templates (title / body):
 *  - "DuitNow Payment" / "You have paid RM8.00 to ROIYARU SUSHI."
 *  - "Payment" / "You have paid RM10.00 for Cleanpro Express Sdn Bhd." ("for" only after "paid")
 *  - "Payment successful" / "Travel Pass: You have paid RM 50.00 for your My50 Pass. View your …"
 *  - "Payment To: VILLAGE GROCER" / "VILLAGE GROCER: RM2.10 has been deducted from your TNG
 *    eWallet. Merchant Reference No. …" (title and body merchant must agree)
 *  - "DuitNow Transfer is successful!" / "You have successfully transferred RM 29.42 to X."
 *  - "Transfer Successful." / "RM 0.01 has been successfully transferred to X."
 *  - "… Payment of RM1,000.50 to X was successful."
 */
object TngNotificationParser {
    const val PACKAGE = "my.com.tngdigital.ewallet"
    private const val amount = "((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d{2})?)"
    private const val rm = "(?:RM|MYR)\\s*"
    private val rejected = Regex(
        "\\b(failed|unsuccessful|pending|declined|cancelled|canceled|refund|refunded|received|credited|cashback|otp|verification|processing|request|reload|points?|voucher|cashed)\\b" +
            "|top[ -]?up|cash[ -]?in",
        RegexOption.IGNORE_CASE,
    )
    /** "… to you": money coming in, whatever the title says. */
    private val incoming = Regex("\\bto\\s+you\\b(?![a-z'’])", RegexOption.IGNORE_CASE)
    private val paid = Regex("\\byou\\s+(?:have\\s+)?(?:successfully\\s+)?(paid)\\s+$rm$amount(?![\\d.])\\s+(?:to|at|for)\\s+(.+)", RegexOption.IGNORE_CASE)
    private val transferred = Regex("\\byou\\s+(?:have\\s+)?(?:successfully\\s+)?(transferred)\\s+$rm$amount(?![\\d.])\\s+(?:to|at)\\s+(.+)", RegexOption.IGNORE_CASE)
    private val payment = Regex("\\bpayment\\s+of\\s+$rm$amount(?![\\d.])\\s+to\\s+(.+?)\\s+(?:was|is)\\s+successful[!.]?$", RegexOption.IGNORE_CASE)
    /** "VILLAGE GROCER: RM2.10 has been deducted from your TNG eWallet. Merchant Reference No. …" */
    private val deducted = Regex("^(.+):\\s*$rm$amount(?![\\d.])\\s+has\\s+been\\s+deducted\\s+from\\s+your\\s+(?:TNG\\s+)?e-?wallet\\b.*$", RegexOption.IGNORE_CASE)
    private val paymentToTitle = Regex("^payment\\s+to\\s*:\\s*(.+?)\\s*$", RegexOption.IGNORE_CASE)
    /** "RM 0.01 has been successfully transferred to Test Friend." */
    private val transferredTo = Regex("^$rm$amount(?![\\d.])\\s+has\\s+been\\s+(?:successfully\\s+)?transferred\\s+to\\s+(.+?)\\.?$", RegexOption.IGNORE_CASE)
    /** Known trailing sentences that carry no payment data. */
    private val trailer = Regex("\\s*(?:Tap here\\b.*|For details\\b.*|View your\\b.*)$", RegexOption.IGNORE_CASE)
    private val leadingYour = Regex("^your\\s+", RegexOption.IGNORE_CASE)
    private val tngCompany = Regex("touchngo(?:digital)?(?:sdnbhd)?|tngdigital(?:sdnbhd)?")
    private val travelPass = Regex("(?:my\\s?\\d+|travel)\\s+pass", RegexOption.IGNORE_CASE)
    private val money = Regex("(?:RM|MYR)\\s*\\d", RegexOption.IGNORE_CASE)
    private val phone = Regex("(?:\\+?6?01\\d[- ]?\\d{3,4}[- ]?\\d{4})")
    /** Wallet IDs, long numbers and reference codes such as "abc00512345678" or "TP0000…". */
    private val reference = Regex("\\b[A-Za-z]*\\d{6,}[A-Za-z0-9]*\\b")

    fun parse(packageName: String, title: String, body: String, groupSummary: Boolean = false): TngExpense? {
        if (packageName != PACKAGE || groupSummary || body.length > 8000 || title.length > 500) return null
        val head = clean(title)
        val text = clean(body)
        if (rejected.containsMatchIn("$head $text") || incoming.containsMatchIn(text)) return null

        // "Payment To: X" / "X: RM2.10 has been deducted from your TNG eWallet."
        deducted.find(text)?.let { m ->
            val titleMerchant = paymentToTitle.matchEntire(head)?.groupValues?.get(1) ?: return null
            if (!titleMerchant.equals(m.groupValues[1].trim(), ignoreCase = true)) return null
            return expense(m.groupValues[2], titleMerchant, transfer = false)
        }

        // "RM 0.01 has been successfully transferred to Test Friend."
        transferredTo.matchEntire(text.replace(trailer, ""))?.let { m ->
            return expense(m.groupValues[1], m.groupValues[2], transfer = true)
        }

        // "You have paid RM8.00 to X." / "You have successfully transferred RM 29.42 to X." / "Payment of RM… to X was successful."
        val match = paid.find(text) ?: transferred.find(text)
        val fallback = if (match == null) payment.find(text) else null
        val rawAmount = match?.groupValues?.get(2) ?: fallback?.groupValues?.get(1) ?: return null
        // "… for your My50 Pass." -> "My50 Pass"
        val merchant = (match?.groupValues?.get(3) ?: fallback!!.groupValues[2]).replace(leadingYour, "")
        return expense(rawAmount, merchant, transfer = match?.groupValues?.get(1)?.equals("transferred", true) == true)
    }

    /** No soft hyphens (U+00AD), single spaces. */
    private fun clean(s: String) = s.replace("\u00AD", "").replace(Regex("\\s+"), " ").trim()

    private fun expense(rawAmount: String, rawMerchant: String, transfer: Boolean): TngExpense? {
        var merchant = rawMerchant.replace(trailer, "")
            .replace(Regex("\\s+(?:your\\s+)?(?:available\\s+)?balance\\b.*|\\s+(?:merchant\\s+)?(?:ref(?:erence)?(?:\\s+no\\.?)?|transaction\\s+(?:id|reference))\\s*[:#.]?\\s.*", RegexOption.IGNORE_CASE), "")
            .trim().trimEnd('.', '!').trim()
        if (merchant.length !in 2..180 || money.containsMatchIn(merchant)) return null
        if (merchant.equals("you", ignoreCase = true)) return null
        // Never keep phone numbers, wallet IDs or reference numbers, even inside the payee field.
        merchant = merchant.replace(phone, "").replace(reference, "").replace(Regex("\\s{2,}"), " ").trim()
        if (merchant.length < 2 || merchant.none(Char::isLetter)) return null
        val sen = runCatching { BigDecimal(rawAmount.replace(",", "")).movePointRight(2).longValueExact() }.getOrNull() ?: return null
        if (sen !in 1..99_999_999L) return null
        return TngExpense(sen, merchant, transfer)
    }

    /**
     * Touch 'n Go's own company name ("Touch 'n Go Sdn. Bhd.", any punctuation or case). TNG names
     * itself as the payee of its own products and may post a second, more specific notification.
     */
    fun isTngCompany(merchant: String): Boolean = tngCompany.matches(merchant.lowercase().filter(Char::isLetterOrDigit))

    /** A category TNG's own wording makes certain: travel passes (e.g. "My50 Pass") are Transport. */
    fun categoryFor(merchant: String): Category? = if (travelPass.matches(merchant.trim())) Category.Transport else null

    fun fingerprint(notificationKey: String, eventTime: Long, expense: TngExpense): String =
        MessageDigest.getInstance("SHA-256").digest("$notificationKey|$eventTime|${expense.amountSen}|${expense.merchant.lowercase()}|${expense.transfer}".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
