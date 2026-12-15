package com.mimianime.app.data.source

import com.mimianime.app.data.model.EpisodeItem
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaDetail
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.model.StreamServerOption
import com.mimianime.app.data.model.SubtitleTrack
import com.mimianime.app.data.model.VideoStreamResult
import com.mimianime.app.data.network.HttpClient
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * Asian Drama + Movies & TV:
 * - TMDB API (MimiAnime's key + Cloudflare DoH) for K-Drama, C-Drama, J-Drama, Thai Drama, Movies, TV
 * - Garageband embed (MimiAnime's Movies/TV embed): https://proxy.garageband.rocks/embed/...
 * - AsianC / Dramacool (https://asianc.id) native Asian drama search, episode list & video mirrors
 */
object AsianDramaApi {
    private const val TMDB_BASE = "https://api.themoviedb.org/3"
    private const val TMDB_KEY = "b61a2144fe43b143498fc39948320d99"
    private const val TMDB_IMG = "https://image.tmdb.org/t/p/w500"
    private const val TMDB_BACKDROP = "https://image.tmdb.org/t/p/w780"
    private const val GARAGEBAND_BASE = "https://proxy.garageband.rocks/embed"
    private const val ASIANC_BASE = "https://asianc.id"

    suspend fun discoverAsianDramas(
        languageCode: String = "ko|zh|ja|th",
        page: Int = 1
    ): List<MediaItem> {
        val resp = HttpClient.getJsonObject(
            "$TMDB_BASE/discover/tv?api_key=$TMDB_KEY&with_original_language=$languageCode&sort_by=popularity.desc&page=$page"
        )
        return parseTmdbArray(resp.optJSONArray("results"), "tv", MediaCategory.ASIAN_DRAMA)
    }

    suspend fun discoverMoviesAndTv(
        isMovie: Boolean = true,
        page: Int = 1
    ): List<MediaItem> {
        val type = if (isMovie) "movie" else "tv"
        val resp = HttpClient.getJsonObject(
            "$TMDB_BASE/discover/$type?api_key=$TMDB_KEY&sort_by=popularity.desc&page=$page"
        )
        return parseTmdbArray(resp.optJSONArray("results"), type, MediaCategory.MOVIES)
    }

    suspend fun searchTmdb(query: String, asianOnly: Boolean = false): List<MediaItem> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val resp = HttpClient.getJsonObject("$TMDB_BASE/search/multi?api_key=$TMDB_KEY&query=$q")
        val arr = resp.optJSONArray("results") ?: return emptyList()
        val list = mutableListOf<MediaItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val mt = o.optString("media_type")
            if (mt != "tv" && mt != "movie") continue
            val origLang = o.optString("original_language")
            val isAsian = origLang in setOf("ko", "zh", "cn", "ja", "th", "tl", "vi", "id")
            if (asianOnly && !isAsian) continue
            val cat = if (isAsian && mt == "tv") MediaCategory.ASIAN_DRAMA else MediaCategory.MOVIES
            parseTmdbItem(o, mt, cat)?.let { list.add(it) }
        }
        return list
    }

    suspend fun fetchTmdbDetail(tmdbId: Int, mediaType: String): MediaDetail? {
        val type = if (mediaType == "movie") "movie" else "tv"
        val obj = HttpClient.getJsonObject("$TMDB_BASE/$type/$tmdbId?api_key=$TMDB_KEY")
        val origLang = obj.optString("original_language")
        val isAsian = origLang in setOf("ko", "zh", "cn", "ja", "th")
        val cat = if (isAsian && type == "tv") MediaCategory.ASIAN_DRAMA else MediaCategory.MOVIES

        val item = parseTmdbItem(obj, type, cat) ?: return null
        val genres = buildList {
            val arr = obj.optJSONArray("genres") ?: return@buildList
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }

        val episodes = if (type == "movie") {
            listOf(
                EpisodeItem(
                    id = "tmdb_movie_$tmdbId",
                    number = 1.0,
                    title = item.title,
                    thumbnail = item.bannerUrl.ifBlank { item.coverUrl },
                    source = SourceProvider.GARAGEBAND,
                    seasonNumber = 1
                )
            )
        } else {
            val seasons = obj.optInt("number_of_seasons", 1).coerceAtLeast(1)
            fetchTmdbSeasonEpisodes(tmdbId, 1, seasons)
        }

        return MediaDetail(
            item = item.copy(genres = genres, episodesOrChapters = episodes.size),
            description = obj.optString("overview"),
            episodes = episodes,
            totalSeasons = obj.optInt("number_of_seasons", 1).coerceAtLeast(1)
        )
    }

    suspend fun fetchTmdbSeasonEpisodes(
        tmdbId: Int,
        season: Int,
        totalSeasons: Int = 1
    ): List<EpisodeItem> {
        val resp = runCatching {
            HttpClient.getJsonObject("$TMDB_BASE/tv/$tmdbId/season/$season?api_key=$TMDB_KEY")
        }.getOrNull() ?: return emptyList()
        val arr = resp.optJSONArray("episodes") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val ep = arr.optJSONObject(i) ?: continue
                val num = ep.optInt("episode_number", i + 1)
                val still = ep.optString("still_path").takeIf { it.isNotBlank() && it != "null" }
                add(
                    EpisodeItem(
                        id = "tmdb_tv_${tmdbId}_s${season}_e${num}",
                        number = num.toDouble(),
                        title = ep.optString("name").ifBlank { "Episode $num" },
                        thumbnail = still?.let { "$TMDB_IMG$it" }.orEmpty(),
                        source = SourceProvider.GARAGEBAND,
                        seasonNumber = season
                    )
                )
            }
        }
    }

    fun garagebandEmbedUrl(tmdbId: Int, mediaType: String, season: Int, episode: Int): String {
        return if (mediaType == "movie") {
            "$GARAGEBAND_BASE/movie/$tmdbId"
        } else {
            "$GARAGEBAND_BASE/tv/$tmdbId/$season/$episode"
        }
    }

    fun autoEmbedUrl(tmdbId: Int, mediaType: String, season: Int, episode: Int): String {
        return if (mediaType == "movie") {
            "https://autoembed.co/movie/tmdb/$tmdbId"
        } else {
            "https://autoembed.co/tv/tmdb/$tmdbId-$season-$episode"
        }
    }

    fun nontonGoUrl(tmdbId: Int, mediaType: String, season: Int, episode: Int): String {
        return if (mediaType == "movie") {
            "https://www.nontongo.win/embed/movie/$tmdbId"
        } else {
            "https://www.nontongo.win/embed/tv/$tmdbId/$season/$episode"
        }
    }

    fun vidSrcSuUrl(tmdbId: Int, mediaType: String, season: Int, episode: Int): String {
        return if (mediaType == "movie") {
            "https://vidsrc.su/embed/movie/$tmdbId"
        } else {
            "https://vidsrc.su/embed/tv/$tmdbId/$season/$episode"
        }
    }

    suspend fun fetchOpenSubtitles(
        tmdbId: Int?,
        mediaType: String,
        season: Int,
        episode: Int,
        titleFallback: String = ""
    ): List<SubtitleTrack> {
        val resolvedTmdb = if (tmdbId != null && tmdbId > 0) {
            tmdbId to mediaType
        } else if (titleFallback.isNotBlank()) {
            val hits = runCatching { searchTmdb(titleFallback, asianOnly = false) }.getOrDefault(emptyList())
            val first = hits.firstOrNull { it.tmdbId != null } ?: return emptyList()
            first.tmdbId!! to (first.tmdbMediaType ?: "tv")
        } else {
            return emptyList()
        }

        val (tid, mt) = resolvedTmdb
        val ext = runCatching {
            HttpClient.getJsonObject("$TMDB_BASE/$mt/$tid/external_ids?api_key=$TMDB_KEY")
        }.getOrNull() ?: return emptyList()
        val imdbId = ext.optString("imdb_id").takeIf { it.startsWith("tt") } ?: return emptyList()

        val stremUrl = if (mt == "movie") {
            "https://opensubtitles-v3.strem.io/subtitles/movie/$imdbId.json"
        } else {
            "https://opensubtitles-v3.strem.io/subtitles/series/$imdbId:$season:$episode.json"
        }
        val resp = runCatching { HttpClient.getJsonObject(stremUrl) }.getOrNull() ?: return emptyList()
        val arr = resp.optJSONArray("subtitles") ?: return emptyList()

        val all = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (!url.startsWith("http")) continue
                val lang = o.optString("lang", "en").lowercase()
                val file = o.optString("subtitleFileName").ifBlank { lang.uppercase() }
                val shortLabel = "${lang.uppercase()} • ${file.take(28)}"
                add(
                    SubtitleTrack(
                        lang = if (lang == "eng") "en" else lang,
                        label = shortLabel,
                        url = url,
                        isDefault = lang == "eng" || lang == "en"
                    )
                )
            }
        }
        // Prioritize English first, deduplicate similar labels, cap at 20 tracks
        val sorted = all.sortedByDescending { it.lang == "en" }
        return sorted.distinctBy { it.url }.take(20)
    }

    suspend fun searchAsianC(query: String): List<MediaItem> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val html = HttpClient.getText("$ASIANC_BASE/search?type=movies&keyword=$q")
        return parseAsianCGrid(html)
    }

    suspend fun fetchAsianCPopular(page: Int = 1): List<MediaItem> {
        val html = HttpClient.getText("$ASIANC_BASE/most-popular-drama?page=$page")
        return parseAsianCGrid(html)
    }

    private fun parseAsianCGrid(html: String): List<MediaItem> {
        val doc = Jsoup.parse(html, ASIANC_BASE)
        return doc.select("ul.list-episode-item li a[href*=/drama-detail/]").mapNotNull { a ->
            val href = a.absUrl("href").ifBlank { "$ASIANC_BASE${a.attr("href")}" }
            val title = a.attr("title").ifBlank { a.selectFirst("h3.title")?.text().orEmpty() }.trim()
            if (title.isBlank()) return@mapNotNull null
            val img = a.selectFirst("img")?.let {
                it.attr("data-original").ifBlank { it.attr("data-src") }.ifBlank { it.attr("src") }
            }.orEmpty()
            MediaItem(
                id = "ac:$href",
                title = title,
                coverUrl = img,
                category = MediaCategory.ASIAN_DRAMA,
                source = SourceProvider.ASIANC,
                extraSlug = href
            )
        }.distinctBy { it.id }
    }

    suspend fun fetchAsianCDetail(dramaUrl: String): MediaDetail {
        val fullUrl = if (dramaUrl.startsWith("http")) dramaUrl else "$ASIANC_BASE/${dramaUrl.trimStart('/')}"
        val html = HttpClient.getText(fullUrl)
        val doc = Jsoup.parse(html, ASIANC_BASE)

        val title = doc.selectFirst("div.info h1, h1")?.text()?.trim().orEmpty().ifBlank { "Asian Drama" }
        val cover = doc.selectFirst("div.img img")?.let {
            it.attr("data-original").ifBlank { it.attr("src") }
        }.orEmpty()
        val desc = doc.select("div.info p").joinToString("\n") { it.text().trim() }.trim()

        val eps = doc.select("ul.all-episode li a[href], ul.list-episode-item-2 li a[href]")
            .mapIndexedNotNull { idx, a ->
                val href = a.absUrl("href").ifBlank { "$ASIANC_BASE${a.attr("href")}" }
                if (!href.endsWith(".html")) return@mapIndexedNotNull null
                val epNum = Regex("""episode-(\d+)""", RegexOption.IGNORE_CASE)
                    .find(href)?.groupValues?.get(1)?.toDoubleOrNull() ?: (idx + 1).toDouble()
                val epTitle = a.selectFirst("h3.title")?.text()?.trim()
                    ?: a.attr("title").ifBlank { "Episode ${epNum.toInt()}" }
                EpisodeItem(
                    id = "ac_ep:$href",
                    number = epNum,
                    title = epTitle,
                    source = SourceProvider.ASIANC,
                    pageUrl = href
                )
            }.distinctBy { it.pageUrl }.sortedBy { it.number }

        val item = MediaItem(
            id = "ac:$fullUrl",
            title = title,
            coverUrl = cover,
            category = MediaCategory.ASIAN_DRAMA,
            source = SourceProvider.ASIANC,
            episodesOrChapters = eps.size.takeIf { it > 0 },
            extraSlug = fullUrl
        )
        return MediaDetail(item = item, description = desc, episodes = eps)
    }

    suspend fun resolveAsianCEpisode(episodeUrl: String): VideoStreamResult {
        val html = HttpClient.getText(episodeUrl)
        val doc = Jsoup.parse(html, ASIANC_BASE)
        val servers = doc.select("div.anime_muti_link ul li[data-video], li[data-video]")
            .mapIndexedNotNull { idx, li ->
                val raw = li.attr("data-video").trim()
                if (raw.isBlank()) return@mapIndexedNotNull null
                val url = if (raw.startsWith("//")) "https:$raw" else raw
                val label = li.ownText().ifBlank { li.text() }.trim().ifBlank { "Server ${idx + 1}" }
                StreamServerOption("ac_srv_$idx", label, false, url)
            }
        val first = servers.firstOrNull()?.embedUrl.orEmpty()
        return VideoStreamResult(
            embedUrl = first,
            isHls = false,
            isIframeOnly = true,
            serverLabel = servers.firstOrNull()?.label ?: "AsianC",
            servers = servers
        )
    }

    private fun parseTmdbArray(
        arr: org.json.JSONArray?,
        mediaType: String,
        category: MediaCategory
    ): List<MediaItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseTmdbItem(obj, mediaType, category)?.let { add(it) }
            }
        }
    }

    private fun parseTmdbItem(
        o: org.json.JSONObject,
        mediaType: String,
        category: MediaCategory
    ): MediaItem? {
        val id = o.optInt("id", -1)
        if (id <= 0) return null
        val title = o.optString("name").ifBlank { o.optString("title") }.ifBlank { return null }
        val alt = o.optString("original_name").ifBlank { o.optString("original_title") }
        val poster = o.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
        val backdrop = o.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
        val dateStr = o.optString("first_air_date").ifBlank { o.optString("release_date") }
        val year = dateStr.take(4).toIntOrNull()
        val vote = o.optDouble("vote_average", 0.0).takeIf { it > 0.0 }
        return MediaItem(
            id = "tmdb_${mediaType}_$id",
            title = title,
            altTitle = if (alt != title) alt else "",
            coverUrl = poster?.let { "$TMDB_IMG$it" }.orEmpty(),
            bannerUrl = backdrop?.let { "$TMDB_BACKDROP$it" }.orEmpty(),
            category = category,
            source = SourceProvider.TMDB,
            score = vote?.let { kotlin.math.round(it * 10.0) / 10.0 },
            year = year,
            format = if (mediaType == "movie") "Movie" else "Series",
            tmdbId = id,
            tmdbMediaType = mediaType
        )
    }
}
