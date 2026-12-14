package io.github.dangtuyencanh.readingbooks.data.remote.opds

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsParserTest {

    private val parser = OpdsParser(Json { ignoreUnknownKeys = true })

    @Test
    fun parseOpds2Json_resolvesAllSupportedAcquisitionFormatsAndNavigation() {
        val feedJson = """
            {
              "metadata": { "title": "Test OPDS 2 Catalog" },
              "links": [
                { "rel": "next", "href": "/catalog?page=2" }
              ],
              "navigation": [
                { "title": "Fiction", "href": "fiction.json" }
              ],
              "publications": [
                {
                  "metadata": {
                    "title": "Sample EPUB",
                    "author": { "name": "Alice" }
                  },
                  "images": [{ "href": "covers/1.jpg" }],
                  "links": [{
                    "rel": "http://opds-spec.org/acquisition",
                    "type": "application/epub+zip",
                    "href": "/books/sample.epub"
                  }]
                },
                {
                  "metadata": {
                    "title": "Sample DOCX",
                    "author": [{ "name": "Bob" }, { "name": "Carol" }]
                  },
                  "links": [{
                    "rel": "http://opds-spec.org/acquisition/open-access",
                    "type": "application/octet-stream",
                    "href": "files/report.docx?token=123"
                  }]
                },
                {
                  "metadata": { "title": "Sample TXT" },
                  "links": [{
                    "rel": "http://opds-spec.org/acquisition",
                    "type": "text/plain; charset=utf-8",
                    "href": "/files/story.txt#top"
                  }]
                }
              ]
            }
        """.trimIndent()

        val feed = parser.parse(feedJson, "https://books.example.com/opds/root.json")
        assertEquals("Test OPDS 2 Catalog", feed.title)
        assertEquals("https://books.example.com/catalog?page=2", feed.nextPageUrl)
        assertEquals(4, feed.entries.size)

        val navEntry = feed.entries[0]
        assertTrue(navEntry.isNavigation)
        assertEquals("https://books.example.com/opds/fiction.json", navEntry.navigationUrl)

        val epubEntry = feed.entries[1]
        assertFalse(epubEntry.isNavigation)
        assertEquals("Alice", epubEntry.author)
        assertEquals("https://books.example.com/opds/covers/1.jpg", epubEntry.coverUrl)
        assertEquals("https://books.example.com/books/sample.epub", epubEntry.acquisitionEpubUrl)

        val docxEntry = feed.entries[2]
        assertEquals("Bob, Carol", docxEntry.author)
        assertEquals("https://books.example.com/opds/files/report.docx?token=123", docxEntry.acquisitionEpubUrl)

        val txtEntry = feed.entries[3]
        assertEquals("https://books.example.com/files/story.txt#top", txtEntry.acquisitionEpubUrl)
    }
}
