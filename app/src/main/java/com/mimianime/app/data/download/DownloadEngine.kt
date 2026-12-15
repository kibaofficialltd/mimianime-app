package com.mimianime.app.data.download

import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mimianime.app.MimiAnimeApp
import com.mimianime.app.R
import com.mimianime.app.data.model.ChapterItem
import com.mimianime.app.data.model.DownloadKind
import com.mimianime.app.data.model.DownloadRecord
import com.mimianime.app.data.model.DownloadStatus
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.network.HttpClient
import com.mimianime.app.data.source.MangaDexApi
import com.mimianime.app.data.source.NovelApi
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object DownloadEngine {

    fun enqueueVideoDownload(
        context: Context,
        item: MediaItem,
        episodeTitle: String,
        streamUrl: String,
        subtitleUrl: String = "",
        headers: Map<String, String> = emptyMap()
    ): String {
        val downloadId = "vid_${item.category.name}_${item.id}_${episodeTitle.hashCode()}_${System.currentTimeMillis()}"
        val record = DownloadRecord(
            id = downloadId,
            kind = DownloadKind.VIDEO,
            mediaKey = "${item.category.name}:${item.id}",
            mediaTitle = item.title,
            itemTitle = episodeTitle,
            category = item.category,
            coverUrl = item.coverUrl,
            status = DownloadStatus.QUEUED,
            sourceUrl = streamUrl
        )
        MimiAnimeApp.instance.localStore.upsertDownload(record)

        val headersJson = JSONObject(headers).toString()
        val data = Data.Builder()
            .putString(DownloadWorker.KEY_ID, downloadId)
            .putString(DownloadWorker.KEY_KIND, DownloadKind.VIDEO.name)
            .putString(DownloadWorker.KEY_MEDIA_TITLE, item.title)
            .putString(DownloadWorker.KEY_ITEM_TITLE, episodeTitle)
            .putString(DownloadWorker.KEY_URL, streamUrl)
            .putString(DownloadWorker.KEY_SUBTITLE_URL, subtitleUrl)
            .putString(DownloadWorker.KEY_HEADERS_JSON, headersJson)
            .build()

        val req = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(data)
            .addTag(downloadId)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(downloadId, ExistingWorkPolicy.KEEP, req)
        return downloadId
    }

    fun enqueueMangaChapterDownload(
        context: Context,
        item: MediaItem,
        chapter: ChapterItem
    ): String {
        val downloadId = "manga_${item.id}_${chapter.id}"
        val record = DownloadRecord(
            id = downloadId,
            kind = DownloadKind.MANGA_CHAPTER,
            mediaKey = "${item.category.name}:${item.id}",
            mediaTitle = item.title,
            itemTitle = chapter.title,
            category = item.category,
            coverUrl = item.coverUrl,
            status = DownloadStatus.QUEUED,
            sourceUrl = chapter.id
        )
        MimiAnimeApp.instance.localStore.upsertDownload(record)

        val data = Data.Builder()
            .putString(DownloadWorker.KEY_ID, downloadId)
            .putString(DownloadWorker.KEY_KIND, DownloadKind.MANGA_CHAPTER.name)
            .putString(DownloadWorker.KEY_MEDIA_TITLE, item.title)
            .putString(DownloadWorker.KEY_ITEM_TITLE, chapter.title)
            .putString(DownloadWorker.KEY_URL, if (chapter.source == com.mimianime.app.data.model.SourceProvider.MANGAPILL) chapter.url else chapter.id)
            .putString(DownloadWorker.KEY_SOURCE_NAME, chapter.source.name)
            .build()

        val req = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(data)
            .addTag(downloadId)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(downloadId, ExistingWorkPolicy.KEEP, req)
        return downloadId
    }

    fun enqueueNovelChapterDownload(
        context: Context,
        item: MediaItem,
        chapter: ChapterItem
    ): String {
        val downloadId = "novel_${item.id}_${chapter.id}"
        val record = DownloadRecord(
            id = downloadId,
            kind = DownloadKind.NOVEL_CHAPTER,
            mediaKey = "${item.category.name}:${item.id}",
            mediaTitle = item.title,
            itemTitle = chapter.title,
            category = MediaCategory.NOVEL,
            coverUrl = item.coverUrl,
            status = DownloadStatus.QUEUED,
            sourceUrl = chapter.url
        )
        MimiAnimeApp.instance.localStore.upsertDownload(record)

        val data = Data.Builder()
            .putString(DownloadWorker.KEY_ID, downloadId)
            .putString(DownloadWorker.KEY_KIND, DownloadKind.NOVEL_CHAPTER.name)
            .putString(DownloadWorker.KEY_MEDIA_TITLE, item.title)
            .putString(DownloadWorker.KEY_ITEM_TITLE, chapter.title)
            .putString(DownloadWorker.KEY_URL, chapter.url)
            .putString(DownloadWorker.KEY_SOURCE_NAME, chapter.source.name)
            .build()

        val req = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(data)
            .addTag(downloadId)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(downloadId, ExistingWorkPolicy.KEEP, req)
        return downloadId
    }

    fun cancelDownload(context: Context, downloadId: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag(downloadId)
        val store = MimiAnimeApp.instance.localStore
        store.getDownload(downloadId)?.let {
            store.upsertDownload(it.copy(status = DownloadStatus.CANCELLED))
        }
    }
}

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val store = MimiAnimeApp.instance.localStore

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_ID) ?: return Result.failure()
        val kind = runCatching {
            DownloadKind.valueOf(inputData.getString(KEY_KIND) ?: "VIDEO")
        }.getOrDefault(DownloadKind.VIDEO)
        val mediaTitle = inputData.getString(KEY_MEDIA_TITLE).orEmpty()
        val itemTitle = inputData.getString(KEY_ITEM_TITLE).orEmpty()
        val url = inputData.getString(KEY_URL).orEmpty()
        val subUrl = inputData.getString(KEY_SUBTITLE_URL).orEmpty()
        val headersJson = inputData.getString(KEY_HEADERS_JSON).orEmpty()
        val sourceName = inputData.getString(KEY_SOURCE_NAME).orEmpty()

        setForeground(createForegroundInfo(id, "$mediaTitle - $itemTitle", 0))
        updateRecord(id) { it.copy(status = DownloadStatus.DOWNLOADING, progressPercent = 0) }

        return try {
            when (kind) {
                DownloadKind.VIDEO -> downloadVideo(id, mediaTitle, itemTitle, url, subUrl, headersJson)
                DownloadKind.MANGA_CHAPTER -> downloadMangaChapter(id, mediaTitle, itemTitle, url, sourceName)
                DownloadKind.NOVEL_CHAPTER -> downloadNovelChapter(id, mediaTitle, itemTitle, url, sourceName)
            }
            Result.success()
        } catch (e: Exception) {
            updateRecord(id) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = e.message ?: "Download failed"
                )
            }
            Result.failure()
        }
    }

    private suspend fun downloadVideo(
        id: String,
        mediaTitle: String,
        itemTitle: String,
        url: String,
        subUrl: String,
        headersJson: String
    ) {
        val headers = mutableMapOf<String, String>()
        if (headersJson.isNotBlank()) {
            runCatching {
                val obj = JSONObject(headersJson)
                obj.keys().forEach { k -> headers[k] = obj.optString(k) }
            }
        }

        val videosDir = File(applicationContext.filesDir, "downloads/videos").apply { mkdirs() }
        val safeBase = sanitizeFilename("${mediaTitle}_$itemTitle")
        val isHls = url.contains(".m3u8", ignoreCase = true) || url.contains("/proxy/hls", ignoreCase = true)
        val ext = if (isHls) "ts" else "mp4"
        val outFile = File(videosDir, "${safeBase}_${System.currentTimeMillis()}.$ext")

        var totalBytes = 0L
        if (isHls) {
            totalBytes = downloadHlsToFile(id, "$mediaTitle - $itemTitle", url, headers, outFile)
        } else {
            totalBytes = downloadDirectToFile(id, "$mediaTitle - $itemTitle", url, headers, outFile)
        }

        var localSubPath = ""
        if (subUrl.isNotBlank()) {
            runCatching {
                val subText = HttpClient.getText(subUrl, headers)
                val subFile = File(videosDir, "${safeBase}_${System.currentTimeMillis()}.vtt")
                subFile.writeText(subText)
                localSubPath = subFile.absolutePath
            }
        }

        // Export copy to /Downloads/MimiAnime/Videos so it is visible in the phone's Downloads folder
        val publicPath = exportToPublicDownloads(
            subDir = "MimiAnime/Videos",
            fileName = "$safeBase.$ext",
            mimeType = if (ext == "mp4") "video/mp4" else "video/mp2t",
            sourceFile = outFile
        )

        updateRecord(id) {
            it.copy(
                status = DownloadStatus.COMPLETED,
                progressPercent = 100,
                bytesDownloaded = totalBytes,
                totalBytes = totalBytes,
                localPath = outFile.absolutePath,
                subtitlePath = localSubPath,
                publicDisplayPath = publicPath
            )
        }
    }

    private suspend fun downloadDirectToFile(
        id: String,
        notifTitle: String,
        url: String,
        headers: Map<String, String>,
        outFile: File
    ): Long {
        val builder = Request.Builder().url(url).header("User-Agent", HttpClient.USER_AGENT)
        headers.forEach { (k, v) -> builder.header(k, v) }
        HttpClient.client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("Empty body")
            val total = body.contentLength()
            var downloaded = 0L
            var lastPct = -1
            body.byteStream().use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        if (isStopped) throw IllegalStateException("Cancelled")
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 99) else 0
                        if (pct != lastPct) {
                            lastPct = pct
                            updateRecord(id) {
                                it.copy(
                                    progressPercent = pct,
                                    bytesDownloaded = downloaded,
                                    totalBytes = total.coerceAtLeast(downloaded)
                                )
                            }
                            setForegroundAsync(createForegroundInfo(id, notifTitle, pct))
                        }
                    }
                }
            }
            return downloaded
        }
    }

    private suspend fun downloadHlsToFile(
        id: String,
        notifTitle: String,
        playlistUrl: String,
        headers: Map<String, String>,
        outFile: File
    ): Long {
        var activeUrl = playlistUrl
        var playlistText = HttpClient.getText(activeUrl, headers)

        // If master playlist, pick highest-bandwidth variant
        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            val lines = playlistText.lines()
            var bestBw = -1
            var bestUrl: String? = null
            for (i in lines.indices) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val nextLine = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim()
                    if (nextLine != null && bw >= bestBw) {
                        bestBw = bw
                        bestUrl = resolveRelative(activeUrl, nextLine)
                    }
                }
            }
            if (bestUrl != null) {
                activeUrl = bestUrl
                playlistText = HttpClient.getText(activeUrl, headers)
            }
        }

        val lines = playlistText.lines()
        var aesKeyBytes: ByteArray? = null
        var aesIvBytes: ByteArray? = null
        var mapUrl: String? = null
        val segments = mutableListOf<String>()

        for (raw in lines) {
            val line = raw.trim()
            if (line.isBlank()) continue
            when {
                line.startsWith("#EXT-X-KEY") -> {
                    val method = Regex("""METHOD=([^,]+)""").find(line)?.groupValues?.get(1)
                    if (method == "AES-128") {
                        val keyUri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.get(1)
                        if (keyUri != null) {
                            aesKeyBytes = downloadBytes(resolveRelative(activeUrl, keyUri), headers)
                            val ivHex = Regex("""IV=0x([0-9a-fA-F]+)""").find(line)?.groupValues?.get(1)
                            aesIvBytes = ivHex?.chunked(2)?.map { it.toInt(16).toByte() }?.toByteArray()
                        }
                    }
                }
                line.startsWith("#EXT-X-MAP") -> {
                    val mapUri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.get(1)
                    if (mapUri != null) mapUrl = resolveRelative(activeUrl, mapUri)
                }
                !line.startsWith("#") -> {
                    segments.add(resolveRelative(activeUrl, line))
                }
            }
        }

        if (segments.isEmpty()) throw IllegalStateException("No segments in HLS playlist")

        var totalBytes = 0L
        FileOutputStream(outFile).use { out ->
            if (mapUrl != null) {
                val initData = downloadBytes(mapUrl, headers)
                out.write(initData)
                totalBytes += initData.size
            }
            segments.forEachIndexed { idx, segUrl ->
                if (isStopped) throw IllegalStateException("Cancelled")
                var bytes = downloadBytes(segUrl, headers)
                if (aesKeyBytes != null) {
                    val iv = aesIvBytes ?: ByteArray(16).apply {
                        val seq = idx
                        this[12] = ((seq ushr 24) and 0xFF).toByte()
                        this[13] = ((seq ushr 16) and 0xFF).toByte()
                        this[14] = ((seq ushr 8) and 0xFF).toByte()
                        this[15] = (seq and 0xFF).toByte()
                    }
                    bytes = decryptAes128(bytes, aesKeyBytes, iv)
                }
                out.write(bytes)
                totalBytes += bytes.size

                val pct = (((idx + 1) * 100) / segments.size).coerceIn(1, 99)
                if (idx % 3 == 0 || idx == segments.lastIndex) {
                    updateRecord(id) {
                        it.copy(progressPercent = pct, bytesDownloaded = totalBytes, totalBytes = totalBytes)
                    }
                    setForegroundAsync(createForegroundInfo(id, notifTitle, pct))
                }
            }
        }
        return totalBytes
    }

    private suspend fun downloadMangaChapter(
        id: String,
        mediaTitle: String,
        itemTitle: String,
        chapterIdOrUrl: String,
        sourceName: String
    ) {
        val pages = if (sourceName == com.mimianime.app.data.model.SourceProvider.MANGAPILL.name || chapterIdOrUrl.startsWith("http")) {
            com.mimianime.app.data.source.MangaPillApi.fetchChapterPages(chapterIdOrUrl)
        } else {
            MangaDexApi.fetchChapterPages(chapterIdOrUrl, dataSaver = true)
        }
        if (pages.isEmpty()) throw IllegalStateException("No manga pages returned")
        val dir = store.mangaChapterDir(id)
        val safeSeries = sanitizeFilename(mediaTitle)
        val safeChap = sanitizeFilename(itemTitle)
        var totalBytes = 0L

        pages.forEachIndexed { idx, pageUrl ->
            if (isStopped) throw IllegalStateException("Cancelled")
            val ext = pageUrl.substringAfterLast('.', "jpg").substringBefore('?').take(4)
            val fileName = String.format("%03d.%s", idx + 1, ext)
            val bytes = downloadBytes(pageUrl, mapOf("User-Agent" to "MimiAnimeApp/1.0"))
            val out = File(dir, fileName)
            out.writeBytes(bytes)
            totalBytes += bytes.size

            exportToPublicDownloads(
                subDir = "MimiAnime/Manga/$safeSeries/$safeChap",
                fileName = fileName,
                mimeType = "image/$ext",
                sourceFile = out
            )

            val pct = (((idx + 1) * 100) / pages.size).coerceIn(1, 99)
            updateRecord(id) {
                it.copy(progressPercent = pct, bytesDownloaded = totalBytes, totalBytes = totalBytes)
            }
            setForegroundAsync(createForegroundInfo(id, "$mediaTitle - $itemTitle", pct))
        }

        updateRecord(id) {
            it.copy(
                status = DownloadStatus.COMPLETED,
                progressPercent = 100,
                bytesDownloaded = totalBytes,
                totalBytes = totalBytes,
                localPath = dir.absolutePath,
                publicDisplayPath = "Downloads/MimiAnime/Manga/$safeSeries/$safeChap"
            )
        }
    }

    private suspend fun downloadNovelChapter(
        id: String,
        mediaTitle: String,
        itemTitle: String,
        chapterUrl: String,
        sourceName: String
    ) {
        val src = runCatching {
            com.mimianime.app.data.model.SourceProvider.valueOf(sourceName)
        }.getOrDefault(com.mimianime.app.data.model.SourceProvider.FREEWEBNOVEL)

        val content = NovelApi.fetchChapterText(chapterUrl, src)
        if (content.paragraphs.isEmpty()) throw IllegalStateException("Empty chapter text")

        val jsonFile = store.saveOfflineNovelChapter(id, content)
        val txtText = buildString {
            appendLine(content.chapterTitle)
            appendLine("=".repeat(content.chapterTitle.length.coerceAtMost(40)))
            appendLine()
            content.paragraphs.forEach { p ->
                appendLine(p)
                appendLine()
            }
        }
        val safeSeries = sanitizeFilename(mediaTitle)
        val safeChap = sanitizeFilename(itemTitle)
        val tempTxt = File(applicationContext.cacheDir, "$safeChap.txt").apply { writeText(txtText) }
        val publicPath = exportToPublicDownloads(
            subDir = "MimiAnime/Novels/$safeSeries",
            fileName = "$safeChap.txt",
            mimeType = "text/plain",
            sourceFile = tempTxt
        )
        tempTxt.delete()

        val bytes = txtText.toByteArray().size.toLong()
        updateRecord(id) {
            it.copy(
                status = DownloadStatus.COMPLETED,
                progressPercent = 100,
                bytesDownloaded = bytes,
                totalBytes = bytes,
                localPath = jsonFile.absolutePath,
                publicDisplayPath = publicPath
            )
        }
    }

    private fun downloadBytes(url: String, headers: Map<String, String>): ByteArray {
        val builder = Request.Builder().url(url).header("User-Agent", HttpClient.USER_AGENT)
        headers.forEach { (k, v) -> builder.header(k, v) }
        HttpClient.client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code} fetching $url")
            return resp.body?.bytes() ?: ByteArray(0)
        }
    }

    private fun decryptAes128(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(data)
    }

    private fun resolveRelative(base: String, ref: String): String {
        return if (ref.startsWith("http://") || ref.startsWith("https://")) ref
        else URI(base).resolve(ref).toString()
    }

    private fun exportToPublicDownloads(
        subDir: String,
        fileName: String,
        mimeType: String,
        sourceFile: File
    ): String {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subDir")
                }
                val resolver = applicationContext.contentResolver
                val uri: Uri? = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    "Downloads/$subDir/$fileName"
                } else {
                    sourceFile.absolutePath
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    subDir
                ).apply { mkdirs() }
                val dest = File(dir, fileName)
                sourceFile.copyTo(dest, overwrite = true)
                dest.absolutePath
            }
        }.getOrDefault(sourceFile.absolutePath)
    }

    private fun sanitizeFilename(s: String): String =
        s.replace(Regex("[^a-zA-Z0-9._ -]"), "_").trim().take(60).ifBlank { "mimi_file" }

    private fun updateRecord(id: String, transform: (DownloadRecord) -> DownloadRecord) {
        val existing = store.getDownload(id) ?: return
        store.upsertDownload(transform(existing))
    }

    private fun createForegroundInfo(id: String, title: String, progress: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, MimiAnimeApp.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Downloading")
            .setContentText(title)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, progress, progress == 0)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                id.hashCode(),
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(id.hashCode(), notification)
        }
    }

    companion object {
        const val KEY_ID = "download_id"
        const val KEY_KIND = "kind"
        const val KEY_MEDIA_TITLE = "media_title"
        const val KEY_ITEM_TITLE = "item_title"
        const val KEY_URL = "url"
        const val KEY_SUBTITLE_URL = "subtitle_url"
        const val KEY_HEADERS_JSON = "headers_json"
        const val KEY_SOURCE_NAME = "source_name"
    }
}
