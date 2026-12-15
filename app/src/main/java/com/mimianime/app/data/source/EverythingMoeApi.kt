package com.mimianime.app.data.source

import com.mimianime.app.data.model.EverythingMoeEntry
import com.mimianime.app.data.network.HttpClient

/**
 * Fetches the curated otaku directory from https://everythingmoe.com/data/cache/search.json
 * and main.json metadata so users can explore top-ranked sites across Anime, Donghua, Manga,
 * Manhwa, Novel, Asian Drama, Downloads, and Apps right inside MimiAnime.
 */
object EverythingMoeApi {
    private const val SEARCH_JSON_URL = "https://everythingmoe.com/data/cache/search.json"
    private const val MAIN_JSON_URL = "https://everythingmoe.com/data/cache/main.json"

    @Volatile
    private var cachedEntries: List<EverythingMoeEntry>? = null

    suspend fun fetchDirectory(forceRefresh: Boolean = false): List<EverythingMoeEntry> {
        if (!forceRefresh) {
            cachedEntries?.let { if (it.isNotEmpty()) return it }
        }
        val arr = HttpClient.getJsonArray(SEARCH_JSON_URL)
        val mainObj = runCatching { HttpClient.getJsonObject(MAIN_JSON_URL) }.getOrNull()

        val list = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val link = o.optString("link")
                val title = o.optString("title")
                if (link.isBlank() || title.isBlank()) continue
                val id = o.optString("id")
                val type = o.optString("type").ifBlank { "other" }
                val rank = o.optString("rank")
                val icon = o.optString("icon")
                val tags = o.optString("tags")

                val mainEntry = mainObj?.optJSONObject(id)
                val positives = mainEntry?.optString("positive")
                    ?.split("#")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
                val negatives = mainEntry?.optString("negative")
                    ?.split("#")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
                val note = mainEntry?.optString("note").orEmpty()
                val mirrors = mainEntry?.optString("mirror")
                    ?.split("#")
                    ?.mapNotNull { chunk ->
                        val parts = chunk.split("<<")
                        if (parts.size == 2 && parts[1].startsWith("http")) {
                            parts[0].trim() to parts[1].trim()
                        } else null
                    } ?: emptyList()

                add(
                    EverythingMoeEntry(
                        id = id,
                        title = title,
                        link = link,
                        iconUrl = icon,
                        type = type,
                        rank = rank,
                        tags = tags,
                        positives = positives,
                        negatives = negatives,
                        mirrors = mirrors,
                        note = note
                    )
                )
            }
        }
        cachedEntries = list
        return list
    }
}
