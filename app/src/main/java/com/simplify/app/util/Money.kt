package com.simplify.app.util

import java.util.Locale
import kotlin.math.abs

/**
 * Ringgit formatting. Amounts are whole sen (RM 1 = 100 sen) everywhere, so no floating
 * point ever touches money.
 */
object Money {
    /** 84260 → "842.60", 110400 → "1,104.00". */
    fun format(sen: Long): String {
        val a = abs(sen)
        val s = String.format(Locale.US, "%,d.%02d", a / 100, a % 100)
        return if (sen < 0) "-$s" else s
    }

    /** 120000 → "1,200"; 120050 → "1,200.50" (budgets are usually whole ringgit). */
    fun formatShort(sen: Long): String =
        if (sen % 100 == 0L) String.format(Locale.US, "%,d", sen / 100) else format(sen)

    /** Rounded to whole ringgit, half up: 3600 → "36", 1650 → "17". */
    fun wholeRm(sen: Long): String = String.format(Locale.US, "%,d", (abs(sen) + 50) / 100)
}
