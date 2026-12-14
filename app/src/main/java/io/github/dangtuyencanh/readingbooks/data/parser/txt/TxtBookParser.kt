package io.github.dangtuyencanh.readingbooks.data.parser.txt

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.parser.BookParser
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ParsedBookMetadata
import io.github.dangtuyencanh.readingbooks.security.MaliciousFileGuard
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses plain text (.txt) books using juniversalchardet charset detection,
 * splitting chapters by heading patterns or ~4,000-word virtual chunks.
 */
@Singleton
class TxtBookParser private constructor(
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") marker: Unit
) : BookParser {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context, Unit)

    internal constructor() : this(null, Unit)

    override val format: BookFileFormat = BookFileFormat.TXT

    override fun extractMetadata(
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): ParsedBookMetadata {
        val coverPath = TextUtils.generateCoverImage(
            title = fallbackTitle,
            author = "",
            formatBadge = format.code,
            outputFile = File(bookAssetsDir, "cover.jpg")
        )
        return ParsedBookMetadata(
            title = fallbackTitle,
            author = "",
            description = "",
            coverPath = coverPath
        )
    }

    override fun parseContent(
        bookId: Int,
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): BookContent {
        val rawBytes = FileInputStream(sourceFile).use { input ->
            MaliciousFileGuard.readBoundedBytes(input, MAX_TXT_BYTES)
        }
        val text = TextUtils.decodeWithDetectedCharset(rawBytes)
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        val rawLines = text.split('\n')
        val chapters = splitByHeadingPatterns(rawLines)
            .takeIf { it.size >= 2 }
            ?: splitByWordChunks(rawLines, fallbackTitle)

        val existingCover = File(bookAssetsDir, "cover.jpg").takeIf { it.exists() }?.absolutePath
        return BookContent(
            bookId = bookId,
            title = fallbackTitle,
            coverImagePath = existingCover,
            fileFormat = BookFileFormat.TXT,
            chapters = chapters
        )
    }

    private fun splitByHeadingPatterns(lines: List<String>): List<Chapter> {
        val chapters = mutableListOf<Chapter>()
        var currentTitle = context?.getString(R.string.txt_chapter_opening) ?: "Opening"
        var currentLines = mutableListOf<String>()

        fun flush() {
            val paragraphs = buildParagraphs(currentLines, chapters.size)
            if (paragraphs.isNotEmpty()) {
                chapters.add(
                    Chapter(
                        chapterIndex = chapters.size,
                        title = currentTitle,
                        paragraphs = paragraphs
                    )
                )
            }
            currentLines = mutableListOf()
        }

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.length in 3..120 && CHAPTER_HEADING_REGEX.matches(trimmed)) {
                flush()
                currentTitle = trimmed
                currentLines.add(trimmed)
            } else {
                currentLines.add(line)
            }
        }
        flush()
        return chapters
    }

    private fun splitByWordChunks(lines: List<String>, fallbackTitle: String): List<Chapter> {
        val allParagraphStrings = collectParagraphStrings(lines)
        if (allParagraphStrings.isEmpty()) return emptyList()

        val chapters = mutableListOf<Chapter>()
        var bucket = mutableListOf<String>()
        var wordCount = 0

        fun flushBucket() {
            if (bucket.isEmpty()) return
            val chIdx = chapters.size
            val title = if (chapters.isEmpty() && allParagraphStrings.size == bucket.size) {
                fallbackTitle
            } else {
                context?.getString(R.string.txt_chapter_part, chIdx + 1) ?: "Part ${chIdx + 1}"
            }
            val paragraphs = bucket.mapIndexed { idx, txt ->
                Paragraph(
                    paragraphId = "c${chIdx}_p$idx",
                    paragraphIndex = idx,
                    fullText = txt,
                    paragraphType = Paragraph.TYPE_BODY
                )
            }
            chapters.add(Chapter(chapterIndex = chIdx, title = title, paragraphs = paragraphs))
            bucket = mutableListOf()
            wordCount = 0
        }

        for (para in allParagraphStrings) {
            val words = para.split(Regex("\\s+")).size
            if (wordCount + words > WORDS_PER_VIRTUAL_CHAPTER && bucket.isNotEmpty()) {
                flushBucket()
            }
            bucket.add(para)
            wordCount += words
        }
        flushBucket()
        return chapters
    }

    private fun buildParagraphs(lines: List<String>, chapterIndex: Int): List<Paragraph> {
        val strings = collectParagraphStrings(lines)
        return strings.mapIndexed { idx, txt ->
            val type = if (idx == 0 && CHAPTER_HEADING_REGEX.matches(txt)) {
                Paragraph.TYPE_HEADING
            } else {
                Paragraph.TYPE_BODY
            }
            Paragraph(
                paragraphId = "c${chapterIndex}_p$idx",
                paragraphIndex = idx,
                fullText = txt,
                paragraphType = type
            )
        }
    }

    private fun collectParagraphStrings(lines: List<String>): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        fun flush() {
            val t = sb.toString().replace(Regex("\\s+"), " ").trim()
            if (t.isNotEmpty()) out.add(t)
            sb.setLength(0)
        }
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                flush()
            } else {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(trimmed)
            }
        }
        flush()
        return out
    }

    companion object {
        private const val MAX_TXT_BYTES = 25 * 1024 * 1024 // 25 MB
        private const val WORDS_PER_VIRTUAL_CHAPTER = 4000
        private val CHAPTER_HEADING_REGEX = Regex(
            "^(chương|chuong|chapter|phần|phan|hồi|hoi|quyển|quyen|part|book|act)\\s+[\\divxlcdmIVXLCDM]+([\\s:.-].*)?$",
            RegexOption.IGNORE_CASE
        )
    }
}
