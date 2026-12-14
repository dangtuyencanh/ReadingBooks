package io.github.dangtuyencanh.readingbooks.data.parser.epub

import io.github.dangtuyencanh.readingbooks.security.MaliciousFileGuard
import io.github.dangtuyencanh.readingbooks.utils.TextUtils
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Zip-Slip & Zip-Bomb hardened EPUB archive reader.
 */
class EpubArchiveReader(archiveFile: File) : Closeable {

    private val zipFile = ZipFile(archiveFile)
    private val entryIndex: Map<String, ZipEntry>
    private var totalBytesRead: Long = 0L

    init {
        val map = LinkedHashMap<String, ZipEntry>()
        val entries = zipFile.entries()
        var count = 0
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            count++
            if (count > MaliciousFileGuard.MAX_ARCHIVE_ENTRIES) {
                zipFile.close()
                throw IOException("Archive exceeds max allowed entry count")
            }
            val normalized = normalizePath(entry.name)
            if (MaliciousFileGuard.isSafeArchiveEntryPath(normalized)) {
                map[normalized] = entry
                map[normalized.lowercase()] = entry
            }
        }
        entryIndex = map
    }

    fun getEntry(path: String?): ZipEntry? {
        if (path.isNullOrBlank()) return null
        val norm = normalizePath(path)
        return entryIndex[norm] ?: entryIndex[norm.lowercase()]
    }

    fun readEntryBytes(path: String?, maxBytes: Int = MaliciousFileGuard.MAX_XML_ENTRY_BYTES): ByteArray? {
        val entry = getEntry(path) ?: return null
        val remaining = MaliciousFileGuard.MAX_TOTAL_UNCOMPRESSED_BYTES - totalBytesRead
        if (remaining <= 0L) {
            throw IOException("Archive exceeded uncompressed size budget")
        }
        val cap = minOf(maxBytes.toLong(), remaining).toInt()
        val bytes = zipFile.getInputStream(entry).use { input ->
            MaliciousFileGuard.readBoundedBytes(input, cap)
        }
        totalBytesRead += bytes.size
        return bytes
    }

    fun readEntryText(path: String?, maxBytes: Int = MaliciousFileGuard.MAX_XML_ENTRY_BYTES): String? {
        val bytes = readEntryBytes(path, maxBytes) ?: return null
        return TextUtils.decodeWithDetectedCharset(bytes)
    }

    fun extractEntryToFile(archivePath: String?, targetDir: File, relativeOutName: String): File? {
        val entry = getEntry(archivePath) ?: return null
        val remaining = MaliciousFileGuard.MAX_TOTAL_UNCOMPRESSED_BYTES - totalBytesRead
        if (remaining <= 0L) return null
        targetDir.mkdirs()
        val outFile = MaliciousFileGuard.resolveSafeChildFile(targetDir, relativeOutName)
        outFile.parentFile?.mkdirs()
        val written = zipFile.getInputStream(entry).use { input ->
            FileOutputStream(outFile).use { out ->
                MaliciousFileGuard.copyBounded(input, out, minOf(15L * 1024L * 1024L, remaining))
            }
        }
        totalBytesRead += written
        return outFile
    }

    fun findFirstByExtension(ext: String): String? {
        val lowerExt = ext.lowercase()
        return entryIndex.keys.firstOrNull { !it.endsWith("/") && it.lowercase().endsWith(lowerExt) }
    }

    fun listHtmlEntries(): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for ((key, entry) in entryIndex) {
            if (entry.isDirectory) continue
            val lower = key.lowercase()
            if (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm")) {
                if (seen.add(lower)) {
                    result.add(key)
                }
            }
        }
        return result.sorted()
    }

    override fun close() {
        runCatching { zipFile.close() }
    }

    companion object {
        fun normalizePath(raw: String): String {
            val cleaned = raw.replace('\\', '/').trim().removePrefix("/")
            val parts = mutableListOf<String>()
            for (seg in cleaned.split('/')) {
                when {
                    seg.isEmpty() || seg == "." -> Unit
                    seg == ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                    else -> parts.add(seg)
                }
            }
            return parts.joinToString("/")
        }

        fun resolveRelative(baseFilePath: String, relativeHref: String): String {
            val cleanHref = relativeHref.substringBefore('#').substringBefore('?')
            val decoded = runCatching {
                java.net.URLDecoder.decode(cleanHref, "UTF-8")
            }.getOrDefault(cleanHref)
            val baseDir = baseFilePath.substringBeforeLast('/', "")
            val combined = if (baseDir.isEmpty() || decoded.startsWith("/")) {
                decoded
            } else {
                "$baseDir/$decoded"
            }
            return normalizePath(combined)
        }
    }
}
