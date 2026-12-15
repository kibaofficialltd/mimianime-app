package com.mimianime.app.data.source

import com.mimianime.app.data.model.AniListUser
import com.mimianime.app.data.model.CharacterInfo
import com.mimianime.app.data.model.EpisodeItem
import com.mimianime.app.data.model.LibraryEntry
import com.mimianime.app.data.model.LibraryStatus
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaDetail
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.ScheduleItem
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.network.HttpClient
import org.json.JSONArray
import org.json.JSONObject

object AniListApi {
    private const val ENDPOINT = "https://graphql.anilist.co"
    const val CLIENT_ID = "47241"
    const val OAUTH_URL =
        "https://anilist.co/api/v2/oauth/authorize?client_id=$CLIENT_ID&response_type=token"
    const val SIGNUP_URL = "https://anilist.co/signup"

    private const val MEDIA_FIELDS = """
        id
        idMal
        type
        format
        status
        countryOfOrigin
        isAdult
        episodes
        chapters
        averageScore
        seasonYear
        genres
        title { romaji english native }
        coverImage { large }
        bannerImage
    """

    suspend fun fetchMediaList(
        category: MediaCategory,
        sort: String = "TRENDING_DESC",
        search: String? = null,
        genre: String? = null,
        year: Int? = null,
        status: String? = null,
        includeAdult: Boolean = false,
        page: Int = 1,
        perPage: Int = 12
    ): List<MediaItem> {
        val type = when (category) {
            MediaCategory.ANIME, MediaCategory.DONGHUA -> "ANIME"
            else -> "MANGA"
        }
        val country = when (category) {
            MediaCategory.DONGHUA, MediaCategory.MANHUA -> "CN"
            MediaCategory.MANHWA -> "KR"
            MediaCategory.MANGA -> "JP"
            else -> null
        }
        val format = when (category) {
            MediaCategory.NOVEL -> "NOVEL"
            else -> null
        }
        val formatNot = if (category in setOf(MediaCategory.MANGA, MediaCategory.MANHWA, MediaCategory.MANHUA)) {
            "NOVEL"
        } else null

        val query = """
            query (
                ${'$'}page: Int,
                ${'$'}perPage: Int,
                ${'$'}type: MediaType,
                ${'$'}sort: [MediaSort],
                ${'$'}search: String,
                ${'$'}genre: String,
                ${'$'}year: Int,
                ${'$'}status: MediaStatus,
                ${'$'}country: CountryCode,
                ${'$'}format: MediaFormat,
                ${'$'}formatNot: MediaFormat,
                ${'$'}isAdult: Boolean
            ) {
                Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                    media(
                        type: ${'$'}type,
                        sort: ${'$'}sort,
                        search: ${'$'}search,
                        genre: ${'$'}genre,
                        seasonYear: ${'$'}year,
                        status: ${'$'}status,
                        countryOfOrigin: ${'$'}country,
                        format: ${'$'}format,
                        format_not: ${'$'}formatNot,
                        isAdult: ${'$'}isAdult
                    ) {
                        $MEDIA_FIELDS
                    }
                }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("page", page)
            put("perPage", perPage)
            put("type", type)
            put("sort", JSONArray().put(if (!search.isNullOrBlank()) "SEARCH_MATCH" else sort))
            if (!search.isNullOrBlank()) put("search", search.trim())
            if (!genre.isNullOrBlank()) put("genre", genre)
            if (year != null) put("year", year)
            if (!status.isNullOrBlank()) put("status", status)
            if (country != null) put("country", country)
            if (format != null) put("format", format)
            if (formatNot != null) put("formatNot", formatNot)
            if (!includeAdult) put("isAdult", false)
        }

        val resp = postGraphQl(query, vars)
        val arr = resp.optJSONObject("data")
            ?.optJSONObject("Page")
            ?.optJSONArray("media") ?: return emptyList()

        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(parseMediaItem(obj, forcedCategory = category))
            }
        }
    }

    suspend fun fetchAiringSchedule(
        startEpochSec: Long,
        endEpochSec: Long,
        includeAdult: Boolean = false
    ): List<ScheduleItem> {
        val query = """
            query (${'$'}start: Int, ${'$'}end: Int) {
                Page(page: 1, perPage: 50) {
                    airingSchedules(airingAt_greater: ${'$'}start, airingAt_lesser: ${'$'}end, sort: TIME) {
                        airingAt
                        episode
                        media {
                            $MEDIA_FIELDS
                        }
                    }
                }
            }
        """.trimIndent()
        val vars = JSONObject().apply {
            put("start", startEpochSec.toInt())
            put("end", endEpochSec.toInt())
        }
        val resp = postGraphQl(query, vars)
        val arr = resp.optJSONObject("data")
            ?.optJSONObject("Page")
            ?.optJSONArray("airingSchedules") ?: return emptyList()

        return buildList {
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val mediaObj = row.optJSONObject("media") ?: continue
                val item = parseMediaItem(mediaObj)
                if (!includeAdult && item.isAdult) continue
                add(
                    ScheduleItem(
                        airingAtEpoch = row.optLong("airingAt"),
                        episode = row.optInt("episode"),
                        media = item
                    )
                )
            }
        }
    }

    suspend fun fetchDetail(anilistId: Int): MediaDetail? {
        val query = """
            query (${'$'}id: Int) {
                Media(id: ${'$'}id) {
                    $MEDIA_FIELDS
                    description(asHtml: false)
                    studios(isMain: true) { nodes { name } }
                    staff(perPage: 4) { nodes { name { full } } }
                    trailer { id site }
                    nextAiringEpisode { episode airingAt }
                    streamingEpisodes { title thumbnail }
                    characters(sort: ROLE, perPage: 12) {
                        edges {
                            role
                            node {
                                id
                                name { full }
                                image { large }
                            }
                        }
                    }
                    relations {
                        edges {
                            node { $MEDIA_FIELDS }
                        }
                    }
                    recommendations(sort: RATING_DESC, perPage: 10) {
                        nodes {
                            mediaRecommendation { $MEDIA_FIELDS }
                        }
                    }
                }
            }
        """.trimIndent()
        val vars = JSONObject().put("id", anilistId)
        val resp = postGraphQl(query, vars)
        val obj = resp.optJSONObject("data")?.optJSONObject("Media") ?: return null
        val item = parseMediaItem(obj)

        val studios = mutableListOf<String>()
        val studioArr = obj.optJSONObject("studios")?.optJSONArray("nodes")
        if (studioArr != null) {
            for (i in 0 until studioArr.length()) {
                studioArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { studios.add(it) }
            }
        }
        if (studios.isEmpty()) {
            val staffArr = obj.optJSONObject("staff")?.optJSONArray("nodes")
            if (staffArr != null) {
                for (i in 0 until staffArr.length()) {
                    staffArr.optJSONObject(i)?.optJSONObject("name")?.optString("full")
                        ?.takeIf { it.isNotBlank() }?.let { studios.add(it) }
                }
            }
        }

        val trailerObj = obj.optJSONObject("trailer")
        val trailerId = if (trailerObj?.optString("site")?.equals("youtube", true) == true) {
            trailerObj.optString("id").takeIf { it.isNotBlank() }
        } else null

        val nextAir = obj.optJSONObject("nextAiringEpisode")

        val chars = buildList {
            val edges = obj.optJSONObject("characters")?.optJSONArray("edges") ?: return@buildList
            for (i in 0 until edges.length()) {
                val e = edges.optJSONObject(i) ?: continue
                val n = e.optJSONObject("node") ?: continue
                add(
                    CharacterInfo(
                        id = n.optInt("id"),
                        name = n.optJSONObject("name")?.optString("full").orEmpty(),
                        role = e.optString("role"),
                        imageUrl = n.optJSONObject("image")?.optString("large").orEmpty()
                    )
                )
            }
        }

        val rels = buildList {
            val edges = obj.optJSONObject("relations")?.optJSONArray("edges") ?: return@buildList
            for (i in 0 until edges.length()) {
                val n = edges.optJSONObject(i)?.optJSONObject("node") ?: continue
                add(parseMediaItem(n))
            }
        }

        val recs = buildList {
            val nodes = obj.optJSONObject("recommendations")?.optJSONArray("nodes") ?: return@buildList
            for (i in 0 until nodes.length()) {
                val n = nodes.optJSONObject(i)?.optJSONObject("mediaRecommendation") ?: continue
                add(parseMediaItem(n))
            }
        }

        val streamingEps = buildList {
            val arr = obj.optJSONArray("streamingEpisodes") ?: return@buildList
            for (i in 0 until arr.length()) {
                val ep = arr.optJSONObject(i) ?: continue
                add(
                    EpisodeItem(
                        id = "al_${item.id}_${i + 1}",
                        number = (i + 1).toDouble(),
                        title = ep.optString("title").ifBlank { "Episode ${i + 1}" },
                        thumbnail = ep.optString("thumbnail"),
                        source = SourceProvider.ANILIST
                    )
                )
            }
        }

        val cleanDesc = obj.optString("description")
            .replace(Regex("<[^>]+>"), "")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&amp;", "&")
            .trim()

        return MediaDetail(
            item = item,
            description = cleanDesc,
            studiosOrAuthors = studios,
            trailerYoutubeId = trailerId,
            nextAiringEpisode = nextAir?.optInt("episode")?.takeIf { it > 0 },
            nextAiringAtEpoch = nextAir?.optLong("airingAt")?.takeIf { it > 0L },
            characters = chars,
            relations = rels,
            recommendations = recs,
            episodes = streamingEps
        )
    }

    suspend fun fetchViewer(token: String): AniListUser? {
        val query = """
            query {
                Viewer {
                    id
                    name
                    avatar { large }
                    bannerImage
                    statistics {
                        anime { count episodesWatched }
                        manga { count chaptersRead }
                    }
                }
            }
        """.trimIndent()
        val resp = postGraphQl(query, JSONObject(), token)
        val v = resp.optJSONObject("data")?.optJSONObject("Viewer") ?: return null
        val stats = v.optJSONObject("statistics")
        val animeStats = stats?.optJSONObject("anime")
        val mangaStats = stats?.optJSONObject("manga")
        return AniListUser(
            id = v.optInt("id"),
            name = v.optString("name"),
            avatarUrl = v.optJSONObject("avatar")?.optString("large").orEmpty(),
            bannerUrl = v.optString("bannerImage"),
            animeCount = animeStats?.optInt("count") ?: 0,
            episodesWatched = animeStats?.optInt("episodesWatched") ?: 0,
            mangaCount = mangaStats?.optInt("count") ?: 0,
            chaptersRead = mangaStats?.optInt("chaptersRead") ?: 0
        )
    }

    suspend fun fetchUserList(token: String, userId: Int, type: String): List<LibraryEntry> {
        val query = """
            query (${'$'}userId: Int, ${'$'}type: MediaType) {
                MediaListCollection(userId: ${'$'}userId, type: ${'$'}type) {
                    lists {
                        status
                        entries {
                            progress
                            status
                            updatedAt
                            media {
                                $MEDIA_FIELDS
                            }
                        }
                    }
                }
            }
        """.trimIndent()
        val vars = JSONObject().apply {
            put("userId", userId)
            put("type", type)
        }
        val resp = postGraphQl(query, vars, token)
        val lists = resp.optJSONObject("data")
            ?.optJSONObject("MediaListCollection")
            ?.optJSONArray("lists") ?: return emptyList()

        val result = mutableListOf<LibraryEntry>()
        for (i in 0 until lists.length()) {
            val listObj = lists.optJSONObject(i) ?: continue
            val entries = listObj.optJSONArray("entries") ?: continue
            for (j in 0 until entries.length()) {
                val e = entries.optJSONObject(j) ?: continue
                val mediaObj = e.optJSONObject("media") ?: continue
                val item = parseMediaItem(mediaObj)
                val alStatus = e.optString("status")
                val mapped = when (alStatus) {
                    "COMPLETED" -> LibraryStatus.COMPLETED
                    "PLANNING" -> LibraryStatus.PLAN_TO
                    else -> LibraryStatus.WATCHING
                }
                result.add(
                    LibraryEntry(
                        key = "${item.category.name}:${item.id}",
                        item = item,
                        status = mapped,
                        progress = e.optInt("progress").takeIf { it > 0 }?.toString().orEmpty(),
                        updatedAt = e.optLong("updatedAt") * 1000L
                    )
                )
            }
        }
        return result
    }

    suspend fun syncMediaListEntry(token: String, mediaId: Int, status: LibraryStatus, progress: Int? = null): Boolean {
        val alStatus = when (status) {
            LibraryStatus.WATCHING -> "CURRENT"
            LibraryStatus.COMPLETED -> "COMPLETED"
            LibraryStatus.PLAN_TO -> "PLANNING"
            LibraryStatus.FAVORITE -> "CURRENT"
        }
        val query = """
            mutation (${'$'}mediaId: Int, ${'$'}status: MediaListStatus, ${'$'}progress: Int) {
                SaveMediaListEntry(mediaId: ${'$'}mediaId, status: ${'$'}status, progress: ${'$'}progress) {
                    id
                }
            }
        """.trimIndent()
        val vars = JSONObject().apply {
            put("mediaId", mediaId)
            put("status", alStatus)
            if (progress != null) put("progress", progress)
        }
        return runCatching {
            postGraphQl(query, vars, token)
            true
        }.getOrDefault(false)
    }

    private suspend fun postGraphQl(
        query: String,
        variables: JSONObject,
        token: String? = null
    ): JSONObject {
        val payload = JSONObject().apply {
            put("query", query)
            put("variables", variables)
        }
        val headers = if (!token.isNullOrBlank()) {
            mapOf("Authorization" to "Bearer $token")
        } else emptyMap()
        return HttpClient.postJson(ENDPOINT, payload, headers)
    }

    fun parseMediaItem(obj: JSONObject, forcedCategory: MediaCategory? = null): MediaItem {
        val id = obj.optInt("id")
        val malId = obj.optInt("idMal").takeIf { it > 0 }
        val type = obj.optString("type")
        val format = obj.optString("format")
        val country = obj.optString("countryOfOrigin")

        val category = forcedCategory ?: when {
            type == "ANIME" && country == "CN" -> MediaCategory.DONGHUA
            type == "ANIME" -> MediaCategory.ANIME
            format == "NOVEL" -> MediaCategory.NOVEL
            country == "KR" -> MediaCategory.MANHWA
            country == "CN" || country == "TW" -> MediaCategory.MANHUA
            else -> MediaCategory.MANGA
        }

        val titleObj = obj.optJSONObject("title")
        val english = titleObj?.optString("english").orEmpty().takeIf { it != "null" }.orEmpty()
        val romaji = titleObj?.optString("romaji").orEmpty().takeIf { it != "null" }.orEmpty()
        val native = titleObj?.optString("native").orEmpty().takeIf { it != "null" }.orEmpty()
        val mainTitle = english.ifBlank { romaji }.ifBlank { native }.ifBlank { "Untitled #$id" }
        val altTitle = if (romaji.isNotBlank() && romaji != mainTitle) romaji else native

        val coverObj = obj.optJSONObject("coverImage")
        val cover = coverObj?.optString("extraLarge").orEmpty()
            .ifBlank { coverObj?.optString("large").orEmpty() }
        val banner = obj.optString("bannerImage").takeIf { it != "null" }.orEmpty()

        val scoreInt = obj.optInt("averageScore", 0)
        val score = if (scoreInt > 0) scoreInt / 10.0 else null

        val genresArr = obj.optJSONArray("genres")
        val genres = buildList {
            if (genresArr != null) {
                for (i in 0 until genresArr.length()) {
                    add(genresArr.optString(i))
                }
            }
        }

        val count = when {
            obj.optInt("episodes", 0) > 0 -> obj.optInt("episodes")
            obj.optInt("chapters", 0) > 0 -> obj.optInt("chapters")
            else -> null
        }

        return MediaItem(
            id = id.toString(),
            title = mainTitle,
            altTitle = altTitle,
            coverUrl = cover,
            bannerUrl = banner,
            category = category,
            source = SourceProvider.ANILIST,
            score = score,
            year = obj.optInt("seasonYear", 0).takeIf { it > 0 },
            status = obj.optString("status").replace("_", " "),
            format = format.replace("_", " "),
            episodesOrChapters = count,
            genres = genres,
            isAdult = obj.optBoolean("isAdult", false),
            anilistId = id,
            malId = malId
        )
    }
}
