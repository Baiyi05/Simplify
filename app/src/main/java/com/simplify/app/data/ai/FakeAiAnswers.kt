package com.simplify.app.data.ai

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What the demo backend says. Built from the numbers the app sends (API.md requests), so
 * every answer matches the demo account. `**text**` marks bold; `highlight` gets the
 * mustard marker in the app.
 */
object FakeAiAnswers {
    private val names = mapOf(
        "Food" to "Food & mamak", "Transport" to "Grab & transit", "Toll" to "Toll & parking",
        "Shopping" to "Shopping", "Bills" to "Bills", "Other" to "Other",
    )
    private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)

    private fun rm(v: Double) = "RM " + String.format(Locale.US, "%,.2f", v)
    private fun round(v: Double) = BigDecimal(v).setScale(2, RoundingMode.HALF_UP).toDouble()

    fun ask(r: AskRequest): AskResponse {
        if (!r.budget_set) return AskResponse(
            "You have spent ${rm(r.spent)} this month. Set a monthly budget before assessing how much is available to spend.",
            rm(r.spent), emptyList(), r.recent.size,
        )
        if (r.spent == 0.0) return AskResponse("No payments have been recorded this month.", null, emptyList(), 0)
        val q = r.question.lowercase()
        val left = round(r.budget - r.spent)
        val top = r.by_category.filter { it.spent > 0 }.sortedByDescending { it.spent }
        // A new account: nothing to talk about yet (and nothing to pick a "biggest" from).
        if (top.isEmpty()) return AskResponse(
            answer = "**Nothing spent yet this month.** Add a payment or import a statement, then ask again.",
            highlight = null, table = emptyList(), based_on = r.recent.size,
        )
        val table = top.take(3).map { TableRowDto(names[it.category] ?: it.category, it.spent) }
        return when {
            listOf("afford", "concert", "ticket", "buy").any { it in q } -> AskResponse(
                answer = "**Tight, but yes.** ${rm(left)} left for ${r.days_left} days, and you usually spend about RM 190 in ${r.days_left} days. " +
                    "You would end with about RM 17. Skipping Grab this week makes it comfortable.",
                highlight = "about RM 17", table = emptyList(), based_on = r.recent.size,
            )
            "october" in q || "compare" in q || "last month" in q -> AskResponse(
                answer = "**More than October so far.** You have spent ${rm(r.spent)} with ${r.days_left} days to go, " +
                    "against RM 720.00 for all of October. ${names[top.first().category]} grew the most.",
                highlight = rm(r.spent), table = table, based_on = r.recent.size,
            )
            "toll" in q || "parking" in q -> {
                val toll = r.by_category.firstOrNull { it.category == "Toll" }
                val days = r.recent.filter { it.category == "Toll" }.groupBy { it.date }.mapValues { (_, l) -> round(l.sumOf { it.amount }) }
                val (bigDay, bigSum) = days.maxByOrNull { it.value }?.toPair() ?: ("" to 0.0)
                val dayText = if (bigDay.isEmpty()) "" else " The biggest day was ${LocalDate.parse(bigDay).format(DAY)}: ${rm(bigSum)}."
                AskResponse(
                    answer = "**${rm(toll?.spent ?: 0.0)} on toll and parking** this month, of your ${rm(toll?.limit ?: 0.0)} limit.$dayText",
                    highlight = rm(bigSum).takeIf { bigDay.isNotEmpty() }, table = emptyList(), based_on = r.recent.size,
                )
            }
            "sav" in q || "goal" in q -> AskResponse(
                answer = "**Put RM 100 aside now.** You have ${rm(left)} left for ${r.days_left} days and usually spend about RM 190 in that time, " +
                    "so RM 100 is safe to move to savings.",
                highlight = "RM 100", table = emptyList(), based_on = r.recent.size,
            )
            "week" in q -> AskResponse(
                answer = "**RM 309.40 last week**, up 25% on the week before. Monday was the biggest day, with RM 66.00 at AEON Big Subang. " +
                    "Toll on 20 Nov came to RM 28.80.",
                highlight = "up 25%", table = emptyList(), based_on = r.recent.size,
            )
            else -> AskResponse(
                answer = "You have spent ${rm(r.spent)} so far. ${names[top.first().category]} is the biggest part.",
                highlight = rm(r.spent), table = table, based_on = r.recent.size,
            )
        }
    }

    /** Three notes, all true for the week sent: busiest toll day, biggest payment, top category. */
    fun insights(r: InsightsRequest): InsightsResponse {
        val t = r.transactions
        if (t.isEmpty()) return InsightsResponse(emptyList())
        val notes = mutableListOf<InsightNoteDto>()
        t.filter { it.category == "Toll" }.groupBy { it.date }.maxByOrNull { (_, l) -> l.sumOf { it.amount } }?.let { (d, l) ->
            notes += InsightNoteDto("Toll", "Toll on ${LocalDate.parse(d).format(DAY)}: ${rm(round(l.sumOf { it.amount }))}")
        }
        t.maxByOrNull { it.amount }?.let { notes += InsightNoteDto(it.category, "Biggest payment: ${it.merchant}, ${rm(it.amount)}") }
        val total = t.sumOf { it.amount }
        t.groupBy { it.category }.maxByOrNull { (_, l) -> l.sumOf { it.amount } }?.let { (c, l) ->
            val pct = (l.sumOf { it.amount } * 100 / total).toInt()
            val busiest = l.groupBy { it.date }.maxByOrNull { (_, x) -> x.sumOf { it.amount } }!!.key
            notes += InsightNoteDto(c, "${names[c]} was $pct% of the week, most on ${LocalDate.parse(busiest).format(WEEKDAY)}")
        }
        return InsightsResponse(notes)
    }
}
