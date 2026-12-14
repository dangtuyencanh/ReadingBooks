package io.github.dangtuyencanh.readingbooks.security

import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MaliciousFileGuardTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun isSafeArchiveEntryPath_blocksTraversalAndAbsolutePaths() {
        assertTrue(MaliciousFileGuard.isSafeArchiveEntryPath("OEBPS/Text/ch1.xhtml"))
        assertTrue(MaliciousFileGuard.isSafeArchiveEntryPath("word/document.xml"))
        assertFalse(MaliciousFileGuard.isSafeArchiveEntryPath(null))
        assertFalse(MaliciousFileGuard.isSafeArchiveEntryPath(""))
        assertFalse(MaliciousFileGuard.isSafeArchiveEntryPath("/etc/passwd"))
        assertFalse(MaliciousFileGuard.isSafeArchiveEntryPath("../outside.txt"))
        assertFalse(MaliciousFileGuard.isSafeArchiveEntryPath("OEBPS/../../evil.xml"))
        assertFalse(MaliciousFileGuard.isSafeArchiveEntryPath("C:\\Windows\\system32\\cmd.exe"))
        assertFalse(MaliciousFileGuard.isSafeArchiveEntryPath("file\u0000.txt"))
    }

    @Test(expected = IOException::class)
    fun resolveSafeChildFile_throwsOnZipSlip() {
        val targetDir = tempFolder.newFolder("extract")
        MaliciousFileGuard.resolveSafeChildFile(targetDir, "../../escape.txt")
    }

    @Test
    fun resolveSafeChildFile_resolvesValidNestedChild() {
        val targetDir = tempFolder.newFolder("extract")
        val resolved = MaliciousFileGuard.resolveSafeChildFile(targetDir, "images/cover.png")
        assertTrue(resolved.canonicalPath.startsWith(targetDir.canonicalPath))
    }

    @Test(expected = IOException::class)
    fun readBoundedBytes_throwsWhenExceedingCap() {
        val data = ByteArray(128) { 0x41 }
        MaliciousFileGuard.readBoundedBytes(ByteArrayInputStream(data), 64)
    }

    @Test
    fun copyBounded_copiesWithinCap() {
        val data = "Hello ReadingBooks".toByteArray()
        val out = ByteArrayOutputStream()
        val copied = MaliciousFileGuard.copyBounded(ByteArrayInputStream(data), out, 100L)
        assertEquals(data.size.toLong(), copied)
        assertEquals("Hello ReadingBooks", out.toString("UTF-8"))
    }

    @Test
    fun detectFormatFromHeader_validatesMagicBytesAgainstSpoofedExtension() {
        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        assertEquals(BookFileFormat.EPUB, MaliciousFileGuard.detectFormatFromHeader(zipHeader, zipHeader.size, "book.epub"))
        assertEquals(BookFileFormat.DOCX, MaliciousFileGuard.detectFormatFromHeader(zipHeader, zipHeader.size, "doc.docx"))

        val pdfHeader = "%PDF-1.7\n".toByteArray()
        assertEquals(BookFileFormat.PDF, MaliciousFileGuard.detectFormatFromHeader(pdfHeader, pdfHeader.size, "file.pdf"))

        val plainText = "Just plain text".toByteArray()
        assertEquals(BookFileFormat.TXT, MaliciousFileGuard.detectFormatFromHeader(plainText, plainText.size, "notes.txt"))
        // Spoofed .epub/.pdf containing plain text must be rejected
        assertNull(MaliciousFileGuard.detectFormatFromHeader(plainText, plainText.size, "fake.epub"))
        assertNull(MaliciousFileGuard.detectFormatFromHeader(plainText, plainText.size, "fake.pdf"))
        assertNull(MaliciousFileGuard.detectFormatFromHeader(plainText, plainText.size, "fake.docx"))

        val binaryWithNul = byteArrayOf(0x01, 0x00, 0x02, 0x03)
        assertNull(MaliciousFileGuard.detectFormatFromHeader(binaryWithNul, binaryWithNul.size, "binary.txt"))
    }

    @Test
    fun isValidFontMagic_recognizesTtfOtfTtc() {
        val ttf = byteArrayOf(0x00, 0x01, 0x00, 0x00)
        val otf = "OTTO".toByteArray()
        val ttc = "ttcf".toByteArray()
        val invalid = "HTML".toByteArray()
        assertTrue(MaliciousFileGuard.isValidFontMagic(ttf, ttf.size))
        assertTrue(MaliciousFileGuard.isValidFontMagic(otf, otf.size))
        assertTrue(MaliciousFileGuard.isValidFontMagic(ttc, ttc.size))
        assertFalse(MaliciousFileGuard.isValidFontMagic(invalid, invalid.size))
    }

    @Test
    fun validateZipArchive_acceptsNormalZipAndRejectsUnsafeEntry() {
        val goodZip = File(tempFolder.root, "good.epub")
        ZipOutputStream(FileOutputStream(goodZip)).use { zos ->
            zos.putNextEntry(ZipEntry("META-INF/container.xml"))
            zos.write("<container/>".toByteArray())
            zos.closeEntry()
        }
        MaliciousFileGuard.validateZipArchive(goodZip)

        val evilZip = File(tempFolder.root, "evil.epub")
        ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../../evil.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        var caught = false
        try {
            MaliciousFileGuard.validateZipArchive(evilZip)
        } catch (_: IOException) {
            caught = true
        }
        assertTrue(caught)
    }
}
