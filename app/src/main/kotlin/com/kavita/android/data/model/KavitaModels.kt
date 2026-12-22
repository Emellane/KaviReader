package com.kavita.android.data.model

import kotlinx.serialization.Serializable

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
    val apiKey: String = ""
)

@Serializable
data class TokenRequestDto(
    val token: String,
    val refreshToken: String
)

@Serializable
data class TokenResponseDto(
    val token: String = "",
    val refreshToken: String = ""
)

@Serializable
data class UserDto(
    val username: String = "",
    val email: String = "",
    val token: String = "",
    val refreshToken: String = "",
    val apiKey: String = "",
    val kavitaVersion: String = ""
)

@Serializable
data class LibraryDto(
    val id: Int = 0,
    val name: String = "",
    val type: Int = 0,
    val coverImage: String? = null
)

@Serializable
data class SeriesDto(
    val id: Int = 0,
    val name: String = "",
    val originalName: String? = null,
    val localizedName: String? = null,
    val sortName: String? = null,
    val pages: Int = 0,
    val pagesRead: Int = 0,
    val format: Int = 0, // 0=Image, 1=Archive, 2=Unknown, 3=Epub, 4=Pdf
    val libraryId: Int = 0,
    val libraryName: String? = null,
    val coverImage: String? = null,
    val created: String? = null,
    val lastChapterAdded: String? = null,
    val wordCount: Long = 0,
    val avgHoursToRead: Double = 0.0
) {
    val progressPercent: Float
        get() = if (pages > 0) (pagesRead.toFloat() / pages.toFloat()).coerceIn(0f, 1f) else 0f

    val isRead: Boolean get() = pages > 0 && pagesRead >= pages
    val isInProgress: Boolean get() = pagesRead > 0 && !isRead
    val isUnread: Boolean get() = pagesRead == 0

    val formatLabel: String
        get() = when (format) {
            0 -> "Images"
            1 -> "Archive (CBZ/CBR)"
            3 -> "EPUB"
            4 -> "PDF"
            else -> "Inconnu"
        }
}

@Serializable
data class NamedTagDto(
    val id: Int = 0,
    val title: String = "",
    val name: String = ""
) {
    val display: String get() = title.ifBlank { name }
}

@Serializable
data class SeriesMetadataDto(
    val id: Int = 0,
    val summary: String? = null,
    val releaseYear: Int = 0,
    val publicationStatus: Int = 0,
    val genres: List<NamedTagDto> = emptyList(),
    val tags: List<NamedTagDto> = emptyList(),
    val writers: List<NamedTagDto> = emptyList(),
    val pencillers: List<NamedTagDto> = emptyList(),
    val publishers: List<NamedTagDto> = emptyList()
) {
    val statusLabel: String
        get() = when (publicationStatus) {
            0 -> "En cours"
            1 -> "En pause"
            2 -> "Terminé"
            3 -> "Annulé"
            4 -> "Terminé (Kavita)"
            else -> ""
        }
}

@Serializable
data class VolumeDto(
    val id: Int = 0,
    val number: Double = 0.0,
    val minNumber: Double = 0.0,
    val maxNumber: Double = 0.0,
    val name: String = "",
    val pages: Int = 0,
    val pagesRead: Int = 0,
    val seriesId: Int = 0,
    val chapters: List<ChapterDto> = emptyList()
)

@Serializable
data class ChapterDto(
    val id: Int = 0,
    val range: String = "",
    val number: String = "",
    val minNumber: Double = 0.0,
    val title: String? = null,
    val titleName: String? = null,
    val pages: Int = 0,
    val pagesRead: Int = 0,
    val isSpecial: Boolean = false,
    val volumeId: Int = 0
) {
    val displayTitle: String
        get() = when {
            !titleName.isNullOrBlank() -> titleName
            !title.isNullOrBlank() -> title
            isSpecial -> range.ifBlank { "Spécial" }
            number.isNotBlank() && number != "-100000" -> "Chapitre $number"
            else -> range.ifBlank { "Chapitre #$id" }
        }

    val progressPercent: Float
        get() = if (pages > 0) (pagesRead.toFloat() / pages.toFloat()).coerceIn(0f, 1f) else 0f
}

@Serializable
data class ChapterInfoDto(
    val chapterNumber: String = "",
    val volumeNumber: String = "",
    val volumeId: Int = 0,
    val seriesName: String = "",
    val seriesFormat: Int = 0, // 0=Image, 1=Archive, 3=Epub, 4=Pdf
    val seriesId: Int = 0,
    val libraryId: Int = 0,
    val libraryType: Int = 0,
    val chapterTitle: String = "",
    val pages: Int = 0,
    val fileName: String = "",
    val isSpecial: Boolean = false,
    val subtitle: String = ""
)

@Serializable
data class ProgressDto(
    val volumeId: Int = 0,
    val chapterId: Int = 0,
    val pageNum: Int = 0,
    val seriesId: Int = 0,
    val libraryId: Int = 0,
    val bookScrollId: String? = null
)

@Serializable
data class SearchResultGroupDto(
    val libraries: List<LibraryDto> = emptyList(),
    val series: List<SearchSeriesDto> = emptyList()
)

@Serializable
data class SearchSeriesDto(
    val seriesId: Int = 0,
    val name: String = "",
    val originalName: String? = null,
    val localizedName: String? = null,
    val format: Int = 0,
    val libraryId: Int = 0,
    val libraryName: String = ""
)

@Serializable
data class BookChapterItemDto(
    val title: String = "",
    val part: String = "",
    val page: Int = 0,
    val children: List<BookChapterItemDto> = emptyList()
)

@Serializable
data class FilterStatementDto(
    val comparison: Int = 0,
    val field: Int = 19,
    val value: String = ""
)

@Serializable
data class SeriesFilterV2Request(
    val statements: List<FilterStatementDto> = emptyList(),
    val combination: Int = 0,
    val limitTo: Int = 0
)

@Serializable
data class MarkReadRequest(
    val seriesId: Int
)

@Serializable
data class WantToReadRequest(
    val seriesIds: List<Int>
)

@Serializable
data class CollectionDto(
    val id: Int = 0,
    val title: String = "",
    val summary: String? = null,
    val itemCount: Int = 0,
    val promoted: Boolean = false
)

@Serializable
data class ReadingListDto(
    val id: Int = 0,
    val title: String = "",
    val summary: String? = null,
    val promoted: Boolean = false,
    val itemCount: Int = 0
)

@Serializable
data class ReadingListItemDto(
    val id: Int = 0,
    val order: Int = 0,
    val chapterId: Int = 0,
    val seriesId: Int = 0,
    val seriesName: String = "",
    val seriesFormat: Int = 0,
    val pagesRead: Int = 0,
    val pagesTotal: Int = 0,
    val chapterNumber: String = "",
    val volumeNumber: String = "",
    val volumeId: Int = 0,
    val title: String = ""
)

@Serializable
data class DownloadedChapterMeta(
    val chapterId: Int,
    val seriesId: Int,
    val volumeId: Int,
    val libraryId: Int = 0,
    val seriesName: String,
    val chapterTitle: String,
    val format: Int, // 0/1=Image, 3=Epub, 4=Pdf
    val totalPages: Int,
    val lastPageRead: Int = 0,
    val dirtyProgress: Boolean = false,
    val downloadedAt: Long = System.currentTimeMillis()
)

@Serializable
data class BookmarkDto(
    val id: Int = 0,
    val page: Int = 0,
    val volumeId: Int = 0,
    val seriesId: Int = 0,
    val chapterId: Int = 0,
    val seriesName: String? = null
)

@Serializable
data class FileDimensionDto(
    val width: Int = 0,
    val height: Int = 0,
    val pageNumber: Int = 0
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0,
    val browser_download_url: String = ""
)

@Serializable
data class GitHubReleaseDto(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val html_url: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

enum class LibraryFormatFilter(val label: String) {
    ALL("Tous formats"),
    COMIC_MANGA("BD / Manga"),
    EPUB("EPUB"),
    PDF("PDF")
}

enum class ReaderMode(val key: String, val label: String) {
    PAGED_LTR("paged_ltr", "Page par page (G → D)"),
    PAGED_RTL("paged_rtl", "Manga (D → G)"),
    WEBTOON("webtoon", "Webtoon (Défilement vertical)");

    companion object {
        fun fromKey(key: String?): ReaderMode =
            entries.firstOrNull { it.key == key } ?: PAGED_LTR
    }
}

enum class EpubTheme(val key: String, val label: String, val bgHex: String, val textHex: String) {
    DARK("dark", "Sombre", "#121212", "#E4E4E7"),
    SEPIA("sepia", "Sépia", "#F4ECD8", "#3B2F2F"),
    LIGHT("light", "Clair", "#FFFFFF", "#18181B");

    companion object {
        fun fromKey(key: String?): EpubTheme =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

enum class AppThemeMode(val key: String, val label: String) {
    SYSTEM("system", "Système"),
    DARK("dark", "Sombre"),
    LIGHT("light", "Clair");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class LibrarySortOption(val label: String) {
    NAME_ASC("Nom (A → Z)"),
    NAME_DESC("Nom (Z → A)"),
    PROGRESS_DESC("Progression"),
    RECENT_DESC("Récemment ajoutés")
}

enum class LibraryFilterOption(val label: String) {
    ALL("Tous"),
    UNREAD("Non lus"),
    IN_PROGRESS("En cours"),
    COMPLETED("Terminés")
}

enum class ImageScaleMode(val key: String, val label: String) {
    FIT("fit", "Écran entier"),
    FILL_WIDTH("fill_width", "Largeur max"),
    FILL_HEIGHT("fill_height", "Hauteur max");

    companion object {
        fun fromKey(key: String?): ImageScaleMode =
            entries.firstOrNull { it.key == key } ?: FIT
    }
}
