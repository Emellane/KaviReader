package com.kavita.android

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object LoginRoute : NavKey
@Serializable data object HomeRoute : NavKey
@Serializable data class LibraryRoute(val libraryId: Int, val libraryName: String) : NavKey
@Serializable data class CollectionDetailRoute(val collectionId: Int, val title: String) : NavKey
@Serializable data class ReadingListDetailRoute(val readingListId: Int, val title: String) : NavKey
@Serializable data class SeriesDetailRoute(val seriesId: Int) : NavKey
@Serializable data class ReaderRoute(
    val chapterId: Int,
    val seriesId: Int,
    val volumeId: Int,
    val format: Int
) : NavKey
@Serializable data object SettingsRoute : NavKey
