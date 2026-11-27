package dev.websign.sillbeam

import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXParseException
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.READ
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** Transport safety only. Layout, nodes and edges are supplied entirely by Core. */
object GraphSvg {
    const val MAX_BYTES = 16 * 1024 * 1024
    fun checkExit(exit: Int) {
        require(exit != 3) { "Core graph usage or module selection failed (3)" }
        require(exit != 4) { "Core graph renderer or output failed (4)" }
        require(exit in 0..2) { "Unexpected graph exit code $exit" }
    }
    fun validate(svg: String) {
        require(svg.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "Invalid SVG document" }
        val body = svg.replaceFirst(Regex("^\\s*<\\?xml\\s+[^?]*\\?>"), "")
        require(!Regex("<!DOCTYPE|<!ENTITY|<\\?|<\\s*(?:script|foreignObject|iframe|object|embed|image|audio|video)\\b|\\bon\\w+\\s*=|@import|(?:href|src)\\s*=\\s*[\"'](?!#)|url\\s*\\(\\s*(?![\"']?#)|javascript:|data:", RegexOption.IGNORE_CASE).containsMatchIn(body)) { "SVG contains active or external content" }
        try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true; isXIncludeAware = false; isExpandEntityReferences = false
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
            }
            val builder = factory.newDocumentBuilder().apply {
                setEntityResolver { _, _ -> throw IllegalArgumentException("External SVG entity") }
                setErrorHandler(object : DefaultHandler() {
                    override fun error(e: SAXParseException) { throw e }
                    override fun fatalError(e: SAXParseException) { throw e }
                })
            }
            val document = builder.parse(InputSource(StringReader(svg)))
            val root = document.documentElement
            require(root.localName == "svg" && root.namespaceURI == "http://www.w3.org/2000/svg")
            val forbidden = setOf("script", "foreignobject", "iframe", "object", "embed", "image", "audio", "video", "animate", "animatetransform", "set")
            // Bound native raster allocation before invoking the IDE renderer.
            fun dimension(name: String): Double {
                val raw = root.getAttribute(name)
                // Core supplies explicit dimensions. Missing/relative sizes can instead
                // inherit an unbounded viewBox in the native SVG renderer.
                val match = Regex("([+0-9.eE-]+)(px|pt|pc|in|cm|mm)?").matchEntire(raw) ?: error("Invalid SVG dimensions")
                val value = match.groupValues[1].toDouble()
                return value * when (match.groupValues[2]) { "pt" -> 96.0 / 72; "pc" -> 16.0; "in" -> 96.0; "cm" -> 96.0 / 2.54; "mm" -> 96.0 / 25.4; else -> 1.0 }
            }
            val width = dimension("width"); val height = dimension("height")
            require(width.isFinite() && height.isFinite() && width > 0 && height > 0 && width <= 16384 && height <= 16384 && width * height <= 16_000_000)
            fun inspect(element: Element, depth: Int = 0) {
                require(depth < 256)
                require(element.namespaceURI == "http://www.w3.org/2000/svg" && element.localName.lowercase() !in forbidden)
                for (i in 0 until element.attributes.length) {
                    val attr = element.attributes.item(i)
                    val name = (attr.localName ?: attr.nodeName).lowercase()
                    require(!name.startsWith("on"))
                    if (name == "href" || name == "src") require(attr.nodeValue.startsWith("#"))
                    if (name == "base") error("External SVG base")
                    require(!Regex("javascript:|data:|@import|url\\s*\\(\\s*(?![\"']?#)", RegexOption.IGNORE_CASE).containsMatchIn(attr.nodeValue))
                    if (name == "style") {
                        require('\\' !in attr.nodeValue && "/*" !in attr.nodeValue)
                        require(!Regex("\\b(?:width|height)\\s*:", RegexOption.IGNORE_CASE).containsMatchIn(attr.nodeValue))
                    }
                }
                if (element.localName == "style") {
                    require('\\' !in element.textContent && "/*" !in element.textContent)
                    require(!Regex("\\b(?:width|height)\\s*:", RegexOption.IGNORE_CASE).containsMatchIn(element.textContent))
                    require(!Regex("@import|javascript:|data:|url\\s*\\(\\s*(?![\"']?#)", RegexOption.IGNORE_CASE).containsMatchIn(element.textContent))
                }
                for (i in 0 until element.childNodes.length) {
                    val node = element.childNodes.item(i)
                    require(node.nodeType != org.w3c.dom.Node.PROCESSING_INSTRUCTION_NODE)
                    if (node is Element) inspect(node, depth + 1)
                }
            }
            inspect(root)
        } catch (_: Exception) { throw IllegalArgumentException("Invalid SVG document") }
    }
    fun readOutput(directory: Path, file: Path): String {
        require(directory.toRealPath() == directory && Files.isRegularFile(file, NOFOLLOW_LINKS) && !Files.isSymbolicLink(file) && file.toRealPath().startsWith(directory)) { "Unsafe graph output" }
        val bytes = ByteArrayOutputStream()
        Files.newByteChannel(file, setOf<java.nio.file.OpenOption>(READ, NOFOLLOW_LINKS)).use { channel ->
            val buffer = ByteBuffer.allocate(8192)
            while (channel.read(buffer) >= 0) {
                require(bytes.size() + buffer.position() <= MAX_BYTES) { "Invalid SVG document" }
                bytes.write(buffer.array(), 0, buffer.position()); buffer.clear()
            }
        }
        return bytes.toString(Charsets.UTF_8).also(::validate)
    }
    fun removeDirectory(directory: Path) {
        if (Files.exists(directory, NOFOLLOW_LINKS)) Files.walk(directory).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
    }
}
