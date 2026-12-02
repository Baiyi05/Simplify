package com.simplify.app.data.ai

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.security.MessageDigest

/** Only structured answers are persisted; no PDF bytes, image bytes, passwords or auth tokens. */
object LocalAiCodec {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val ask = moshi.adapter(AskResponse::class.java)
    private val insight = moshi.adapter(InsightsResponse::class.java)
    private val input = moshi.adapter(InsightsRequest::class.java)
    fun encode(response: AskResponse): String = ask.toJson(response)
    fun encode(response: InsightsResponse): String = insight.toJson(response)
    fun answer(json: String?): AskResponse? = runCatching { json?.let(ask::fromJson) }.getOrNull()
    fun insights(json: String?): InsightsResponse? = runCatching { json?.let(insight::fromJson) }.getOrNull()
    fun key(request: InsightsRequest): String = MessageDigest.getInstance("SHA-256")
        .digest(input.toJson(request).toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
