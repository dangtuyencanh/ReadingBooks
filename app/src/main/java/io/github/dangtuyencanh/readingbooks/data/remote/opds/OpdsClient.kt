package io.github.dangtuyencanh.readingbooks.data.remote.opds

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dangtuyencanh.readingbooks.domain.model.OpdsFeed
import io.github.dangtuyencanh.readingbooks.security.MaliciousFileGuard
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OpdsClient @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val opdsParser: OpdsParser
) {
    suspend fun fetchFeed(url: String): OpdsFeed = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ReadingBooks-Android/1.0")
            .header("Accept", "application/atom+xml, application/opds+json, application/xml, text/xml;q=0.9")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("OPDS server returned HTTP ${response.code}")
            }
            val body = response.body
            val bytes = body.byteStream().use { input ->
                MaliciousFileGuard.readBoundedBytes(input, MaliciousFileGuard.MAX_OPDS_FEED_BYTES.toInt())
            }
            val text = TextUtils.decodeWithDetectedCharset(bytes)
            opdsParser.parse(text, response.request.url.toString())
        }
    }

    suspend fun downloadBookToTemp(
        url: String,
        suggestedName: String,
        onProgress: ((Float) -> Unit)? = null
    ): Pair<File, String> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ReadingBooks-Android/1.0")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Download failed (HTTP ${response.code})")
            }
            val body = response.body
            val contentLength = body.contentLength()
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            val cleanUrlPath = url.substringBefore('?').substringBefore('#').lowercase()
            val ext = when {
                contentType.contains("pdf") || cleanUrlPath.endsWith(".pdf") -> "pdf"
                contentType.contains("wordprocessingml") || cleanUrlPath.endsWith(".docx") -> "docx"
                contentType.startsWith("text/plain") || cleanUrlPath.endsWith(".txt") -> "txt"
                else -> "epub"
            }
            val cleanName = suggestedName.replace(Regex("[^\\p{L}\\p{N}\\s._-]"), "").trim()
                .ifEmpty { "opds_book" }
            val finalFileName = if (cleanName.endsWith(".$ext", ignoreCase = true)) cleanName else "$cleanName.$ext"
            val tempFile = java.nio.file.Files.createTempFile(context.cacheDir.toPath(), "opds_dl_", ".$ext").toFile()

            try {
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { fos ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            total += read
                            if (total > MaliciousFileGuard.MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                throw IOException("Downloaded book exceeds size limit")
                            }
                            fos.write(buffer, 0, read)
                            if (contentLength > 0L) {
                                onProgress?.invoke((total.toFloat() / contentLength).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                tempFile to finalFileName
            } catch (e: Exception) {
                tempFile.delete()
                throw e
            }
        }
    }
}
