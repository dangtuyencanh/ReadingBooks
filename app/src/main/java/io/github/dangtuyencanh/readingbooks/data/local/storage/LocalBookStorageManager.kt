package io.github.dangtuyencanh.readingbooks.data.local.storage

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.AudiobookDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.BookDao
import io.github.dangtuyencanh.readingbooks.data.local.db.dao.CustomFontDao
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.BookEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.CustomFontEntity
import io.github.dangtuyencanh.readingbooks.data.local.db.entity.LocalAudiobookEntity
import io.github.dangtuyencanh.readingbooks.data.parser.BookParserFactory
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.security.MaliciousFileGuard
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.DigestInputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class ImportBookResult(
    val book: BookEntity,
    val alreadyExisted: Boolean
)

@Singleton
class LocalBookStorageManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val bookDao: BookDao,
    private val audiobookDao: AudiobookDao,
    private val customFontDao: CustomFontDao,
    private val parserFactory: BookParserFactory
) {

    private val booksRootDir: File
        get() = File(context.filesDir, "books").apply { mkdirs() }

    private val audiobooksRootDir: File
        get() = File(context.filesDir, "audiobooks").apply { mkdirs() }

    private val fontsRootDir: File
        get() = File(context.filesDir, "fonts").apply { mkdirs() }

    suspend fun importBookFromUri(uri: Uri): ImportBookResult = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "imported_book"
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open selected document")
        inputStream.use { stream ->
            importBookFromStream(stream, displayName)
        }
    }

    suspend fun importBookFromFile(tempFile: File, displayName: String): ImportBookResult =
        withContext(Dispatchers.IO) {
            FileInputStream(tempFile).use { stream ->
                importBookFromStream(stream, displayName)
            }
        }

    private suspend fun importBookFromStream(
        inputStream: InputStream,
        displayName: String
    ): ImportBookResult = withContext(Dispatchers.IO) {
        val tempFile = Files.createTempFile(context.cacheDir.toPath(), "import_", ".tmp").toFile()
        try {
            val md = MessageDigest.getInstance("SHA-256")
            val header = ByteArray(512)
            var headerLen = 0
            var totalBytes = 0L

            DigestInputStream(inputStream, md).use { dis ->
                FileOutputStream(tempFile).use { fos ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = dis.read(buffer)
                        if (read == -1) break
                        if (headerLen < header.size) {
                            val toCopy = minOf(read, header.size - headerLen)
                            System.arraycopy(buffer, 0, header, headerLen, toCopy)
                            headerLen += toCopy
                        }
                        totalBytes += read
                        if (totalBytes > MaliciousFileGuard.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                            throw IOException("Book file exceeds maximum supported size")
                        }
                        fos.write(buffer, 0, read)
                    }
                }
            }

            if (totalBytes == 0L) throw IOException("Selected file is empty")

            val format = MaliciousFileGuard.detectFormatFromHeader(header, headerLen, displayName)
                ?: throw IOException("Unsupported or corrupted book format")

            if (format == BookFileFormat.EPUB || format == BookFileFormat.DOCX) {
                MaliciousFileGuard.validateZipArchive(tempFile)
            }

            val sha256 = md.digest().joinToString("") { "%02x".format(it) }
            bookDao.findBySha256(sha256)?.let { existing ->
                return@withContext ImportBookResult(book = existing, alreadyExisted = true)
            }

            val bookDir = File(booksRootDir, sha256.take(24)).apply { mkdirs() }
            val destFile = File(bookDir, "source.${format.extension}")
            tempFile.copyTo(destFile, overwrite = true)

            val fallbackTitle = displayName
                .substringAfterLast('/')
                .substringBeforeLast('.')
                .replace('_', ' ')
                .trim()
                .ifEmpty { "Untitled Book" }

            val parser = parserFactory.getParser(format)
            val meta = runCatching {
                parser.extractMetadata(destFile, bookDir, fallbackTitle)
            }.getOrElse {
                val coverPath = TextUtils.generateCoverImage(
                    title = fallbackTitle,
                    author = "",
                    formatBadge = format.code,
                    outputFile = File(bookDir, "cover.jpg")
                )
                io.github.dangtuyencanh.readingbooks.domain.model.ParsedBookMetadata(
                    title = fallbackTitle,
                    coverPath = coverPath
                )
            }

            val entity = BookEntity(
                title = meta.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                author = meta.author.orEmpty(),
                description = meta.description.orEmpty(),
                categoryName = meta.joinedSubjects,
                language = meta.language.orEmpty(),
                fileFormat = format.code,
                storagePath = destFile.absolutePath,
                originalFilename = displayName,
                fileSizeBytes = totalBytes,
                coverImagePath = meta.coverPath,
                seriesName = meta.seriesName,
                seriesIndex = meta.seriesIndex,
                sha256Hash = sha256
            )
            val insertedId = bookDao.insertBook(entity).toInt()
            return@withContext ImportBookResult(book = entity.copy(bookId = insertedId), alreadyExisted = false)
        } finally {
            tempFile.delete()
        }
    }

    suspend fun importAudiobookFromUri(uri: Uri): LocalAudiobookEntity = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "audiobook.mp3"
        val ext = displayName.substringAfterLast('.', "mp3").lowercase().take(6)
        val tempFile = Files.createTempFile(context.cacheDir.toPath(), "audio_", ".$ext").toFile()
        try {
            val md = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)?.use { raw ->
                DigestInputStream(raw, md).use { dis ->
                    FileOutputStream(tempFile).use { fos ->
                        MaliciousFileGuard.copyBounded(dis, fos, 1024L * 1024L * 1024L)
                    }
                }
            } ?: throw IOException("Unable to open audio file")

            val sha = md.digest().joinToString("") { "%02x".format(it) }
            audiobookDao.findBySha256(sha)?.let { return@withContext it }

            val destFile = File(audiobooksRootDir, "${sha.take(24)}.$ext")
            tempFile.copyTo(destFile, overwrite = true)

            var title = displayName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Audiobook" }
            var author = ""
            var durationMs = 0L
            var coverPath: String? = null

            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(destFile.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { author = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.let { durationMs = it }
                retriever.embeddedPicture?.let { artBytes ->
                    val coverFile = File(audiobooksRootDir, "${sha.take(24)}_cover.jpg")
                    coverFile.writeBytes(artBytes)
                    coverPath = coverFile.absolutePath
                }
            }
            runCatching { retriever.release() }

            val entity = LocalAudiobookEntity(
                title = title,
                author = author,
                sha256Hash = sha,
                filePath = destFile.absolutePath,
                format = ext.uppercase(),
                durationMs = durationMs,
                coverPath = coverPath
            )
            val id = audiobookDao.insert(entity)
            entity.copy(id = id)
        } finally {
            tempFile.delete()
        }
    }

    suspend fun importCustomFontFromUri(uri: Uri): CustomFontEntity = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "custom_font.ttf"
        val ext = displayName.substringAfterLast('.', "ttf").lowercase().take(4)
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            MaliciousFileGuard.readBoundedBytes(input, 20 * 1024 * 1024)
        } ?: throw IOException("Unable to open font file")

        if (!MaliciousFileGuard.isValidFontMagic(bytes, bytes.size)) {
            throw IOException("Invalid font file (expected TTF/OTF/TTC)")
        }

        val sha = TextUtils.sha256Hex(bytes)
        val destFile = File(fontsRootDir, "${sha.take(24)}.$ext")
        customFontDao.findByFilePath(destFile.absolutePath)?.let { existing ->
            if (destFile.exists()) return@withContext existing
        }
        if (!destFile.exists()) {
            destFile.writeBytes(bytes)
        }

        val cleanName = displayName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Custom Font" }
        val entity = CustomFontEntity(displayName = cleanName, filePath = destFile.absolutePath)
        val id = customFontDao.insertFont(entity)
        entity.copy(id = id)
    }

    fun getBookAssetsDir(book: BookEntity): File {
        val parent = File(book.storagePath).parentFile
        return if ((parent != null) && parent.exists()) {
            parent
        } else {
            File(booksRootDir, book.sha256Hash.take(24)).apply { mkdirs() }
        }
    }

    fun deleteBookStorage(book: BookEntity) {
        runCatching {
            val sourceFile = File(book.storagePath)
            val parent = sourceFile.parentFile
            if (parent != null && parent.canonicalPath.startsWith(booksRootDir.canonicalPath + File.separator)) {
                parent.deleteRecursively()
            } else {
                sourceFile.delete()
                book.coverImagePath?.let { File(it).delete() }
            }
        }
    }

    fun deleteAudiobookFiles(entity: LocalAudiobookEntity) {
        runCatching { File(entity.filePath).delete() }
        runCatching { entity.coverPath?.let { File(it).delete() } }
    }

    fun deleteCustomFontFile(entity: CustomFontEntity) {
        runCatching { File(entity.filePath).delete() }
    }

    fun calculateTotalStorageBytes(): Long {
        fun dirSize(dir: File): Long {
            if (!dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        return dirSize(booksRootDir) + dirSize(audiobooksRootDir) + dirSize(fontsRootDir)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
