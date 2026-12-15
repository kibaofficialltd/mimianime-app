package com.mimianime.app.data.network

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private object SmartDohDns : Dns {
    private val dnsCache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
    private val dohClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private val dohPriorityHosts = setOf(
        "api.themoviedb.org",
        "image.tmdb.org"
    )

    override fun lookup(hostname: String): List<InetAddress> {
        val now = System.currentTimeMillis()
        dnsCache[hostname]?.let { (ts, cached) ->
            if (now - ts < 5 * 60_000L && cached.isNotEmpty()) return cached
        }

        if (hostname in dohPriorityHosts) {
            resolveViaDoh(hostname)?.let {
                if (it.isNotEmpty()) {
                    dnsCache[hostname] = now to it
                    return it
                }
            }
        }

        return try {
            val sys = Dns.SYSTEM.lookup(hostname)
            val v4 = sys.filterIsInstance<Inet4Address>()
            val chosen = if (v4.isNotEmpty()) v4 else sys
            if (chosen.isNotEmpty()) dnsCache[hostname] = now to chosen
            chosen
        } catch (e: UnknownHostException) {
            resolveViaDoh(hostname)?.takeIf { it.isNotEmpty() }?.also {
                dnsCache[hostname] = now to it
            } ?: throw e
        }
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress>? {
        return try {
            val req = Request.Builder()
                .url("https://1.1.1.1/dns-query?name=$hostname&type=A")
                .header("Accept", "application/dns-json")
                .build()
            dohClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body.string()
                val ans = JSONObject(body).optJSONArray("Answer") ?: return null
                val list = mutableListOf<InetAddress>()
                for (i in 0 until ans.length()) {
                    val item = ans.getJSONObject(i)
                    if (item.optInt("type") == 1) {
                        val ip = item.optString("data")
                        if (ip.isNotBlank()) {
                            runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { list.add(it) }
                        }
                    }
                }
                list
            }
        } catch (_: Exception) {
            null
        }
    }
}

object HttpClient {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val formMediaType = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()

    @Volatile
    private var appCache: Cache? = null

    fun init(context: Context) {
        if (appCache == null) {
            val dir = File(context.cacheDir, "http_cache").apply { mkdirs() }
            appCache = Cache(dir, 50L * 1024L * 1024L)
        }
    }

    private val refererInterceptor = Interceptor { chain ->
        val orig = chain.request()
        val host = orig.url.host.lowercase()
        val builder = orig.newBuilder()
        if (host.contains("readdetectiveconan") || host.contains("mangapill")) {
            if (orig.header("Referer") == null) {
                builder.header("Referer", "https://mangapill.com/")
            }
        }
        chain.proceed(builder.build())
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .apply { appCache?.let { cache(it) } }
            .dns(SmartDohDns)
            .addInterceptor(refererInterceptor)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(14, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            val body = resp.body.string()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} for $url")
            }
            body
        }
    }

    suspend fun getJsonObject(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): JSONObject = JSONObject(getText(url, headers))

    suspend fun getJsonArray(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): JSONArray = JSONArray(getText(url, headers))

    suspend fun postJson(
        url: String,
        payload: JSONObject,
        headers: Map<String, String> = emptyMap()
    ): JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            val body = resp.body.string()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} for $url: ${body.take(180)}")
            }
            JSONObject(body)
        }
    }

    suspend fun postForm(
        url: String,
        formBody: String,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .post(formBody.toRequestBody(formMediaType))
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            val body = resp.body.string()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} for $url")
            }
            body
        }
    }
}
