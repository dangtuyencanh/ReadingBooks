package io.github.dangtuyencanh.readingbooks.data.parser.epub

import android.util.Log
import io.github.dangtuyencanh.readingbooks.security.SafeXmlParserFactory
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

internal data class OpfManifestItem(
    val id: String,
    val href: String,
    val mediaType: String,
    val properties: String
)

internal data class OpfPackageData(
    val opfPath: String,
    val title: String? = null,
    val author: String? = null,
    val description: String? = null,
    val language: String? = null,
    val seriesName: String? = null,
    val seriesIndex: Int? = null,
    val subjects: List<String> = emptyList(),
    val coverHref: String? = null,
    val ncxPath: String? = null,
    val navPath: String? = null,
    val spineHrefs: List<String> = emptyList()
)

internal data class TocEntry(
    val title: String,
    val resolvedPath: String,
    val depth: Int
)

internal object EpubOpfTocParser {

    private const val TAG = "EpubOpfTocParser"

    fun findOpfPath(archive: EpubArchiveReader): String? {
        val containerXml = archive.readEntryText("META-INF/container.xml")
        if (!containerXml.isNullOrBlank()) {
            runCatching {
                val parser = SafeXmlParserFactory.newPullParser()
                parser.setInput(StringReader(SafeXmlParserFactory.sanitizeXml(containerXml)))
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG &&
                        parser.name.substringAfter(':').equals("rootfile", ignoreCase = true)
                    ) {
                        val fullPath = parser.getAttributeValue(null, "full-path")
                        if (!fullPath.isNullOrBlank()) return EpubArchiveReader.normalizePath(fullPath)
                    }
                    event = parser.next()
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to parse META-INF/container.xml: ${err.message}")
            }
        }
        return archive.findFirstByExtension(".opf")
    }

    fun parseOpf(opfPath: String, opfXml: String): OpfPackageData {
        var title: String? = null
        var author: String? = null
        var description: String? = null
        var language: String? = null
        var seriesName: String? = null
        var seriesIndex: Int? = null
        var coverMetaId: String? = null
        var tocIdAttr: String? = null
        val subjects = mutableListOf<String>()
        val manifest = LinkedHashMap<String, OpfManifestItem>()
        val linearSpineIds = mutableListOf<String>()
        val allSpineIds = mutableListOf<String>()

        runCatching {
            val parser = SafeXmlParserFactory.newPullParser()
            parser.setInput(StringReader(SafeXmlParserFactory.sanitizeXml(opfXml)))
            var event = parser.eventType
            var depth = 0
            var captureTag: String? = null
            var captureDepth = -1
            var currentMetaProperty = ""
            val textBuffer = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        depth++
                        val localName = parser.name.substringAfter(':').lowercase()
                        when (localName) {
                            "title", "creator", "description", "language", "subject" -> {
                                if (captureTag == null) {
                                    captureTag = localName
                                    captureDepth = depth
                                    textBuffer.setLength(0)
                                }
                            }
                            "meta" -> {
                                val name = parser.getAttributeValue(null, "name").orEmpty()
                                val content = parser.getAttributeValue(null, "content").orEmpty()
                                val prop = parser.getAttributeValue(null, "property").orEmpty()
                                when (name.lowercase()) {
                                    "cover" -> if (content.isNotBlank()) coverMetaId = content
                                    "calibre:series" -> if (content.isNotBlank()) seriesName = content
                                    "calibre:series_index" -> seriesIndex = content.toFloatOrNull()?.toInt()
                                }
                                if (captureTag == null && prop.isNotBlank()) {
                                    captureTag = "meta"
                                    captureDepth = depth
                                    currentMetaProperty = prop
                                    textBuffer.setLength(0)
                                }
                            }
                            "item" -> {
                                val id = parser.getAttributeValue(null, "id").orEmpty()
                                val href = parser.getAttributeValue(null, "href").orEmpty()
                                val mediaType = parser.getAttributeValue(null, "media-type").orEmpty()
                                val props = parser.getAttributeValue(null, "properties").orEmpty()
                                if (id.isNotBlank() && href.isNotBlank()) {
                                    manifest[id] = OpfManifestItem(id, href, mediaType, props)
                                }
                            }
                            "spine" -> {
                                tocIdAttr = parser.getAttributeValue(null, "toc")
                            }
                            "itemref" -> {
                                val idref = parser.getAttributeValue(null, "idref").orEmpty()
                                val linear = parser.getAttributeValue(null, "linear").orEmpty()
                                if (idref.isNotBlank()) {
                                    allSpineIds.add(idref)
                                    if (!linear.equals("no", ignoreCase = true)) {
                                        linearSpineIds.add(idref)
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                        if (captureTag != null) {
                            parser.text?.let { textBuffer.append(it) }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (captureTag != null && depth == captureDepth) {
                            val txt = textBuffer.toString().trim()
                            if (txt.isNotEmpty()) {
                                when (captureTag) {
                                    "title" -> if (title.isNullOrBlank()) title = txt
                                    "creator" -> if (author.isNullOrBlank()) author = txt
                                    "description" -> if (description.isNullOrBlank()) description = txt
                                    "language" -> if (language.isNullOrBlank()) language = txt
                                    "subject" -> subjects.add(txt)
                                    "meta" -> when (currentMetaProperty) {
                                        "belongs-to-collection" -> if (seriesName.isNullOrBlank()) seriesName = txt
                                        "group-position" -> if (seriesIndex == null) seriesIndex = txt.toFloatOrNull()?.toInt()
                                    }
                                }
                            }
                            textBuffer.setLength(0)
                            captureTag = null
                            captureDepth = -1
                            currentMetaProperty = ""
                        }
                        depth = (depth - 1).coerceAtLeast(0)
                    }
                }
                event = parser.next()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to parse OPF '$opfPath': ${err.message}")
        }

        val coverItem = manifest.values.firstOrNull { it.properties.contains("cover-image") }
            ?: coverMetaId?.let { manifest[it] }
            ?: manifest.values.firstOrNull {
                it.mediaType.startsWith("image/") &&
                    (it.id.contains("cover", ignoreCase = true) || it.href.contains("cover", ignoreCase = true))
            }

        val navItem = manifest.values.firstOrNull { it.properties.contains("nav") }
        val ncxItem = tocIdAttr?.let { manifest[it] }
            ?: manifest.values.firstOrNull { it.mediaType.contains("ncx", ignoreCase = true) }

        val effectiveSpineIds = linearSpineIds.ifEmpty { allSpineIds }
        val spineHrefs = effectiveSpineIds.mapNotNull { manifest[it]?.href }
            .map { EpubArchiveReader.resolveRelative(opfPath, it) }
            .ifEmpty {
                manifest.values
                    .filter {
                        it.mediaType.contains("html", ignoreCase = true) ||
                            it.href.endsWith(".xhtml", ignoreCase = true) ||
                            it.href.endsWith(".html", ignoreCase = true)
                    }
                    .map { EpubArchiveReader.resolveRelative(opfPath, it.href) }
            }

        return OpfPackageData(
            opfPath = opfPath,
            title = title,
            author = author,
            description = description,
            language = language,
            seriesName = seriesName,
            seriesIndex = seriesIndex,
            subjects = subjects.distinct(),
            coverHref = coverItem?.href?.let { EpubArchiveReader.resolveRelative(opfPath, it) },
            ncxPath = ncxItem?.href?.let { EpubArchiveReader.resolveRelative(opfPath, it) },
            navPath = navItem?.href?.let { EpubArchiveReader.resolveRelative(opfPath, it) },
            spineHrefs = spineHrefs
        )
    }

    fun parseNcxToc(ncxPath: String, ncxXml: String): Map<String, TocEntry> {
        val result = LinkedHashMap<String, TocEntry>()
        runCatching {
            val parser = SafeXmlParserFactory.newPullParser()
            parser.setInput(StringReader(SafeXmlParserFactory.sanitizeXml(ncxXml)))
            var event = parser.eventType
            var depth = -1
            var inNavLabel = false
            var inText = false
            val labelBuilder = StringBuilder()
            var currentLabel = ""
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name.substringAfter(':').lowercase()) {
                            "navpoint" -> {
                                depth++
                                currentLabel = ""
                            }
                            "navlabel" -> inNavLabel = true
                            "text" -> if (inNavLabel) {
                                inText = true
                                labelBuilder.setLength(0)
                            }
                            "content" -> {
                                val src = parser.getAttributeValue(null, "src").orEmpty()
                                if (src.isNotBlank() && currentLabel.isNotBlank()) {
                                    val resolved = EpubArchiveReader.resolveRelative(ncxPath, src)
                                    val entry = TocEntry(currentLabel, resolved, depth.coerceAtLeast(0))
                                    result.putIfAbsent(resolved, entry)
                                    result.putIfAbsent(resolved.lowercase(), entry)
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                        if (inText) {
                            parser.text?.let { labelBuilder.append(it) }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name.substringAfter(':').lowercase()) {
                            "navpoint" -> depth--
                            "navlabel" -> inNavLabel = false
                            "text" -> {
                                if (inText) {
                                    val built = labelBuilder.toString().trim()
                                    if (built.isNotEmpty()) currentLabel = built
                                    labelBuilder.setLength(0)
                                    inText = false
                                }
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to parse NCX '$ncxPath': ${err.message}")
        }
        return result
    }
}
