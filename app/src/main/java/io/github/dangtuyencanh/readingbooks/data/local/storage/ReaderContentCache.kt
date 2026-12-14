package io.github.dangtuyencanh.readingbooks.data.local.storage

import android.content.Context
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.domain.model.BookContent
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Two-tier cache (in-memory LruCache + GZIP-compressed streaming JSON disk cache) for parsed BookContent.
 */
@OptIn(ExperimentalSerializationApi::class)
@Singleton
class ReaderContentCache @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val json: Json
) {
    private val memoryCache = LruCache<Int, BookContent>(4)
    private val cacheDir: File
        get() = File(context.cacheDir, "parsed_books").apply { mkdirs() }

    fun get(bookId: Int, sourceLastModified: Long): BookContent? {
        memoryCache.get(bookId)?.let { cached ->
            if (cached.chapters.isNotEmpty()) return cached
            memoryCache.remove(bookId)
        }

        val diskFile = cacheFile(bookId, sourceLastModified)
        if (!diskFile.exists()) return null

        return runCatching {
            val parsed = GZIPInputStream(BufferedInputStream(FileInputStream(diskFile), 32 * 1024)).use { input ->
                json.decodeFromStream(BookContent.serializer(), input)
            }
            if (parsed.chapters.isEmpty()) {
                diskFile.delete()
                return@runCatching null
            }
            memoryCache.put(bookId, parsed)
            parsed
        }.onFailure {
            diskFile.delete()
        }.getOrNull()
    }

    fun put(bookId: Int, sourceLastModified: Long, content: BookContent) {
        if (content.chapters.isEmpty()) return
        memoryCache.put(bookId, content)
        runCatching {
            clearDiskForBook(bookId)
            val diskFile = cacheFile(bookId, sourceLastModified)
            GZIPOutputStream(BufferedOutputStream(FileOutputStream(diskFile), 32 * 1024)).use { output ->
                json.encodeToStream(BookContent.serializer(), content, output)
            }
        }
    }

    fun invalidate(bookId: Int) {
        memoryCache.remove(bookId)
        clearDiskForBook(bookId)
    }

    fun clearAll() {
        memoryCache.evictAll()
        runCatching { cacheDir.deleteRecursively() }
    }

    private fun clearDiskForBook(bookId: Int) {
        runCatching {
            cacheDir.listFiles()?.filter { it.name.startsWith("book_${bookId}_") }?.forEach { it.delete() }
        }
    }

    private fun cacheFile(bookId: Int, sourceLastModified: Long): File {
        return File(cacheDir, "book_${bookId}_${sourceLastModified}.json.gz")
    }
}
