package com.mimianime.app.data.source

import com.mimianime.app.data.model.EpisodeItem
import com.mimianime.app.data.model.SkipInterval
import com.mimianime.app.data.model.SourceProvider
import com.mimianime.app.data.model.StreamQualityOption
import com.mimianime.app.data.model.StreamServerOption
import com.mimianime.app.data.model.SubtitleTrack
import com.mimianime.app.data.model.VideoStreamResult
import com.mimianime.app.data.network.HttpClient
import kotlinx.coroutines.async
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Integrates every streaming & helper API used by the MimiAnime website:
 * - Railway Server 1 (AniFam): /api/anifam/search, /anime/{id}, /episodes/{id}, /play
 * - Railway Server 1 Alt (MiruDL): /api/catalog/search, /api/catalog/episodes, /api/mirudl/play
 * - MegaPlay Server 2: https://megaplay.buzz/stream/ani/{anilistId}/{ep}/{sub|dub}
 * - AniSkip: https://api.aniskip.com/v2/skip-times/{malId}/{ep}
 * - Jikan v4: https://api.jikan.moe/v4/anime/{malId}/episodes
 */
object MimiAnimeStreamingApi {
    private const val RAILWAY_BASE = "https://app-decompiling-production.up.railway.app"
    private const val JIKAN_BASE = "https://api.jikan.moe/v4"
    private const val ANISKIP_BASE = "https://api.aniskip.com/v2"

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    private fun normalizeTitle(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), "")

    suspend fun findAnifamAnimeId(
        titles: List<String>,
        anilistId: Int?,
        malId: Int?
    ): Int? = kotlinx.coroutines.coroutineScope {
        val seen = mutableSetOf<Int>()
        val queries = titles.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(2)
        var firstFallbackId: Int? = null

        for (q in queries) {
            val resp = kotlinx.coroutines.withTimeoutOrNull(5000) {
                runCatching {
                    HttpClient.getJsonObject("$RAILWAY_BASE/api/anifam/search?q=${enc(q)}")
                }.getOrNull()
            } ?: continue
            val data = resp.optJSONArray("data") ?: continue
            val normQ = normalizeTitle(q)

            val candidates = buildList {
                for (i in 0 until data.length()) {
                    val o = data.optJSONObject(i) ?: continue
                    val id = o.optInt("id", -1)
                    if (id > 0 && seen.add(id)) add(o)
                }
            }.sortedByDescending { o ->
                val t1 = normalizeTitle(o.optString("title"))
                val t2 = normalizeTitle(o.optString("title_romaji"))
                val t3 = normalizeTitle(o.optString("title_jp"))
                when {
                    t1 == normQ || t2 == normQ || t3 == normQ -> 3
                    t1.contains(normQ) || t2.contains(normQ) -> 2
                    else -> 1
                }
            }

            // Fast path: if search already returned an exact normalized title match, return immediately (saves 3 extra HTTP calls)
            candidates.firstOrNull { o ->
                val t1 = normalizeTitle(o.optString("title"))
                val t2 = normalizeTitle(o.optString("title_romaji"))
                val t3 = normalizeTitle(o.optString("title_jp"))
                t1 == normQ || t2 == normQ || t3 == normQ
            }?.let { exact ->
                return@coroutineScope exact.optInt("id")
            }

            if (firstFallbackId == null && candidates.isNotEmpty()) {
                firstFallbackId = candidates.first().optInt("id")
            }

            // Check top 3 candidates in parallel with a 4.5s timeout instead of 24 sequential calls
            val topChecks = candidates.take(3).map { cand ->
                val cid = cand.optInt("id")
                async {
                    val detail = kotlinx.coroutines.withTimeoutOrNull(4500) {
                        runCatching {
                            HttpClient.getJsonObject("$RAILWAY_BASE/api/anifam/anime/$cid")
                        }.getOrNull()
                    }
                    cid to detail
                }
            }
            for (job in topChecks) {
                val (cid, detail) = job.await()
                if (detail != null) {
                    val alMatch = anilistId != null && detail.optInt("anilist_id", -1) == anilistId
                    val malMatch = malId != null && detail.optInt("mal_id", -1) == malId
                    if (alMatch || malMatch) return@coroutineScope cid
                }
            }
            if (firstFallbackId != null) return@coroutineScope firstFallbackId
        }
        firstFallbackId
    }

    suspend fun fetchAnifamEpisodes(anifamAnimeId: Int): List<EpisodeItem> {
        val resp = HttpClient.getJsonObject("$RAILWAY_BASE/api/anifam/episodes/$anifamAnimeId")
        val arr = resp.optJSONArray("data") ?: resp.optJSONArray("episodes") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val ep = arr.optJSONObject(i) ?: continue
                val epId = ep.optInt("id", -1)
                if (epId <= 0) continue
                val num = ep.optDouble("number", (i + 1).toDouble())
                add(
                    EpisodeItem(
                        id = "anifam_$epId",
                        number = num,
                        title = ep.optString("title").ifBlank { "Episode ${formatEpNum(num)}" },
                        thumbnail = ep.optString("thumbnail").takeIf { it != "null" }.orEmpty(),
                        isFiller = ep.optBoolean("is_filler", false),
                        source = SourceProvider.ANIFAM,
                        anifamEpisodeId = epId,
                        hasSub = ep.optBoolean("has_sub", true),
                        hasDub = ep.optBoolean("has_dub", false)
                    )
                )
            }
        }
    }

    suspend fun playAnifamEpisode(
        anifamEpisodeId: Int,
        track: String = "sub",
        serverIndex: Int? = null
    ): VideoStreamResult {
        val payload = JSONObject().apply {
            put("episodeId", anifamEpisodeId)
            put("track", track)
            if (serverIndex != null) put("serverIndex", serverIndex)
        }
        val resp = HttpClient.postJson("$RAILWAY_BASE/api/anifam/play", payload)
        val status = resp.optString("status")
        if (status != "ready") {
            throw IllegalStateException("Episode not ready on AniFam ($status)")
        }

        val rawStreamUrl = resp.optString("streamUrl").ifBlank {
            val proxy = resp.optString("proxyHlsUrl")
            if (proxy.startsWith("http")) proxy else if (proxy.isNotBlank()) "$RAILWAY_BASE$proxy" else ""
        }
        val proxyHls = resp.optString("proxyHlsUrl").let {
            if (it.startsWith("http")) it else if (it.isNotBlank()) "$RAILWAY_BASE$it" else ""
        }
        val embedUrl = resp.optString("embedUrl").ifBlank { resp.optString("iframeUrl") }
        val mode = resp.optString("mode")

        val headersMap = mutableMapOf<String, String>()
        resp.optJSONObject("mediaHeaders")?.let { mh ->
            mh.keys().forEach { k ->
                val v = mh.optString(k)
                if (v.isNotBlank()) headersMap[k] = v
            }
        }

        val subs = buildList {
            val arr = resp.optJSONArray("subtitles") ?: return@buildList
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val rawUrl = s.optString("url").ifBlank {
                    val p = s.optString("proxyUrl")
                    if (p.startsWith("http")) p else if (p.isNotBlank()) "$RAILWAY_BASE$p" else ""
                }
                if (rawUrl.isNotBlank()) {
                    add(
                        SubtitleTrack(
                            lang = s.optString("lang", "en"),
                            label = s.optString("label", "Subtitle"),
                            url = rawUrl,
                            isDefault = s.optBoolean("default", false)
                        )
                    )
                }
            }
        }

        val qualities = buildList {
            val arr = resp.optJSONArray("qualities") ?: return@buildList
            for (i in 0 until arr.length()) {
                val q = arr.optJSONObject(i) ?: continue
                val h = q.optInt("height", 0)
                if (h > 0) {
                    add(StreamQualityOption(label = "${h}p", height = h, url = q.optString("url")))
                }
            }
        }

        val servers = buildList {
            val arr = resp.optJSONArray("servers") ?: return@buildList
            for (i in 0 until arr.length()) {
                val sv = arr.optJSONObject(i) ?: continue
                add(
                    StreamServerOption(
                        id = "anifam_srv_${sv.optInt("index", i)}",
                        label = sv.optString("label", "Server ${i + 1}"),
                        isNative = sv.optBoolean("isNative", true)
                    )
                )
            }
        }

        val finalStream = rawStreamUrl.ifBlank { proxyHls }
        return VideoStreamResult(
            streamUrl = finalStream,
            downloadUrl = finalStream,
            embedUrl = embedUrl,
            isHls = mode == "hls" || finalStream.contains(".m3u8"),
            isIframeOnly = finalStream.isBlank() && embedUrl.isNotBlank(),
            serverLabel = resp.optJSONObject("server")?.optString("label", "AniFam") ?: "AniFam",
            headers = headersMap,
            subtitles = subs,
            qualities = qualities,
            servers = servers
        )
    }

    suspend fun searchMirudlId(titles: List<String>): String? {
        for (q in titles.map { it.trim() }.filter { it.isNotBlank() }.distinct()) {
            val resp = runCatching {
                HttpClient.getJsonObject("$RAILWAY_BASE/api/catalog/search?provider=mirudl&q=${enc(q)}")
            }.getOrNull() ?: continue
            val items = resp.optJSONArray("items") ?: continue
            if (items.length() > 0) {
                val normQ = normalizeTitle(q)
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    if (normalizeTitle(item.optString("title")) == normQ) {
                        return item.optString("id")
                    }
                }
                return items.optJSONObject(0)?.optString("id")
            }
        }
        return null
    }

    suspend fun fetchMirudlEpisodes(mirudlAnimeId: String): List<EpisodeItem> {
        val resp = HttpClient.getJsonObject(
            "$RAILWAY_BASE/api/catalog/episodes?provider=mirudl&animeId=${enc(mirudlAnimeId)}"
        )
        val arr = resp.optJSONArray("episodes") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val ep = arr.optJSONObject(i) ?: continue
                val eid = ep.optString("id")
                if (eid.isBlank()) continue
                val num = ep.optDouble("number", (i + 1).toDouble())
                add(
                    EpisodeItem(
                        id = "mirudl_$eid",
                        number = num,
                        title = ep.optString("title").ifBlank { "Episode ${formatEpNum(num)}" },
                        thumbnail = ep.optString("thumbnail"),
                        isFiller = ep.optBoolean("isFiller", false),
                        source = SourceProvider.MIRUDL,
                        mirudlEpisodeId = eid,
                        hasSub = true,
                        hasDub = true
                    )
                )
            }
        }
    }

    suspend fun playMirudlEpisode(
        mirudlEpisodeId: String,
        track: String = "sub",
        quality: String = "auto"
    ): VideoStreamResult {
        val lang = if (track == "dub") "eng" else "jpn"
        val resp = HttpClient.getJsonObject(
            "$RAILWAY_BASE/api/mirudl/play?episodeId=${enc(mirudlEpisodeId)}&lang=$lang&quality=${enc(quality)}"
        )
        fun absUrl(u: String, prefix: String): String = when {
            u.startsWith("http") -> u
            u.isNotBlank() -> "$RAILWAY_BASE${if (u.startsWith("/")) u else "$prefix/$u"}"
            else -> ""
        }
        val hlsUrl = absUrl(
            resp.optString("proxySelectedHlsUrl").ifBlank { resp.optString("proxyHlsUrl") },
            "/api/proxy/hls"
        )
        val dlUrl = absUrl(resp.optString("downloadUrl"), "/api/download")
        val subs = buildList {
            val arr = resp.optJSONArray("subtitles") ?: return@buildList
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val u = absUrl(s.optString("url"), "/api/proxy/subtitle")
                if (u.isNotBlank()) {
                    add(
                        SubtitleTrack(
                            lang = s.optString("lang", "en"),
                            label = s.optString("label", "Subtitle"),
                            url = u
                        )
                    )
                }
            }
        }
        val variants = buildList {
            val arr = resp.optJSONArray("variants") ?: return@buildList
            for (i in 0 until arr.length()) {
                val v = arr.optJSONObject(i) ?: continue
                val lbl = v.optString("label")
                val h = lbl.filter { it.isDigit() }.toIntOrNull() ?: 0
                if (lbl.isNotBlank()) add(StreamQualityOption(lbl, h))
            }
        }
        return VideoStreamResult(
            streamUrl = hlsUrl,
            downloadUrl = dlUrl.ifBlank { hlsUrl },
            isHls = true,
            isIframeOnly = false,
            serverLabel = "MiruDL (Server 1 Alt)",
            subtitles = subs,
            qualities = variants
        )
    }

    fun megaPlayEmbedUrl(anilistId: Int, episodeNumber: Int, track: String = "sub"): String {
        val t = if (track == "dub") "dub" else "sub"
        return "https://megaplay.buzz/stream/ani/$anilistId/$episodeNumber/$t"
    }

    suspend fun fetchJikanEpisodes(malId: Int, page: Int = 1): List<EpisodeItem> {
        val resp = runCatching {
            HttpClient.getJsonObject("$JIKAN_BASE/anime/$malId/episodes?page=$page")
        }.getOrNull() ?: return emptyList()
        val arr = resp.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val num = o.optInt("mal_id", i + 1).toDouble()
                add(
                    EpisodeItem(
                        id = "jikan_${malId}_${num.toInt()}",
                        number = num,
                        title = o.optString("title").ifBlank { "Episode ${num.toInt()}" },
                        isFiller = o.optBoolean("filler", false),
                        source = SourceProvider.ANILIST
                    )
                )
            }
        }
    }

    suspend fun fetchAniSkip(malId: Int, episodeNumber: Int): SkipInterval? {
        return runCatching {
            val resp = HttpClient.getJsonObject(
                "$ANISKIP_BASE/skip-times/$malId/$episodeNumber?types[]=op&episodeLength=0"
            )
            if (!resp.optBoolean("found", false)) return@runCatching null
            val arr = resp.optJSONArray("results") ?: return@runCatching null
            val first = arr.optJSONObject(0) ?: return@runCatching null
            val interval = first.optJSONObject("interval") ?: return@runCatching null
            SkipInterval(
                startSeconds = interval.optDouble("startTime", 0.0),
                endSeconds = interval.optDouble("endTime", 0.0),
                type = first.optString("skipType", "op")
            )
        }.getOrNull()
    }

    private fun formatEpNum(n: Double): String =
        if (n == n.toLong().toDouble()) n.toLong().toString() else n.toString()
}
