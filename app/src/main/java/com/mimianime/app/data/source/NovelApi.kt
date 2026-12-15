package com.mimianime.app.data.source

import com.mimianime.app.data.model.ChapterItem
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaDetail
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.NovelChapterContent
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.network.HttpClient
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * Dual-provider native Light Novel & Web Novel reader/downloader:
 * 1. NovelFull (https://novelfull.com) — exact AJAX chapter list + clean #chapter-content
 * 2. FreeWebNovel (https://freewebnovel.com) — huge web novel catalog + #article text
 */
object NovelApi {
    private const val FWN_BASE = "https://freewebnovel.com"
    private const val NF_BASE = "https://novelfull.com"

    suspend fun fetchPopular(page: Int = 1): List<MediaItem> {
        val fwn = runCatching {
            val html = HttpClient.getText("$FWN_BASE/sort/most-popular${if (page > 1) "/$page" else ""}")
            parseFreeWebNovelList(html)
        }.getOrDefault(emptyList())
        if (fwn.isNotEmpty()) return fwn

        return runCatching {
            val html = HttpClient.getText("$NF_BASE/most-popular?page=$page")
            parseNovelFullList(html)
        }.getOrDefault(emptyList())
    }

    suspend fun search(query: String): List<MediaItem> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return fetchPopular(1)

        val nf = runCatching {
            val html = HttpClient.getText("$NF_BASE/search?keyword=${URLEncoder.encode(trimmed, "UTF-8")}")
            parseNovelFullList(html)
        }.getOrDefault(emptyList())

        val fwn = runCatching {
            val html = HttpClient.postForm(
                "$FWN_BASE/search/",
                "searchkey=${URLEncoder.encode(trimmed, "UTF-8")}"
            )
            parseFreeWebNovelList(html)
        }.getOrDefault(emptyList())

        return (fwn + nf).distinctBy { it.title.lowercase() }
    }

    suspend fun findAndFetchChaptersByTitle(titles: List<String>): Pair<SourceProvider, List<ChapterItem>> {
        for (t in titles.map { it.trim() }.filter { it.isNotBlank() }.distinct()) {
            val results = search(t)
            val best = results.firstOrNull() ?: continue
            val detail = runCatching { fetchDetail(best.extraSlug, best.source) }.getOrNull()
            if (detail != null && detail.chapters.isNotEmpty()) {
                return best.source to detail.chapters
            }
        }
        return SourceProvider.FREEWEBNOVEL to emptyList()
    }

    suspend fun fetchDetail(novelUrl: String, source: SourceProvider): MediaDetail {
        return if (source == SourceProvider.NOVELFULL || novelUrl.contains("novelfull.com")) {
            fetchNovelFullDetail(novelUrl)
        } else {
            fetchFreeWebNovelDetail(novelUrl)
        }
    }

    suspend fun fetchChapterText(chapterUrl: String, source: SourceProvider): NovelChapterContent {
        val fullUrl = when {
            chapterUrl.startsWith("http") -> chapterUrl
            source == SourceProvider.NOVELFULL -> "$NF_BASE/${chapterUrl.trimStart('/')}"
            else -> "$FWN_BASE/${chapterUrl.trimStart('/')}"
        }
        val html = HttpClient.getText(fullUrl)
        val doc = Jsoup.parse(html, fullUrl)

        return if (source == SourceProvider.NOVELFULL || fullUrl.contains("novelfull.com")) {
            val title = doc.selectFirst(".chapter-title, h2 a, h2")?.text()?.trim().orEmpty()
                .ifBlank { "Chapter" }
            val container = doc.selectFirst("#chapter-content")
            val paras = container?.select("p")
                ?.map { it.text().trim() }
                ?.filter { it.isNotBlank() && !it.contains("novelfull", ignoreCase = true) }
                ?: container?.text()?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() }
                ?: emptyList()
            val prev = doc.selectFirst("#prev_chap")?.absUrl("href")?.takeIf { it.isNotBlank() && !it.endsWith("#") }
            val next = doc.selectFirst("#next_chap")?.absUrl("href")?.takeIf { it.isNotBlank() && !it.endsWith("#") }
            NovelChapterContent(title, paras, prev, next)
        } else {
            val title = doc.selectFirst("span.chapter, #article h4, h1")?.text()?.trim().orEmpty()
                .ifBlank { "Chapter" }
            val article = doc.selectFirst("#article, div.txt")
            val paras = article?.select("p")
                ?.map { it.text().trim() }
                ?.filter {
                    it.isNotBlank() &&
                        !it.contains("freewebnovel", ignoreCase = true) &&
                        !it.startsWith("Read latest Chapters", ignoreCase = true)
                } ?: emptyList()
            val prev = doc.selectFirst("a#prev_url, a[title*=Prev]")?.absUrl("href")
                ?.takeIf { it.contains("chapter", ignoreCase = true) }
            val next = doc.selectFirst("a#next_url, a[title*=Next]")?.absUrl("href")
                ?.takeIf { it.contains("chapter", ignoreCase = true) }
            NovelChapterContent(title, paras, prev, next)
        }
    }

    private fun parseFreeWebNovelList(html: String): List<MediaItem> {
        val doc = Jsoup.parse(html, FWN_BASE)
        return doc.select("div.li-row").mapNotNull { row ->
            val a = row.selectFirst("h3.tit a[href]") ?: return@mapNotNull null
            val href = a.absUrl("href").ifBlank { "$FWN_BASE${a.attr("href")}" }
            val title = a.text().trim()
            if (title.isBlank()) return@mapNotNull null
            val img = row.selectFirst("div.pic img")?.let {
                val raw = it.attr("data-src").ifBlank { it.attr("src") }
                if (raw.startsWith("http")) raw else "$FWN_BASE/${raw.trimStart('/')}"
            }.orEmpty()
            MediaItem(
                id = "fwn:$href",
                title = title,
                coverUrl = img,
                category = MediaCategory.NOVEL,
                source = SourceProvider.FREEWEBNOVEL,
                extraSlug = href
            )
        }
    }

    private fun parseNovelFullList(html: String): List<MediaItem> {
        val doc = Jsoup.parse(html, NF_BASE)
        return doc.select("div.list-truyen div.row, div.list div.row").mapNotNull { row ->
            val a = row.selectFirst("h3.truyen-title a[href]") ?: return@mapNotNull null
            val href = a.absUrl("href").ifBlank { "$NF_BASE${a.attr("href")}" }
            val title = a.attr("title").ifBlank { a.text() }.trim()
            if (title.isBlank()) return@mapNotNull null
            val img = row.selectFirst("img")?.let {
                val raw = it.attr("data-src").ifBlank { it.attr("src") }
                if (raw.startsWith("http")) raw else "$NF_BASE/${raw.trimStart('/')}"
            }.orEmpty()
            MediaItem(
                id = "nf:$href",
                title = title,
                coverUrl = img,
                category = MediaCategory.NOVEL,
                source = SourceProvider.NOVELFULL,
                extraSlug = href
            )
        }
    }

    private suspend fun fetchFreeWebNovelDetail(url: String): MediaDetail {
        val fullUrl = if (url.startsWith("http")) url else "$FWN_BASE/${url.trimStart('/')}"
        val html = HttpClient.getText(fullUrl)
        val doc = Jsoup.parse(html, FWN_BASE)

        val title = doc.selectFirst("h1.tit")?.text()?.trim().orEmpty().ifBlank { "Web Novel" }
        val cover = doc.selectFirst("div.pic img")?.let {
            val raw = it.attr("data-src").ifBlank { it.attr("src") }
            if (raw.startsWith("http")) raw else "$FWN_BASE/${raw.trimStart('/')}"
        }.orEmpty()
        val desc = doc.select("div.inner p, div.desc-text p").text().trim()
        val authors = doc.select("a[href*=/author/]").map { it.text().trim() }.filter { it.isNotBlank() }
        val genres = doc.select("a[href*=/genre/]").map { it.text().trim() }.filter { it.isNotBlank() }

        val slugBase = fullUrl.removeSuffix(".html").trimEnd('/')
        var maxChap = 0
        val listedChapters = doc.select("ul#idData li a[href]").mapNotNull { a ->
            val chHref = a.absUrl("href").ifBlank { "$FWN_BASE${a.attr("href")}" }
            val chTitle = a.text().trim()
            val num = Regex("""chapter-(\d+)""", RegexOption.IGNORE_CASE).find(chHref)?.groupValues?.get(1)?.toIntOrNull()
            if (num != null && num > maxChap) maxChap = num
            num?.let { it to (chHref to chTitle) }
        }.toMap()

        val chapters = if (maxChap > 0) {
            (1..maxChap).map { num ->
                val pair = listedChapters[num]
                val chUrl = pair?.first ?: "$slugBase/chapter-$num"
                val chTitle = pair?.second?.takeIf { it.isNotBlank() } ?: "Chapter $num"
                ChapterItem(
                    id = "fwn_ch_$num:${chUrl.hashCode()}",
                    number = num.toString(),
                    title = chTitle,
                    source = SourceProvider.FREEWEBNOVEL,
                    url = chUrl
                )
            }
        } else {
            doc.select("ul#idData li a[href]").mapIndexed { idx, a ->
                val chHref = a.absUrl("href").ifBlank { "$FWN_BASE${a.attr("href")}" }
                ChapterItem(
                    id = "fwn_ch_${idx + 1}:${chHref.hashCode()}",
                    number = (idx + 1).toString(),
                    title = a.text().trim().ifBlank { "Chapter ${idx + 1}" },
                    source = SourceProvider.FREEWEBNOVEL,
                    url = chHref
                )
            }
        }

        val item = MediaItem(
            id = "fwn:$fullUrl",
            title = title,
            coverUrl = cover,
            category = MediaCategory.NOVEL,
            source = SourceProvider.FREEWEBNOVEL,
            episodesOrChapters = chapters.size.takeIf { it > 0 },
            genres = genres,
            extraSlug = fullUrl
        )
        return MediaDetail(
            item = item,
            description = desc,
            studiosOrAuthors = authors,
            chapters = chapters,
            externalSourceId = fullUrl
        )
    }

    private suspend fun fetchNovelFullDetail(url: String): MediaDetail {
        val fullUrl = if (url.startsWith("http")) url else "$NF_BASE/${url.trimStart('/')}"
        val html = HttpClient.getText(fullUrl)
        val doc = Jsoup.parse(html, NF_BASE)

        val title = doc.selectFirst("h3.title")?.text()?.trim().orEmpty().ifBlank { "Novel" }
        val cover = doc.selectFirst("div.book img")?.let {
            val raw = it.attr("data-src").ifBlank { it.attr("src") }
            if (raw.startsWith("http")) raw else "$NF_BASE/${raw.trimStart('/')}"
        }.orEmpty()
        val desc = doc.select("div.desc-text").text().trim()
        val authors = doc.select("div.info a[href*=/author/]").map { it.text().trim() }
        val genres = doc.select("div.info a[href*=/genre/]").map { it.text().trim() }
        val novelId = doc.selectFirst("#rating")?.attr("data-novel-id").orEmpty()

        val chapters = if (novelId.isNotBlank()) {
            val ajaxHtml = runCatching {
                HttpClient.getText("$NF_BASE/ajax-chapter-option?novelId=$novelId")
            }.getOrDefault("")
            val ajaxDoc = Jsoup.parse(ajaxHtml, NF_BASE)
            ajaxDoc.select("option[value]").mapIndexed { idx, opt ->
                val path = opt.attr("value").trim()
                val chUrl = if (path.startsWith("http")) path else "$NF_BASE/${path.trimStart('/')}"
                ChapterItem(
                    id = "nf_ch_${idx + 1}:${chUrl.hashCode()}",
                    number = (idx + 1).toString(),
                    title = opt.text().trim().ifBlank { "Chapter ${idx + 1}" },
                    source = SourceProvider.NOVELFULL,
                    url = chUrl
                )
            }
        } else {
            doc.select("ul.list-chapter li a[href]").mapIndexed { idx, a ->
                val chUrl = a.absUrl("href").ifBlank { "$NF_BASE${a.attr("href")}" }
                ChapterItem(
                    id = "nf_ch_${idx + 1}:${chUrl.hashCode()}",
                    number = (idx + 1).toString(),
                    title = a.text().trim().ifBlank { "Chapter ${idx + 1}" },
                    source = SourceProvider.NOVELFULL,
                    url = chUrl
                )
            }
        }

        val item = MediaItem(
            id = "nf:$fullUrl",
            title = title,
            coverUrl = cover,
            category = MediaCategory.NOVEL,
            source = SourceProvider.NOVELFULL,
            episodesOrChapters = chapters.size.takeIf { it > 0 },
            genres = genres,
            extraSlug = fullUrl
        )
        return MediaDetail(
            item = item,
            description = desc,
            studiosOrAuthors = authors,
            chapters = chapters,
            externalSourceId = fullUrl
        )
    }
}
