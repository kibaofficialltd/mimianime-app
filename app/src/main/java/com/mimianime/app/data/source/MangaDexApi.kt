package com.mimianime.app.data.source

import com.mimianime.app.data.model.ChapterItem
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaDetail
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.network.HttpClient
import org.json.JSONObject
import java.net.URLEncoder

/**
 * MangaDex API v5 for Manga (ja), Manhwa (ko), and Manhua (zh, zh-hk).
 * Uses a clean non-browser User-Agent so MangaDex returns pure JSON reliably.
 */
object MangaDexApi {
    private const val BASE = "https://api.mangadex.org"
    private val headers = mapOf("User-Agent" to "MimiAnimeApp/1.0")

    suspend fun searchOrBrowse(
        category: MediaCategory,
        query: String? = null,
        includeAdult: Boolean = false,
        limit: Int = 12,
        offset: Int = 0
    ): List<MediaItem> {
        val sb = StringBuilder("$BASE/manga?limit=$limit&offset=$offset&includes[]=cover_art&includes[]=author")
        when (category) {
            MediaCategory.MANGA -> sb.append("&originalLanguage[]=ja")
            MediaCategory.MANHWA -> sb.append("&originalLanguage[]=ko")
            MediaCategory.MANHUA -> sb.append("&originalLanguage[]=zh&originalLanguage[]=zh-hk")
            else -> {}
        }
        if (!query.isNullOrBlank()) {
            sb.append("&title=${URLEncoder.encode(query.trim(), "UTF-8")}")
            sb.append("&order[relevance]=desc")
        } else {
            sb.append("&order[followedCount]=desc")
        }
        sb.append("&contentRating[]=safe&contentRating[]=suggestive")
        if (includeAdult) {
            sb.append("&contentRating[]=erotica&contentRating[]=pornographic")
        }

        val resp = HttpClient.getJsonObject(sb.toString(), headers)
        val arr = resp.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(parseMangaObject(obj, category))
            }
        }
    }

    suspend fun fetchDetail(mangadexId: String, categoryHint: MediaCategory = MediaCategory.MANGA): MediaDetail? {
        val resp = HttpClient.getJsonObject(
            "$BASE/manga/$mangadexId?includes[]=cover_art&includes[]=author&includes[]=artist",
            headers
        )
        val obj = resp.optJSONObject("data") ?: return null
        val item = parseMangaObject(obj, categoryHint)
        val attr = obj.optJSONObject("attributes")
        val descObj = attr?.optJSONObject("description")
        val desc = descObj?.optString("en").orEmpty()
            .ifBlank { descObj?.keys()?.asSequence()?.firstOrNull()?.let { descObj.optString(it) }.orEmpty() }

        val authors = mutableListOf<String>()
        val rels = obj.optJSONArray("relationships")
        if (rels != null) {
            for (i in 0 until rels.length()) {
                val r = rels.optJSONObject(i) ?: continue
                val type = r.optString("type")
                if (type == "author" || type == "artist") {
                    r.optJSONObject("attributes")?.optString("name")?.takeIf { it.isNotBlank() }?.let {
                        if (it !in authors) authors.add(it)
                    }
                }
            }
        }

        val chapters = fetchChapters(mangadexId)
        return MediaDetail(
            item = item.copy(episodesOrChapters = chapters.size.takeIf { it > 0 }),
            description = desc.trim(),
            studiosOrAuthors = authors,
            chapters = chapters,
            externalSourceId = mangadexId
        )
    }

    suspend fun findBestIdByTitle(title: String, category: MediaCategory): String? {
        val list = searchOrBrowse(category = category, query = title, includeAdult = true, limit = 5)
        if (list.isNotEmpty()) return list.first().id
        val broad = searchOrBrowse(category = MediaCategory.MANGA, query = title, includeAdult = true, limit = 5)
        return broad.firstOrNull()?.id
    }

    suspend fun fetchChapters(mangadexId: String): List<ChapterItem> {
        val url = "$BASE/manga/$mangadexId/feed?translatedLanguage[]=en&limit=100&order[chapter]=asc&includes[]=scanlation_group"
        val resp = HttpClient.getJsonObject(url, headers)
        var arr = resp.optJSONArray("data")
        if (arr == null || arr.length() == 0) {
            val fb = HttpClient.getJsonObject(
                "$BASE/manga/$mangadexId/feed?limit=100&order[chapter]=asc&includes[]=scanlation_group",
                headers
            )
            arr = fb.optJSONArray("data") ?: return emptyList()
        }

        val seenChapters = mutableSetOf<String>()
        return buildList {
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val id = c.optString("id")
                val attr = c.optJSONObject("attributes") ?: continue
                val pages = attr.optInt("pages", 0)
                val extUrl = attr.optString("externalUrl").takeIf { it != "null" && it.isNotBlank() }
                if (pages <= 0 || extUrl != null) continue
                val chNum = attr.optString("chapter").takeIf { it != "null" && it.isNotBlank() } ?: "0"
                val lang = attr.optString("translatedLanguage", "en")
                if (!seenChapters.add("$lang:$chNum")) continue

                val chTitle = attr.optString("title").takeIf { it != "null" && it.isNotBlank() }.orEmpty()
                var group = ""
                val rels = c.optJSONArray("relationships")
                if (rels != null) {
                    for (j in 0 until rels.length()) {
                        val r = rels.optJSONObject(j) ?: continue
                        if (r.optString("type") == "scanlation_group") {
                            group = r.optJSONObject("attributes")?.optString("name").orEmpty()
                            break
                        }
                    }
                }
                add(
                    ChapterItem(
                        id = id,
                        number = chNum,
                        title = if (chTitle.isNotBlank()) "Ch. $chNum — $chTitle" else "Chapter $chNum",
                        volume = attr.optString("volume").takeIf { it != "null" }.orEmpty(),
                        scanlationGroup = group,
                        pageCount = pages,
                        source = SourceProvider.MANGADEX,
                        language = lang
                    )
                )
            }
        }
    }

    suspend fun fetchChapterPages(chapterId: String, dataSaver: Boolean = true): List<String> {
        val resp = HttpClient.getJsonObject("$BASE/at-home/server/$chapterId", headers)
        val baseUrl = resp.optString("baseUrl").trimEnd('/')
        val chObj = resp.optJSONObject("chapter") ?: return emptyList()
        val hash = chObj.optString("hash")
        val mode = if (dataSaver) "data-saver" else "data"
        val files = chObj.optJSONArray(if (dataSaver) "dataSaver" else "data")
            ?: chObj.optJSONArray("data")
            ?: return emptyList()
        val finalMode = if (files == chObj.optJSONArray("data")) "data" else mode
        return buildList {
            for (i in 0 until files.length()) {
                val file = files.optString(i)
                if (file.isNotBlank()) add("$baseUrl/$finalMode/$hash/$file")
            }
        }
    }

    private fun parseMangaObject(obj: JSONObject, categoryHint: MediaCategory): MediaItem {
        val id = obj.optString("id")
        val attr = obj.optJSONObject("attributes") ?: JSONObject()
        val titleObj = attr.optJSONObject("title")
        val mainTitle = titleObj?.optString("en").orEmpty()
            .ifBlank { titleObj?.optString("ja-ro").orEmpty() }
            .ifBlank { titleObj?.optString("ko-ro").orEmpty() }
            .ifBlank { titleObj?.keys()?.asSequence()?.firstOrNull()?.let { titleObj.optString(it) }.orEmpty() }
            .ifBlank { "Untitled" }

        val origLang = attr.optString("originalLanguage")
        val cat = when (origLang) {
            "ko" -> MediaCategory.MANHWA
            "zh", "zh-hk" -> MediaCategory.MANHUA
            "ja" -> MediaCategory.MANGA
            else -> categoryHint
        }

        var coverUrl = ""
        val rels = obj.optJSONArray("relationships")
        if (rels != null) {
            for (i in 0 until rels.length()) {
                val r = rels.optJSONObject(i) ?: continue
                if (r.optString("type") == "cover_art") {
                    val fn = r.optJSONObject("attributes")?.optString("fileName").orEmpty()
                    if (fn.isNotBlank()) {
                        coverUrl = "https://uploads.mangadex.org/covers/$id/$fn.256.jpg"
                        break
                    }
                }
            }
        }

        val genres = buildList {
            val tags = attr.optJSONArray("tags") ?: return@buildList
            for (i in 0 until tags.length()) {
                val t = tags.optJSONObject(i)?.optJSONObject("attributes")?.optJSONObject("name")
                    ?.optString("en").orEmpty()
                if (t.isNotBlank()) add(t)
            }
        }.take(6)

        val rating = attr.optString("contentRating")
        val isAdult = rating == "erotica" || rating == "pornographic"

        return MediaItem(
            id = id,
            title = mainTitle,
            coverUrl = coverUrl,
            category = cat,
            source = SourceProvider.MANGADEX,
            year = attr.optInt("year", 0).takeIf { it > 0 },
            status = attr.optString("status").replaceFirstChar { it.uppercase() },
            format = cat.label,
            genres = genres,
            isAdult = isAdult,
            extraSlug = id
        )
    }
}
