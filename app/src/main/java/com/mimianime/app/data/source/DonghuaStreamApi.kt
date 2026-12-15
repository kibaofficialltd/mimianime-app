package com.mimianime.app.data.source

import android.util.Base64
import com.mimianime.app.data.model.EpisodeItem
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaDetail
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.model.StreamServerOption
import com.mimianime.app.data.model.VideoStreamResult
import com.mimianime.app.data.network.HttpClient
import org.jsoup.Jsoup
import java.net.URLEncoder

/**
 * Native Donghua source powered by DonghuaStream (https://donghuastream.org),
 * used alongside AniList (countryOfOrigin=CN) and AniFam.
 */
object DonghuaStreamApi {
    private const val BASE = "https://donghuastream.org"

    suspend fun search(query: String): List<MediaItem> {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val html = HttpClient.getText("$BASE/?s=$q")
        return parseGrid(html)
    }

    suspend fun fetchLatest(page: Int = 1): List<MediaItem> {
        val url = if (page <= 1) "$BASE/anime/?order=update" else "$BASE/anime/page/$page/?order=update"
        val html = HttpClient.getText(url)
        return parseGrid(html)
    }

    private fun parseGrid(html: String): List<MediaItem> {
        val doc = Jsoup.parse(html, BASE)
        val articles = doc.select("article.bs, div.listupd article")
        return articles.mapNotNull { el ->
            val a = el.selectFirst("a[href]") ?: return@mapNotNull null
            val href = a.absUrl("href").ifBlank { a.attr("href") }
            if (href.isBlank()) return@mapNotNull null
            val title = el.selectFirst("div.tt, h2[itemprop=name], a[title]")
                ?.text()?.trim()?.ifBlank { a.attr("title") }.orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val img = el.selectFirst("img")?.let {
                it.attr("data-src").ifBlank { it.attr("src") }
            }.orEmpty()
            MediaItem(
                id = "ds:$href",
                title = title,
                coverUrl = img,
                category = MediaCategory.DONGHUA,
                source = SourceProvider.DONGHUASTREAM,
                extraSlug = href
            )
        }.distinctBy { it.id }
    }

    suspend fun fetchDetailAndEpisodes(seriesUrl: String): MediaDetail {
        val url = if (seriesUrl.startsWith("http")) seriesUrl else "$BASE/${seriesUrl.trimStart('/')}"
        val html = HttpClient.getText(url)
        val doc = Jsoup.parse(html, BASE)

        val title = doc.selectFirst("h1.entry-title")?.text()?.trim().orEmpty().ifBlank { "Donghua" }
        val cover = doc.selectFirst("div.thumb img")?.let {
            it.attr("data-src").ifBlank { it.attr("src") }
        }.orEmpty()
        val desc = doc.select("div.entry-content p, div.mindesc").text().trim()
        val genres = doc.select("div.genxed a").map { it.text().trim() }.filter { it.isNotBlank() }

        val eps = doc.select("div.eplister ul li a, ul.eplister li a").mapIndexedNotNull { idx, a ->
            val href = a.absUrl("href").ifBlank { a.attr("href") }
            if (href.isBlank()) return@mapIndexedNotNull null
            val epNumStr = a.selectFirst(".epl-num")?.text()?.trim().orEmpty()
            val epNum = Regex("""(\d+(?:\.\d+)?)""").find(epNumStr)?.groupValues?.get(1)?.toDoubleOrNull()
                ?: Regex("""episode-(\d+)""", RegexOption.IGNORE_CASE).find(href)?.groupValues?.get(1)?.toDoubleOrNull()
                ?: (idx + 1).toDouble()
            val epTitle = a.selectFirst(".epl-title")?.text()?.trim().orEmpty()
                .ifBlank { "Episode ${if (epNum == epNum.toLong().toDouble()) epNum.toLong() else epNum}" }
            EpisodeItem(
                id = "ds_ep:$href",
                number = epNum,
                title = epTitle,
                source = SourceProvider.DONGHUASTREAM,
                pageUrl = href
            )
        }.sortedBy { it.number }

        val item = MediaItem(
            id = "ds:$url",
            title = title,
            coverUrl = cover,
            category = MediaCategory.DONGHUA,
            source = SourceProvider.DONGHUASTREAM,
            episodesOrChapters = eps.size.takeIf { it > 0 },
            genres = genres,
            extraSlug = url
        )
        return MediaDetail(
            item = item,
            description = desc,
            episodes = eps
        )
    }

    suspend fun resolveEpisodeStream(episodePageUrl: String): VideoStreamResult {
        val html = HttpClient.getText(episodePageUrl)
        val doc = Jsoup.parse(html, BASE)

        val servers = mutableListOf<StreamServerOption>()
        doc.select("select.mirror option[value]").forEachIndexed { idx, opt ->
            val b64 = opt.attr("value").trim()
            if (b64.isBlank()) return@forEachIndexed
            val label = opt.text().trim().ifBlank { "Mirror ${idx + 1}" }
            val decoded = runCatching {
                String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
            }.getOrNull().orEmpty()
            val iframeSrc = Jsoup.parse(decoded).selectFirst("iframe")?.attr("src")?.let { src ->
                when {
                    src.startsWith("//") -> "https:$src"
                    src.startsWith("http") -> src
                    else -> ""
                }
            }.orEmpty()
            if (iframeSrc.isNotBlank()) {
                servers.add(
                    StreamServerOption(
                        id = "ds_srv_$idx",
                        label = label,
                        isNative = false,
                        embedUrl = iframeSrc
                    )
                )
            }
        }

        if (servers.isEmpty()) {
            doc.selectFirst("div.player-embed iframe, #pembed iframe")?.attr("src")?.let { src ->
                val full = if (src.startsWith("//")) "https:$src" else src
                if (full.isNotBlank()) {
                    servers.add(StreamServerOption("ds_srv_0", "Default Player", false, full))
                }
            }
        }

        val primary = servers.firstOrNull()?.embedUrl.orEmpty()
        return VideoStreamResult(
            embedUrl = primary,
            isHls = false,
            isIframeOnly = true,
            serverLabel = servers.firstOrNull()?.label ?: "DonghuaStream",
            servers = servers
        )
    }
}
