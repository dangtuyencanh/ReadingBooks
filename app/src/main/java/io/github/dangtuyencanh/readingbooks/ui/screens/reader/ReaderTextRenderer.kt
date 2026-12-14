package io.github.dangtuyencanh.readingbooks.ui.screens.reader

import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.core.graphics.toColorInt
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.HighlightEntity
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ReaderThemePalette
import java.io.File

object ReaderTextRenderer {

    const val LINK_ANNOTATION_TAG = "EPUB_LINK"

    fun resolveFontFamily(fontKey: String): FontFamily {
        return when (fontKey) {
            "sans" -> FontFamily.SansSerif
            "mono" -> FontFamily.Monospace
            "serif" -> FontFamily.Serif
            else -> {
                val file = File(fontKey)
                if (file.exists()) {
                    runCatching { FontFamily(Typeface.createFromFile(file)) }.getOrDefault(FontFamily.Serif)
                } else {
                    FontFamily.Serif
                }
            }
        }
    }

    fun buildParagraphAnnotatedString(
        paragraph: Paragraph,
        displayText: String,
        charOffsetInParagraph: Int,
        highlights: List<HighlightEntity>,
        activeTtsSentenceIndex: Int?,
        palette: ReaderThemePalette,
        hasLeadingIndent: Boolean,
        isTranslatedOverlay: Boolean
    ): AnnotatedString {
        val indentShift = if (hasLeadingIndent && displayText.startsWith("\u3000\u3000")) 2 else 0

        return buildAnnotatedString {
            append(displayText)

            // Apply inline HTML/DOCX spans (only when displaying original text)
            if (!isTranslatedOverlay) {
                for (span in paragraph.inlineSpans) {
                    val s = (span.start - charOffsetInParagraph + indentShift).coerceIn(0, displayText.length)
                    val e = (span.end - charOffsetInParagraph + indentShift).coerceIn(s, displayText.length)
                    if (e <= s) continue
                    val style = when (span.type) {
                        "bold" -> SpanStyle(fontWeight = FontWeight.Bold)
                        "italic" -> SpanStyle(fontStyle = FontStyle.Italic)
                        "underline" -> SpanStyle(textDecoration = TextDecoration.Underline)
                        "strike" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                        "code" -> SpanStyle(fontFamily = FontFamily.Monospace)
                        "link" -> SpanStyle(color = palette.accentColor, textDecoration = TextDecoration.Underline)
                        else -> null
                    }
                    if (style != null) addStyle(style, s, e)
                    if (span.type == "link" && !span.href.isNullOrBlank()) {
                        addStringAnnotation(
                            tag = LINK_ANNOTATION_TAG,
                            annotation = span.href,
                            start = s,
                            end = e
                        )
                    }
                }
            }

            // Apply user highlights
            for (hl in highlights) {
                val s = (hl.charStart - charOffsetInParagraph + indentShift).coerceIn(0, displayText.length)
                val e = (hl.charEnd - charOffsetInParagraph + indentShift).coerceIn(s, displayText.length)
                if (e <= s) continue
                val bg = parseHexColor(hl.colorHex) ?: palette.highlightBgColor
                addStyle(SpanStyle(background = bg.copy(alpha = 0.65f)), s, e)
            }

            // Apply active TTS sentence highlight
            if (activeTtsSentenceIndex != null) {
                val sent = paragraph.sentences.getOrNull(activeTtsSentenceIndex)
                if (sent != null && !isTranslatedOverlay) {
                    val s = (sent.startOffset - charOffsetInParagraph + indentShift).coerceIn(0, displayText.length)
                    val e = (sent.endOffset - charOffsetInParagraph + indentShift).coerceIn(s, displayText.length)
                    if (e > s) {
                        addStyle(SpanStyle(background = palette.ttsHighlightBgColor), s, e)
                    }
                } else {
                    // When translated overlay is active, highlight the whole paragraph being spoken
                    addStyle(SpanStyle(background = palette.ttsHighlightBgColor.copy(alpha = 0.7f)), 0, displayText.length)
                }
            }
        }
    }

    private fun parseHexColor(hex: String): Color? {
        return runCatching {
            Color(hex.toColorInt())
        }.getOrNull()
    }
}
