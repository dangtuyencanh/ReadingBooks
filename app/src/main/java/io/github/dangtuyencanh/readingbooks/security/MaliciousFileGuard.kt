package io.github.dangtuyencanh.readingbooks.security

import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Defends against Zip-Slip, Zip Bombs, oversized XML/XHTML entries, and spoofed file extensions.
 */
object MaliciousFileGuard {

    const val MAX_TOTAL_UNCOMPRESSED_BYTES: Long = 150L * 1024L * 1024L // 150 MB per book
    const val MAX_ARCHIVE_ENTRIES: Int = 15_000
    const val MAX_XML_ENTRY_BYTES: Int = 5 * 1024 * 1024 // 5 MB per XML/XHTML/OPF entry
    const val MAX_OPDS_FEED_BYTES: Long = 5L * 1024L * 1024L // 5 MB per OPDS feed
    private const val BUFFER_SIZE = 8192

    fun isSafeArchiveEntryPath(entryName: String?): Boolean {
        if (entryName.isNullOrBlank()) return false
        val normalized = entryName.replace('\\', '/')
        if (normalized.startsWith("/") || normalized.contains(":") || normalized.contains('\u0000')) {
            return false
        }
        return normalized.split('/').none { it == ".." }
    }

    @Throws(IOException::class)
    fun resolveSafeChildFile(targetDir: File, relativePath: String): File {
        if (!isSafeArchiveEntryPath(relativePath)) {
            throw IOException("Unsafe archive path detected")
        }
        val dirCanonical = targetDir.canonicalPath
        val outFile = File(targetDir, relativePath)
        val outCanonical = outFile.canonicalPath
        if (outCanonical != dirCanonical && !outCanonical.startsWith(dirCanonical + File.separator)) {
            throw IOException("Zip-Slip path traversal blocked")
        }
        return outFile
    }

    /**
     * Reads stream with an enforced hard byte cap (minSdk 26 compatible, no readAllBytes).
     */
    @Throws(IOException::class)
    fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("Entry exceeds maximum allowed size ($maxBytes bytes)")
            }
            baos.write(buffer, 0, read)
        }
        return baos.toByteArray()
    }

    @Throws(IOException::class)
    fun copyBounded(input: InputStream, output: OutputStream, maxBytes: Long): Long {
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IOException("Stream exceeds maximum allowed size ($maxBytes bytes)")
            }
            output.write(buffer, 0, read)
        }
        return total
    }

    fun isZipMagic(header: ByteArray, length: Int): Boolean {
        return length >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
    }

    fun isPdfMagic(header: ByteArray, length: Int): Boolean {
        return length >= 5 &&
            header[0] == 0x25.toByte() && // %
            header[1] == 0x50.toByte() && // P
            header[2] == 0x44.toByte() && // D
            header[3] == 0x46.toByte() && // F
            header[4] == 0x2D.toByte()    // -
    }

    fun isLikelyPlainText(header: ByteArray, length: Int): Boolean {
        if (length <= 0) return false
        // Allow UTF-16 LE / BE BOM
        if (length >= 2) {
            val b0 = header[0].toInt() and 0xFF
            val b1 = header[1].toInt() and 0xFF
            if ((b0 == 0xFF && b1 == 0xFE) || (b0 == 0xFE && b1 == 0xFF)) {
                return true
            }
        }
        // Reject binary files containing NUL bytes
        val checkLen = minOf(length, 512)
        for (i in 0 until checkLen) {
            if (header[i] == 0x00.toByte()) return false
        }
        return true
    }

    fun isValidFontMagic(header: ByteArray, length: Int): Boolean {
        if (length < 4) return false
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF
        val isTtf = (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
            (b0 == 0x74 && b1 == 0x72 && b2 == 0x75 && b3 == 0x65) // 'true'
        val isOtf = b0 == 0x4F && b1 == 0x54 && b2 == 0x54 && b3 == 0x4F // 'OTTO'
        val isTtc = b0 == 0x74 && b1 == 0x74 && b2 == 0x63 && b3 == 0x66 // 'ttcf'
        return isTtf || isOtf || isTtc
    }

    fun detectFormatFromHeader(header: ByteArray, length: Int, fileName: String?): BookFileFormat? {
        if (isPdfMagic(header, length)) return BookFileFormat.PDF
        if (isZipMagic(header, length)) {
            val lower = fileName?.lowercase().orEmpty()
            return if (lower.endsWith(".docx")) BookFileFormat.DOCX else BookFileFormat.EPUB
        }
        if (isLikelyPlainText(header, length)) {
            val lower = fileName?.lowercase().orEmpty()
            if (lower.endsWith(".txt") || lower.isEmpty() || !lower.contains('.')) {
                return BookFileFormat.TXT
            }
            // Even if extension isn't .txt, reject spoofed .epub/.docx/.pdf that failed binary magic check
            if (lower.endsWith(".epub") || lower.endsWith(".docx") || lower.endsWith(".pdf")) {
                return null
            }
            return BookFileFormat.TXT
        }
        return null
    }

    /**
     * Pre-validates ZIP/EPUB/DOCX archive headers before persistence to block Zip Bombs,
     * excessive entry counts, and Zip-Slip paths.
     */
    @Throws(IOException::class)
    fun validateZipArchive(file: File) {
        java.util.zip.ZipFile(file).use { zip ->
            val entries = zip.entries()
            var count = 0
            var totalDeclaredSize = 0L
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                count++
                if (count > MAX_ARCHIVE_ENTRIES) {
                    throw IOException("Archive exceeds max allowed entry count")
                }
                if (!isSafeArchiveEntryPath(entry.name)) {
                    throw IOException("Unsafe archive entry path detected")
                }
                val entrySize = entry.size
                if (entrySize > 0L) {
                    totalDeclaredSize += entrySize
                    if (totalDeclaredSize > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                        throw IOException("Archive uncompressed content exceeds 150 MB limit")
                    }
                }
            }
        }
    }
}
