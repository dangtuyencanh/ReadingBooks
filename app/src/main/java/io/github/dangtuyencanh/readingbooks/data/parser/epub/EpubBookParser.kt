package io.github.dangtuyencanh.readingbooks.data.parser.epub

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.R
import io.github.dangtuyencanh.readingbooks.data.parser.BookParser
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.domain.model.ParsedBookMetadata
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import org.jsoup.Jsoup
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EpubBookParser private constructor(
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") marker: Unit
) : BookParser {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context, Unit)

    internal constructor() : this(null, Unit)

    override val format: BookFileFormat = BookFileFormat.EPUB

    override fun extractMetadata(
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): ParsedBookMetadata {
        return EpubArchiveReader(sourceFile).use { archive ->
            val opfPath = EpubOpfTocParser.findOpfPath(archive)
            val opfXml = opfPath?.let { archive.readEntryText(it) }
            val opf = if (opfPath != null && !opfXml.isNullOrBlank()) {
                EpubOpfTocParser.parseOpf(opfPath, opfXml)
            } else {
                OpfPackageData(opfPath = "")
            }

            val title = opf.title?.trim().takeUnless { it.isNullOrBlank() } ?: fallbackTitle
            val author = opf.author?.trim().orEmpty()
            val cleanDesc = opf.description?.let { Jsoup.parse(it).text().trim() }.orEmpty()

            val coverFile = opf.coverHref?.let { coverArchivePath ->
                val ext = coverArchivePath.substringAfterLast('.', "jpg").take(5)
                runCatching {
                    archive.extractEntryToFile(coverArchivePath, bookAssetsDir, "cover.$ext")
                }.getOrNull()
            }
            val coverPath = coverFile?.absolutePath ?: TextUtils.generateCoverImage(
                title = title,
                author = author,
                formatBadge = format.code,
                outputFile = File(bookAssetsDir, "cover.jpg")
            )

            ParsedBookMetadata(
                title = title,
                author = author,
                description = cleanDesc,
                language = opf.language,
                coverPath = coverPath,
                seriesName = opf.seriesName,
                seriesIndex = opf.seriesIndex,
                subjects = opf.subjects
            )
        }
    }

    override fun parseContent(
        bookId: Int,
        sourceFile: File,
        bookAssetsDir: File,
        fallbackTitle: String
    ): BookContent {
        val imagesDir = File(bookAssetsDir, "images").apply { mkdirs() }
        return EpubArchiveReader(sourceFile).use { archive ->
            val opfPath = EpubOpfTocParser.findOpfPath(archive)
            val opfXml = opfPath?.let { archive.readEntryText(it) }
            val opf = if (opfPath != null && !opfXml.isNullOrBlank()) {
                EpubOpfTocParser.parseOpf(opfPath, opfXml)
            } else {
                OpfPackageData(opfPath = "")
            }

            val tocByPath = LinkedHashMap<String, TocEntry>()
            opf.ncxPath?.let { ncxPath ->
                archive.readEntryText(ncxPath)?.let { ncxXml ->
                    tocByPath.putAll(EpubOpfTocParser.parseNcxToc(ncxPath, ncxXml))
                }
            }
            if (tocByPath.isEmpty() && opf.navPath != null) {
                archive.readEntryText(opf.navPath)?.let { navHtml ->
                    parseNavToc(opf.navPath, navHtml, tocByPath)
                }
            }

            val spineCandidates = opf.spineHrefs.ifEmpty { archive.listHtmlEntries() }
            val chapters = mutableListOf<Chapter>()
            for (spinePath in spineCandidates) {
                val html = archive.readEntryText(spinePath) ?: continue
                val chapterIdx = chapters.size
                val paragraphs = EpubHtmlNormalizer.parseHtml(
                    html = html,
                    chapterIndex = chapterIdx,
                    chapterArchivePath = spinePath,
                    archive = archive,
                    imagesDir = imagesDir
                )
                if (paragraphs.isEmpty()) continue

                val tocMatch = tocByPath[spinePath] ?: tocByPath[spinePath.lowercase()]
                val headingTitle = paragraphs.firstOrNull { it.paragraphType == Paragraph.TYPE_HEADING }?.fullText
                val title = tocMatch?.title?.takeIf { it.isNotBlank() }
                    ?: headingTitle?.take(80)
                    ?: context?.getString(R.string.reader_chapter_number, chapterIdx + 1)
                    ?: "Chapter ${chapterIdx + 1}"

                chapters.add(
                    Chapter(
                        chapterIndex = chapterIdx,
                        title = title,
                        depth = tocMatch?.depth ?: 0,
                        sourceArchivePath = spinePath,
                        paragraphs = paragraphs
                    )
                )
            }

            if (chapters.isEmpty()) {
                throw IOException(
                    context?.getString(R.string.reader_no_chapters_found)
                        ?: "No chapters found in this EPUB file."
                )
            }

            val existingCover = File(bookAssetsDir, "cover.jpg").takeIf { it.exists() }?.absolutePath
                ?: File(bookAssetsDir, "cover.png").takeIf { it.exists() }?.absolutePath

            BookContent(
                bookId = bookId,
                title = opf.title?.trim().takeUnless { it.isNullOrBlank() } ?: fallbackTitle,
                author = opf.author?.trim().orEmpty(),
                description = opf.description?.let { Jsoup.parse(it).text().trim() }.orEmpty(),
                language = opf.language.orEmpty(),
                coverImagePath = existingCover,
                fileFormat = BookFileFormat.EPUB,
                genres = opf.subjects,
                chapters = chapters
            )
        }
    }

    private fun parseNavToc(navPath: String, navHtml: String, out: MutableMap<String, TocEntry>) {
        runCatching {
            val doc = Jsoup.parse(navHtml)
            val nav = doc.select("nav[epub|type=toc], nav#toc, nav").first() ?: return
            nav.select("a[href]").forEach { link ->
                val href = link.attr("href")
                val label = link.text().trim()
                if (href.isNotBlank() && label.isNotBlank()) {
                    val resolved = EpubArchiveReader.resolveRelative(navPath, href)
                    val entry = TocEntry(label, resolved, 0)
                    out.putIfAbsent(resolved, entry)
                    out.putIfAbsent(resolved.lowercase(), entry)
                }
            }
        }
    }
}
