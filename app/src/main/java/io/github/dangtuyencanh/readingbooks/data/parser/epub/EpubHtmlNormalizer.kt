package io.github.dangtuyencanh.readingbooks.data.parser.epub

import io.github.dangtuyencanh.readingbooks.domain.model.InlineSpan
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.io.File

/**
 * Converts EPUB XHTML chapter content into structured Paragraphs with InlineSpans,
 * Sentences, and extracted local image paths.
 */
object EpubHtmlNormalizer {

    private val BLOCK_TAGS = setOf(
        "p", "h1", "h2", "h3", "h4", "h5", "h6",
        "blockquote", "li", "pre", "dt", "dd", "figcaption"
    )

    private val MULTI_SPACE_REGEX = Regex("[ \\t\\r\\n]+")
    private val ALL_WHITESPACE_REGEX = Regex("\\s+")

    fun parseHtml(
        html: String,
        chapterIndex: Int,
        chapterArchivePath: String,
        archive: EpubArchiveReader,
        imagesDir: File
    ): List<Paragraph> {
        val doc = Jsoup.parse(html)
        doc.select("script, style, head, title").remove()
        doc.select("nav").filter { it.attr("epub:type").equals("toc", ignoreCase = true) }.forEach { it.remove() }
        val body = doc.body()

        val paragraphs = mutableListOf<Paragraph>()
        collectBlocks(body, chapterIndex, chapterArchivePath, archive, imagesDir, paragraphs)

        if (paragraphs.isEmpty()) {
            val plain = body.text().replace(ALL_WHITESPACE_REGEX, " ").trim()
            if (plain.isNotEmpty()) {
                paragraphs.add(
                    Paragraph(
                        paragraphId = "c${chapterIndex}_p0",
                        paragraphIndex = 0,
                        fullText = plain,
                        paragraphType = Paragraph.TYPE_BODY
                    )
                )
            }
        }
        return paragraphs
    }

    private fun collectBlocks(
        element: Element,
        chapterIndex: Int,
        chapterPath: String,
        archive: EpubArchiveReader,
        imagesDir: File,
        out: MutableList<Paragraph>
    ) {
        val tag = element.tagName().lowercase()

        if (tag == "hr") {
            out.add(
                Paragraph(
                    paragraphId = "c${chapterIndex}_p${out.size}",
                    paragraphIndex = out.size,
                    fullText = "",
                    paragraphType = Paragraph.TYPE_DIVIDER
                )
            )
            return
        }

        if (tag == "img" || tag == "image") {
            extractImageParagraph(element, chapterIndex, chapterPath, archive, imagesDir, out)
            return
        }

        if (tag in BLOCK_TAGS) {
            element.select("img, image").forEach { img ->
                extractImageParagraph(img, chapterIndex, chapterPath, archive, imagesDir, out)
            }
            addTextParagraph(element, tag, chapterIndex, out)
            return
        }

        val hasChildBlocks = element.children().any { child ->
            val ct = child.tagName().lowercase()
            ct in BLOCK_TAGS || ct == "div" || ct == "section" || ct == "article" ||
                ct == "ul" || ct == "ol" || ct == "table" || ct == "hr" || ct == "img" || ct == "svg"
        }

        if (!hasChildBlocks && (tag == "div" || tag == "section" || tag == "article" || tag == "td")) {
            addTextParagraph(element, tag, chapterIndex, out)
            return
        }

        for (child in element.children()) {
            collectBlocks(child, chapterIndex, chapterPath, archive, imagesDir, out)
        }
    }

    private fun extractImageParagraph(
        imgElement: Element,
        chapterIndex: Int,
        chapterPath: String,
        archive: EpubArchiveReader,
        imagesDir: File,
        out: MutableList<Paragraph>
    ) {
        val src = imgElement.attr("src").ifBlank {
            imgElement.attr("xlink:href").ifBlank { imgElement.attr("href") }
        }
        if (src.isBlank() || src.startsWith("http://") || src.startsWith("https://")) return
        val resolved = EpubArchiveReader.resolveRelative(chapterPath, src)
        val ext = resolved.substringAfterLast('.', "img").take(5)
        val safeName = "${TextUtils.sha256Hex(resolved).take(16)}.$ext"
        val extracted = runCatching {
            archive.extractEntryToFile(resolved, imagesDir, safeName)
        }.getOrNull() ?: return

        out.add(
            Paragraph(
                paragraphId = "c${chapterIndex}_p${out.size}",
                paragraphIndex = out.size,
                fullText = "",
                paragraphType = Paragraph.TYPE_IMAGE,
                imageUrl = extracted.absolutePath,
                imageAltText = imgElement.attr("alt").ifBlank { null }
            )
        )
    }

    private fun addTextParagraph(
        element: Element,
        tag: String,
        chapterIndex: Int,
        out: MutableList<Paragraph>
    ) {
        val sb = StringBuilder()
        val spans = mutableListOf<InlineSpan>()
        val anchors = mutableListOf<String>()
        element.id().takeIf { it.isNotBlank() }?.let { anchors.add(it) }

        extractInline(element, sb, spans, anchors)
        val raw = sb.toString().replace(MULTI_SPACE_REGEX, " ").trim()
        if (raw.isEmpty()) return

        val type = when {
            tag in setOf("h1", "h2", "h3", "h4", "h5", "h6") -> Paragraph.TYPE_HEADING
            tag == "blockquote" -> Paragraph.TYPE_BLOCKQUOTE
            element.attr("style").contains("text-align: center", ignoreCase = true) ||
                element.hasClass("center") -> Paragraph.TYPE_CENTER
            else -> Paragraph.TYPE_BODY
        }

        val clampedSpans = spans.mapNotNull { sp ->
            val s = sp.start.coerceIn(0, raw.length)
            val e = sp.end.coerceIn(s, raw.length)
            if (e > s) sp.copy(start = s, end = e) else null
        }

        out.add(
            Paragraph(
                paragraphId = "c${chapterIndex}_p${out.size}",
                paragraphIndex = out.size,
                fullText = raw,
                paragraphType = type,
                inlineSpans = clampedSpans,
                anchorIds = anchors.distinct()
            )
        )
    }

    private fun extractInline(
        node: Node,
        sb: StringBuilder,
        spans: MutableList<InlineSpan>,
        anchors: MutableList<String>
    ) {
        when (node) {
            is TextNode -> {
                val text = node.text()
                if (text.isNotEmpty()) {
                    val normalized = text.replace(ALL_WHITESPACE_REGEX, " ")
                    if (sb.isEmpty()) {
                        sb.append(normalized.trimStart())
                    } else if (sb.last() == ' ' && normalized.startsWith(" ")) {
                        sb.append(normalized.drop(1))
                    } else {
                        sb.append(normalized)
                    }
                }
            }
            is Element -> {
                val tag = node.tagName().lowercase()
                if (tag == "img" || tag == "image" || tag == "script" || tag == "style") return
                node.id().takeIf { it.isNotBlank() }?.let { anchors.add(it) }
                if (tag == "br") {
                    if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                    return
                }
                val isNestedBlock = tag in setOf("p", "div", "li", "blockquote", "tr")
                if (isNestedBlock && sb.isNotEmpty() && sb.last() != '\n' && sb.last() != ' ') {
                    sb.append('\n')
                }

                val start = sb.length
                for (child in node.childNodes()) {
                    extractInline(child, sb, spans, anchors)
                }
                val end = sb.length
                if (isNestedBlock && end > start && sb.isNotEmpty() && sb.last() != '\n') {
                    sb.append('\n')
                }
                if (end > start) {
                    val spanType = when (tag) {
                        "b", "strong" -> "bold"
                        "i", "em", "cite" -> "italic"
                        "u", "ins" -> "underline"
                        "s", "del", "strike" -> "strike"
                        "code", "tt" -> "code"
                        "a" -> "link"
                        else -> null
                    }
                    if (spanType != null) {
                        spans.add(
                            InlineSpan(
                                start = start,
                                end = end,
                                type = spanType,
                                href = if (spanType == "link") node.attr("href").ifBlank { null } else null
                            )
                        )
                    }
                }
            }
        }
    }
}
