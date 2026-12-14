package io.github.dangtuyencanh.readingbooks.security

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Provides XXE-hardened XML parsers with DOCTYPE and external entities disabled.
 *
 * Important: Android's XmlPullParserFactory caches features in a map and applies them only when
 * newPullParser() is invoked, causing KXmlParser to throw XmlPullParserException for SAX/Xerces
 * feature URIs. Features must therefore be applied directly on the created parser instance, and
 * DOCTYPE/ENTITY declarations are stripped from input XML before parsing.
 */
object SafeXmlParserFactory {

    private val DOCTYPE_REGEX = Regex(
        pattern = """<!DOCTYPE\s+[^>\[]*(?:\[[\s\S]*?])?\s*>""",
        option = RegexOption.IGNORE_CASE
    )
    private val ENTITY_REGEX = Regex(
        pattern = """<!ENTITY\s+[^>]*>""",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Strips DOCTYPE and ENTITY declarations to prevent XXE / Billion Laughs while keeping
     * real-world EPUB 2/3 XML documents (which often include an NCX/XHTML DOCTYPE header) parseable.
     */
    fun sanitizeXml(xml: String): String {
        if (xml.isEmpty()) return xml
        var cleaned = xml.removePrefix("\uFEFF")
        if (cleaned.contains("<!DOCTYPE", ignoreCase = true)) {
            cleaned = DOCTYPE_REGEX.replace(cleaned, "")
        }
        if (cleaned.contains("<!ENTITY", ignoreCase = true)) {
            cleaned = ENTITY_REGEX.replace(cleaned, "")
        }
        return cleaned
    }

    fun newPullParser(): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
        }
        return factory.newPullParser().apply {
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            runCatching { setFeature(XmlPullParser.FEATURE_VALIDATION, false) }
        }
    }

    fun newDocumentBuilderFactory(): DocumentBuilderFactory {
        return DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
            isXIncludeAware = false
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
    }
}
