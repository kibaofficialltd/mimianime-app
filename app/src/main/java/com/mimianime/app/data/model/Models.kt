package com.mimianime.app.data.model

enum class MediaCategory(
    val label: String,
    val isVideo: Boolean,
    val badge: String
) {
    ANIME("Anime", true, "ANIME"),
    DONGHUA("Donghua", true, "DONGHUA"),
    MANGA("Manga", false, "MANGA"),
    MANHWA("Manhwa", false, "MANHWA"),
    MANHUA("Manhua", false, "MANHUA"),
    NOVEL("Novel", false, "NOVEL"),
    ASIAN_DRAMA("Asian Drama", true, "DRAMA"),
    MOVIES("Movies & TV", true, "MOVIE");

    companion object {
        fun fromName(name: String?): MediaCategory =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ANIME
    }
}

enum class SourceProvider(val label: String) {
    ANILIST("AniList"),
    ANIFAM("AniFam"),
    MIRUDL("MiruDL"),
    MEGAPLAY("MegaPlay"),
    DONGHUASTREAM("DonghuaStream"),
    MANGADEX("MangaDex"),
    MANGAPILL("MangaPill"),
    FREEWEBNOVEL("FreeWebNovel"),
    NOVELFULL("NovelFull"),
    TMDB("TMDB"),
    ASIANC("AsianC"),
    GARAGEBAND("Garageband"),
    LOCAL("Offline")
}

data class MediaItem(
    val id: String,
    val title: String,
    val altTitle: String = "",
    val coverUrl: String = "",
    val bannerUrl: String = "",
    val category: MediaCategory,
    val source: SourceProvider,
    val score: Double? = null,
    val year: Int? = null,
    val status: String = "",
    val format: String = "",
    val episodesOrChapters: Int? = null,
    val genres: List<String> = emptyList(),
    val isAdult: Boolean = false,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val tmdbId: Int? = null,
    val tmdbMediaType: String? = null, // "tv" or "movie"
    val extraSlug: String = ""
)

data class CharacterInfo(
    val id: Int,
    val name: String,
    val role: String,
    val imageUrl: String
)

data class EpisodeItem(
    val id: String,
    val number: Double,
    val title: String,
    val thumbnail: String = "",
    val isFiller: Boolean = false,
    val source: SourceProvider,
    val anifamEpisodeId: Int? = null,
    val mirudlEpisodeId: String? = null,
    val pageUrl: String = "",
    val seasonNumber: Int = 1,
    val hasSub: Boolean = true,
    val hasDub: Boolean = false
)

data class ChapterItem(
    val id: String,
    val number: String,
    val title: String,
    val volume: String = "",
    val scanlationGroup: String = "",
    val pageCount: Int = 0,
    val source: SourceProvider,
    val url: String = "",
    val language: String = "en"
)

data class MediaDetail(
    val item: MediaItem,
    val description: String = "",
    val studiosOrAuthors: List<String> = emptyList(),
    val trailerYoutubeId: String? = null,
    val nextAiringEpisode: Int? = null,
    val nextAiringAtEpoch: Long? = null,
    val characters: List<CharacterInfo> = emptyList(),
    val relations: List<MediaItem> = emptyList(),
    val recommendations: List<MediaItem> = emptyList(),
    val episodes: List<EpisodeItem> = emptyList(),
    val chapters: List<ChapterItem> = emptyList(),
    val totalSeasons: Int = 1,
    val externalSourceId: String = ""
)

data class SubtitleTrack(
    val lang: String,
    val label: String,
    val url: String,
    val isDefault: Boolean = false
)

data class StreamQualityOption(
    val label: String,
    val height: Int,
    val url: String = ""
)

data class StreamServerOption(
    val id: String,
    val label: String,
    val isNative: Boolean,
    val embedUrl: String = ""
)

data class VideoStreamResult(
    val streamUrl: String = "",
    val downloadUrl: String = "",
    val embedUrl: String = "",
    val isHls: Boolean = true,
    val isIframeOnly: Boolean = false,
    val serverLabel: String = "",
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val qualities: List<StreamQualityOption> = emptyList(),
    val servers: List<StreamServerOption> = emptyList()
)

data class SkipInterval(
    val startSeconds: Double,
    val endSeconds: Double,
    val type: String
)

data class ScheduleItem(
    val airingAtEpoch: Long,
    val episode: Int,
    val media: MediaItem
)

data class AniListUser(
    val id: Int,
    val name: String,
    val avatarUrl: String,
    val bannerUrl: String = "",
    val animeCount: Int = 0,
    val episodesWatched: Int = 0,
    val mangaCount: Int = 0,
    val chaptersRead: Int = 0
)

data class EverythingMoeEntry(
    val id: String,
    val title: String,
    val link: String,
    val iconUrl: String,
    val type: String,
    val rank: String,
    val tags: String,
    val positives: List<String>,
    val negatives: List<String>,
    val mirrors: List<Pair<String, String>>,
    val note: String
)

enum class LibraryStatus(val label: String) {
    WATCHING("Watching / Reading"),
    COMPLETED("Completed"),
    PLAN_TO("Plan to Watch/Read"),
    FAVORITE("Favorites")
}

data class LibraryEntry(
    val key: String, // "${category.name}:${id}"
    val item: MediaItem,
    val status: LibraryStatus,
    val progress: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class DownloadKind {
    VIDEO,
    MANGA_CHAPTER,
    NOVEL_CHAPTER
}

data class DownloadRecord(
    val id: String,
    val kind: DownloadKind,
    val mediaKey: String,
    val mediaTitle: String,
    val itemTitle: String,
    val category: MediaCategory,
    val coverUrl: String,
    val status: DownloadStatus,
    val progressPercent: Int = 0,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val localPath: String = "",
    val subtitlePath: String = "",
    val publicDisplayPath: String = "",
    val errorMessage: String = "",
    val sourceUrl: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class NovelChapterContent(
    val chapterTitle: String,
    val paragraphs: List<String>,
    val prevUrl: String? = null,
    val nextUrl: String? = null
)
