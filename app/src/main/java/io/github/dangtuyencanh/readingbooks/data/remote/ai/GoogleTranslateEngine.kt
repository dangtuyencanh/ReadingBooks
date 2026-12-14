package io.github.dangtuyencanh.readingbooks.data.remote.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

data class GoogleTranslateOutput(
    val translatedText: String,
    val detectedSourceLang: String?,
    val isSameLanguage: Boolean
)

/**
 * Free fallback translation engine using Google Translate GTX endpoint over HTTP POST,
 * with automatic chunking for long paragraphs and transient retry/backoff.
 */
@Singleton
class GoogleTranslateEngine @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun translate(text: String, targetLang: String = "vi"): String {
        return translateDetailed(text, targetLang).translatedText
    }

    suspend fun translateDetailed(text: String, targetLang: String = "vi"): GoogleTranslateOutput =
        withContext(Dispatchers.IO) {
            if (text.isBlank()) {
                return@withContext GoogleTranslateOutput("", null, isSameLanguage = true)
            }
            val chunks = chunkText(text)
            val sb = StringBuilder()
            var detectedLang: String? = null
            var anySameLanguage = false

            for ((idx, chunk) in chunks.withIndex()) {
                val out = translateChunkWithRetry(chunk, targetLang)
                if (idx > 0 && sb.isNotEmpty() && !sb.last().isWhitespace()) {
                    sb.append(' ')
                }
                sb.append(out.translatedText)
                if (detectedLang == null && !out.detectedSourceLang.isNullOrBlank()) {
                    detectedLang = out.detectedSourceLang
                }
                if (out.isSameLanguage) anySameLanguage = true
            }

            val merged = sb.toString().trim()
            if (merged.isBlank()) {
                throw IOException("Empty translation returned")
            }
            val sameLang = isLanguageEquivalent(detectedLang, targetLang) || anySameLanguage
            GoogleTranslateOutput(
                translatedText = merged,
                detectedSourceLang = detectedLang,
                isSameLanguage = sameLang
            )
        }

    private suspend fun translateChunkWithRetry(chunk: String, targetLang: String): GoogleTranslateOutput {
        var lastError: Throwable? = null
        val retryDelaysMs = longArrayOf(300L, 800L)
        for (attempt in 0..retryDelaysMs.size) {
            try {
                return executePostTranslate(chunk, targetLang)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                if (attempt < retryDelaysMs.size) {
                    delay(retryDelaysMs[attempt].milliseconds)
                }
            }
        }
        throw (lastError as? IOException) ?: IOException("Translation failed: ${lastError?.message}", lastError)
    }

    private fun executePostTranslate(text: String, targetLang: String): GoogleTranslateOutput {
        val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", targetLang)
            .addQueryParameter("dt", "t")
            .build()

        val formBody = FormBody.Builder()
            .add("q", text)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ReadingBooks-Android/1.0")
            .post(formBody)
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Translation service error (HTTP ${response.code})")
            }
            val raw = response.body.string()
            val root = json.parseToJsonElement(raw).jsonArray
            val segments = root.firstOrNull() as? JsonArray
                ?: throw IOException("Malformed translation payload")
            val sb = StringBuilder()
            for (seg in segments) {
                val arr = seg as? JsonArray ?: continue
                arr.firstOrNull()?.jsonPrimitive?.contentOrNull?.let { sb.append(it) }
            }
            val translated = sb.toString().trim()
            if (translated.isBlank()) {
                throw IOException("Blank translation response")
            }
            val detectedSource = root.getOrNull(2)?.jsonPrimitive?.contentOrNull
            val sameLanguage = isLanguageEquivalent(detectedSource, targetLang)
            if (!sameLanguage &&
                translated == text.trim() &&
                text.count { it.isLetter() } >= 15
            ) {
                throw IOException("Translation returned unchanged source text")
            }
            return GoogleTranslateOutput(
                translatedText = translated,
                detectedSourceLang = detectedSource,
                isSameLanguage = sameLanguage
            )
        }
    }

    private fun isLanguageEquivalent(sourceLang: String?, targetLang: String): Boolean {
        if (sourceLang.isNullOrBlank()) return false
        val s = sourceLang.lowercase().substringBefore('-').substringBefore('_')
        val t = targetLang.lowercase().substringBefore('-').substringBefore('_')
        return s == t
    }

    private fun chunkText(text: String): List<String> {
        val maxChars = MAX_CHARS_PER_REQUEST
        if (text.length <= maxChars) return listOf(text)
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            if (text.length - start <= maxChars) {
                chunks.add(text.substring(start))
                break
            }
            val limit = start + maxChars
            var splitAt = -1
            for (i in limit downTo (start + maxChars / 2)) {
                val ch = text[i]
                if (ch == '\n' || ch == '.' || ch == '!' || ch == '?' || ch == '。' || ch == '！' || ch == '？') {
                    splitAt = i + 1
                    break
                }
            }
            if (splitAt <= start) {
                for (i in limit downTo (start + maxChars / 2)) {
                    if (text[i].isWhitespace()) {
                        splitAt = i + 1
                        break
                    }
                }
            }
            if (splitAt <= start) splitAt = limit
            val piece = text.substring(start, splitAt).trim()
            if (piece.isNotEmpty()) chunks.add(piece)
            start = splitAt
        }
        return chunks.ifEmpty { listOf(text) }
    }

    companion object {
        private const val MAX_CHARS_PER_REQUEST = 2400
    }
}
