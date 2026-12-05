package com.simplify.app.data.ai

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Only the public Simplify endpoint is shipped in the APK; provider keys stay on Vercel. */
class RealAiApi(
    baseUrl: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(100, TimeUnit.SECONDS)
        .callTimeout(105, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .build(),
    private val offline: () -> Boolean = { false },
) : AiApi, BatchQuickAdd, StreamingAskApi {
    private val base = baseUrl.trimEnd('/').plus('/').toHttpUrl()
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    override fun streamAsk(request: AskRequest): kotlinx.coroutines.flow.Flow<AskStreamEvent> =
        kotlinx.coroutines.flow.callbackFlow {
            if (offline()) { close(AiException("AI offline")); return@callbackFlow }
            val json = moshi.adapter(AskRequest::class.java).toJson(request)
            val call = client.newCall(Request.Builder().url(base.newBuilder().addPathSegment("ask-stream").build())
                .header("Accept", "text/event-stream").post(json.toRequestBody("application/json; charset=utf-8".toMediaType())).build())
            val activeResponse = java.util.concurrent.atomic.AtomicReference<Response?>()
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { close(AiException("AI stream interrupted", e)) }
                override fun onResponse(call: Call, response: Response) {
                    activeResponse.set(response)
                    try {
                        response.use {
                            if (!it.isSuccessful || it.header("Content-Type")?.startsWith("text/event-stream") != true)
                                throw AiException("AI stream unavailable")
                            val source = it.body?.source() ?: throw AiException("Empty AI stream")
                            val adapter = moshi.adapter(AskStreamEvent::class.java)
                            val text = StringBuilder()
                            var done = false
                            while (!source.exhausted()) {
                                val line = source.readUtf8LineStrict(65536)
                                if (!line.startsWith("data:")) continue
                                val event = adapter.fromJson(line.substring(5).trim()) ?: throw AiException("Invalid AI stream")
                                when (event.type) {
                                    "start" -> Unit
                                    "delta" -> {
                                        val delta = event.text ?: throw AiException("Invalid AI stream")
                                        if (text.length + delta.length > 6000) throw AiException("AI response too long")
                                        text.append(delta)
                                        if (trySend(event).isFailure) return
                                    }
                                    "done" -> {
                                        val answer = event.response ?: throw AiException("Invalid AI stream")
                                        if (answer.answer != text.toString() || answer.answer.isBlank() || answer.based_on < 0 ||
                                            answer.table.isNotEmpty() || answer.changePreview || answer.context != null)
                                            throw AiException("Incomplete AI stream")
                                        trySend(event)
                                        done = true
                                    }
                                    else -> throw AiException("AI stream interrupted")
                                }
                                if (done) break
                            }
                            if (!done) throw AiException("AI stream interrupted")
                        }
                        close()
                    } catch (e: Exception) { close(if (e is AiException) e else AiException("AI stream interrupted", e)) }
                    finally { activeResponse.set(null) }
                }
            })
            awaitClose { call.cancel(); activeResponse.getAndSet(null)?.close() }
        }.buffer(kotlinx.coroutines.channels.Channel.UNLIMITED)

    override suspend fun intent(input: IntentInput): QueryScope = postJson("intent", input)

    override suspend fun drafts(request: QuickAddRequest): List<QuickAddResponse> {
        val items = postJson<QuickAddRequest, QuickBatch>("quick-add", request.copy(batch = true)).items
        if (items.size !in 1..20) throw AiException("Invalid draft count")
        return items.map { item ->
            if (item.kind !in listOf("Expense", "Income", "Transfer")) throw AiException("Invalid transaction type")
            checked(item)
        }
    }

    override suspend fun ask(request: AskRequest): AskResponse =
        postJson<AskRequest, AskResponse>("ask", request).also { response ->
            if (response.based_on < 0) throw AiException("Invalid AI response")
            response.table.forEach { validateAmount(it.value) }
        }

    override suspend fun insights(request: InsightsRequest): InsightsResponse = postJson("insights", request)

    override suspend fun quickAdd(request: QuickAddRequest): QuickAddResponse {
        return checked(postJson("quick-add", request))
    }

    private fun checked(response: QuickAddResponse): QuickAddResponse {
        validateAmount(response.amount)
        response.`when`?.let { value ->
            try { OffsetDateTime.parse(value) }
            catch (_: IllegalArgumentException) { throw AiException("Invalid AI date") }
            catch (_: java.time.format.DateTimeParseException) { throw AiException("Invalid AI date") }
        }
        // The backend uses 0/empty-string placeholders for fields listed in missing.
        return response.copy(
            amount = response.amount.takeUnless { "amount" in response.missing },
            merchant = response.merchant?.takeIf { it.isNotBlank() },
        )
    }

    override suspend fun parseStatement(text: String, fileName: String): ParseStatementResponse {
        if (text.isBlank() || text.length > 80_000) throw AiException("Statement text must be between 1 and 80,000 characters")
        val response = postJson<ParseStatementRequest, ParseStatementResponse>("parse-statement", ParseStatementRequest(text))
        (response.transactions.map { it.date to it.amount } + response.needs_review.map { it.date to it.amount }).forEach { (date, amount) ->
            try { LocalDate.parse(date) }
            catch (_: java.time.format.DateTimeParseException) { throw AiException("Invalid AI date") }
            validateAmount(amount)
        }
        return response
    }

    override suspend fun parseReceipt(image: ByteArray, fileName: String): ParseReceiptResponse {
        val mime = AiUploads.imageMime(image)
        val extension = when (mime) { "image/jpeg" -> "jpg"; "image/webp" -> "webp"; else -> "png" }
        return upload<ParseReceiptResponse>("parse-receipt", "image", image, mime, "receipt.$extension").also {
            validateAmount(it.amount)
            if (it.date != null && AiDates.receiptTime(it.date) == null) throw AiException("Invalid AI date")
        }
    }

    private suspend inline fun <reified I : Any, reified O : Any> postJson(path: String, value: I): O =
        withContext(Dispatchers.IO) {
            val body = moshi.adapter(I::class.java).toJson(value).toRequestBody("application/json; charset=utf-8".toMediaType())
            execute(path, body)
        }

    private suspend inline fun <reified O : Any> upload(path: String, field: String, bytes: ByteArray, mime: String, name: String): O =
        withContext(Dispatchers.IO) {
            AiUploads.validateSize(bytes.size)
            val categories = currentCategoryOptions()
            val type = com.squareup.moshi.Types.newParameterizedType(List::class.java, CategoryOptionDto::class.java)
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart(field, name, bytes.toRequestBody(mime.toMediaType()))
                .apply { if (categories.isNotEmpty()) addFormDataPart("categories", moshi.adapter<List<CategoryOptionDto>>(type).toJson(categories)) }.build()
            execute(path, body)
        }

    private suspend inline fun <reified O : Any> execute(path: String, body: RequestBody): O {
        if (offline()) throw AiException("Simulated: couldn't reach Simplify AI")
        val request = Request.Builder().url(base.newBuilder().addPathSegment(path).build())
            .header("Accept", "application/json").post(body).build()
        val json = awaitBody(client.newCall(request))
        try {
            return moshi.adapter(O::class.java).fromJson(json) ?: throw AiException("Empty AI response")
        } catch (error: JsonDataException) {
            throw AiException("Invalid AI response", error)
        } catch (error: IOException) {
            throw AiException("Invalid AI response", error)
        }
    }

    private suspend fun awaitBody(call: Call): String = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(AiException("Couldn't reach Simplify AI", e))
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val body = response.use {
                        // Do not surface server bodies: they may contain private data.
                        if (!it.isSuccessful) throw AiException("Simplify AI returned HTTP ${it.code}")
                        it.body?.string() ?: throw AiException("Empty AI response")
                    }
                    if (continuation.isActive) continuation.resume(body)
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(
                        if (error is AiException) error else AiException("Couldn't read Simplify AI response", error),
                    )
                }
            }
        })
    }

    private fun validateAmount(amount: Double?) {
        if (amount != null && (!amount.isFinite() || amount < 0 || amount > 1_000_000_000)) throw AiException("Invalid AI amount")
    }
}
