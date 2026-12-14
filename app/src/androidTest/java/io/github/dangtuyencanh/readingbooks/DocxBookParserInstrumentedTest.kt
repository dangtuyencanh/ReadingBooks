package io.github.dangtuyencanh.readingbooks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.dangtuyencanh.readingbooks.data.parser.docx.DocxBookParser
import io.github.dangtuyencanh.readingbooks.domain.model.BookFileFormat
import io.github.dangtuyencanh.readingbooks.domain.model.Paragraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class DocxBookParserInstrumentedTest {

    @Test
    fun docxBookParser_extractsMetadataAndChaptersUsingJavaZip() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rootDir = File(context.cacheDir, "docx_parser_test").apply {
            deleteRecursively()
            mkdirs()
        }
        val docxFile = File(rootDir, "sample.docx")
        ZipOutputStream(FileOutputStream(docxFile)).use { zos ->
            zos.putNextEntry(ZipEntry("docProps/core.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties"
                    xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:title>DOCX Title</dc:title>
                    <dc:creator>DOCX Author</dc:creator>
                </cp:coreProperties>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                    <w:body>
                        <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Chapter One</w:t></w:r></w:p>
                        <w:p><w:r><w:rPr><w:b/></w:rPr><w:t>Bold</w:t></w:r><w:r><w:t> body</w:t></w:r></w:p>
                    </w:body>
                </w:document>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()
        }

        try {
            val parser = DocxBookParser()
            val assetsDir = File(rootDir, "assets").apply { mkdirs() }
            val meta = parser.extractMetadata(docxFile, assetsDir, "Fallback")
            assertEquals("DOCX Title", meta.title)
            assertEquals("DOCX Author", meta.author)

            val content = parser.parseContent(9, docxFile, assetsDir, "Fallback")
            assertEquals(BookFileFormat.DOCX, content.fileFormat)
            assertEquals(1, content.chapters.size)
            assertEquals("Chapter One", content.chapters[0].title)
            assertEquals(2, content.chapters[0].paragraphs.size)
            assertEquals(Paragraph.TYPE_HEADING, content.chapters[0].paragraphs[0].paragraphType)
            assertEquals("Bold body", content.chapters[0].paragraphs[1].fullText)
            assertTrue(content.chapters[0].paragraphs[1].inlineSpans.any { it.type == "bold" })
        } finally {
            rootDir.deleteRecursively()
        }
    }
}
