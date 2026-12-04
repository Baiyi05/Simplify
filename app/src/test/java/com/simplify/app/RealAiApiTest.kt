package com.simplify.app

import com.simplify.app.data.ai.*
import com.squareup.moshi.Moshi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class RealAiApiTest {
    private val server = MockWebServer().apply { start() }
    private val client = OkHttpClient.Builder().retryOnConnectionFailure(false).build()
    private val api = RealAiApi(server.url("/").toString(), client)
    private val transaction = """{"date":"2026-11-19","merchant":"Test Cafe","amount":12.5,"category":"Food"}"""
    private val quick = """{"amount":12.5,"merchant":"Test Cafe","when":"2026-11-24T12:00:00+08:00","category":"Food","note":"Lunch","missing":[]}"""

    @After fun close() {
        client.dispatcher.cancelAll()
        server.shutdown()
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }

    private fun respond(json: String) = server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(json))
    private fun recorded() = checkNotNull(server.takeRequest(2, TimeUnit.SECONDS))

    private suspend fun failure(block: suspend () -> Unit): AiException {
        try { block() } catch (error: AiException) { return error }
        throw AssertionError("Expected AiException")
    }

    @Test fun realBackendIsTheDefaultImplementation() {
        assertTrue(if (BuildConfig.USE_FAKE_AI) AiApiProvider.api is FakeAiApi else AiApiProvider.api is RealAiApi)
        assertEquals("https://simplify-backend-six.vercel.app/", BuildConfig.AI_BASE_URL)
    }

    @Test fun askUsesTheContractAndReadsStructuredAnswers() = runBlocking {
        respond("""{"answer":"You have RM 100 remaining.","highlight":"RM 100","table":[{"label":"Food","value":12.5}],"based_on":1,"future_field":true}""")
        val response = api.ask(AskRequest("Can I afford lunch?", "2026-11", 200.0, 100.0, 6,
            listOf(CategorySpendDto("Food", 12.5, 50.0)), listOf(TransactionDto("2026-11-19", "Test Cafe", 12.5, "Food"))))
        assertEquals(1, response.based_on)
        assertEquals(12.5, response.table.single().value, 0.0)
        val request = recorded()
        assertEquals("/ask", request.path)
        assertEquals("POST", request.method)
        assertTrue(request.getHeader("Content-Type")!!.startsWith("application/json"))
        assertNull(request.getHeader("Authorization"))
        val payload = Moshi.Builder().build().adapter(Map::class.java).fromJson(request.body.readUtf8())!!
        assertEquals(setOf("question", "month", "budget", "budget_set", "spent", "days_left", "by_category", "recent", "categories"), payload.keys)
    }

    @Test fun insightsUsesWeekStartAndParsesAnEmptyWeek() = runBlocking {
        respond("""{"notes":[]}""")
        assertTrue(api.insights(InsightsRequest("2026-11-16", emptyList())).notes.isEmpty())
        val request = recorded()
        assertEquals("/insights", request.path)
        assertTrue(request.body.readUtf8().contains("\"week_start\":\"2026-11-16\""))
    }

    @Test fun quickAddPreservesOffsetAndConvertsMissingAmountToNull() = runBlocking {
        respond(quick)
        val response = api.quickAdd(QuickAddRequest("lunch 12.50", "2026-11-24T13:00:00+08:00"))
        assertEquals("2026-11-24T12:00:00+08:00", response.`when`)
        assertEquals("/quick-add", recorded().path)
        respond("""{"amount":0,"merchant":"","when":"2026-11-24T00:00:00+08:00","category":"Other","note":"food","missing":["amount","merchant","when"]}""")
        val missing = api.quickAdd(QuickAddRequest("food", "2026-11-24T13:00:00+08:00"))
        assertNull(missing.amount)
        assertNull(missing.merchant)
        assertTrue("amount" in missing.missing)
    }

    @Test fun statementSendsOnlyExtractedTextAndHidesTheOriginalFilename() = runBlocking {
        respond("""{"transactions":[$transaction],"needs_review":[{"date":"2026-11-20","merchant":"QR","amount":35,"reason":"merchant_unclear"}]}""")
        val text = "2026-11-19 Test Cafe Debit RM 12.50"
        val response = api.parseStatement(text, "private-wallet-0123456789.pdf")
        assertEquals(1, response.transactions.size)
        assertEquals("merchant_unclear", response.needs_review.single().reason)
        val request = recorded()
        assertEquals("/parse-statement", request.path)
        assertTrue(request.getHeader("Content-Type")!!.startsWith("application/json"))
        val body = request.body.readUtf8()
        val payload = Moshi.Builder().build().adapter(Map::class.java).fromJson(body)!!
        assertEquals(mapOf("text" to text, "categories" to emptyList<Any>()), payload)
        assertFalse(body.contains("password"))
        assertFalse(body.contains("%PDF"))
        assertFalse(body.contains("private-wallet"))
    }

    @Test fun receiptDetectsPngFromBytesAndPreservesDateOnlyResponses() = runBlocking {
        respond(transaction)
        val png = byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10)
        val result = api.parseReceipt(png, "misleading.jpg")
        assertEquals("2026-11-19", result.date)
        assertEquals(LocalDateTime.of(2026, 11, 19, 0, 0), AiDates.receiptTime(result.date!!))
        val request = recorded()
        assertEquals("/parse-receipt", request.path)
        val body = request.body.readUtf8()
        assertTrue(body.contains("name=\"image\"; filename=\"receipt.png\""))
        assertTrue(body.contains("Content-Type: image/png"))
    }

    @Test fun httpFailuresAndMalformedResponsesUseExistingUiErrorType() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(502).setBody("secret provider details"))
        val error = failure { api.insights(InsightsRequest("2026-11-16", emptyList())) }
        assertFalse(error.message!!.contains("secret"))
        respond("not json")
        failure { api.insights(InsightsRequest("2026-11-16", emptyList())) }
        respond("""{"answer":"missing required fields"}""")
        failure { api.ask(AskRequest("q", "2026-11", 0.0, 0.0, 0, emptyList(), emptyList())) }
        Unit
    }

    @Test fun invalidDatesAndAmountsAreRejectedBeforeTheUiUsesThem() = runBlocking {
        respond("""{"transactions":[{"date":"2026-02-30","merchant":"Cafe","amount":1,"category":"Food"}],"needs_review":[]}""")
        failure { api.parseStatement("2026-11-19 Test Cafe 12.50", "test.pdf") }
        respond(quick.replace("12.5", "-1"))
        failure { api.quickAdd(QuickAddRequest("lunch", "2026-11-24T13:00:00+08:00")) }
        Unit
    }

    @Test fun cancellingTheCoroutineCancelsTheHttpCall() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val pending = async { api.quickAdd(QuickAddRequest("lunch", "2026-11-24T13:00:00+08:00")) }
        withTimeout(5000) { while (server.requestCount == 0) delay(10) }
        pending.cancelAndJoin()
        withTimeout(5000) { while (client.dispatcher.runningCallsCount() > 0) delay(10) }
        assertTrue(pending.isCancelled)
    }

    @Test fun demoOfflineSwitchAndUploadLimitsPreventNetworkRequests() = runBlocking {
        val offlineApi = RealAiApi(server.url("/").toString(), client, offline = { true })
        failure { offlineApi.insights(InsightsRequest("2026-11-16", emptyList())) }
        failure { api.parseStatement("a".repeat(80_001), "huge.pdf") }
        failure { api.parseStatement("  ", "empty.pdf") }
        failure { api.parseReceipt("not an image".toByteArray(), "fake.png") }
        assertEquals(0, server.requestCount)
    }

    @Test fun boundedFileReadingAndDateCompatibility() {
        assertArrayEquals(byteArrayOf(1, 2), AiUploads.read(ByteArrayInputStream(byteArrayOf(1, 2))))
        try {
            AiUploads.read(ByteArrayInputStream(ByteArray(AiUploads.MAX_BYTES + 1)))
            fail("Expected upload limit")
        } catch (_: AiException) { }
        assertEquals(LocalDateTime.of(2026, 11, 24, 8, 42), AiDates.receiptTime("2026-11-24T00:42:00Z"))
        assertNull(AiDates.receiptTime("invalid"))
    }
}
