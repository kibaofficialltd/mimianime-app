package com.mimianime.app.data.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mimianime.app.data.model.DownloadKind
import com.mimianime.app.data.model.DownloadRecord
import com.mimianime.app.data.model.DownloadStatus
import com.mimianime.app.data.model.LibraryEntry
import com.mimianime.app.data.model.LibraryStatus
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.NovelChapterContent
import com.mimianime.app.data.model.SourceProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.dataStore by preferencesDataStore(name = "mimianime_prefs")

class LocalStore(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val libraryLock = Any()
    private val downloadLock = Any()

    private val libraryFile = File(context.filesDir, "library.json")
    private val historyFile = File(context.filesDir, "history.json")
    private val downloadsFile = File(context.filesDir, "downloads.json")
    private val novelOfflineDir = File(context.filesDir, "downloads/novels").apply { mkdirs() }
    private val mangaOfflineDir = File(context.filesDir, "downloads/manga").apply { mkdirs() }

    private val _library = MutableStateFlow<List<LibraryEntry>>(emptyList())
    val library: StateFlow<List<LibraryEntry>> = _library.asStateFlow()

    private val _history = MutableStateFlow<List<LibraryEntry>>(emptyList())
    val history: StateFlow<List<LibraryEntry>> = _history.asStateFlow()

    private val _downloads = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val downloads: StateFlow<List<DownloadRecord>> = _downloads.asStateFlow()

    init {
        scope.launch {
            _library.value = readEntries(libraryFile)
            _history.value = readEntries(historyFile)
            _downloads.value = readDownloads(downloadsFile)
        }
    }

    // Preferences
    private val keyToken = stringPreferencesKey("anilist_token")
    private val keyShowAdult = booleanPreferencesKey("show_adult")
    private val keyAudio = stringPreferencesKey("preferred_audio")
    private val keyWebtoon = booleanPreferencesKey("manga_webtoon")
    private val keyNovelFont = intPreferencesKey("novel_font_size")
    private val keyNovelTheme = stringPreferencesKey("novel_theme")
    private val keyDataSaver = booleanPreferencesKey("data_saver_mode")
    private val keyTutorialDone = booleanPreferencesKey("tutorial_completed")
    private val keyMimiPetEnabled = booleanPreferencesKey("mimi_pet_enabled")

    val anilistTokenFlow: Flow<String> = context.dataStore.data.map { it[keyToken].orEmpty() }
    val showAdultFlow: Flow<Boolean> = context.dataStore.data.map { it[keyShowAdult] ?: false }
    val preferredAudioFlow: Flow<String> = context.dataStore.data.map { it[keyAudio] ?: "sub" }
    val webtoonModeFlow: Flow<Boolean> = context.dataStore.data.map { it[keyWebtoon] ?: true }
    val novelFontSizeFlow: Flow<Int> = context.dataStore.data.map { it[keyNovelFont] ?: 18 }
    val novelThemeFlow: Flow<String> = context.dataStore.data.map { it[keyNovelTheme] ?: "VIOLET" }
    val dataSaverModeFlow: Flow<Boolean> = context.dataStore.data.map { it[keyDataSaver] ?: true }
    val tutorialCompletedFlow: Flow<Boolean> = context.dataStore.data.map { it[keyTutorialDone] ?: false }
    val mimiPetEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[keyMimiPetEnabled] ?: true }

    suspend fun setAnilistToken(token: String) {
        context.dataStore.edit { it[keyToken] = token }
    }

    suspend fun setShowAdult(show: Boolean) {
        context.dataStore.edit { it[keyShowAdult] = show }
    }

    suspend fun setPreferredAudio(audio: String) {
        context.dataStore.edit { it[keyAudio] = audio }
    }

    suspend fun setWebtoonMode(enabled: Boolean) {
        context.dataStore.edit { it[keyWebtoon] = enabled }
    }

    suspend fun setNovelFontSize(size: Int) {
        context.dataStore.edit { it[keyNovelFont] = size.coerceIn(13, 28) }
    }

    suspend fun setNovelTheme(theme: String) {
        context.dataStore.edit { it[keyNovelTheme] = theme }
    }

    suspend fun setDataSaverMode(enabled: Boolean) {
        context.dataStore.edit { it[keyDataSaver] = enabled }
    }

    suspend fun setTutorialCompleted(done: Boolean) {
        context.dataStore.edit { it[keyTutorialDone] = done }
    }

    suspend fun setMimiPetEnabled(enabled: Boolean) {
        context.dataStore.edit { it[keyMimiPetEnabled] = enabled }
    }

    // Library / Watchlist
    fun upsertLibrary(item: MediaItem, status: LibraryStatus, progress: String = "") {
        val key = "${item.category.name}:${item.id}"
        synchronized(libraryLock) {
            val current = _library.value.toMutableList()
            val idx = current.indexOfFirst { it.key == key }
            val entry = LibraryEntry(key, item, status, progress, System.currentTimeMillis())
            if (idx >= 0) current[idx] = entry else current.add(0, entry)
            _library.value = current
            writeEntries(libraryFile, current)
        }
    }

    fun removeFromLibrary(key: String) {
        synchronized(libraryLock) {
            val updated = _library.value.filterNot { it.key == key }
            _library.value = updated
            writeEntries(libraryFile, updated)
        }
    }

    fun recordHistory(item: MediaItem, progress: String) {
        val key = "${item.category.name}:${item.id}"
        synchronized(libraryLock) {
            val current = _history.value.toMutableList()
            current.removeAll { it.key == key }
            current.add(
                0,
                LibraryEntry(
                    key = key,
                    item = item,
                    status = if (item.category.isVideo) LibraryStatus.WATCHING else LibraryStatus.WATCHING,
                    progress = progress,
                    updatedAt = System.currentTimeMillis()
                )
            )
            val trimmed = current.take(40)
            _history.value = trimmed
            writeEntries(historyFile, trimmed)
        }
    }

    // Downloads
    fun upsertDownload(record: DownloadRecord) {
        synchronized(downloadLock) {
            val current = _downloads.value.toMutableList()
            val idx = current.indexOfFirst { it.id == record.id }
            if (idx >= 0) current[idx] = record else current.add(0, record)
            _downloads.value = current
            writeDownloads(downloadsFile, current)
        }
    }

    fun getDownload(id: String): DownloadRecord? = _downloads.value.firstOrNull { it.id == id }

    fun removeDownload(id: String) {
        synchronized(downloadLock) {
            val existing = _downloads.value.firstOrNull { it.id == id }
            if (existing != null && existing.localPath.isNotBlank()) {
                val f = File(existing.localPath)
                if (f.isDirectory) f.deleteRecursively() else f.delete()
            }
            val updated = _downloads.value.filterNot { it.id == id }
            _downloads.value = updated
            writeDownloads(downloadsFile, updated)
        }
    }

    fun mangaChapterDir(downloadId: String): File {
        val safe = downloadId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(mangaOfflineDir, safe).apply { mkdirs() }
    }

    fun getOfflineMangaPages(downloadId: String): List<String>? {
        val rec = getDownload(downloadId)
        if (rec?.status != DownloadStatus.COMPLETED || rec.localPath.isBlank()) return null
        val dir = File(rec.localPath)
        if (!dir.exists() || !dir.isDirectory) return null
        return dir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".jpg") || it.name.endsWith(".png") || it.name.endsWith(".webp")) }
            ?.sortedBy { it.name }
            ?.map { it.toURI().toString() }
            ?.takeIf { it.isNotEmpty() }
    }

    fun saveOfflineNovelChapter(downloadId: String, content: NovelChapterContent): File {
        val safe = downloadId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(novelOfflineDir, "$safe.json")
        val obj = JSONObject().apply {
            put("title", content.chapterTitle)
            put("paragraphs", JSONArray(content.paragraphs))
        }
        file.writeText(obj.toString())
        return file
    }

    fun getOfflineNovelChapter(downloadId: String): NovelChapterContent? {
        val safe = downloadId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(novelOfflineDir, "$safe.json")
        if (!file.exists()) return null
        return runCatching {
            val obj = JSONObject(file.readText())
            val arr = obj.optJSONArray("paragraphs") ?: JSONArray()
            val paras = buildList {
                for (i in 0 until arr.length()) add(arr.optString(i))
            }
            NovelChapterContent(obj.optString("title", "Offline Chapter"), paras)
        }.getOrNull()
    }

    private fun writeEntries(file: File, list: List<LibraryEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("key", e.key)
                put("status", e.status.name)
                put("progress", e.progress)
                put("updatedAt", e.updatedAt)
                put("item", itemToJson(e.item))
            })
        }
        file.writeText(arr.toString())
    }

    private fun readEntries(file: File): List<LibraryEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val item = jsonToItem(o.optJSONObject("item") ?: continue)
                    add(
                        LibraryEntry(
                            key = o.optString("key"),
                            item = item,
                            status = runCatching { LibraryStatus.valueOf(o.optString("status")) }
                                .getOrDefault(LibraryStatus.WATCHING),
                            progress = o.optString("progress"),
                            updatedAt = o.optLong("updatedAt")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeDownloads(file: File, list: List<DownloadRecord>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("kind", d.kind.name)
                put("mediaKey", d.mediaKey)
                put("mediaTitle", d.mediaTitle)
                put("itemTitle", d.itemTitle)
                put("category", d.category.name)
                put("coverUrl", d.coverUrl)
                put("status", d.status.name)
                put("progressPercent", d.progressPercent)
                put("bytesDownloaded", d.bytesDownloaded)
                put("totalBytes", d.totalBytes)
                put("localPath", d.localPath)
                put("subtitlePath", d.subtitlePath)
                put("publicDisplayPath", d.publicDisplayPath)
                put("errorMessage", d.errorMessage)
                put("sourceUrl", d.sourceUrl)
                put("createdAt", d.createdAt)
            })
        }
        file.writeText(arr.toString())
    }

    private fun readDownloads(file: File): List<DownloadRecord> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        DownloadRecord(
                            id = o.optString("id"),
                            kind = DownloadKind.valueOf(o.optString("kind", "VIDEO")),
                            mediaKey = o.optString("mediaKey"),
                            mediaTitle = o.optString("mediaTitle"),
                            itemTitle = o.optString("itemTitle"),
                            category = MediaCategory.fromName(o.optString("category")),
                            coverUrl = o.optString("coverUrl"),
                            status = runCatching { DownloadStatus.valueOf(o.optString("status")) }
                                .getOrDefault(DownloadStatus.FAILED),
                            progressPercent = o.optInt("progressPercent"),
                            bytesDownloaded = o.optLong("bytesDownloaded"),
                            totalBytes = o.optLong("totalBytes"),
                            localPath = o.optString("localPath"),
                            subtitlePath = o.optString("subtitlePath"),
                            publicDisplayPath = o.optString("publicDisplayPath"),
                            errorMessage = o.optString("errorMessage"),
                            sourceUrl = o.optString("sourceUrl"),
                            createdAt = o.optLong("createdAt")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun itemToJson(item: MediaItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("title", item.title)
        put("altTitle", item.altTitle)
        put("coverUrl", item.coverUrl)
        put("bannerUrl", item.bannerUrl)
        put("category", item.category.name)
        put("source", item.source.name)
        if (item.score != null) put("score", item.score)
        if (item.year != null) put("year", item.year)
        put("status", item.status)
        put("format", item.format)
        if (item.episodesOrChapters != null) put("episodesOrChapters", item.episodesOrChapters)
        put("genres", JSONArray(item.genres))
        put("isAdult", item.isAdult)
        if (item.anilistId != null) put("anilistId", item.anilistId)
        if (item.malId != null) put("malId", item.malId)
        if (item.tmdbId != null) put("tmdbId", item.tmdbId)
        if (item.tmdbMediaType != null) put("tmdbMediaType", item.tmdbMediaType)
        put("extraSlug", item.extraSlug)
    }

    private fun jsonToItem(o: JSONObject): MediaItem {
        val gArr = o.optJSONArray("genres") ?: JSONArray()
        val genres = buildList { for (i in 0 until gArr.length()) add(gArr.optString(i)) }
        return MediaItem(
            id = o.optString("id"),
            title = o.optString("title"),
            altTitle = o.optString("altTitle"),
            coverUrl = o.optString("coverUrl"),
            bannerUrl = o.optString("bannerUrl"),
            category = MediaCategory.fromName(o.optString("category")),
            source = runCatching { SourceProvider.valueOf(o.optString("source")) }
                .getOrDefault(SourceProvider.ANILIST),
            score = if (o.has("score")) o.optDouble("score") else null,
            year = if (o.has("year")) o.optInt("year") else null,
            status = o.optString("status"),
            format = o.optString("format"),
            episodesOrChapters = if (o.has("episodesOrChapters")) o.optInt("episodesOrChapters") else null,
            genres = genres,
            isAdult = o.optBoolean("isAdult", false),
            anilistId = if (o.has("anilistId")) o.optInt("anilistId") else null,
            malId = if (o.has("malId")) o.optInt("malId") else null,
            tmdbId = if (o.has("tmdbId")) o.optInt("tmdbId") else null,
            tmdbMediaType = o.optString("tmdbMediaType").takeIf { it.isNotBlank() },
            extraSlug = o.optString("extraSlug")
        )
    }
}
