package com.minlauncher.app.reader

import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

sealed interface EpubBlock {
    val text: String

    data class Heading(override val text: String) : EpubBlock
    data class Paragraph(override val text: String) : EpubBlock
}

data class EpubChapterRef(
    val href: String,
    val title: String
)

data class EpubBookIndex(
    val title: String,
    val chapters: List<EpubChapterRef>
)

data class EpubChapter(
    val title: String,
    val blocks: List<EpubBlock>
)

data class EpubBook(
    val title: String,
    val chapters: List<EpubChapter>
)

/**
 * Pure Kotlin offline EPUB parser with lazy single-chapter loading, zip-slip/zip-bomb bounds,
 * and zero script/WebView execution.
 */
object EpubParser {

    private const val MAX_ENTRY_BYTES = 5 * 1024 * 1024
    private const val MAX_TOTAL_INDEX_BYTES = 8 * 1024 * 1024
    private const val MAX_ENTRIES = 2000

    private val INDEX_EXTENSIONS = setOf("xml", "opf", "ncx")
    private val SKIP_SUBTREE_TAGS = setOf("head", "script", "style", "svg", "noscript")
    private val HEADING_TAGS = setOf("h1", "h2", "h3", "h4")
    private val BLOCK_TAGS = setOf("p", "li", "blockquote", "div", "section", "article", "tr", "pre")

    /**
     * Parses only container/OPF/NCX metadata so opening large EPUBs uses minimal RAM.
     */
    fun parseIndex(inputStream: InputStream, fallbackTitle: String): EpubBookIndex {
        val metaEntries = readEntriesMatching(inputStream, MAX_TOTAL_INDEX_BYTES) { name ->
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            ext in INDEX_EXTENSIONS
        }

        val containerBytes = metaEntries["meta-inf/container.xml"]
        val opfPath = containerBytes?.let(::parseContainerOpfPath)
            ?: metaEntries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
            ?: throw IllegalArgumentException("Invalid EPUB: missing OPF package")

        val opfBytes = metaEntries[opfPath.lowercase(Locale.US)]
            ?: throw IllegalArgumentException("Invalid EPUB: OPF file not found")

        val opfDir = opfPath.substringBeforeLast('/', "")
        val opf = parseOpf(opfBytes, opfDir)
        val ncxTitles = opf.ncxHref?.let { ncxPath ->
            metaEntries[ncxPath.lowercase(Locale.US)]?.let { ncxBytes ->
                parseNcxTitles(ncxBytes, ncxPath.substringBeforeLast('/', ""))
            }
        }.orEmpty()

        val chapterRefs = opf.spineHrefs.mapIndexed { idx, href ->
            val title = ncxTitles[href.lowercase(Locale.US)] ?: "Chapter ${idx + 1}"
            EpubChapterRef(href = href, title = title)
        }

        if (chapterRefs.isEmpty()) {
            throw IllegalArgumentException("No readable chapters found in this EPUB")
        }

        return EpubBookIndex(
            title = opf.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
            chapters = chapterRefs
        )
    }

    /**
     * Decompresses and parses only a single chapter from the EPUB stream.
     */
    fun parseChapter(inputStream: InputStream, chapterRef: EpubChapterRef): EpubChapter {
        val targetLower = chapterRef.href.lowercase(Locale.US)
        val matched = readEntriesMatching(inputStream, MAX_ENTRY_BYTES) { name ->
            name.lowercase(Locale.US) == targetLower
        }
        val rawBytes = matched[targetLower]
            ?: return EpubChapter(
                title = chapterRef.title,
                blocks = listOf(EpubBlock.Paragraph("Chapter content not found in EPUB."))
            )

        val html = rawBytes.toString(StandardCharsets.UTF_8)
        val (extractedTitle, blocks) = extractBlocksFromHtml(html)
        val resolvedTitle = extractedTitle?.takeIf { it.isNotBlank() }
            ?: blocks.firstOrNull { it is EpubBlock.Heading }?.text
            ?: chapterRef.title

        return EpubChapter(
            title = resolvedTitle,
            blocks = if (blocks.isNotEmpty()) blocks else listOf(EpubBlock.Paragraph(" "))
        )
    }

    /**
     * Full-book parse helper (convenient for tests or small in-memory EPUBs).
     */
    fun parse(inputStream: InputStream, fallbackTitle: String): EpubBook {
        val textExts = setOf("xml", "opf", "ncx", "xhtml", "html", "htm")
        val entries = readEntriesMatching(inputStream, 40 * 1024 * 1024) { name ->
            name.substringAfterLast('.', "").lowercase(Locale.US) in textExts
        }

        val containerBytes = entries["meta-inf/container.xml"]
        val opfPath = containerBytes?.let(::parseContainerOpfPath)
            ?: entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
            ?: throw IllegalArgumentException("Invalid EPUB: missing OPF package")

        val opfBytes = entries[opfPath.lowercase(Locale.US)]
            ?: throw IllegalArgumentException("Invalid EPUB: OPF file not found")

        val opfDir = opfPath.substringBeforeLast('/', "")
        val opf = parseOpf(opfBytes, opfDir)

        val chapters = mutableListOf<EpubChapter>()
        for (href in opf.spineHrefs) {
            val rawBytes = entries[href.lowercase(Locale.US)] ?: continue
            val html = rawBytes.toString(StandardCharsets.UTF_8)
            val (extractedTitle, blocks) = extractBlocksFromHtml(html)
            if (blocks.isNotEmpty()) {
                val chapterTitle = extractedTitle?.takeIf { it.isNotBlank() }
                    ?: blocks.firstOrNull { it is EpubBlock.Heading }?.text
                    ?: "Chapter ${chapters.size + 1}"
                chapters.add(EpubChapter(title = chapterTitle, blocks = blocks))
            }
        }

        if (chapters.isEmpty()) {
            chapters.add(
                EpubChapter(
                    title = opf.title ?: fallbackTitle,
                    blocks = listOf(EpubBlock.Paragraph("No readable text content found in this EPUB."))
                )
            )
        }

        return EpubBook(
            title = opf.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
            chapters = chapters
        )
    }

    private fun readEntriesMatching(
        inputStream: InputStream,
        maxTotalBytes: Int,
        predicate: (String) -> Boolean
    ): Map<String, ByteArray> {
        val entries = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0
        var entryCount = 0

        ZipInputStream(inputStream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ENTRIES) break
                if (entry.isDirectory) continue

                val normalizedName = normalizeZipPath(entry.name) ?: continue
                if (!predicate(normalizedName)) continue

                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var entryBytes = 0
                while (true) {
                    val read = zis.read(buffer)
                    if (read <= 0) break
                    entryBytes += read
                    totalBytes += read
                    if (entryBytes > MAX_ENTRY_BYTES || totalBytes > maxTotalBytes) {
                        throw IllegalArgumentException("EPUB exceeds safe size limits")
                    }
                    out.write(buffer, 0, read)
                }
                entries[normalizedName.lowercase(Locale.US)] = out.toByteArray()
            }
        }
        return entries
    }

    internal fun normalizeZipPath(rawName: String): String? {
        val cleaned = rawName.replace('\\', '/').trimStart('/')
        if (cleaned.isEmpty()) return null
        val segments = cleaned.split('/')
        if (segments.any { it == ".." || it.isEmpty() }) return null
        return segments.joinToString("/")
    }

    private fun parseContainerOpfPath(bytes: ByteArray): String? {
        val doc = parseSafeXmlDocument(bytes)
        val rootfiles = doc.getElementsByTagName("rootfile")
        for (i in 0 until rootfiles.length) {
            val elem = rootfiles.item(i) as? Element ?: continue
            val fullPath = elem.getAttribute("full-path")
            if (!fullPath.isNullOrBlank()) {
                return normalizeZipPath(fullPath)
            }
        }
        return null
    }

    private data class OpfPackage(
        val title: String?,
        val spineHrefs: List<String>,
        val ncxHref: String?
    )

    private fun parseOpf(bytes: ByteArray, opfDir: String): OpfPackage {
        val doc = parseSafeXmlDocument(bytes)
        var title: String? = null
        val manifest = HashMap<String, String>()
        val allManifestItems = HashMap<String, String>()
        val spineIds = mutableListOf<String>()
        var tocId: String? = null

        val allElements = doc.getElementsByTagName("*")
        for (i in 0 until allElements.length) {
            val elem = allElements.item(i) as? Element ?: continue
            val tag = (elem.localName ?: elem.tagName).substringAfter(':').lowercase(Locale.US)
            when (tag) {
                "title" -> {
                    if (title == null) {
                        val candidate = elem.textContent?.trim()
                        if (!candidate.isNullOrEmpty()) title = candidate
                    }
                }
                "item" -> {
                    val id = elem.getAttribute("id")
                    val href = elem.getAttribute("href")
                    val mediaType = elem.getAttribute("media-type").orEmpty()
                    if (!id.isNullOrBlank() && !href.isNullOrBlank()) {
                        resolveRelativePath(opfDir, href)?.let { resolved ->
                            allManifestItems[id] = resolved
                            if (mediaType.contains("html", ignoreCase = true) ||
                                href.endsWith(".xhtml", ignoreCase = true) ||
                                href.endsWith(".html", ignoreCase = true) ||
                                href.endsWith(".htm", ignoreCase = true)
                            ) {
                                manifest[id] = resolved
                            }
                        }
                    }
                }
                "spine" -> {
                    tocId = elem.getAttribute("toc")?.takeIf { it.isNotBlank() }
                }
                "itemref" -> {
                    val idref = elem.getAttribute("idref")
                    val linear = elem.getAttribute("linear")
                    if (!idref.isNullOrBlank() && linear != "no") {
                        spineIds.add(idref)
                    }
                }
            }
        }

        val spineHrefs = spineIds.mapNotNull { manifest[it] }
        val ncxHref = tocId?.let { allManifestItems[it] }
            ?: allManifestItems.values.firstOrNull { it.endsWith(".ncx", ignoreCase = true) }
        return OpfPackage(title = title, spineHrefs = spineHrefs, ncxHref = ncxHref)
    }

    private fun parseNcxTitles(bytes: ByteArray, ncxDir: String): Map<String, String> {
        val doc = runCatching { parseSafeXmlDocument(bytes) }.getOrNull() ?: return emptyMap()
        val titles = HashMap<String, String>()
        val navPoints = doc.getElementsByTagName("*")
        for (i in 0 until navPoints.length) {
            val elem = navPoints.item(i) as? Element ?: continue
            val tag = (elem.localName ?: elem.tagName).substringAfter(':').lowercase(Locale.US)
            if (tag != "navpoint") continue

            var labelText: String? = null
            var srcHref: String? = null
            val children = elem.childNodes
            for (c in 0 until children.length) {
                val child = children.item(c) as? Element ?: continue
                val childTag = (child.localName ?: child.tagName).substringAfter(':').lowercase(Locale.US)
                if (childTag == "navlabel") {
                    labelText = child.textContent?.trim()?.takeIf { it.isNotEmpty() }
                } else if (childTag == "content") {
                    srcHref = child.getAttribute("src")?.takeIf { it.isNotBlank() }
                }
            }
            if (labelText != null && srcHref != null) {
                val resolved = resolveRelativePath(ncxDir, srcHref)?.lowercase(Locale.US) ?: continue
                titles.putIfAbsent(resolved, labelText)
            }
        }
        return titles
    }

    private fun resolveRelativePath(baseDir: String, rawHref: String): String? {
        val withoutFragment = rawHref.substringBefore('#').substringBefore('?')
        val decoded = runCatching { URLDecoder.decode(withoutFragment, "UTF-8") }.getOrDefault(withoutFragment)
        val combined = if (baseDir.isEmpty()) decoded else "$baseDir/$decoded"
        val stack = ArrayDeque<String>()
        for (part in combined.replace('\\', '/').split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast() else return null
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/").takeIf { it.isNotEmpty() }
    }

    private fun parseSafeXmlDocument(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
            isExpandEntityReferences = false
            runCatching { isXIncludeAware = false }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    /**
     * Single-pass HTML/XHTML block extractor that avoids intermediate full-chapter regex string copies.
     */
    internal fun extractBlocksFromHtml(rawHtml: String): Pair<String?, List<EpubBlock>> {
        val blocks = mutableListOf<EpubBlock>()
        val buffer = StringBuilder()
        var docTitle: String? = null
        var currentHeading = false
        var skipDepth = 0
        var inTitle = false
        var pos = 0
        val n = rawHtml.length

        fun flushBuffer(asHeading: Boolean = currentHeading) {
            if (buffer.isEmpty()) return
            val text = collapseWhitespace(decodeHtmlEntities(buffer.toString()))
            buffer.clear()
            if (text.isNotEmpty()) {
                blocks.add(if (asHeading) EpubBlock.Heading(text) else EpubBlock.Paragraph(text))
            }
        }

        while (pos < n) {
            val lt = rawHtml.indexOf('<', pos)
            if (lt < 0) {
                if (skipDepth == 0) {
                    buffer.append(rawHtml, pos, n)
                }
                break
            }

            if (lt > pos) {
                if (inTitle && docTitle == null) {
                    buffer.append(rawHtml, pos, lt)
                } else if (skipDepth == 0) {
                    buffer.append(rawHtml, pos, lt)
                }
            }

            if (rawHtml.startsWith("<!--", lt)) {
                val endComment = rawHtml.indexOf("-->", lt + 4)
                pos = if (endComment >= 0) endComment + 3 else n
                continue
            }

            val gt = rawHtml.indexOf('>', lt + 1)
            if (gt < 0) break

            val tagBody = rawHtml.substring(lt + 1, gt).trim()
            pos = gt + 1
            if (tagBody.isEmpty() || tagBody.startsWith("!") || tagBody.startsWith("?")) continue

            val isClosing = tagBody.startsWith("/")
            val isSelfClosing = tagBody.endsWith("/")
            val nameStart = if (isClosing) 1 else 0
            var nameEnd = nameStart
            while (nameEnd < tagBody.length && tagBody[nameEnd].isLetterOrDigit()) {
                nameEnd++
            }
            if (nameEnd == nameStart) continue
            val tagName = tagBody.substring(nameStart, nameEnd).lowercase(Locale.US)

            if (tagName == "title") {
                if (!isClosing && !isSelfClosing) {
                    inTitle = true
                    buffer.clear()
                } else if (isClosing && inTitle) {
                    inTitle = false
                    if (docTitle == null) {
                        docTitle = collapseWhitespace(decodeHtmlEntities(buffer.toString()))
                            .takeIf { it.isNotBlank() }
                    }
                    buffer.clear()
                }
                continue
            }

            if (tagName in SKIP_SUBTREE_TAGS) {
                if (!isClosing && !isSelfClosing) {
                    skipDepth++
                } else if (isClosing && skipDepth > 0) {
                    skipDepth--
                }
                continue
            }

            if (skipDepth > 0) continue

            when {
                tagName == "br" -> buffer.append('\n')
                tagName in HEADING_TAGS -> {
                    if (!isClosing) {
                        flushBuffer(asHeading = false)
                        currentHeading = true
                    } else {
                        flushBuffer(asHeading = true)
                        currentHeading = false
                    }
                }
                tagName in BLOCK_TAGS -> flushBuffer(asHeading = currentHeading)
            }
        }

        if (skipDepth == 0) {
            flushBuffer(asHeading = currentHeading)
        }

        return docTitle to blocks
    }

    private fun collapseWhitespace(text: String): String {
        return text.lines()
            .map { it.replace(Regex("[\\t\\x0B\\f\\r ]+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    internal fun decodeHtmlEntities(input: String): String {
        if ('&' !in input) return input
        return Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);").replace(input) { match ->
            val entity = match.groupValues[1]
            when {
                entity.startsWith("#x", ignoreCase = true) -> {
                    val code = entity.substring(2).toIntOrNull(16)
                    if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
                }
                entity.startsWith("#") -> {
                    val code = entity.substring(1).toIntOrNull()
                    if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
                }
                else -> NAMED_ENTITIES[entity] ?: match.value
            }
        }
    }

    private val NAMED_ENTITIES = mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to " ",
        "mdash" to "—",
        "ndash" to "–",
        "hellip" to "…",
        "lsquo" to "‘",
        "rsquo" to "’",
        "ldquo" to "“",
        "rdquo" to "”",
        "copy" to "©",
        "reg" to "®",
        "trade" to "™"
    )
}
