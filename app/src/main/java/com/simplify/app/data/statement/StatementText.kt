package com.simplify.app.data.statement

/**
 * Turns the text of a TNG statement into what may leave the phone: only the transaction
 * lines, with the owner's name, wallet ID, phone number (and e-mail / IC number, if present)
 * removed. Pure Kotlin, unit-tested.
 */
object StatementText {
    const val REMOVED = "[removed]"

    private const val MONTHS = "jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec"
    private val date = Regex(
        """(?i)(?<!\d)(?:\d{1,2}[/.-]\d{1,2}[/.-](?:\d{4}|\d{2})|\d{4}-\d{2}-\d{2}|\d{1,2}\s+(?:$MONTHS)[a-z]*\.?,?\s+\d{2,4})(?!\d)""",
    )
    private val amount = Regex("""(?<![\d.])-?(?:RM\s*)?-?\d{1,3}(?:,\d{3})*\.\d{2}(?![\d.])""", RegexOption.IGNORE_CASE)

    /** "Name: AIMAN BIN ...", "Wallet ID 1234...", "Mobile No: 012-...": the label and its value. */
    private val identityLine = Regex(
        """(?i)^\s*(?:(?:full|customer|account\s+holder|account|user)\s+)?(?:name|wallet\s*(?:id|no\.?|number)|account\s*(?:id|no\.?|number)|""" +
            """(?:mobile|phone|tel(?:ephone)?)\s*(?:no\.?|number)?|e-?mail(?:\s+address)?|(?:nric|ic|mykad)\s*(?:no\.?|number)?|address)""" +
            """(?![a-z])\s*[:：#\-]?\s*(.*)$""",
    )
    private val phone = Regex("""(?<!\d)(?:\+?60[-\s]?|0)1\d[-\s]?\d{3,4}[-\s]?\d{4}(?!\d)""")
    private val longNumber = Regex("""(?<!\d)\d{10,}(?!\d)""")   // wallet IDs, account numbers
    private val icNumber = Regex("""(?<!\d)\d{6}-\d{2}-\d{4}(?!\d)""")
    private val email = Regex("""[\w.+-]+@[\w-]+(?:\.[\w-]+)+""")

    /**
     * The transaction text to send, or null when there are no transactions in it at all
     * (a scanned image, or not a TNG statement).
     * [knownNames]: the signed-in account's name, removed too.
     */
    fun prepare(pages: List<String>, knownNames: List<String> = emptyList()): String? {
        val pageLines = pages.map { page -> page.lines().map { it.trimEnd() } }
        val learned = (pageLines.flatMap { identityValues(it) } + knownNames)
            .map { it.trim() }.filter { it.length >= 3 }.distinct().sortedByDescending { it.length }
        val kept = pageLines.map { lines -> crop(dropIdentityLines(lines)).map { redact(it, learned) } }
            .filter { it.isNotEmpty() }
        if (kept.isEmpty()) return null
        return kept.joinToString("\n\n") { it.joinToString("\n") }
    }

    /** Values written after identity labels. A label alone on its line takes the next line as its value. */
    private fun identityValues(lines: List<String>): List<String> = buildList {
        lines.forEachIndexed { i, line ->
            val m = identityLine.find(line) ?: return@forEachIndexed
            val value = m.groupValues[1].trim()
            if (value.isNotEmpty()) add(value)
            else lines.getOrNull(i + 1)?.takeIf { looksLikeValue(it) }?.let { add(it.trim()) }
        }
    }

    private fun dropIdentityLines(lines: List<String>): List<String> {
        val out = ArrayList<String>(lines.size)
        var skipNext = false
        for (line in lines) {
            if (skipNext) {
                skipNext = false
                if (looksLikeValue(line)) continue
            }
            val m = identityLine.find(line)
            if (m != null) {
                skipNext = m.groupValues[1].isBlank()
                continue
            }
            out += line
        }
        return out
    }

    private fun looksLikeValue(line: String) = line.isNotBlank() && !date.containsMatchIn(line) && !amount.containsMatchIn(line)

    /**
     * Keeps a page's transaction table: from the first row with a date and an amount to the last line with an amount, plus up to two column-header lines
     * just above it. Headers, the customer box and footers outside it are dropped.
     */
    private fun crop(lines: List<String>): List<String> {
        val nonBlank = lines.filter { it.isNotBlank() }
        val start = nonBlank.indices.firstOrNull { i -> date.containsMatchIn(nonBlank[i]) && amountBeforeNextDate(nonBlank, i) }
            ?: return emptyList()
        val end = nonBlank.indices.last { amount.containsMatchIn(nonBlank[it]) }
        var from = start
        while (from > 0 && start - from < 2 && nonBlank[from - 1].none { it.isDigit() }) from--
        return nonBlank.subList(from, end + 1)
    }

    /** A row's amount is on its date line or on one of the next two lines, before another date. */
    private fun amountBeforeNextDate(lines: List<String>, i: Int): Boolean {
        if (amount.containsMatchIn(lines[i])) return true
        for (j in i + 1..minOf(i + 2, lines.lastIndex)) {
            if (date.containsMatchIn(lines[j])) return false
            if (amount.containsMatchIn(lines[j])) return true
        }
        return false
    }

    private fun redact(line: String, learned: List<String>): String {
        var s = line
        for (value in learned) {
            s = s.replace(Regex("(?i)(?<![\\p{L}\\d])" + Regex.escape(value) + "(?![\\p{L}\\d])"), REMOVED)
        }
        return s.replace(email, REMOVED)
            .replace(icNumber, REMOVED)
            .replace(phone, REMOVED)
            .replace(longNumber, REMOVED)
    }
}
