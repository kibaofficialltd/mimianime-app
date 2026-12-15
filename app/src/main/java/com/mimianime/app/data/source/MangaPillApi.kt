package com.mimianime.app.data.source

import com.mimianime.app.data.model.ChapterItem
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaDetail
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.network.HttpClient
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * MangaPill native source (https://mangapill.com) for Manga, Manhwa & Manhua.
 * Covers licensed series (One Piece, Solo Leveling, Jujutsu Kaisen, etc.) where MangaDex
 * only returns externalUrl links with 0 pages.
 */
object MangaPillApi {
    private const val BASE = "https://mangapill.com"

    suspend fun search(query: String, categoryHint: MediaCategory = MediaCategory.MANGA): List<MediaItem> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val html = HttpClient.getText("$BASE/search?q=$q")
        val doc = Jsoup.parse(html, BASE)
        val cards = doc.select("div.grid > div")
        return cards.mapNotNull { card ->
            val a = card.selectFirst("a[href^=/manga/]") ?: return@mapNotNull null
            val href = a.absUrl("href").ifBlank { "$BASE${a.attr("href")}" }
            val title = card.selectFirst("div.mt-3 a, a div.font-black, div.leading-tight")
                ?.text()?.trim()
                ?.ifBlank { card.select("a[href^=/manga/]").lastOrNull()?.text()?.trim().orEmpty() }
                .orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val img = card.selectFirst("img")?.let {
                it.attr("data-src").ifBlank { it.attr("src") }
            }.orEmpty()
            MediaItem(
                id = "mp:$href",
                title = title,
                coverUrl = img,
                category = categoryHint,
                source = SourceProvider.MANGAPILL,
                extraSlug = href
            )
        }.distinctBy { it.id }
    }

    suspend fun findBestUrlByTitle(titles: List<String>, category: MediaCategory): String? {
        for (t in titles.map { it.trim() }.filter { it.isNotBlank() }.distinct()) {
            val hits = runCatching { search(t, category) }.getOrDefault(emptyList())
            if (hits.isNotEmpty()) {
                val normT = t.lowercase().replace(Regex("[^a-z0-9]+"), "")
                val nonNovel = hits.filterNot { it.title.contains("(novel)", ignoreCase = true) }
                val pool = nonNovel.ifEmpty { hits }
                val exact = pool.firstOrNull {
                    it.title.lowercase().replace(Regex("[^a-z0-9]+"), "") == normT
                }
                return (exact ?: pool.first()).extraSlug
            }
        }
        return null
    }

    suspend fun fetchChapters(mangaUrl: String): List<ChapterItem> {
        val fullUrl = if (mangaUrl.startsWith("http")) mangaUrl else "$BASE/${mangaUrl.trimStart('/')}"
        val html = HttpClient.getText(fullUrl)
        val doc = Jsoup.parse(html, BASE)
        val raw = doc.select("#chapters a[href^=/chapters/], a[href^=/chapters/]").mapNotNull { a ->
            val chUrl = a.absUrl("href").ifBlank { "$BASE${a.attr("href")}" }
            val chTitle = a.text().trim()
            if (chUrl.isBlank() || chTitle.isBlank()) return@mapNotNull null
            val num = Regex("""chapter\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
                .find(chTitle)?.groupValues?.get(1) ?: chTitle
            ChapterItem(
                id = "mp_ch_${chUrl.hashCode()}",
                number = num,
                title = chTitle,
                source = SourceProvider.MANGAPILL,
                url = chUrl
            )
        }.distinctBy { it.url }
        // MangaPill lists newest chapter first, reverse to ascending order
        return raw.reversed()
    }

    suspend fun fetchDetail(mangaUrl: String, category: MediaCategory): MediaDetail {
        val fullUrl = if (mangaUrl.startsWith("http")) mangaUrl else "$BASE/${mangaUrl.trimStart('/')}"
        val html = HttpClient.getText(fullUrl)
        val doc = Jsoup.parse(html, BASE)
        val title = doc.selectFirst("h1")?.text()?.trim().orEmpty().ifBlank { "Manga" }
        val cover = doc.selectFirst("img[data-src], img[src]")?.let {
            it.attr("data-src").ifBlank { it.attr("src") }
        }.orEmpty()
        val desc = doc.selectFirst("p.text-sm")?.text()?.trim().orEmpty()
        val chapters = doc.select("#chapters a[href^=/chapters/], a[href^=/chapters/]").mapNotNull { a ->
            val chUrl = a.absUrl("href").ifBlank { "$BASE${a.attr("href")}" }
            val chTitle = a.text().trim()
            if (chUrl.isBlank() || chTitle.isBlank()) return@mapNotNull null
            val num = Regex("""chapter\s*(\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
                .find(chTitle)?.groupValues?.get(1) ?: chTitle
            ChapterItem(
                id = "mp_ch_${chUrl.hashCode()}",
                number = num,
                title = chTitle,
                source = SourceProvider.MANGAPILL,
                url = chUrl
            )
        }.distinctBy { it.url }.reversed()

        val item = MediaItem(
            id = "mp:$fullUrl",
            title = title,
            coverUrl = cover,
            category = category,
            source = SourceProvider.MANGAPILL,
            episodesOrChapters = chapters.size.takeIf { it > 0 },
            extraSlug = fullUrl
        )
        return MediaDetail(item = item, description = desc, chapters = chapters)
    }

    suspend fun fetchChapterPages(chapterUrl: String): List<String> {
        val fullUrl = if (chapterUrl.startsWith("http")) chapterUrl else "$BASE/${chapterUrl.trimStart('/')}"
        val html = HttpClient.getText(fullUrl)
        val doc = Jsoup.parse(html, BASE)
        return doc.select("chapter-page img, img.js-page, picture img")
            .mapNotNull { img ->
                img.attr("data-src").ifBlank { img.attr("src") }.takeIf { it.startsWith("http") }
            }
            .distinct()
    }
}
