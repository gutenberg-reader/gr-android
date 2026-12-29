package com.gutenbergreader.epub

import java.io.Closeable
import java.util.zip.ZipFile

/** An opened EPUB. Resource reads are thread-safe; call [close] when done. */
class EpubBook internal constructor(
    private val zip: ZipFile,
    private val entries: ZipEntries,
    val metadata: EpubMetadata,
    val spine: List<SpineItem>,
    toc: List<TocEntry>,
    manifest: List<ManifestItem>,
) : Closeable {

    /** The table of contents, or one entry per spine document when the book has none. */
    val toc: List<TocEntry> = toc.ifEmpty {
        spine.map { TocEntry("Section ${it.index + 1}", it.path, null, 0) }
    }

    private val spineIndexByPath: Map<String, Int> = spine.associate { it.path.lowercase() to it.index }
    private val mediaTypeByPath: Map<String, String> = manifest.associate { it.path.lowercase() to it.mediaType }

    /** Title shown for each spine document: its first TOC entry, else the previous one's. */
    val chapterTitles: List<String?> = run {
        val firstTitle = HashMap<Int, String>()
        for (entry in this.toc) {
            val index = entry.path?.let(::spineIndexOf) ?: -1
            if (index >= 0 && index !in firstTitle) firstTitle[index] = entry.title
        }
        var current: String? = null
        spine.map { item -> firstTitle[item.index]?.also { current = it } ?: current }
    }

    private val totalSize: Long = spine.sumOf { it.size }.coerceAtLeast(1)
    private val sizeBefore: LongArray = LongArray(spine.size).also { sizes ->
        var running = 0L
        for (item in spine) {
            sizes[item.index] = running
            running += item.size
        }
    }

    val title: String? get() = metadata.title

    fun spineIndexOf(path: String): Int = spineIndexByPath[path.lowercase()] ?: -1

    /** Media type declared in the manifest for [path], if any. */
    fun mediaTypeOf(path: String): String? = mediaTypeByPath[path.lowercase()]

    /** Whole-book progress in 0..1 for a position inside spine document [index]. */
    fun progressOf(index: Int, chapterFraction: Float): Float {
        if (index !in spine.indices) return 0f
        val position = sizeBefore[index] + spine[index].size * chapterFraction.coerceIn(0f, 1f)
        return (position / totalSize).toFloat().coerceIn(0f, 1f)
    }

    /** Raw bytes of a resource, or null when it does not exist. */
    fun read(path: String): ByteArray? = runCatching { entries.open(path)?.use { it.readBytes() } }.getOrNull()

    fun readCover(): ByteArray? = metadata.coverPath?.let(::read)

    override fun close() = zip.close()
}
