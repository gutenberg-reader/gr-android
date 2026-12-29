package com.gutenbergreader.data

import kotlinx.serialization.Serializable

@Serializable
data class Book(
    val id: String,
    val title: String,
    val author: String? = null,
    /** File name inside the library's books directory. */
    val fileName: String,
    /** File name inside the library's covers directory. */
    val coverFileName: String? = null,
    /** Set for books downloaded from Project Gutenberg. */
    val gutenbergId: Int? = null,
    val addedAt: Long,
    val lastOpenedAt: Long? = null,
    val position: ReadingPosition? = null,
    /** Whole-book progress in 0..1. */
    val progress: Float = 0f,
    /** Marked as a favourite by the user. Defaults to false so older library files still load. */
    val favorite: Boolean = false,
)

@Serializable
data class ReadingPosition(
    val chapterIndex: Int,
    /** Scroll position within the chapter, 0..1. */
    val chapterFraction: Float,
)
