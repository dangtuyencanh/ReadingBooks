package io.github.dangtuyencanh.readingbooks.data.parser.docx

import io.github.dangtuyencanh.readingbooks.data.parser.BookParser
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.InlineSpan
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ParsedBookMetadata
import io.github.dangtuyencanh.readingbooks.security.MaliciousFileGuard
import io.github.dangtuyencanh.readingbooks.security.SafeXmlParserFactory
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.StringReader
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight DOCX parser using commons-compress + XXE-safe XmlPullParser (no Apache POI).
 */
@Singleton
class DocxBookParser @Inject constructor() : BookParser {

    override val format: BookFileFormat = BookFileFormat.DOCX

    override fun extractMetadata(
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): ParsedBookMetadata {
        var title = fallbackTitle
        var author = ""
        var description = ""

        ZipFile.builder().setFile(sourceFile).get().use { zip ->
            val coreXml = readBoundedXml(zip, "docProps/core.xml")
            if (!coreXml.isNullOrBlank()) {
                runCatching {
                    val parser = SafeXmlParserFactory.newPullParser()
                    parser.setInput(StringReader(SafeXmlParserFactory.sanitizeXml(coreXml)))
                    var event = parser.eventType
                    var tag = ""
                    while (event != XmlPullParser.END_DOCUMENT) {
                        when (event) {
                            XmlPullParser.START_TAG -> tag = parser.name.substringAfter(':').lowercase()
                            XmlPullParser.TEXT -> {
                                val text = parser.text?.trim().orEmpty()
                                if (text.isNotEmpty()) {
                                    when (tag) {
                                        "title" -> title = text
                                        "creator" -> author = text
                                        "description", "subject" -> if (description.isBlank()) description = text
                                    }
                                }
                            }
                            XmlPullParser.END_TAG -> tag = ""
                        }
                        event = parser.next()
                    }
                }
            }
        }

        val coverPath = TextUtils.generateCoverImage(
            title = title,
            author = author,
            formatBadge = format.code,
            outputFile = File(bookAssetsDir, "cover.jpg")
        )

        return ParsedBookMetadata(
            title = title,
            author = author,
            description = description,
            coverPath = coverPath
        )
    }

    override fun parseContent(
        bookId: Int,
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): BookContent {
        val imagesDir = File(bookAssetsDir, "images").apply { mkdirs() }
        val chapters = mutableListOf<Chapter>()

        ZipFile.builder().setFile(sourceFile).get().use { zip ->
            verifyArchiveSafety(zip)
            val rels = parseRelationships(readBoundedXml(zip, "word/_rels/document.xml.rels"))
            val docXml = readBoundedXml(zip, "word/document.xml")
                ?: throw IOException("DOCX missing word/document.xml")

            val parser = SafeXmlParserFactory.newPullParser()
            parser.setInput(StringReader(SafeXmlParserFactory.sanitizeXml(docXml)))

            var currentChapterTitle = fallbackTitle
            var currentParagraphs = mutableListOf<Paragraph>()

            var inParagraph = false
            var pStyle = ""
            var inRun = false
            var runBold = false
            var runItalic = false
            var runUnderline = false
            var runStrike = false
            var inText = false

            val pBuilder = StringBuilder()
            val pSpans = mutableListOf<InlineSpan>()
            val pendingImages = mutableListOf<String>()

            fun flushChapter() {
                if (currentParagraphs.isEmpty()) return
                val chIdx = chapters.size
                val reindexed = currentParagraphs.mapIndexed { idx, p ->
                    p.copy(paragraphId = "c${chIdx}_p$idx", paragraphIndex = idx)
                }
                chapters.add(
                    Chapter(
                        chapterIndex = chIdx,
                        title = currentChapterTitle,
                        paragraphs = reindexed
                    )
                )
                currentParagraphs = mutableListOf()
            }

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.substringAfter(':')
                        when (name) {
                            "p" -> {
                                inParagraph = true
                                pStyle = ""
                                pBuilder.setLength(0)
                                pSpans.clear()
                                pendingImages.clear()
                            }
                            "pStyle" -> if (inParagraph) {
                                pStyle = parser.getAttributeValue(null, "val")
                                    ?: parser.getAttributeValue(
                                        "http://schemas.openxmlformats.org/wordprocessingml/2006/main",
                                        "val"
                                    ).orEmpty()
                            }
                            "r" -> if (inParagraph) {
                                inRun = true
                                runBold = false
                                runItalic = false
                                runUnderline = false
                                runStrike = false
                            }
                            "b" -> if (inRun) runBold = true
                            "i" -> if (inRun) runItalic = true
                            "u" -> if (inRun) runUnderline = true
                            "strike" -> if (inRun) runStrike = true
                            "t" -> if (inRun) inText = true
                            "br" -> if (inRun) pBuilder.append('\n')
                            "tab" -> if (inRun) pBuilder.append(' ')
                            "blip" -> if (inParagraph) {
                                val rId = findAttrByLocalName(parser, "embed")
                                val relTarget = rId?.let { rels[it] }
                                if (!relTarget.isNullOrBlank()) {
                                    resolveDocumentMediaTarget(relTarget)?.let { entryPath ->
                                        extractMedia(zip, entryPath, imagesDir)?.let { pendingImages.add(it) }
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inText) {
                            val chunk = parser.text.orEmpty()
                            if (chunk.isNotEmpty()) {
                                val start = pBuilder.length
                                pBuilder.append(chunk)
                                val end = pBuilder.length
                                if (runBold) pSpans.add(InlineSpan(start, end, "bold"))
                                if (runItalic) pSpans.add(InlineSpan(start, end, "italic"))
                                if (runUnderline) pSpans.add(InlineSpan(start, end, "underline"))
                                if (runStrike) pSpans.add(InlineSpan(start, end, "strike"))
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.substringAfter(':')
                        when (name) {
                            "t" -> inText = false
                            "r" -> inRun = false
                            "p" -> {
                                inParagraph = false
                                val text = pBuilder.toString().trim()
                                val isHeading12 = pStyle.equals("Heading1", ignoreCase = true) ||
                                    pStyle.equals("Heading2", ignoreCase = true) ||
                                    pStyle.equals("Title", ignoreCase = true) ||
                                    pStyle.equals("1", ignoreCase = true) ||
                                    pStyle.equals("2", ignoreCase = true)

                                if (isHeading12 && text.isNotEmpty()) {
                                    if (currentParagraphs.isNotEmpty()) flushChapter()
                                    currentChapterTitle = text.take(80)
                                    currentParagraphs.add(
                                        Paragraph(
                                            paragraphId = "",
                                            paragraphIndex = currentParagraphs.size,
                                            fullText = text,
                                            paragraphType = Paragraph.TYPE_HEADING
                                        )
                                    )
                                } else if (text.isNotEmpty()) {
                                    val clamped = pSpans.mapNotNull { sp ->
                                        val s = sp.start.coerceIn(0, text.length)
                                        val e = sp.end.coerceIn(s, text.length)
                                        if (e > s) sp.copy(start = s, end = e) else null
                                    }
                                    currentParagraphs.add(
                                        Paragraph(
                                            paragraphId = "",
                                            paragraphIndex = currentParagraphs.size,
                                            fullText = text,
                                            paragraphType = Paragraph.TYPE_BODY,
                                            inlineSpans = clamped
                                        )
                                    )
                                }
                                pendingImages.forEach { imgPath ->
                                    currentParagraphs.add(
                                        Paragraph(
                                            paragraphId = "",
                                            paragraphIndex = currentParagraphs.size,
                                            fullText = "",
                                            paragraphType = Paragraph.TYPE_IMAGE,
                                            imageUrl = imgPath
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                event = parser.next()
            }
            flushChapter()
        }

        val existingCover = File(bookAssetsDir, "cover.jpg").takeIf { it.exists() }?.absolutePath
        return BookContent(
            bookId = bookId,
            title = fallbackTitle,
            coverImagePath = existingCover,
            fileFormat = BookFileFormat.DOCX,
            chapters = chapters
        )
    }

    private fun verifyArchiveSafety(zip: ZipFile) {
        var count = 0
        var totalDeclaredSize = 0L
        val entries = zip.entries
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            count++
            if (count > MaliciousFileGuard.MAX_ARCHIVE_ENTRIES) {
                throw IOException("DOCX archive exceeds max allowed entry count")
            }
            if (!MaliciousFileGuard.isSafeArchiveEntryPath(e.name)) {
                throw IOException("Unsafe DOCX entry path")
            }
            if (e.size > 0L) {
                totalDeclaredSize += e.size
                if (totalDeclaredSize > MaliciousFileGuard.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    throw IOException("DOCX archive exceeds max allowed uncompressed size")
                }
            }
        }
    }

    internal fun resolveDocumentMediaTarget(relTarget: String): String? {
        val clean = relTarget.replace('\\', '/').substringBefore('#').substringBefore('?').trim()
        if (clean.isEmpty() || clean.contains('\u0000') || clean.contains(":")) return null
        val stack = ArrayDeque<String>()
        if (!clean.startsWith("/")) {
            stack.addLast("word")
        }
        for (seg in clean.removePrefix("/").split('/')) {
            when {
                seg.isEmpty() || seg == "." -> Unit
                seg == ".." -> {
                    if (stack.isEmpty()) return null
                    stack.removeLast()
                }
                else -> stack.addLast(seg)
            }
        }
        if (stack.isEmpty()) return null
        return stack.joinToString("/")
    }

    private fun readBoundedXml(zip: ZipFile, path: String): String? {
        val entry: ZipArchiveEntry = zip.getEntry(path) ?: return null
        val bytes = zip.getInputStream(entry).use { input ->
            MaliciousFileGuard.readBoundedBytes(input, MaliciousFileGuard.MAX_XML_ENTRY_BYTES * 2)
        }
        return TextUtils.decodeWithDetectedCharset(bytes)
    }

    private fun parseRelationships(relsXml: String?): Map<String, String> {
        if (relsXml.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        runCatching {
            val parser = SafeXmlParserFactory.newPullParser()
            parser.setInput(StringReader(SafeXmlParserFactory.sanitizeXml(relsXml)))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':').equals("Relationship", true)) {
                    val id = parser.getAttributeValue(null, "Id")
                    val target = parser.getAttributeValue(null, "Target")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                        map[id] = target
                    }
                }
                event = parser.next()
            }
        }
        return map
    }

    private fun extractMedia(zip: ZipFile, entryPath: String, imagesDir: File): String? {
        if (!MaliciousFileGuard.isSafeArchiveEntryPath(entryPath)) return null
        val entry = zip.getEntry(entryPath) ?: return null
        val ext = entryPath.substringAfterLast('.', "png").take(5)
        val safeName = "${TextUtils.sha256Hex(entryPath).take(16)}.$ext"
        val outFile = MaliciousFileGuard.resolveSafeChildFile(imagesDir, safeName)
        if (!outFile.exists()) {
            zip.getInputStream(entry).use { input ->
                FileOutputStream(outFile).use { out ->
                    MaliciousFileGuard.copyBounded(input, out, 15L * 1024L * 1024L)
                }
            }
        }
        return outFile.absolutePath
    }

    private fun findAttrByLocalName(parser: XmlPullParser, localName: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (parser.getAttributeName(i).substringAfter(':').equals(localName, ignoreCase = true)) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }
}
