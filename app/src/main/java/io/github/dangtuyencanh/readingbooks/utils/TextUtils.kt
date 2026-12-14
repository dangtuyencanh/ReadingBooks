package io.github.dangtuyencanh.readingbooks.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import io.github.dangtuyencanh.readingbooks.domain.model.Sentence
import org.mozilla.universalchardet.UniversalDetector
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.Calendar
import kotlin.math.abs

object TextUtils {

    private val SENTENCE_END_REGEX = Regex("(?<=[.!?。！？…\"”»])\\s+")

    fun splitSentences(text: String): List<Sentence> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()

        val result = mutableListOf<Sentence>()
        var cursor = 0
        var idx = 0

        val matches = SENTENCE_END_REGEX.findAll(trimmed)
        for (m in matches) {
            val end = m.range.first + 1
            val piece = trimmed.substring(cursor, end).trim()
            if (piece.isNotEmpty()) {
                val startOffset = trimmed.indexOf(piece, cursor).coerceAtLeast(cursor)
                result.add(
                    Sentence(
                        sentenceIndex = idx++,
                        text = piece,
                        startOffset = startOffset,
                        endOffset = startOffset + piece.length
                    )
                )
            }
            cursor = m.range.last + 1
        }
        if (cursor < trimmed.length) {
            val tail = trimmed.substring(cursor).trim()
            if (tail.isNotEmpty()) {
                val startOffset = trimmed.indexOf(tail, cursor).coerceAtLeast(cursor)
                result.add(
                    Sentence(
                        sentenceIndex = idx,
                        text = tail,
                        startOffset = startOffset,
                        endOffset = startOffset + tail.length
                    )
                )
            }
        }
        if (result.isEmpty()) {
            result.add(Sentence(0, trimmed, 0, trimmed.length))
        }
        return result
    }

    fun decodeWithDetectedCharset(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        // Fast path for UTF-8 BOM
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        // Fast path for UTF-16 BOM
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
            }
        }
        // Fast strict UTF-8 path avoids UniversalDetector allocations for 99.9% of EPUBs
        try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            return decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        } catch (_: Exception) {
            // Fall through to charset detection for non-UTF-8 files (e.g. Shift_JIS, Windows-1252)
        }

        val detector = UniversalDetector(null)
        detector.handleData(bytes, 0, bytes.size)
        detector.dataEnd()
        val detected = detector.detectedCharset
        detector.reset()
        val charset = try {
            if (!detected.isNullOrBlank()) Charset.forName(detected) else Charsets.UTF_8
        } catch (_: Exception) {
            Charsets.UTF_8
        }
        return String(bytes, charset).removePrefix("\uFEFF")
    }

    fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    fun startOfTodayMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMillis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun generateCoverImage(
        title: String,
        author: String,
        formatBadge: String,
        outputFile: File
    ): String? {
        return runCatching {
            outputFile.parentFile?.mkdirs()
            val width = 480
            val height = 720
            val bitmap = createBitmap(width, height)
            val canvas = Canvas(bitmap)

            val palettes = listOf(
                Pair(0xFF1F3B73.toInt(), 0xFF3E6BBF.toInt()),
                Pair(0xFF2E4F4F.toInt(), 0xFF0E8388.toInt()),
                Pair(0xFF5C2E2E.toInt(), 0xFFA24E4E.toInt()),
                Pair(0xFF3A3054.toInt(), 0xFF6B5B95.toInt()),
                Pair(0xFF5B4636.toInt(), 0xFF9C7A5B.toInt())
            )
            val (startColor, endColor) = palettes[abs(title.hashCode()) % palettes.size]
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    startColor, endColor, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x55FFFFFF
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(36f, 40f, 168f, 92f, 16f, 16f, badgePaint)

            val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 26f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(formatBadge.uppercase(), 56f, 75f, badgeTextPaint)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 44f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder
                .obtain(title.take(80), 0, title.take(80).length, titlePaint, width - 72)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(6)
                .build()
            canvas.withTranslation(36f, 160f) {
                titleLayout.draw(this)
            }

            if (author.isNotBlank()) {
                val authorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xDDEEEEEE.toInt()
                    textSize = 28f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
                val authorLayout = StaticLayout.Builder
                    .obtain(author.take(60), 0, author.take(60).length, authorPaint, width - 72)
                    .setMaxLines(2)
                    .build()
                canvas.withTranslation(36f, height - 120f) {
                    authorLayout.draw(this)
                }
            }

            FileOutputStream(outputFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            bitmap.recycle()
            outputFile.absolutePath
        }.getOrNull()
    }
}
