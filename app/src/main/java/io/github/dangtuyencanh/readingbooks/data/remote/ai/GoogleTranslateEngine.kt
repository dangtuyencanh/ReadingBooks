package io.github.dangtuyencanh.readingbooks.data.remote.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Free fallback translation engine using Google Translate GTX endpoint + kotlinx.serialization.
 */
@Singleton
class GoogleTranslateEngine @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun translate(text: String, targetLang: String = "vi"): String = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext ""
        val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", targetLang)
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", text)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ReadingBooks-Android/1.0")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Translation service error (HTTP ${response.code})")
            }
            val raw = response.body.string()
            val root = json.parseToJsonElement(raw).jsonArray
            val segments = root.firstOrNull() as? JsonArray ?: return@withContext text
            val sb = StringBuilder()
            for (seg in segments) {
                val arr = seg as? JsonArray ?: continue
                arr.firstOrNull()?.jsonPrimitive?.contentOrNull?.let { sb.append(it) }
            }
            sb.toString().ifBlank { text }
        }
    }
}
