package eu.kanade.tachiyomi.network

import android.content.Context
import android.webkit.CookieManager
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.network.interceptor.UncaughtExceptionInterceptor
import eu.kanade.tachiyomi.network.interceptor.UserAgentInterceptor
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class NetworkHelper(context: Context) {
    private val appContext = context.applicationContext
    private val memoryCookies = ConcurrentHashMap<String, MutableList<Cookie>>()
    private val cookieManager: CookieManager? by lazy {
        runCatching { CookieManager.getInstance() }.getOrNull()
    }

    val cookieJar: CookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val host = url.host
            val list = memoryCookies.getOrPut(host) { mutableListOf() }
            synchronized(list) {
                cookies.forEach { incoming ->
                    list.removeAll { it.name == incoming.name && it.path == incoming.path }
                    if (incoming.expiresAt > System.currentTimeMillis()) {
                        list.add(incoming)
                    }
                }
            }
            val urlString = url.toString()
            cookieManager?.let { mgr ->
                runCatching {
                    cookies.forEach { mgr.setCookie(urlString, it.toString()) }
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val raw = cookieManager?.let { mgr ->
                runCatching { mgr.getCookie(url.toString()) }.getOrNull()
            }
            if (!raw.isNullOrEmpty()) {
                val parsed = raw.split(";").mapNotNull { Cookie.parse(url, it) }
                if (parsed.isNotEmpty()) return parsed
            }
            val now = System.currentTimeMillis()
            val matched = mutableListOf<Cookie>()
            memoryCookies.entries.forEach { (host, list) ->
                if (url.host == host || url.host.endsWith(".$host")) {
                    synchronized(list) {
                        list.removeAll { it.expiresAt <= now }
                        list.forEach { c ->
                            if (c.matches(url)) matched.add(c)
                        }
                    }
                }
            }
            return matched
        }
    }

    private val defaultUserAgent: String =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    fun defaultUserAgentProvider(): String = defaultUserAgent

    val client: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 12
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .cookieJar(cookieJar)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .cache(
                Cache(
                    directory = File(appContext.cacheDir, "network_cache"),
                    maxSize = 32L * 1024 * 1024,
                )
            )
            // Exact Mihon default interceptor order expected by Keiyoushi extensions.
            .addInterceptor(UncaughtExceptionInterceptor())
            .addInterceptor(UserAgentInterceptor(::defaultUserAgentProvider))
            .addInterceptor(CloudflareInterceptor())
            .build()
    }

    @Deprecated("The regular client handles Cloudflare by default")
    val cloudflareClient: OkHttpClient
        get() = client
}
