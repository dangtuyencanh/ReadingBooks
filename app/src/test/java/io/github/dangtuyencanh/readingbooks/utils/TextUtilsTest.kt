package io.github.dangtuyencanh.readingbooks.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset
import java.util.Calendar

class TextUtilsTest {

    @Test
    fun splitSentences_preservesOffsetsAndHandlesPunctuation() {
        val text = "Câu một kết thúc. Câu hai hỏi gì? Câu ba!"
        val sentences = TextUtils.splitSentences(text)
        assertEquals(3, sentences.size)
        assertEquals("Câu một kết thúc.", sentences[0].text)
        assertEquals("Câu hai hỏi gì?", sentences[1].text)
        assertEquals("Câu ba!", sentences[2].text)

        for (s in sentences) {
            assertEquals(s.text, text.substring(s.startOffset, s.endOffset))
        }
    }

    @Test
    fun decodeWithDetectedCharset_handlesBomAndNonUtf8Charsets() {
        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Xin chào".toByteArray(Charsets.UTF_8)
        assertEquals("Xin chào", TextUtils.decodeWithDetectedCharset(utf8Bom))

        val utf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Hello".toByteArray(Charsets.UTF_16LE)
        assertEquals("Hello", TextUtils.decodeWithDetectedCharset(utf16Le))

        val win1252 = "Café résumé naïve".toByteArray(Charset.forName("Windows-1252"))
        val decoded = TextUtils.decodeWithDetectedCharset(win1252)
        assertTrue(decoded.contains("Caf"))
    }

    @Test
    fun sha256Hex_isDeterministicAnd64Chars() {
        val hash1 = TextUtils.sha256Hex("readingbooks")
        val hash2 = TextUtils.sha256Hex("readingbooks".toByteArray(Charsets.UTF_8))
        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
    }

    @Test
    fun startOfTodayMillis_zeroesHourMinuteSecondMillis() {
        val midnight = TextUtils.startOfTodayMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = midnight }
        assertEquals(0, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
        assertEquals(0, cal.get(Calendar.SECOND))
        assertEquals(0, cal.get(Calendar.MILLISECOND))
    }
}
