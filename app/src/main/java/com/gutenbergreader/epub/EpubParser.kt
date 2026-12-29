package com.gutenbergreader.epub

import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * Reads EPUB 2 and EPUB 3 packages: container.xml → OPF (metadata, manifest, spine) →
 * table of contents from the EPUB 3 nav document, falling back to the EPUB 2 NCX.
 */
object EpubParser {

    private const val CONTAINER_PATH = "META-INF/container.xml"

    /** Opens [file] for reading. The caller owns the returned book and must close it. */
    fun open(file: File): EpubBook {
        val zip = try {
            ZipFile(file)
        } catch (e: ZipException) {
            throw InvalidEpubException("Not an EPUB file (not a zip archive)", e)
        }
        try {
            return read(zip)
        } catch (e: Throwable) {
            zip.close()
            throw when (e) {
                is InvalidEpubException -> e
                else -> InvalidEpubException("Could not read EPUB: ${e.message}", e)
            }
        }
    }

    /** Metadata only, closing the file afterwards. Throws [InvalidEpubException]. */
    fun readMetadata(file: File): EpubMetadata = open(file).use { it.metadata }

    private fun read(zip: ZipFile): EpubBook {
        val entries = ZipEntries(zip)
        val opfPath = entries.open(CONTAINER_PATH)?.use(::parseContainer)
            ?: entries.firstNameEndingWith(".opf")
            ?: throw InvalidEpubException("Missing META-INF/container.xml and no package document found")
        val opf = entries.open(opfPath)?.use { parseOpf(it, opfPath) }
            ?: throw InvalidEpubException("Package document $opfPath is missing")

        val spine = opf.spineIds.mapNotNull { opf.manifest[it] }
            .filter { entries.exists(it.path) }
            .mapIndexed { index, item -> SpineItem(index, entries.actualName(item.path) ?: item.path, item.mediaType, entries.size(item.path)) }
        if (spine.isEmpty()) throw InvalidEpubException("The book has no readable content")

        val navItem = opf.manifest.values.firstOrNull { "nav" in it.properties }
        val ncxItem = opf.ncxId?.let { opf.manifest[it] }
            ?: opf.manifest.values.firstOrNull { it.mediaType == "application/x-dtbncx+xml" }

        var toc = navItem?.let { item -> entries.open(item.path)?.use { runCatching { parseNav(it, item.path) }.getOrNull() } }.orEmpty()
        if (toc.isEmpty()) {
            toc = ncxItem?.let { item -> entries.open(item.path)?.use { runCatching { parseNcx(it, item.path) }.getOrNull() } }.orEmpty()
        }
        toc = toc.map { entry -> entry.copy(path = entry.path?.let { entries.actualName(it) ?: it }) }

        val metadata = EpubMetadata(
            title = opf.title,
            authors = opf.creators,
            language = opf.language,
            coverPath = findCover(opf)?.takeIf { entries.exists(it) }?.let { entries.actualName(it) },
        )
        return EpubBook(zip, entries, metadata, spine, toc, opf.manifest.values.toList())
    }

    private fun findCover(opf: OpfDocument): String? {
        val items = opf.manifest.values
        items.firstOrNull { "cover-image" in it.properties }?.let { return it.path }
        opf.coverMetaId?.let { id ->
            opf.manifest[id]?.takeIf { it.mediaType.startsWith("image/") }?.let { return it.path }
            items.firstOrNull { it.path.endsWith(id) && it.mediaType.startsWith("image/") }?.let { return it.path }
        }
        return items.firstOrNull {
            it.mediaType.startsWith("image/") &&
                (it.id.contains("cover", ignoreCase = true) || it.path.substringAfterLast('/').contains("cover", ignoreCase = true))
        }?.path
    }

    // --- container.xml ---------------------------------------------------------------

    internal fun parseContainer(input: InputStream): String? {
        val parser = Xml.parser(input)
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.localName == "rootfile") {
                val path = parser.attr("full-path")
                val type = parser.attr("media-type")
                if (!path.isNullOrBlank() && (type == null || type == "application/oebps-package+xml")) {
                    return EpubPaths.normalize(EpubPaths.percentDecode(path))
                }
            }
        }
        return null
    }

    // --- OPF -------------------------------------------------------------------------

    internal data class OpfDocument(
        val title: String?,
        val creators: List<String>,
        val language: String?,
        val manifest: Map<String, ManifestItem>,
        val spineIds: List<String>,
        val ncxId: String?,
        val coverMetaId: String?,
    )

    internal fun parseOpf(input: InputStream, opfPath: String): OpfDocument {
        val baseDir = EpubPaths.directoryOf(opfPath)
        val parser = Xml.parser(input)
        var inMetadata = false
        var title: String? = null
        val creators = mutableListOf<String>()
        var language: String? = null
        var coverMetaId: String? = null
        val manifest = LinkedHashMap<String, ManifestItem>()
        val spine = mutableListOf<String>()
        var ncxId: String? = null

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.localName) {
                    "metadata" -> inMetadata = true
                    "title" -> if (inMetadata) {
                        val text = parser.readText().collapseWhitespace()
                        if (title == null && text.isNotEmpty()) title = text
                    }
                    "creator" -> if (inMetadata) {
                        val text = parser.readText().collapseWhitespace()
                        if (text.isNotEmpty()) creators += text
                    }
                    "language" -> if (inMetadata) {
                        if (language == null) language = parser.readText().trim().ifEmpty { null }
                    }
                    "meta" -> if (parser.attr("name") == "cover") coverMetaId = parser.attr("content")
                    "item" -> {
                        val id = parser.attr("id")
                        val href = parser.attr("href")
                        if (id != null && href != null) {
                            manifest[id] = ManifestItem(
                                id = id,
                                path = EpubPaths.resolve(baseDir, href),
                                mediaType = parser.attr("media-type").orEmpty(),
                                properties = parser.attr("properties").orEmpty().split(' ').filter { it.isNotBlank() }.toSet(),
                            )
                        }
                    }
                    "spine" -> ncxId = parser.attr("toc")
                    "itemref" -> parser.attr("idref")?.let { spine += it }
                }
                XmlPullParser.END_TAG -> if (parser.localName == "metadata") inMetadata = false
            }
        }
        return OpfDocument(title, creators, language, manifest, spine, ncxId, coverMetaId)
    }

    // --- EPUB 3 navigation document --------------------------------------------------

    internal fun parseNav(input: InputStream, navPath: String): List<TocEntry> {
        val baseDir = EpubPaths.directoryOf(navPath)
        val parser = Xml.parser(input)
        val entries = mutableListOf<TocEntry>()
        var tocNavDepth = -1      // element depth of <nav epub:type="toc">, -1 when outside it
        var listDepth = 0         // nesting of <ol> inside the toc nav
        var labelTag: String? = null
        var labelDepth = -1
        var labelHref: String? = null
        val label = StringBuilder()

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    val name = parser.localName
                    if (tocNavDepth < 0) {
                        if (name == "nav" && parser.attr("type").orEmpty().split(' ').contains("toc")) {
                            tocNavDepth = parser.depth
                        }
                        continue
                    }
                    when {
                        name == "ol" -> listDepth++
                        labelTag == null && (name == "a" || name == "span") -> {
                            labelTag = name
                            labelDepth = parser.depth
                            labelHref = if (name == "a") parser.attr("href") else null
                            label.clear()
                        }
                    }
                }
                XmlPullParser.TEXT -> if (labelTag != null) label.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (tocNavDepth < 0) continue
                    val name = parser.localName
                    when {
                        name == labelTag && parser.depth == labelDepth -> {
                            val title = label.toString().collapseWhitespace()
                            val href = labelHref
                            if (title.isNotEmpty() || href != null) {
                                entries += TocEntry(
                                    title = title.ifEmpty { "Untitled" },
                                    path = href?.let { EpubPaths.resolve(baseDir, it) },
                                    fragment = href?.let(EpubPaths::fragmentOf),
                                    depth = (listDepth - 1).coerceAtLeast(0),
                                )
                            }
                            labelTag = null
                        }
                        name == "ol" -> listDepth--
                        name == "nav" && parser.depth == tocNavDepth -> return entries
                    }
                }
            }
        }
        return entries
    }

    // --- EPUB 2 NCX ------------------------------------------------------------------

    internal fun parseNcx(input: InputStream, ncxPath: String): List<TocEntry> {
        val baseDir = EpubPaths.directoryOf(ncxPath)
        val parser = Xml.parser(input)
        val entries = mutableListOf<TocEntry>()
        var inNavMap = false
        var navPointDepth = 0
        var inLabel = false
        var pendingTitle = ""

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.localName) {
                    "navMap" -> inNavMap = true
                    "navPoint" -> if (inNavMap) {
                        navPointDepth++
                        pendingTitle = ""
                    }
                    "navLabel" -> if (inNavMap) inLabel = true
                    "text" -> if (inLabel) pendingTitle = parser.readText().collapseWhitespace()
                    "content" -> if (inNavMap && navPointDepth > 0) {
                        val src = parser.attr("src")
                        entries += TocEntry(
                            title = pendingTitle.ifEmpty { "Untitled" },
                            path = src?.let { EpubPaths.resolve(baseDir, it) },
                            fragment = src?.let(EpubPaths::fragmentOf),
                            depth = navPointDepth - 1,
                        )
                    }
                }
                XmlPullParser.END_TAG -> when (parser.localName) {
                    "navMap" -> inNavMap = false
                    "navPoint" -> if (inNavMap) navPointDepth--
                    "navLabel" -> inLabel = false
                }
            }
        }
        return entries
    }
}

/** Zip lookup that tolerates case differences between hrefs and entry names. */
internal class ZipEntries(private val zip: ZipFile) {
    private val byLowerCase: Map<String, String> =
        zip.entries().asSequence().filter { !it.isDirectory }.associate { it.name.lowercase() to it.name }

    fun actualName(path: String): String? =
        if (zip.getEntry(path) != null) path else byLowerCase[path.lowercase()]

    fun exists(path: String): Boolean = actualName(path) != null

    fun size(path: String): Long = actualName(path)?.let { zip.getEntry(it)?.size }?.takeIf { it > 0 } ?: 1L

    fun open(path: String): InputStream? = actualName(path)?.let { name -> zip.getInputStream(zip.getEntry(name)) }

    fun firstNameEndingWith(suffix: String): String? = byLowerCase.entries.firstOrNull { it.key.endsWith(suffix) }?.value
}
