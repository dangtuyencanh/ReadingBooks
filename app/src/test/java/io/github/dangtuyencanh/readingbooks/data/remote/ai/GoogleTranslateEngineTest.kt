package io.github.dangtuyencanh.readingbooks.data.remote.ai

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class GoogleTranslateEngineTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun buildClient(handler: (okhttp3.Request, String) -> Pair<Int, String>): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buf = Buffer()
                req.body?.writeTo(buf)
                val bodyStr = buf.readUtf8()
                val (code, jsonBody) = handler(req, bodyStr)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 200) "OK" else "Error")
                    .body(jsonBody.toResponseBody("application/json; charset=utf-8".toMediaType()))
                    .build()
            }
            .build()
    }

    @Test
    fun translateDetailed_usesPostAndRetriesOnTransient429() = runBlocking {
        val attempts = AtomicInteger(0)
        val client = buildClient { req, _ ->
            assertEquals("POST", req.method)
            val attempt = attempts.incrementAndGet()
            if (attempt == 1) {
                429 to """{"error":"rate limit"}"""
            } else {
                200 to """[[["Xin chào thế giới","Hello world",null,null,1]],null,"en"]"""
            }
        }
        val engine = GoogleTranslateEngine(client, json)

        val out = engine.translateDetailed("Hello world", "vi")

        assertEquals(2, attempts.get())
        assertEquals("Xin chào thế giới", out.translatedText)
        assertEquals("en", out.detectedSourceLang)
        assertFalse(out.isSameLanguage)
    }

    @Test
    fun translateDetailed_chunksLongParagraphWithoutLoss() = runBlocking {
        val calls = AtomicInteger(0)
        val client = buildClient { _, body ->
            calls.incrementAndGet()
            assertTrue(body.startsWith("q="))
            200 to """[[["Đoạn đã dịch.","Source sentence.",null,null,1]],null,"en"]"""
        }
        val engine = GoogleTranslateEngine(client, json)
        val longText = buildString {
            repeat(120) {
                append("This is a sample English sentence used for chunking verification. ")
            }
        }.trim()

        val out = engine.translateDetailed(longText, "vi")

        assertTrue("Expected >1 chunk requests for >2400 chars", calls.get() >= 2)
        assertTrue(out.translatedText.contains("Đoạn đã dịch."))
    }

    @Test
    fun translateDetailed_throwsWhenDifferentLanguageReturnsUnchangedSource() = runBlocking {
        val client = buildClient { _, _ ->
            200 to """[[["This paragraph was accidentally echoed back without translation.","This paragraph was accidentally echoed back without translation.",null,null,1]],null,"en"]"""
        }
        val engine = GoogleTranslateEngine(client, json)

        try {
            engine.translateDetailed(
                "This paragraph was accidentally echoed back without translation.",
                "vi"
            )
            fail("Expected IOException when source text is echoed unchanged for a different target language")
        } catch (_: IOException) {
            // Expected so caller does not cache untranslated text
        }
    }

    @Test
    fun translateDetailed_allowsUnchangedTextWhenAlreadySameLanguage() = runBlocking {
        val client = buildClient { _, _ ->
            200 to """[[["Đây là một đoạn văn tiếng Việt hoàn chỉnh.","Đây là một đoạn văn tiếng Việt hoàn chỉnh.",null,null,1]],null,"vi"]"""
        }
        val engine = GoogleTranslateEngine(client, json)

        val out = engine.translateDetailed("Đây là một đoạn văn tiếng Việt hoàn chỉnh.", "vi")

        assertTrue(out.isSameLanguage)
        assertEquals("Đây là một đoạn văn tiếng Việt hoàn chỉnh.", out.translatedText)
    }
}
