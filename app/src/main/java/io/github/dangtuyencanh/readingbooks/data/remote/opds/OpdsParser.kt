package io.github.dangtuyencanh.readingbooks.data.remote.opds

import io.github.dangtuyencanh.readingbooks.domain.model.OpdsEntry
import io.github.dangtuyencanh.readingbooks.domain.model.OpdsFeed
import io.github.dangtuyencanh.readingbooks.security.SafeXmlParserFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses OPDS 1.2 Atom XML (XXE-hardened) and OPDS 2.0 JSON catalogs.
 */
@Singleton
class OpdsParser @Inject constructor(
    private val json: Json
) {
    fun parse(rawContent: String, feedUrl: String): OpdsFeed {
        val trimmed = rawContent.trimStart()
        return if (trimmed.startsWith("{")) {
            parseOpds2Json(trimmed, feedUrl)
        } else {
            parseOpds1AtomXml(trimmed, feedUrl)
        }
    }

    private fun parseOpds1AtomXml(xml: String, feedUrl: String): OpdsFeed {
        var feedTitle = ""
        var nextPageUrl: String? = null
        var searchTemplate: String? = null
        val entries = mutableListOf<OpdsEntry>()

        val parser = SafeXmlParserFactory.newPullParser()
        parser.setInput(StringReader(SafeXmlParserFactory.sanitizeXml(xml)))

        var event = parser.eventType
        var inEntry = false
        var inAuthor = false
        var currentTag = ""

        var eId = ""
        var eTitle = ""
        var eAuthor = ""
        var eSummary = ""
        var eCover: String? = null
        var eNav: String? = null
        var eEpub: String? = null

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':').lowercase()
                    currentTag = tag
                    when (tag) {
                        "entry" -> {
                            inEntry = true
                            eId = ""
                            eTitle = ""
                            eAuthor = ""
                            eSummary = ""
                            eCover = null
                            eNav = null
                            eEpub = null
                        }
                        "author" -> if (inEntry) inAuthor = true
                        "link" -> {
                            val rel = parser.getAttributeValue(null, "rel").orEmpty().lowercase()
                            val type = parser.getAttributeValue(null, "type").orEmpty().lowercase()
                            val href = parser.getAttributeValue(null, "href").orEmpty()
                            val resolved = resolveUrl(feedUrl, href)

                            if (!inEntry) {
                                if (rel == "next" && resolved != null) nextPageUrl = resolved
                                if (rel == "search" && resolved != null && searchTemplate == null) {
                                    searchTemplate = resolved
                                }
                            } else if (resolved != null) {
                                when {
                                    rel.contains("image") || rel.contains("thumbnail") -> {
                                        if (eCover == null || rel.contains("image")) eCover = resolved
                                    }
                                    isSupportedBookLink(rel, type, resolved) -> {
                                        if (eEpub == null) eEpub = resolved
                                    }
                                    type.contains("atom+xml") || rel == "subsection" || rel == "http://opds-spec.org/sort/popular" -> {
                                        if (eNav == null) eNav = resolved
                                    }
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val txt = parser.text?.trim().orEmpty()
                    if (txt.isNotEmpty()) {
                        if (!inEntry) {
                            if (currentTag == "title" && feedTitle.isEmpty()) feedTitle = txt
                        } else {
                            when {
                                inAuthor && currentTag == "name" -> {
                                    eAuthor = if (eAuthor.isEmpty()) txt else "$eAuthor, $txt"
                                }
                                currentTag == "id" -> eId = txt
                                currentTag == "title" -> eTitle = txt
                                currentTag == "summary" || currentTag == "content" -> {
                                    if (eSummary.isEmpty()) eSummary = txt
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':').lowercase()
                    when (tag) {
                        "author" -> inAuthor = false
                        "entry" -> {
                            inEntry = false
                            if (eTitle.isNotBlank()) {
                                val isNav = eEpub == null && eNav != null
                                entries.add(
                                    OpdsEntry(
                                        id = eId.ifBlank { eTitle + entries.size },
                                        title = eTitle,
                                        author = eAuthor,
                                        summary = eSummary,
                                        coverUrl = eCover,
                                        navigationUrl = eNav,
                                        acquisitionEpubUrl = eEpub,
                                        isNavigation = isNav
                                    )
                                )
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }

        return OpdsFeed(
            title = feedTitle.ifBlank { "OPDS Catalog" },
            feedUrl = feedUrl,
            nextPageUrl = nextPageUrl,
            searchUrlTemplate = searchTemplate,
            entries = entries
        )
    }

    private fun parseOpds2Json(raw: String, feedUrl: String): OpdsFeed {
        val root = json.parseToJsonElement(raw).jsonObject
        val metadata = root["metadata"] as? JsonObject
        val feedTitle = metadata?.get("title")?.jsonPrimitive?.contentOrNull ?: "OPDS Catalog"
        val entries = mutableListOf<OpdsEntry>()

        var nextPage: String? = null
        (root["links"] as? JsonArray)?.forEach { item ->
            val obj = item.jsonObject
            if (obj["rel"]?.jsonPrimitive?.contentOrNull == "next") {
                nextPage = resolveUrl(feedUrl, obj["href"]?.jsonPrimitive?.contentOrNull.orEmpty())
            }
        }

        (root["navigation"] as? JsonArray)?.forEachIndexed { idx, el ->
            val obj = el.jsonObject
            val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val href = resolveUrl(feedUrl, obj["href"]?.jsonPrimitive?.contentOrNull.orEmpty())
            if (title.isNotBlank() && href != null) {
                entries.add(
                    OpdsEntry(
                        id = "nav_$idx",
                        title = title,
                        navigationUrl = href,
                        isNavigation = true
                    )
                )
            }
        }

        (root["publications"] as? JsonArray)?.forEachIndexed { idx, el ->
            val pub = el.jsonObject
            val pubMeta = pub["metadata"] as? JsonObject
            val title = pubMeta?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
            val author = when (val authEl = pubMeta?.get("author")) {
                is JsonObject -> authEl["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                is JsonArray -> authEl.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.joinToString(", ")
                else -> ""
            }
            val cover = (pub["images"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("href")?.jsonPrimitive?.contentOrNull
                ?.let { resolveUrl(feedUrl, it) }
            val epubLink = (pub["links"] as? JsonArray)?.firstOrNull { link ->
                val obj = link.jsonObject
                val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                val rel = obj["rel"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                val href = obj["href"]?.jsonPrimitive?.contentOrNull.orEmpty()
                isSupportedBookLink(rel, type, href)
            }?.jsonObject?.get("href")?.jsonPrimitive?.contentOrNull?.let { resolveUrl(feedUrl, it) }

            if (title.isNotBlank()) {
                entries.add(
                    OpdsEntry(
                        id = "pub_$idx",
                        title = title,
                        author = author,
                        coverUrl = cover,
                        acquisitionEpubUrl = epubLink,
                        isNavigation = false
                    )
                )
            }
        }

        return OpdsFeed(
            title = feedTitle,
            feedUrl = feedUrl,
            nextPageUrl = nextPage,
            entries = entries
        )
    }

    private fun isSupportedBookLink(rel: String, type: String, href: String): Boolean {
        val cleanHref = href.substringBefore('?').substringBefore('#').lowercase()
        val isAcquisition = rel.isEmpty() || rel.contains("acquisition")
        return type.contains("epub") ||
            type.contains("wordprocessingml") ||
            (isAcquisition && (type.contains("pdf") || type.startsWith("text/plain"))) ||
            (isAcquisition && (
                cleanHref.endsWith(".epub") ||
                    cleanHref.endsWith(".pdf") ||
                    cleanHref.endsWith(".docx") ||
                    cleanHref.endsWith(".txt")
                ))
    }

    private fun resolveUrl(baseUrl: String, href: String): String? {
        if (href.isBlank()) return null
        val base = baseUrl.toHttpUrlOrNull() ?: return href
        return base.resolve(href)?.toString()
    }
}
