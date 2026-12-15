package com.mimianime.app.data.repository

import com.mimianime.app.data.model.ChapterItem
import com.mimianime.app.data.model.EpisodeItem
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaDetail
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.NovelChapterContent
import com.mimianime.app.data.model.ScheduleItem
import com.mimianime.app.data.model.SkipInterval
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.model.StreamServerOption
import com.mimianime.app.data.model.VideoStreamResult
import com.mimianime.app.data.source.AniListApi
import com.mimianime.app.data.source.AsianDramaApi
import com.mimianime.app.data.source.DonghuaStreamApi
import com.mimianime.app.data.source.MangaDexApi
import com.mimianime.app.data.source.MangaPillApi
import com.mimianime.app.data.source.MimiAnimeStreamingApi
import com.mimianime.app.data.source.NovelApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Central coordinator with in-memory caching, fast two-phase detail loading,
 * and automatic source fallbacks (AniFam/MiruDL/MegaPlay, MangaDex/MangaPill, etc.).
 */
object MimiRepository {
    private val itemCache = ConcurrentHashMap<String, MediaItem>()
    private val feedCache = ConcurrentHashMap<String, Pair<Long, List<MediaItem>>>()
    private val detailCache = ConcurrentHashMap<String, Pair<Long, MediaDetail>>()
    private const val CACHE_TTL_MS = 5 * 60_000L

    fun cacheItems(items: List<MediaItem>) {
        items.forEach { itemCache[keyFor(it)] = it }
    }

    fun getCachedItem(category: MediaCategory, id: String): MediaItem? =
        itemCache["${category.name}:$id"]

    fun getCachedDetail(category: MediaCategory, id: String): MediaDetail? {
        val key = "${category.name}:$id"
        val entry = detailCache[key] ?: return null
        return if (System.currentTimeMillis() - entry.first < CACHE_TTL_MS) entry.second else null
    }

    fun keyFor(item: MediaItem): String = "${item.category.name}:${item.id}"

    suspend fun fetchCategoryFeed(
        category: MediaCategory,
        includeAdult: Boolean,
        page: Int = 1,
        sort: String = "TRENDING_DESC",
        perPage: Int = 10
    ): List<MediaItem> {
        val cacheKey = "${category.name}:$includeAdult:$page:$sort:$perPage"
        feedCache[cacheKey]?.let { (ts, cached) ->
            if (System.currentTimeMillis() - ts < CACHE_TTL_MS && cached.isNotEmpty()) {
                return cached
            }
        }

        val list = when (category) {
            MediaCategory.ANIME -> AniListApi.fetchMediaList(
                category = MediaCategory.ANIME,
                sort = sort,
                includeAdult = includeAdult,
                page = page,
                perPage = perPage
            )
            MediaCategory.DONGHUA -> {
                val al = runCatching {
                    AniListApi.fetchMediaList(
                        category = MediaCategory.DONGHUA,
                        sort = sort,
                        includeAdult = includeAdult,
                        page = page,
                        perPage = perPage
                    )
                }.getOrDefault(emptyList())
                if (al.isNotEmpty()) al else runCatching { DonghuaStreamApi.fetchLatest(page) }.getOrDefault(emptyList())
            }
            MediaCategory.MANGA, MediaCategory.MANHWA, MediaCategory.MANHUA -> {
                val al = runCatching {
                    AniListApi.fetchMediaList(
                        category = category,
                        sort = sort,
                        includeAdult = includeAdult,
                        page = page,
                        perPage = perPage
                    )
                }.getOrDefault(emptyList())
                if (al.isNotEmpty()) al else runCatching {
                    MangaDexApi.searchOrBrowse(category, includeAdult = includeAdult, limit = perPage, offset = (page - 1) * perPage)
                }.getOrDefault(emptyList())
            }
            MediaCategory.NOVEL -> {
                val al = runCatching {
                    AniListApi.fetchMediaList(
                        category = MediaCategory.NOVEL,
                        sort = sort,
                        includeAdult = includeAdult,
                        page = page,
                        perPage = perPage
                    )
                }.getOrDefault(emptyList())
                if (al.isNotEmpty()) al else runCatching { NovelApi.fetchPopular(page) }.getOrDefault(emptyList())
            }
            MediaCategory.ASIAN_DRAMA -> {
                val tmdb = runCatching { AsianDramaApi.discoverAsianDramas(page = page).take(perPage) }.getOrDefault(emptyList())
                if (tmdb.isNotEmpty()) tmdb else runCatching { AsianDramaApi.fetchAsianCPopular(page).take(perPage) }.getOrDefault(emptyList())
            }
            MediaCategory.MOVIES -> AsianDramaApi.discoverMoviesAndTv(isMovie = true, page = page).take(perPage)
        }
        cacheItems(list)
        if (list.isNotEmpty()) feedCache[cacheKey] = System.currentTimeMillis() to list
        return list
    }

    suspend fun searchAll(
        query: String,
        category: MediaCategory?,
        includeAdult: Boolean,
        genre: String? = null,
        year: Int? = null,
        sort: String = "TRENDING_DESC"
    ): List<MediaItem> = coroutineScope {
        if (category != null) {
            val res = when (category) {
                MediaCategory.ANIME -> AniListApi.fetchMediaList(
                    category = MediaCategory.ANIME,
                    sort = sort,
                    search = query.takeIf { it.isNotBlank() },
                    genre = genre,
                    year = year,
                    includeAdult = includeAdult,
                    perPage = 16
                )
                MediaCategory.DONGHUA -> {
                    val a = async {
                        runCatching {
                            AniListApi.fetchMediaList(
                                category = MediaCategory.DONGHUA,
                                sort = sort,
                                search = query.takeIf { it.isNotBlank() },
                                genre = genre,
                                year = year,
                                includeAdult = includeAdult,
                                perPage = 14
                            )
                        }.getOrDefault(emptyList())
                    }
                    val b = async {
                        if (query.isNotBlank()) {
                            runCatching { DonghuaStreamApi.search(query) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    (a.await() + b.await()).distinctBy { it.id }
                }
                MediaCategory.MANGA, MediaCategory.MANHWA, MediaCategory.MANHUA -> {
                    val a = async {
                        runCatching {
                            AniListApi.fetchMediaList(
                                category = category,
                                sort = sort,
                                search = query.takeIf { it.isNotBlank() },
                                genre = genre,
                                year = year,
                                includeAdult = includeAdult,
                                perPage = 14
                            )
                        }.getOrDefault(emptyList())
                    }
                    val b = async {
                        if (query.isNotBlank()) {
                            runCatching { MangaPillApi.search(query, category) }.getOrDefault(emptyList())
                        } else emptyList()
                    }
                    (a.await() + b.await()).distinctBy { it.title.lowercase() }
                }
                MediaCategory.NOVEL -> {
                    val a = async {
                        if (query.isNotBlank()) {
                            runCatching { NovelApi.search(query) }.getOrDefault(emptyList())
                        } else runCatching { NovelApi.fetchPopular(1) }.getOrDefault(emptyList())
                    }
                    val b = async {
                        runCatching {
                            AniListApi.fetchMediaList(
                                category = MediaCategory.NOVEL,
                                sort = sort,
                                search = query.takeIf { it.isNotBlank() },
                                genre = genre,
                                year = year,
                                includeAdult = includeAdult,
                                perPage = 12
                            )
                        }.getOrDefault(emptyList())
                    }
                    (a.await() + b.await()).distinctBy { it.title.lowercase() }
                }
                MediaCategory.ASIAN_DRAMA -> {
                    val a = async {
                        if (query.isNotBlank()) {
                            runCatching { AsianDramaApi.searchAsianC(query) }.getOrDefault(emptyList())
                        } else runCatching { AsianDramaApi.fetchAsianCPopular(1) }.getOrDefault(emptyList())
                    }
                    val b = async {
                        if (query.isNotBlank()) {
                            runCatching { AsianDramaApi.searchTmdb(query, asianOnly = true) }.getOrDefault(emptyList())
                        } else runCatching { AsianDramaApi.discoverAsianDramas() }.getOrDefault(emptyList())
                    }
                    (b.await() + a.await()).distinctBy { it.id }
                }
                MediaCategory.MOVIES -> {
                    if (query.isNotBlank()) AsianDramaApi.searchTmdb(query, asianOnly = false)
                    else AsianDramaApi.discoverMoviesAndTv(isMovie = true)
                }
            }
            cacheItems(res)
            return@coroutineScope res
        }

        val animeD = async { runCatching { AniListApi.fetchMediaList(MediaCategory.ANIME, search = query, includeAdult = includeAdult, perPage = 8) }.getOrDefault(emptyList()) }
        val donghuaD = async { runCatching { AniListApi.fetchMediaList(MediaCategory.DONGHUA, search = query, includeAdult = includeAdult, perPage = 6) }.getOrDefault(emptyList()) }
        val mangaD = async { runCatching { AniListApi.fetchMediaList(MediaCategory.MANGA, search = query, includeAdult = includeAdult, perPage = 8) }.getOrDefault(emptyList()) }
        val novelD = async { runCatching { NovelApi.search(query).take(6) }.getOrDefault(emptyList()) }
        val dramaD = async { runCatching { AsianDramaApi.searchTmdb(query, asianOnly = false).take(6) }.getOrDefault(emptyList()) }

        val merged = animeD.await() + donghuaD.await() + mangaD.await() + novelD.await() + dramaD.await()
        cacheItems(merged)
        merged
    }

    /**
     * Phase 1: Fast base metadata load (< 0.5s) so DetailScreen paints immediately.
     */
    suspend fun loadBaseDetail(item: MediaItem): MediaDetail {
        cacheItems(listOf(item))
        getCachedDetail(item.category, item.id)?.let { return it }

        val detail = when (item.source) {
            SourceProvider.ANILIST -> {
                val alId = item.anilistId ?: item.id.toIntOrNull()
                if (alId != null) {
                    runCatching { AniListApi.fetchDetail(alId) }.getOrNull() ?: MediaDetail(item = item)
                } else MediaDetail(item = item)
            }
            SourceProvider.DONGHUASTREAM ->
                DonghuaStreamApi.fetchDetailAndEpisodes(item.extraSlug.ifBlank { item.id.removePrefix("ds:") })
            SourceProvider.MANGADEX ->
                MangaDexApi.fetchDetail(item.id, item.category) ?: MediaDetail(item = item)
            SourceProvider.MANGAPILL ->
                MangaPillApi.fetchDetail(item.extraSlug.ifBlank { item.id.removePrefix("mp:") }, item.category)
            SourceProvider.FREEWEBNOVEL, SourceProvider.NOVELFULL ->
                NovelApi.fetchDetail(item.extraSlug.ifBlank { item.id.substringAfter(":") }, item.source)
            SourceProvider.TMDB ->
                AsianDramaApi.fetchTmdbDetail(
                    item.tmdbId ?: item.id.substringAfterLast("_").toIntOrNull() ?: 0,
                    item.tmdbMediaType ?: "tv"
                ) ?: MediaDetail(item = item)
            SourceProvider.ASIANC ->
                AsianDramaApi.fetchAsianCDetail(item.extraSlug.ifBlank { item.id.removePrefix("ac:") })
            else -> MediaDetail(item = item)
        }
        cacheItems(detail.relations + detail.recommendations)
        return detail
    }

    /**
     * Phase 2: Fast episode/chapter resolution in background without blocking DetailScreen UI.
     */
    suspend fun loadEpisodesOrChapters(base: MediaDetail): MediaDetail = coroutineScope {
        val item = base.item
        if (item.source != SourceProvider.ANILIST) {
            detailCache[keyFor(item)] = System.currentTimeMillis() to base
            return@coroutineScope base
        }

        val alId = item.anilistId ?: item.id.toIntOrNull() ?: return@coroutineScope base
        val titles = listOf(item.title, item.altTitle).filter { it.isNotBlank() }

        val updated = when (item.category) {
            MediaCategory.ANIME, MediaCategory.DONGHUA -> {
                val anifamDef = async {
                    withTimeoutOrNull(15000) {
                        runCatching {
                            val aid = MimiAnimeStreamingApi.findAnifamAnimeId(titles, item.anilistId, item.malId)
                            if (aid != null) MimiAnimeStreamingApi.fetchAnifamEpisodes(aid) else emptyList()
                        }.getOrDefault(emptyList())
                    } ?: emptyList()
                }
                val dsDef = async {
                    if (item.category == MediaCategory.DONGHUA) {
                        withTimeoutOrNull(7000) {
                            runCatching {
                                val dsMatches = DonghuaStreamApi.search(item.title)
                                dsMatches.firstOrNull()?.let { DonghuaStreamApi.fetchDetailAndEpisodes(it.extraSlug).episodes }
                                    ?: emptyList()
                            }.getOrDefault(emptyList())
                        } ?: emptyList()
                    } else emptyList()
                }

                val anifamEps = anifamDef.await()
                val dsEps = dsDef.await()

                val chosen = when {
                    anifamEps.isNotEmpty() -> anifamEps
                    dsEps.isNotEmpty() -> dsEps
                    base.episodes.isNotEmpty() -> base.episodes
                    else -> {
                        val total = (item.episodesOrChapters ?: 12).coerceIn(1, 100)
                        (1..total).map { n ->
                            EpisodeItem(
                                id = "megaplay_${alId}_$n",
                                number = n.toDouble(),
                                title = "Episode $n",
                                source = SourceProvider.MEGAPLAY
                            )
                        }
                    }
                }
                base.copy(episodes = chosen)
            }

            MediaCategory.MANGA, MediaCategory.MANHWA, MediaCategory.MANHUA -> {
                // Run MangaDex and MangaPill in parallel; prefer MangaDex if it has readable chapters,
                // otherwise seamlessly use MangaPill (covers all licensed series like One Piece, Solo Leveling, etc.)
                val mdDef = async {
                    withTimeoutOrNull(7000) {
                        runCatching {
                            val mdId = MangaDexApi.findBestIdByTitle(item.title, item.category)
                                ?: item.altTitle.takeIf { it.isNotBlank() }?.let {
                                    MangaDexApi.findBestIdByTitle(it, item.category)
                                }
                            if (mdId != null) mdId to MangaDexApi.fetchChapters(mdId) else null
                        }.getOrNull()
                    }
                }
                val mpDef = async {
                    withTimeoutOrNull(8000) {
                        runCatching {
                            val mpUrl = MangaPillApi.findBestUrlByTitle(titles, item.category)
                            if (mpUrl != null) mpUrl to MangaPillApi.fetchChapters(mpUrl) else null
                        }.getOrNull()
                    }
                }

                val mdPair = mdDef.await()
                val mpPair = mpDef.await()
                val mdChaps = mdPair?.second.orEmpty()
                val mpChaps = mpPair?.second.orEmpty()

                if (mdChaps.isNotEmpty()) {
                    base.copy(chapters = mdChaps, externalSourceId = mdPair?.first.orEmpty())
                } else {
                    base.copy(chapters = mpChaps, externalSourceId = mpPair?.first.orEmpty())
                }
            }

            MediaCategory.NOVEL -> {
                val (prov, chapters) = withTimeoutOrNull(8000) {
                    runCatching { NovelApi.findAndFetchChaptersByTitle(titles) }.getOrNull()
                } ?: (SourceProvider.FREEWEBNOVEL to emptyList())
                base.copy(chapters = chapters, externalSourceId = prov.name)
            }

            else -> base
        }

        detailCache[keyFor(item)] = System.currentTimeMillis() to updated
        updated
    }

    suspend fun resolveEpisodeStream(
        detail: MediaDetail,
        episode: EpisodeItem,
        preferredServer: String,
        track: String = "sub"
    ): VideoStreamResult {
        val raw = resolveEpisodeStreamInternal(detail, episode, preferredServer, track)
        if (raw.subtitles.isNotEmpty()) return raw

        val item = detail.item
        val epNumInt = episode.number.toInt().coerceAtLeast(1)
        val extraSubs = withTimeoutOrNull(4500) {
            when {
                item.category == MediaCategory.ASIAN_DRAMA || item.category == MediaCategory.MOVIES || item.tmdbId != null -> {
                    runCatching {
                        AsianDramaApi.fetchOpenSubtitles(
                            tmdbId = item.tmdbId,
                            mediaType = item.tmdbMediaType ?: "tv",
                            season = episode.seasonNumber,
                            episode = epNumInt,
                            titleFallback = item.title
                        )
                    }.getOrDefault(emptyList())
                }
                episode.anifamEpisodeId != null -> {
                    runCatching {
                        MimiAnimeStreamingApi.playAnifamEpisode(episode.anifamEpisodeId, track).subtitles
                    }.getOrDefault(emptyList())
                }
                item.category == MediaCategory.ANIME || item.category == MediaCategory.DONGHUA -> {
                    runCatching {
                        val titles = listOf(item.title, item.altTitle).filter { it.isNotBlank() }
                        val aid = MimiAnimeStreamingApi.findAnifamAnimeId(titles, item.anilistId, item.malId)
                        val epId = aid?.let { id ->
                            MimiAnimeStreamingApi.fetchAnifamEpisodes(id)
                                .firstOrNull { it.number.toInt() == epNumInt }?.anifamEpisodeId
                        }
                        if (epId != null) MimiAnimeStreamingApi.playAnifamEpisode(epId, track).subtitles else emptyList()
                    }.getOrDefault(emptyList())
                }
                else -> emptyList()
            }
        } ?: emptyList()

        return if (extraSubs.isNotEmpty()) raw.copy(subtitles = extraSubs) else raw
    }

    private suspend fun resolveEpisodeStreamInternal(
        detail: MediaDetail,
        episode: EpisodeItem,
        preferredServer: String,
        track: String = "sub"
    ): VideoStreamResult {
        val item = detail.item
        val titles = listOf(item.title, item.altTitle).filter { it.isNotBlank() }
        val epNumInt = episode.number.toInt().coerceAtLeast(1)

        val serverOptions = mutableListOf<StreamServerOption>()
        if (episode.anifamEpisodeId != null || item.anilistId != null) {
            serverOptions.add(StreamServerOption("anifam", "Server 1 (AniFam HLS)", true))
            serverOptions.add(StreamServerOption("mirudl", "Server 1 Alt (MiruDL)", true))
        }
        if (item.anilistId != null) {
            serverOptions.add(
                StreamServerOption(
                    "megaplay",
                    "Server 2 (MegaPlay)",
                    false,
                    MimiAnimeStreamingApi.megaPlayEmbedUrl(item.anilistId, epNumInt, track)
                )
            )
        }
        if (item.category == MediaCategory.DONGHUA || episode.source == SourceProvider.DONGHUASTREAM) {
            serverOptions.add(StreamServerOption("donghuastream", "DonghuaStream", false))
        }
        if (item.tmdbId != null) {
            val mt = item.tmdbMediaType ?: "tv"
            serverOptions.add(
                StreamServerOption(
                    "autoembed",
                    "Server 1 (AutoEmbed)",
                    false,
                    AsianDramaApi.autoEmbedUrl(item.tmdbId, mt, episode.seasonNumber, epNumInt)
                )
            )
            serverOptions.add(
                StreamServerOption(
                    "nontongo",
                    "Server 2 (NontonGo)",
                    false,
                    AsianDramaApi.nontonGoUrl(item.tmdbId, mt, episode.seasonNumber, epNumInt)
                )
            )
            serverOptions.add(
                StreamServerOption(
                    "vidsrcsu",
                    "Server 3 (VidSrc)",
                    false,
                    AsianDramaApi.vidSrcSuUrl(item.tmdbId, mt, episode.seasonNumber, epNumInt)
                )
            )
            serverOptions.add(
                StreamServerOption(
                    "garageband",
                    "Server 4 (Garageband)",
                    false,
                    AsianDramaApi.garagebandEmbedUrl(item.tmdbId, mt, episode.seasonNumber, epNumInt)
                )
            )
            serverOptions.add(StreamServerOption("asianc", "AsianC Drama", false))
        } else if (episode.source == SourceProvider.ASIANC) {
            serverOptions.add(StreamServerOption("asianc", "AsianC Drama", false))
        }

        val target = preferredServer.ifBlank {
            when {
                episode.anifamEpisodeId != null -> "anifam"
                episode.source == SourceProvider.DONGHUASTREAM -> "donghuastream"
                episode.source == SourceProvider.ASIANC -> "asianc"
                item.tmdbId != null -> "autoembed"
                episode.source == SourceProvider.MEGAPLAY -> "megaplay"
                else -> "anifam"
            }
        }

        when (target) {
            "anifam" -> {
                val epId = episode.anifamEpisodeId ?: withTimeoutOrNull(12000) {
                    runCatching {
                        val aid = MimiAnimeStreamingApi.findAnifamAnimeId(titles, item.anilistId, item.malId)
                        aid?.let { id ->
                            MimiAnimeStreamingApi.fetchAnifamEpisodes(id)
                                .firstOrNull { it.number.toInt() == epNumInt }?.anifamEpisodeId
                        }
                    }.getOrNull()
                }
                if (epId != null) {
                    val res = withTimeoutOrNull(10000) {
                        runCatching { MimiAnimeStreamingApi.playAnifamEpisode(epId, track) }.getOrNull()
                    }
                    if (res != null && (res.streamUrl.isNotBlank() || res.embedUrl.isNotBlank())) {
                        return res.copy(servers = (serverOptions + res.servers).distinctBy { it.id })
                    }
                }
            }

            "mirudl" -> {
                val res = withTimeoutOrNull(8000) {
                    runCatching {
                        val mid = MimiAnimeStreamingApi.searchMirudlId(titles)
                        val mEpId = episode.mirudlEpisodeId ?: mid?.let { id ->
                            MimiAnimeStreamingApi.fetchMirudlEpisodes(id)
                                .firstOrNull { it.number.toInt() == epNumInt }?.mirudlEpisodeId
                        }
                        if (mEpId != null) MimiAnimeStreamingApi.playMirudlEpisode(mEpId, track) else null
                    }.getOrNull()
                }
                if (res != null && res.streamUrl.isNotBlank()) {
                    return res.copy(servers = serverOptions)
                }
            }

            "megaplay" -> {
                item.anilistId?.let { alId ->
                    return VideoStreamResult(
                        embedUrl = MimiAnimeStreamingApi.megaPlayEmbedUrl(alId, epNumInt, track),
                        isHls = false,
                        isIframeOnly = true,
                        serverLabel = "Server 2 (MegaPlay)",
                        servers = serverOptions
                    )
                }
            }

            "donghuastream" -> {
                val pageUrl = episode.pageUrl.ifBlank {
                    runCatching {
                        val hit = DonghuaStreamApi.search(item.title).firstOrNull()
                        hit?.let {
                            DonghuaStreamApi.fetchDetailAndEpisodes(it.extraSlug).episodes
                                .firstOrNull { e -> e.number.toInt() == epNumInt }?.pageUrl
                        }
                    }.getOrNull().orEmpty()
                }
                if (pageUrl.isNotBlank()) {
                    val res = runCatching { DonghuaStreamApi.resolveEpisodeStream(pageUrl) }.getOrNull()
                    if (res != null) {
                        return res.copy(servers = (serverOptions + res.servers).distinctBy { it.id })
                    }
                }
            }

            "autoembed" -> {
                item.tmdbId?.let { tid ->
                    return VideoStreamResult(
                        embedUrl = AsianDramaApi.autoEmbedUrl(
                            tid,
                            item.tmdbMediaType ?: "tv",
                            episode.seasonNumber,
                            epNumInt
                        ),
                        isHls = false,
                        isIframeOnly = true,
                        serverLabel = "Server 1 (AutoEmbed)",
                        servers = serverOptions
                    )
                }
            }

            "nontongo" -> {
                item.tmdbId?.let { tid ->
                    return VideoStreamResult(
                        embedUrl = AsianDramaApi.nontonGoUrl(
                            tid,
                            item.tmdbMediaType ?: "tv",
                            episode.seasonNumber,
                            epNumInt
                        ),
                        isHls = false,
                        isIframeOnly = true,
                        serverLabel = "Server 2 (NontonGo)",
                        servers = serverOptions
                    )
                }
            }

            "vidsrcsu" -> {
                item.tmdbId?.let { tid ->
                    return VideoStreamResult(
                        embedUrl = AsianDramaApi.vidSrcSuUrl(
                            tid,
                            item.tmdbMediaType ?: "tv",
                            episode.seasonNumber,
                            epNumInt
                        ),
                        isHls = false,
                        isIframeOnly = true,
                        serverLabel = "Server 3 (VidSrc)",
                        servers = serverOptions
                    )
                }
            }

            "garageband" -> {
                item.tmdbId?.let { tid ->
                    return VideoStreamResult(
                        embedUrl = AsianDramaApi.garagebandEmbedUrl(
                            tid,
                            item.tmdbMediaType ?: "tv",
                            episode.seasonNumber,
                            epNumInt
                        ),
                        isHls = false,
                        isIframeOnly = true,
                        serverLabel = "Server 4 (Garageband)",
                        servers = serverOptions
                    )
                }
            }

            "asianc" -> {
                val epUrl = episode.pageUrl.ifBlank {
                    runCatching {
                        val hit = AsianDramaApi.searchAsianC(item.title).firstOrNull()
                        hit?.let {
                            AsianDramaApi.fetchAsianCDetail(it.extraSlug).episodes
                                .firstOrNull { e -> e.number.toInt() == epNumInt }?.pageUrl
                        }
                    }.getOrNull().orEmpty()
                }
                if (epUrl.isNotBlank()) {
                    val res = runCatching { AsianDramaApi.resolveAsianCEpisode(epUrl) }.getOrNull()
                    if (res != null) {
                        return res.copy(servers = (serverOptions + res.servers).distinctBy { it.id })
                    }
                }
            }
        }

        if (item.anilistId != null) {
            return VideoStreamResult(
                embedUrl = MimiAnimeStreamingApi.megaPlayEmbedUrl(item.anilistId, epNumInt, track),
                isHls = false,
                isIframeOnly = true,
                serverLabel = "Server 2 (MegaPlay Fallback)",
                servers = serverOptions
            )
        }
        if (item.tmdbId != null) {
            return VideoStreamResult(
                embedUrl = AsianDramaApi.autoEmbedUrl(
                    item.tmdbId,
                    item.tmdbMediaType ?: "tv",
                    episode.seasonNumber,
                    epNumInt
                ),
                isHls = false,
                isIframeOnly = true,
                serverLabel = "Server 1 (AutoEmbed)",
                servers = serverOptions
            )
        }
        return VideoStreamResult(servers = serverOptions)
    }

    suspend fun fetchSkipTimes(malId: Int?, episodeNumber: Int): SkipInterval? {
        if (malId == null || malId <= 0) return null
        return withTimeoutOrNull(3000) { MimiAnimeStreamingApi.fetchAniSkip(malId, episodeNumber) }
    }

    suspend fun fetchAiringSchedule(dayOffset: Int): List<ScheduleItem> {
        val nowSec = System.currentTimeMillis() / 1000L
        val daySec = 86400L
        val startOfToday = nowSec - (nowSec % daySec) + (dayOffset * daySec)
        return AniListApi.fetchAiringSchedule(startOfToday, startOfToday + daySec)
    }

    suspend fun fetchMangaPages(chapter: ChapterItem, dataSaver: Boolean = true): List<String> {
        return when (chapter.source) {
            SourceProvider.MANGAPILL -> MangaPillApi.fetchChapterPages(chapter.url)
            else -> MangaDexApi.fetchChapterPages(chapter.id, dataSaver)
        }
    }

    suspend fun fetchNovelChapter(chapter: ChapterItem): NovelChapterContent {
        return NovelApi.fetchChapterText(chapter.url, chapter.source)
    }
}
