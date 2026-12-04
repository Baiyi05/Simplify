package com.simplify.app.data.model

/** Stable database key. Display names and icons live in each account's category catalogue. */
data class Category(val name: String) {
    companion object {
        val Food = Category("Food")
        val Transport = Category("Transport")
        val Toll = Category("Toll")
        val Shopping = Category("Shopping")
        val Bills = Category("Bills")
        val Other = Category("Other")
        val entries = listOf(Food, Transport, Toll, Shopping, Bills, Other)
        fun valueOf(name: String) = Category(name)
    }
}
