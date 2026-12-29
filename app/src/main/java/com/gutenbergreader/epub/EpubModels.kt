package com.gutenbergreader.epub

import java.io.IOException

class InvalidEpubException(message: String, cause: Throwable? = null) : IOException(message, cause)

data class EpubMetadata(
    val title: String?,
    val authors: List<String>,
    val language: String?,
    /** Zip path of the cover image, if the book declares or contains one. */
    val coverPath: String?,
)

data class ManifestItem(
    val id: String,
    /** Zip entry path, resolved against the OPF location. */
    val path: String,
    val mediaType: String,
    val properties: Set<String>,
)

data class SpineItem(
    val index: Int,
    val path: String,
    val mediaType: String,
    /** Uncompressed size, used to weight chapters when computing overall progress. */
    val size: Long,
)

data class TocEntry(
    val title: String,
    /** Zip path of the target document, or null for a heading without a link. */
    val path: String?,
    val fragment: String?,
    val depth: Int,
)
