package com.simplify.app.data.demo

import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Category.Companion.Bills
import com.simplify.app.data.model.Category.Companion.Food
import com.simplify.app.data.model.Category.Companion.Shopping
import com.simplify.app.data.model.Category.Companion.Toll
import com.simplify.app.data.model.Category.Companion.Transport
import com.simplify.app.data.model.Payment
import com.simplify.app.data.model.PaymentSource
import com.simplify.app.data.model.PaymentSource.AutoLog
import com.simplify.app.data.model.PaymentSource.Manual
import com.simplify.app.data.model.PaymentSource.Statement
import java.time.LocalDateTime

/**
 * The demo account's 46 November payments. They reproduce the design exactly:
 *  - the nine rows on the Spending board (17–24 Nov),
 *  - the Summary totals (Food 312.40, Grab 184.00, Shopping 150.00, Bills 100.00, Toll 96.20),
 *  - Last week 16–22 Nov = RM 309.40, 14 mamak visits, 3 earlier Shopee payments.
 * Unit-tested in DemoPaymentsTest. DemoSeed puts them in the demo database.
 */
object DemoPayments {
    private var nextId = 1L

    private fun p(day: Int, h: Int, m: Int, merchant: String, sen: Long, cat: Category, src: PaymentSource = AutoLog, note: String = "") =
        Payment(nextId++, merchant, sen, cat, LocalDateTime.of(2026, 11, day, h, m), note, src)

    val november: List<Payment> = listOf(
        // ---- On the Spending board ----
        p(24, 8, 42, "Mamak Ali Corner", 650, Food, note = "teh tarik + roti canai"),
        p(23, 18, 20, "Grab", 1420, Transport),
        p(23, 13, 5, "Kopitiam Lim", 900, Food, Manual),
        p(21, 21, 14, "Shopee", 4200, Shopping, Statement, "phone case"),
        p(20, 17, 45, "PLUS Toll", 2380, Toll),
        p(20, 14, 30, "Parking Sunway Pyramid", 500, Toll),
        p(19, 22, 10, "7-Eleven Jalan SS15", 890, Food),
        p(18, 9, 0, "Unifi", 10000, Bills),
        p(17, 7, 50, "LRT Reload", 2000, Transport),
        // ---- 16 Nov (rest of "last week") ----
        p(16, 20, 15, "Restoran Mamak Bistro", 1870, Food),
        p(16, 23, 40, "Grab", 2500, Transport),
        p(16, 16, 30, "AEON Big Subang", 6600, Shopping),
        // ---- 1–15 Nov ----
        p(15, 22, 30, "Mamak Sri Ganesh", 2670, Food),
        p(15, 17, 20, "Shell Jalan Kewajipan", 1600, Transport),
        p(15, 13, 15, "Parking Sunway Pyramid", 600, Toll),
        p(14, 19, 45, "Pizza Hut Subang", 5060, Food),
        p(14, 9, 5, "PLUS Toll", 1120, Toll),
        p(13, 8, 25, "Mamak Ali Corner", 810, Food),
        p(13, 18, 50, "Grab", 1100, Transport),
        p(13, 21, 50, "Shopee", 1110, Shopping, Statement),
        p(12, 13, 0, "Restoran Mamak Bistro", 1740, Food),
        p(12, 8, 35, "LDP Toll", 210, Toll),
        p(11, 21, 15, "Mamak Sri Ganesh", 2260, Food),
        p(11, 18, 0, "Parking Mid Valley", 400, Toll),
        p(10, 8, 20, "Mamak Ali Corner", 730, Food),
        p(10, 19, 5, "Grab", 1540, Transport),
        p(9, 12, 40, "Kopitiam Lim", 1450, Food, Statement),
        p(9, 9, 10, "PLUS Toll", 1120, Toll, Statement),
        p(9, 23, 5, "Shopee", 1200, Shopping, Statement),
        p(8, 12, 50, "Restoran Mamak Bistro", 1680, Food, Statement),
        p(8, 10, 0, "Petronas Subang Jaya", 3000, Transport, Statement),
        p(7, 20, 40, "Mamak Sri Ganesh", 2450, Food, Statement),
        p(7, 17, 30, "SMART Tunnel", 300, Toll, Statement),
        p(6, 8, 30, "Mamak Ali Corner", 690, Food, Statement),
        p(6, 8, 50, "PLUS Toll", 1070, Toll, Statement),
        p(5, 15, 20, "Tealive SS15", 990, Food, Statement),
        p(5, 18, 30, "Grab", 1260, Transport, Statement),
        p(5, 8, 40, "Parking KLCC", 800, Toll, Statement),
        p(4, 22, 5, "Restoran Mamak Bistro", 1920, Food, Statement),
        p(4, 22, 40, "Shopee", 1890, Shopping, Statement),
        p(3, 13, 10, "Mamak Sri Ganesh", 1560, Food, Statement),
        p(3, 7, 45, "LRT Reload", 2000, Transport, Statement),
        p(2, 8, 15, "Mamak Ali Corner", 780, Food, Statement),
        p(2, 9, 20, "PLUS Toll", 1120, Toll, Statement),
        p(1, 21, 30, "Restoran Mamak Bistro", 2140, Food, Statement),
        p(1, 23, 10, "Grab", 1980, Transport, Statement),
    )

    /**
     * Before November: one auto-logged Grab ride on 18 Oct. The demo October statement
     * contains the same ride, so Review import shows it as "DUPLICATE │ ALREADY AUTO-LOGGED".
     */
    val earlier: List<Payment> = listOf(
        Payment(nextId++, "Grab", 1650, Transport, LocalDateTime.of(2026, 10, 18, 18, 10), "", AutoLog),
    )
}
