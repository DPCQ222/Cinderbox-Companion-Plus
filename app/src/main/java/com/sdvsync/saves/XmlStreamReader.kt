package com.sdvsync.saves

import java.io.InputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * Lightweight streaming XML reader built on standard SAXParserFactory,
 * which is natively available on both Android and pure JVM unit tests.
 * Accumulates character chunks cleanly across entity/buffer boundaries.
 */
internal object XmlStreamReader {

    fun parse(
        input: InputStream,
        onStartTag: (tagName: String) -> Unit,
        onText: (text: String) -> Unit,
        onEndTag: (tagName: String) -> Unit
    ) {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val parser = factory.newSAXParser()
        val textBuf = StringBuilder(64)

        val handler = object : DefaultHandler() {
            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                val tag = qName?.takeIf { it.isNotEmpty() } ?: localName.orEmpty()
                textBuf.setLength(0)
                onStartTag(tag)
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                textBuf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = qName?.takeIf { it.isNotEmpty() } ?: localName.orEmpty()
                if (textBuf.isNotEmpty()) {
                    val trimmed = textBuf.toString().trim()
                    textBuf.setLength(0)
                    if (trimmed.isNotEmpty()) {
                        onText(trimmed)
                    }
                }
                onEndTag(tag)
            }
        }
        parser.parse(input, handler)
    }
}
