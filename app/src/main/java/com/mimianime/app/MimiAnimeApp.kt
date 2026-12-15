package com.mimianime.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.mimianime.app.data.network.HttpClient
import com.mimianime.app.data.storage.LocalStore

class MimiAnimeApp : Application(), SingletonImageLoader.Factory {

    lateinit var localStore: LocalStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        HttpClient.init(this)
        localStore = LocalStore(this)
        createNotificationChannels()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_images"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { HttpClient.client }))
            }
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                DOWNLOAD_CHANNEL_ID,
                "MimiAnime Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Offline downloads for anime, donghua, dramas, manga, and novels"
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val DOWNLOAD_CHANNEL_ID = "mimianime_downloads"
        lateinit var instance: MimiAnimeApp
            private set
    }
}
