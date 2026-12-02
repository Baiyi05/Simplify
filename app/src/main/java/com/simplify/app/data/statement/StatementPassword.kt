package com.simplify.app.data.statement

/**
 * TNG's statement password is the registered mobile number with no spaces, symbols, country
 * code or leading 0 (+6011-2345 6789 → 1123456789). The user can type it any way.
 *
 * Nothing here keeps the password: it is passed in, used, and dropped.
 */
object StatementPassword {
    /** Digits only, then without a leading "60", then without a leading "0". */
    fun normalise(typed: String): String =
        typed.filter { it in '0'..'9' }.removePrefix("60").removePrefix("0")

    /** What to try, in order: the normalised number, then exactly what was typed. */
    fun candidates(typed: String): List<String> =
        listOf(normalise(typed), typed).filter { it.isNotEmpty() }.distinct()

    /** Tries each candidate; WrongPassword only when none opens the file. */
    fun unlock(bytes: ByteArray, typed: String, open: (ByteArray, String) -> PdfOpen = StatementPdf::open): PdfOpen {
        for (candidate in candidates(typed)) {
            val result = open(bytes, candidate)
            if (result != PdfOpen.WrongPassword) return result
        }
        return PdfOpen.WrongPassword
    }
}
