package io.github.dangtuyencanh.readingbooks.data.remote.ai

import io.github.dangtuyencanh.readingbooks.data.local.db.dao.TranslatedParagraphDao
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.TranslatedParagraphEntity
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Translates a chapter's paragraphs in batches prioritized around the reader's active paragraph
 * and caches results in Room (TranslatedParagraphDao).
 */
@Singleton
class ChapterOverlayTranslator @Inject constructor(
    private val translatedParagraphDao: TranslatedParagraphDao,
    private val translatorRepository: TranslatorRepository
) {
    suspend fun translateChapter(
        bookId: Int,
        chapter: Chapter,
        targetLang: String,
        priorityParagraphIndex: Int = 0,
        onBatchReady: (Map<Int, String>, Int, Int) -> Unit
    ): Map<Int, String> = withContext(Dispatchers.IO) {
        val translatable = chapter.paragraphs.filter {
            it.paragraphType != Paragraph.TYPE_IMAGE &&
                it.paragraphType != Paragraph.TYPE_DIVIDER &&
                it.fullText.isNotBlank()
        }
        val total = translatable.size
        if (total == 0) return@withContext emptyMap()

        val existing = translatedParagraphDao.getChapterTranslations(bookId, chapter.chapterIndex, targetLang)
            .associateBy { it.paragraphIndex }

        val result = LinkedHashMap<Int, String>()
        val missing = mutableListOf<Paragraph>()

        for (p in translatable) {
            val hash = TextUtils.sha256Hex(p.fullText)
            val cached = existing[p.paragraphIndex]
            if (cached != null && cached.sourceHash == hash) {
                result[p.paragraphIndex] = cached.translatedText
            } else {
                missing.add(p)
            }
        }

        onBatchReady(result.toMap(), result.size, total)
        if (missing.isEmpty()) return@withContext result

        // Order missing paragraphs closest to the reader's current paragraph first
        val prioritized = missing.sortedBy { kotlin.math.abs(it.paragraphIndex - priorityParagraphIndex) }

        val batches = prioritized.chunked(BATCH_SIZE)
        for (batch in batches) {
            try {
                val texts = batch.map { it.fullText }
                val (translatedList, engineName) = translatorRepository.translateBatch(texts, targetLang)
                val entities = mutableListOf<TranslatedParagraphEntity>()
                batch.forEachIndexed { idx, p ->
                    val translated = translatedList.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: p.fullText
                    result[p.paragraphIndex] = translated
                    entities.add(
                        TranslatedParagraphEntity(
                            bookId = bookId,
                            chapterIndex = chapter.chapterIndex,
                            paragraphIndex = p.paragraphIndex,
                            targetLang = targetLang,
                            sourceHash = TextUtils.sha256Hex(p.fullText),
                            translatedText = translated,
                            engineName = engineName
                        )
                    )
                }
                translatedParagraphDao.upsertAll(entities)
                onBatchReady(result.toMap(), result.size, total)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Skip failed batch and continue remaining paragraphs
            }
        }
        result
    }

    companion object {
        private const val BATCH_SIZE = 6
    }
}
