package io.github.dangtuyencanh.readingbooks.utils

import io.github.dangtuyencanh.readingbooks.data.parser.epub.EpubArchiveReader
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import java.net.URLDecoder

sealed interface EpubLinkTarget {
    data class External(val url: String) : EpubLinkTarget
    data class Internal(
        val chapterIndex: Int,
        val chapterTitle: String,
        val paragraphIndex: Int,
        val previewText: String,
        val isFootnote: Boolean
    ) : EpubLinkTarget
}

object EpubLinkResolver {

    private val FOOTNOTE_HINTS = listOf("note", "fn", "ftn", "footnote", "endnote", "gloss", "bib", "ref")

    fun resolve(
        book: BookContent,
        currentChapter: Chapter,
        rawHref: String,
        linkLabel: String = ""
    ): EpubLinkTarget? {
        val trimmed = rawHref.trim()
        if (trimmed.isEmpty()) return null

        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("mailto:") ||
            lower.startsWith("tel:")
        ) {
            return EpubLinkTarget.External(trimmed)
        }

        val pathPart = trimmed.substringBefore('#').substringBefore('?').trim()
        val rawFragment = trimmed.substringAfter('#', "").trim()
        val fragment = runCatching { URLDecoder.decode(rawFragment, "UTF-8") }
            .getOrDefault(rawFragment)

        val targetChapter = if (pathPart.isEmpty()) {
            currentChapter
        } else {
            val basePath = currentChapter.sourceArchivePath.orEmpty()
            val resolvedPath = EpubArchiveReader.resolveRelative(basePath, pathPart)
            findChapterByPath(book.chapters, resolvedPath)
                ?: findChapterByPath(book.chapters, EpubArchiveReader.normalizePath(pathPart))
        }

        if (targetChapter != null) {
            val matchedParagraph = if (fragment.isNotEmpty()) {
                findParagraphByAnchor(targetChapter.paragraphs, fragment)
            } else null

            val paraIndex = matchedParagraph?.paragraphIndex ?: 0
            val preview = buildPreviewText(targetChapter, paraIndex)
            val isFootnote = classifyAsFootnote(
                fragment = fragment,
                resolvedPath = targetChapter.sourceArchivePath.orEmpty(),
                linkLabel = linkLabel,
                matchedParagraph = matchedParagraph,
                targetChapter = targetChapter
            )
            return EpubLinkTarget.Internal(
                chapterIndex = targetChapter.chapterIndex,
                chapterTitle = targetChapter.title,
                paragraphIndex = paraIndex,
                previewText = preview,
                isFootnote = isFootnote
            )
        }

        // Fallback: anchor ID lookup across all chapters if file path didn't match
        if (fragment.isNotEmpty()) {
            for (ch in book.chapters) {
                val matched = findParagraphByAnchor(ch.paragraphs, fragment)
                if (matched != null) {
                    val isFootnote = classifyAsFootnote(
                        fragment = fragment,
                        resolvedPath = ch.sourceArchivePath.orEmpty(),
                        linkLabel = linkLabel,
                        matchedParagraph = matched,
                        targetChapter = ch
                    )
                    return EpubLinkTarget.Internal(
                        chapterIndex = ch.chapterIndex,
                        chapterTitle = ch.title,
                        paragraphIndex = matched.paragraphIndex,
                        previewText = buildPreviewText(ch, matched.paragraphIndex),
                        isFootnote = isFootnote
                    )
                }
            }
        }

        return null
    }

    private fun findChapterByPath(chapters: List<Chapter>, candidatePath: String): Chapter? {
        if (candidatePath.isBlank()) return null
        val normCandidate = EpubArchiveReader.normalizePath(candidatePath)
        return chapters.firstOrNull { ch ->
            val src = ch.sourceArchivePath?.let { EpubArchiveReader.normalizePath(it) } ?: return@firstOrNull false
            src.equals(normCandidate, ignoreCase = true) ||
                src.endsWith("/$normCandidate", ignoreCase = true) ||
                normCandidate.endsWith("/$src", ignoreCase = true)
        }
    }

    private fun findParagraphByAnchor(paragraphs: List<Paragraph>, fragment: String): Paragraph? {
        return paragraphs.firstOrNull { p -> p.anchorIds.any { it == fragment } }
            ?: paragraphs.firstOrNull { p -> p.anchorIds.any { it.equals(fragment, ignoreCase = true) } }
    }

    private fun buildPreviewText(chapter: Chapter, paragraphIndex: Int): String {
        val target = chapter.paragraphs.getOrNull(paragraphIndex) ?: return ""
        return target.fullText.trim().take(650)
    }

    private fun classifyAsFootnote(
        fragment: String,
        resolvedPath: String,
        linkLabel: String,
        matchedParagraph: Paragraph?,
        targetChapter: Chapter
    ): Boolean {
        if (matchedParagraph == null || matchedParagraph.fullText.isBlank()) return false
        val cleanLabel = linkLabel.trim()
        val labelLooksLikeMarker = cleanLabel.isNotEmpty() && (
            cleanLabel.length <= 5 && (
                cleanLabel.all { it.isDigit() || it in "[]()*†‡§" } ||
                    cleanLabel.startsWith("[") && cleanLabel.endsWith("]")
                )
            )
        val fragLower = fragment.lowercase()
        val pathLower = resolvedPath.lowercase()
        val pathOrFragLooksLikeNote = FOOTNOTE_HINTS.any { hint ->
            fragLower.contains(hint) || pathLower.contains(hint)
        }
        val titleLower = targetChapter.title.lowercase()
        val titleLooksLikeNote = titleLower.contains("note") ||
            titleLower.contains("chú thích") ||
            titleLower.contains("footnote") ||
            titleLower.contains("endnote")

        return (labelLooksLikeMarker || pathOrFragLooksLikeNote || titleLooksLikeNote) &&
            matchedParagraph.paragraphType != Paragraph.TYPE_HEADING
    }
}
