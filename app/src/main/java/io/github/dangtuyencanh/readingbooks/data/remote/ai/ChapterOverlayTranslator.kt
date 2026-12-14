package io.github.dangtuyencanh.readingbooks.data.remote.ai

import io.github.dangtuyencanh.readingbooks.data.local.db.dao.TranslatedParagraphDao
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.TranslatedParagraphEntity
import io.github.dangtuyencanh.readingbooks.domain.model.Chapter
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

/**
 * Translates a chapter's paragraphs in prioritized batches around the reader's active paragraph
 * and caches only verified translations in Room (TranslatedParagraphDao).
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
        onBatchReady: (Map<Int, String>, Int, Int) -> Unit = { _, _, _ -> }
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
            val isStaleUntranslated = cached != null &&
                cached.translatedText.trim() == p.fullText.trim() &&
                p.fullText.count { it.isLetter() } >= 20 &&
                !cached.engineName.endsWith(SAME_LANG_SUFFIX)

            if (cached != null &&
                cached.sourceHash == hash &&
                cached.translatedText.isNotBlank() &&
                !isStaleUntranslated
            ) {
                result[p.paragraphIndex] = cached.translatedText
            } else {
                missing.add(p)
            }
        }

        onBatchReady(result.toMap(), result.size, total)
        if (missing.isEmpty()) return@withContext result

        // Prioritize paragraphs closest to the reader's current position first
        val prioritized = missing.sortedBy { abs(it.paragraphIndex - priorityParagraphIndex) }
        val failedOnFirstPass = mutableListOf<Paragraph>()

        for (batch in prioritized.chunked(BATCH_SIZE)) {
            val batchFailed = processBatch(
                bookId = bookId,
                chapterIndex = chapter.chapterIndex,
                targetLang = targetLang,
                batch = batch,
                result = result
            )
            failedOnFirstPass.addAll(batchFailed)
            onBatchReady(result.toMap(), result.size, total)
        }

        // Second recovery pass for any paragraphs that hit transient rate limits/errors
        if (failedOnFirstPass.isNotEmpty()) {
            delay(600.milliseconds)
            for (batch in failedOnFirstPass.chunked(RECOVERY_BATCH_SIZE)) {
                processBatch(
                    bookId = bookId,
                    chapterIndex = chapter.chapterIndex,
                    targetLang = targetLang,
                    batch = batch,
                    result = result
                )
                onBatchReady(result.toMap(), result.size, total)
            }
        }

        result
    }

    suspend fun prefetchChapter(
        bookId: Int,
        chapter: Chapter,
        targetLang: String
    ) {
        translateChapter(
            bookId = bookId,
            chapter = chapter,
            targetLang = targetLang,
            priorityParagraphIndex = 0
        )
    }

    private suspend fun processBatch(
        bookId: Int,
        chapterIndex: Int,
        targetLang: String,
        batch: List<Paragraph>,
        result: MutableMap<Int, String>
    ): List<Paragraph> {
        val failed = mutableListOf<Paragraph>()
        try {
            val texts = batch.map { it.fullText }
            val items = translatorRepository.translateBatchDetailed(texts, targetLang)
            val entities = mutableListOf<TranslatedParagraphEntity>()
            batch.forEachIndexed { idx, p ->
                val item = items.getOrNull(idx)
                if (item != null && item.isSuccess && item.translatedText.isNotBlank()) {
                    result[p.paragraphIndex] = item.translatedText
                    val engineLabel = if (item.sameLanguage) "${item.engineName}$SAME_LANG_SUFFIX" else item.engineName
                    entities.add(
                        TranslatedParagraphEntity(
                            bookId = bookId,
                            chapterIndex = chapterIndex,
                            paragraphIndex = p.paragraphIndex,
                            targetLang = targetLang,
                            sourceHash = TextUtils.sha256Hex(p.fullText),
                            translatedText = item.translatedText,
                            engineName = engineLabel
                        )
                    )
                } else {
                    failed.add(p)
                }
            }
            if (entities.isNotEmpty()) {
                translatedParagraphDao.upsertAll(entities)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            failed.addAll(batch)
        }
        return failed
    }

    companion object {
        private const val BATCH_SIZE = 8
        private const val RECOVERY_BATCH_SIZE = 2
        private const val SAME_LANG_SUFFIX = " (same)"
    }
}
