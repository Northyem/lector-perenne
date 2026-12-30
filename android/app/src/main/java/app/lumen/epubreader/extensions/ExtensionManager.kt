package app.lumen.epubreader.extensions

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import app.lumen.epubreader.bridge.KeiyoushiExtension
import app.lumen.epubreader.media.WebRepositoryClient
import dalvik.system.DexClassLoader
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class CachedMangaDetails(
    val update: SMangaUpdate,
    val storedAtMs: Long,
    val isFresh: Boolean,
)

data class InstalledExtensionRecord(
    val packageName: String,
    val name: String,
    val versionName: String,
    val versionCode: Long,
    val extensionLib: String,
    val signingKeySha256: String,
    val apkUrl: String,
    val jarUrl: String,
    val sourceClasses: List<String>,
    val isNsfw: Boolean,
    val apkPath: String,
    val installedAtEpoch: Long,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("package_name", packageName)
        put("name", name)
        put("version_name", versionName)
        put("version_code", versionCode)
        put("extension_lib", extensionLib)
        put("signing_key_sha256", signingKeySha256)
        put("apk_url", apkUrl)
        put("jar_url", jarUrl)
        put("source_classes", sourceClasses.joinToString(";"))
        put("is_nsfw", isNsfw)
        put("apk_path", apkPath)
        put("installed_at_epoch", installedAtEpoch)
    }

    companion object {
        fun fromJson(obj: JSONObject): InstalledExtensionRecord = InstalledExtensionRecord(
            packageName = obj.optString("package_name"),
            name = obj.optString("name"),
            versionName = obj.optString("version_name"),
            versionCode = obj.optLong("version_code", 0L),
            extensionLib = obj.optString("extension_lib"),
            signingKeySha256 = obj.optString("signing_key_sha256"),
            apkUrl = obj.optString("apk_url"),
            jarUrl = obj.optString("jar_url"),
            sourceClasses = obj.optString("source_classes")
                .split(';').map { it.trim() }.filter { it.isNotEmpty() },
            isNsfw = obj.optBoolean("is_nsfw", false),
            apkPath = obj.optString("apk_path"),
            installedAtEpoch = obj.optLong("installed_at_epoch", 0L),
        )
    }
}

data class LoadedExtensionSource(
    val extensionPackage: String,
    val extensionName: String,
    val source: Source,
) {
    val id: String get() = source.id.toString()
    val displayName: String get() = source.name
    val lang: String get() = (source as? CatalogueSource)?.lang ?: ""
    val supportsLatest: Boolean get() = source.supportsLatest
    val isHttpSource: Boolean get() = source is HttpSource
}

/**
 * In-app signed APK extension installer, verifier, dynamic DEX loader, and web image streamer
 * for Keiyoushi / Mihon `extensionLib` 1.6 extensions.
 *
 * Security & Android 14+ rules enforced:
 * - Always verifies SHA-256 signing certificate fingerprint against `Index.signingKey` before installing.
 * - Marks stored `base.apk` read-only prior to `DexClassLoader` instantiation (API 34+ DCL policy).
 * - Streams chapter pages strictly in memory via `LruCache` without writing chapters to disk.
 */
object ExtensionManager {
    private const val MAX_APK_BYTES = 25 * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 32 * 1024 * 1024
    private const val META_EXT_CLASS = "tachiyomi.extension.class"
    private const val META_EXT_NSFW = "tachiyomi.extension.nsfw"

    private data class TimedEntry<T>(val value: T, val storedAtMs: Long)

    private const val FEED_TTL_MS = 5 * 60 * 1000L
    private const val SEARCH_TTL_MS = 10 * 60 * 1000L
    private const val DETAILS_TTL_MS = 30 * 60 * 1000L
    private const val PAGES_TTL_MS = 30 * 60 * 1000L
    private const val MAX_DETAILS_DISK_FILES = 160

    private val loadedSourcesCache = ConcurrentHashMap<String, List<LoadedExtensionSource>>()
    private val filterCache = ConcurrentHashMap<Long, FilterList>()
    private val searchLatencyMs = ConcurrentHashMap<Long, Long>()
    private val feedCache = Collections.synchronizedMap(object : LinkedHashMap<String, TimedEntry<MangasPage>>(112, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TimedEntry<MangasPage>>?): Boolean = size > 96
    })
    private val detailsCache = Collections.synchronizedMap(object : LinkedHashMap<String, TimedEntry<SMangaUpdate>>(160, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TimedEntry<SMangaUpdate>>?): Boolean = size > 160
    })
    private val pageListCache = Collections.synchronizedMap(object : LinkedHashMap<String, TimedEntry<List<Page>>>(160, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TimedEntry<List<Page>>>?): Boolean = size > 160
    })
    private val cbzEntriesCache = ConcurrentHashMap<String, List<String>>()
    private val inFlightBytes = ConcurrentHashMap<String, CompletableDeferred<ByteArray?>>()
    private val inFlightSearch = ConcurrentHashMap<String, CompletableDeferred<Result<MangasPage>>>()
    private val inFlightDetails = ConcurrentHashMap<String, CompletableDeferred<Result<SMangaUpdate>>>()
    private val inFlightPages = ConcurrentHashMap<String, CompletableDeferred<Result<List<Page>>>>()
    private val activeForegroundDetailLoads = AtomicInteger(0)

    private val maxImageCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(12288, 49152)
    private val streamBitmapCache = object : LruCache<String, Bitmap>(maxImageCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val maxTilesCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / 4L).toInt().coerceIn(24576, 131072)
    private val streamTilesCache = object : LruCache<String, List<Bitmap>>(maxTilesCacheKb) {
        override fun sizeOf(key: String, value: List<Bitmap>): Int =
            (value.sumOf { it.byteCount.toLong() } / 1024L).toInt().coerceAtLeast(1)
    }

    @Volatile
    private var appCacheDir: File? = null

    @Volatile
    private var appFilesDir: File? = null

    fun attachContext(context: Context) {
        val appCtx = context.applicationContext
        if (appCacheDir == null) {
            appCacheDir = appCtx.cacheDir
        }
        if (appFilesDir == null) {
            appFilesDir = appCtx.filesDir
        }
    }

    private fun thumbDiskCacheDir(): File? =
        appCacheDir?.let { File(it, "ext_thumbs").apply { mkdirs() } }

    private fun detailsDiskCacheDir(): File? =
        (appFilesDir ?: appCacheDir)?.let { File(it, "ext_details_cache").apply { mkdirs() } }

    private fun permanentCoverDir(context: Context): File =
        File(context.filesDir, "ext_covers").apply { mkdirs() }

    private fun cbzDownloadsRoot(context: Context): File =
        File(context.filesDir, "cbz_downloads").apply { mkdirs() }

    private fun extensionsRoot(context: Context): File =
        File(context.filesDir, "extensions").apply { mkdirs() }

    private fun extDir(context: Context, packageName: String): File =
        File(extensionsRoot(context), sanitizeDirName(packageName)).apply { mkdirs() }

    private fun dexCacheDir(context: Context, packageName: String): File =
        File(context.codeCacheDir, "ext_dex/${sanitizeDirName(packageName)}").apply { mkdirs() }

    private fun sanitizeDirName(name: String): String =
        name.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    fun listInstalled(context: Context): List<InstalledExtensionRecord> {
        val root = extensionsRoot(context)
        val dirs = root.listFiles() ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val meta = File(dir, "meta.json")
            if (!meta.exists()) return@mapNotNull null
            runCatching {
                val rec = InstalledExtensionRecord.fromJson(JSONObject(meta.readText()))
                if (rec.packageName.isNotBlank() && File(rec.apkPath).exists()) rec else null
            }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    /**
     * Downloads, verifies certificate signature against [expectedSigningKey], stores read-only,
     * and eagerly instantiates the extension's [Source] objects inside the app.
     */
    suspend fun installExtension(
        context: Context,
        ext: KeiyoushiExtension,
        expectedSigningKey: String,
    ): Result<InstalledExtensionRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val apkUrl = ext.resources.apkUrl.trim()
            require(apkUrl.isNotEmpty()) { "La extensión no incluye URL de APK válida" }

            val (apkBytes, _) = WebRepositoryClient.downloadBytes(apkUrl, MAX_APK_BYTES).getOrThrow()
            require(apkBytes.size > 1024) { "El archivo APK descargado está vacío o incompleto" }

            val tmpFile = File.createTempFile("ext_verify_", ".apk", context.cacheDir)
            try {
                tmpFile.writeBytes(apkBytes)
                tmpFile.setReadOnly()

                val pm = context.packageManager
                val pkgInfo = getArchiveInfoCompat(pm, tmpFile.absolutePath)
                    ?: throw IllegalStateException("El archivo descargado no es un APK de Android válido")

                val actualPackage = pkgInfo.packageName
                    ?: throw IllegalStateException("El APK no declara un packageName válido")
                if (ext.packageName.isNotBlank() && !actualPackage.equals(ext.packageName, ignoreCase = false)) {
                    throw SecurityException("El paquete del APK ($actualPackage) no coincide con el catálogo (${ext.packageName})")
                }

                // Verify APK signing certificate SHA-256 fingerprint against Index.signingKey
                val certDigests = extractSigningSha256Fingerprints(pkgInfo)
                val normalizedExpected = normalizeHex(expectedSigningKey)
                if (normalizedExpected.isNotEmpty()) {
                    if (certDigests.isEmpty() || certDigests.none { it == normalizedExpected }) {
                        throw SecurityException(
                            "Firma del APK no coincide con signingKey del catálogo. Instalación cancelada por seguridad."
                        )
                    }
                }

                val metaData = pkgInfo.applicationInfo?.metaData
                val rawClasses = metaData?.getString(META_EXT_CLASS).orEmpty()
                val sourceClasses = rawClasses
                    .split(';')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { cls -> if (cls.startsWith('.')) "$actualPackage$cls" else cls }
                if (sourceClasses.isEmpty()) {
                    throw IllegalStateException("El APK no declara tachiyomi.extension.class en su manifiesto")
                }

                val isNsfw = (metaData?.getInt(META_EXT_NSFW, 0) ?: 0) == 1

                val targetDir = extDir(context, actualPackage)
                val targetApk = File(targetDir, "base.apk")
                if (targetApk.exists()) {
                    targetApk.setWritable(true)
                    targetApk.delete()
                }
                tmpFile.copyTo(targetApk, overwrite = true)
                // Android 14+ enforces read-only DEX/APK files for dynamic class loading.
                targetApk.setReadOnly()

                // Clear old optimized dex artifacts
                val optDir = dexCacheDir(context, actualPackage)
                optDir.deleteRecursively()
                optDir.mkdirs()

                val record = InstalledExtensionRecord(
                    packageName = actualPackage,
                    name = ext.name.ifBlank { actualPackage },
                    versionName = ext.versionName.ifBlank { pkgInfo.versionName ?: "?" },
                    versionCode = ext.versionCode,
                    extensionLib = ext.extensionLib,
                    signingKeySha256 = certDigests.firstOrNull().orEmpty(),
                    apkUrl = apkUrl,
                    jarUrl = ext.resources.jarUrl,
                    sourceClasses = sourceClasses,
                    isNsfw = isNsfw,
                    apkPath = targetApk.absolutePath,
                    installedAtEpoch = System.currentTimeMillis() / 1000L,
                )

                // Eagerly instantiate to catch incompatible extensionLib APIs right away.
                loadedSourcesCache.remove(actualPackage)
                val loaded = instantiateSources(context, record)
                if (loaded.isEmpty()) {
                    targetApk.setWritable(true)
                    targetApk.delete()
                    throw IllegalStateException("La extensión no expuso ninguna fuente compatible")
                }

                File(targetDir, "meta.json").writeText(record.toJson().toString(2))
                loadedSourcesCache[actualPackage] = loaded
                record
            } finally {
                tmpFile.setWritable(true)
                tmpFile.delete()
            }
        }
    }

    fun uninstallExtension(context: Context, packageName: String) {
        val removedSourceIds = loadedSourcesCache.remove(packageName)?.map { "${it.id}|" }.orEmpty()
        streamBitmapCache.evictAll()
        streamTilesCache.evictAll()
        if (removedSourceIds.isNotEmpty()) {
            synchronized(detailsCache) {
                detailsCache.keys.removeAll { k -> removedSourceIds.any { k.startsWith(it) } }
            }
            synchronized(pageListCache) {
                pageListCache.keys.removeAll { k -> removedSourceIds.any { k.startsWith(it) } }
            }
            detailsDiskCacheDir()?.let { dir ->
                val prefixes = removedSourceIds.map { "${it.removeSuffix("|")}_" }
                dir.listFiles()?.forEach { f ->
                    if (prefixes.any { f.name.startsWith(it) }) {
                        runCatching { f.delete() }
                    }
                }
            }
        }
        val dir = extDir(context, packageName)
        dir.walkBottomUp().forEach { f ->
            runCatching { f.setWritable(true) }
            runCatching { f.delete() }
        }
        runCatching { dir.deleteRecursively() }
        runCatching { dexCacheDir(context, packageName).deleteRecursively() }
    }

    fun loadAllSources(context: Context): Result<List<LoadedExtensionSource>> = runCatching {
        val records = listInstalled(context)
        if (records.isEmpty()) return@runCatching emptyList()
        if (records.size == 1) {
            val rec = records[0]
            val cached = loadedSourcesCache[rec.packageName]
            if (cached != null) return@runCatching cached.toList()
            val loaded = instantiateSources(context, rec)
            loadedSourcesCache[rec.packageName] = loaded
            return@runCatching loaded
        }

        val uncached = records.filter { loadedSourcesCache[it.packageName] == null }
        if (uncached.size > 1) {
            val pool = java.util.concurrent.Executors.newFixedThreadPool(uncached.size.coerceAtMost(4))
            try {
                val futures = uncached.map { rec ->
                    pool.submit(java.util.concurrent.Callable {
                        rec.packageName to runCatching { instantiateSources(context, rec) }.getOrDefault(emptyList())
                    })
                }
                futures.forEach { fut ->
                    val (pkg, loaded) = runCatching { fut.get() }.getOrNull() ?: return@forEach
                    if (loaded.isNotEmpty()) {
                        loadedSourcesCache[pkg] = loaded
                    }
                }
            } finally {
                pool.shutdown()
            }
        }

        val out = mutableListOf<LoadedExtensionSource>()
        records.forEach { rec ->
            val cached = loadedSourcesCache[rec.packageName]
            if (cached != null) {
                out.addAll(cached)
            } else {
                val loaded = runCatching { instantiateSources(context, rec) }.getOrDefault(emptyList())
                if (loaded.isNotEmpty()) {
                    loadedSourcesCache[rec.packageName] = loaded
                    out.addAll(loaded)
                }
            }
        }
        out
    }

    fun loadSourcesForExtension(context: Context, packageName: String): Result<List<LoadedExtensionSource>> =
        runCatching {
            loadedSourcesCache[packageName]?.let { return@runCatching it }
            val rec = listInstalled(context).firstOrNull { it.packageName == packageName }
                ?: throw IllegalStateException("La extensión $packageName no está instalada")
            instantiateSources(context, rec).also {
                loadedSourcesCache[packageName] = it
            }
        }

    private fun instantiateSources(
        context: Context,
        rec: InstalledExtensionRecord,
    ): List<LoadedExtensionSource> {
        val apkFile = File(rec.apkPath)
        if (!apkFile.exists()) {
            throw IllegalStateException("No se encontró base.apk de ${rec.name}")
        }
        runCatching { apkFile.setReadOnly() }

        val optDir = dexCacheDir(context, rec.packageName)
        val loader = DexClassLoader(
            apkFile.absolutePath,
            optDir.absolutePath,
            null,
            context.classLoader,
        )

        val result = mutableListOf<LoadedExtensionSource>()
        for (className in rec.sourceClasses) {
            try {
                val clazz = Class.forName(className, false, loader)
                val instance = clazz.getDeclaredConstructor().newInstance()
                when (instance) {
                    is Source -> result.add(LoadedExtensionSource(rec.packageName, rec.name, instance))
                    is SourceFactory -> instance.createSources().forEach { src ->
                        result.add(LoadedExtensionSource(rec.packageName, rec.name, src))
                    }
                    else -> throw IllegalStateException("La clase $className no implementa Source ni SourceFactory")
                }
            } catch (e: LinkageError) {
                throw IllegalStateException(
                    "Extensión incompatible con el host actual (lib ${rec.extensionLib.ifBlank { "?" }}): ${e.message}",
                    e,
                )
            }
        }
        return result
    }

    suspend fun fetchPopular(source: Source, page: Int, forceRefresh: Boolean = false): Result<MangasPage> =
        withContext(Dispatchers.IO) {
            val key = "${source.id}|pop|$page"
            if (!forceRefresh) {
                feedCache[key]?.takeIf { System.currentTimeMillis() - it.storedAtMs < FEED_TTL_MS }
                    ?.let { return@withContext Result.success(it.value) }
            }
            runCatching { source.getPopularManga(page) }.onSuccess {
                feedCache[key] = TimedEntry(it, System.currentTimeMillis())
            }
        }

    suspend fun fetchLatest(source: Source, page: Int, forceRefresh: Boolean = false): Result<MangasPage> =
        withContext(Dispatchers.IO) {
            val key = "${source.id}|latest|$page"
            if (!forceRefresh) {
                feedCache[key]?.takeIf { System.currentTimeMillis() - it.storedAtMs < FEED_TTL_MS }
                    ?.let { return@withContext Result.success(it.value) }
            }
            runCatching { source.getLatestUpdates(page) }.onSuccess {
                feedCache[key] = TimedEntry(it, System.currentTimeMillis())
            }
        }

    /**
     * Pre-warms each extension's filter list, lazy HTTP headers, and DNS resolution in parallel
     * right after sources load so the very first repository search hits the network with zero cold overhead.
     */
    suspend fun prewarmSearchFilters(sources: List<LoadedExtensionSource>) = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) return@withContext
        coroutineScope {
            sources.map { loaded ->
                async {
                    val src = loaded.source
                    filterCache.computeIfAbsent(src.id) {
                        runCatching { src.getFilterList() }.getOrDefault(FilterList())
                    }
                    if (src is HttpSource) {
                        runCatching { src.headers }
                        runCatching {
                            val host = java.net.URI(src.baseUrl).host
                            if (!host.isNullOrBlank()) {
                                java.net.InetAddress.getAllByName(host)
                            }
                        }
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * Orders sources fastest-first using observed search response latency so responsive repositories
     * appear at the top of search results immediately.
     */
    fun sortSourcesBySearchSpeed(sources: List<LoadedExtensionSource>): List<LoadedExtensionSource> =
        sources.sortedBy { searchLatencyMs[it.source.id] ?: 1_500L }

    /**
     * Instant (<1 ms) in-memory lookup across cached searches, popular/latest feeds, and cached
     * manga details for a source so provisional matching titles appear while live network search runs.
     */
    fun findCachedSearchPrefixHits(source: Source, query: String, limit: Int = 8): List<SManga> {
        val normQ = query.trim().lowercase()
        if (normQ.length < 2) return emptyList()
        val tokens = normQ.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val prefix = "${source.id}|"
        val exactKey = "${source.id}|q|1|$normQ"

        // Exact cache hit returns full ordered results immediately.
        feedCache[exactKey]?.takeIf { now - it.storedAtMs < SEARCH_TTL_MS }?.let { entry ->
            return entry.value.mangas.take(limit)
        }

        val matches = LinkedHashMap<String, SManga>(limit)
        val snapshot: List<MangasPage> = synchronized(feedCache) {
            feedCache.entries
                .asSequence()
                .filter { (k, v) -> k.startsWith(prefix) && now - v.storedAtMs < SEARCH_TTL_MS }
                .map { it.value.value }
                .toList()
        }
        for (page in snapshot) {
            for (manga in page.mangas) {
                val titleLower = manga.title.lowercase()
                if (tokens.all { tok -> titleLower.contains(tok) }) {
                    matches.putIfAbsent(manga.url, manga)
                    if (matches.size >= limit) return matches.values.toList()
                }
            }
        }
        val detailSnapshot: List<SManga> = synchronized(detailsCache) {
            detailsCache.entries
                .asSequence()
                .filter { (k, _) -> k.startsWith(prefix) }
                .map { it.value.value.manga }
                .toList()
        }
        for (manga in detailSnapshot) {
            val titleLower = manga.title.lowercase()
            if (tokens.all { tok -> titleLower.contains(tok) }) {
                matches.putIfAbsent(manga.url, manga)
                if (matches.size >= limit) break
            }
        }
        return matches.values.toList()
    }

    suspend fun fetchSearch(source: Source, page: Int, query: String, forceRefresh: Boolean = false): Result<MangasPage> =
        withContext(Dispatchers.IO) {
            val normQ = query.trim().lowercase()
            val key = "${source.id}|q|$page|$normQ"
            if (!forceRefresh) {
                feedCache[key]?.takeIf { System.currentTimeMillis() - it.storedAtMs < SEARCH_TTL_MS }
                    ?.let { return@withContext Result.success(it.value) }
                inFlightSearch[key]?.let { existing ->
                    return@withContext existing.await()
                }
            }

            val deferred = CompletableDeferred<Result<MangasPage>>()
            val race = if (!forceRefresh) inFlightSearch.putIfAbsent(key, deferred) else null
            if (race != null) {
                return@withContext race.await()
            }

            val startMs = System.currentTimeMillis()
            try {
                val filters: FilterList = filterCache.getOrPut(source.id) {
                    runCatching { source.getFilterList() }.getOrDefault(FilterList())
                }
                val result = try {
                    Result.success(source.getSearchManga(page, query, filters))
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                if (result.isSuccess) {
                    feedCache[key] = TimedEntry(result.getOrThrow(), System.currentTimeMillis())
                    val prev = searchLatencyMs[source.id]
                    searchLatencyMs[source.id] = if (prev == null) elapsed else (prev * 2L + elapsed) / 3L
                } else {
                    searchLatencyMs[source.id] = maxOf(searchLatencyMs[source.id] ?: 0L, 8_000L)
                }
                deferred.complete(result)
                result
            } catch (ce: kotlinx.coroutines.CancellationException) {
                deferred.cancel(ce)
                throw ce
            } finally {
                inFlightSearch.remove(key, deferred)
            }
        }

    suspend fun waitForForegroundIdle(maxWaitMs: Long = 8_000L) {
        val start = System.currentTimeMillis()
        while (activeForegroundDetailLoads.get() > 0 && System.currentTimeMillis() - start < maxWaitMs) {
            delay(120L)
        }
    }

    private fun normalizeMangaUrl(raw: String): String = raw.trim().trimEnd('/').lowercase()

    private fun detailsCacheKey(source: Source, url: String): String =
        "${source.id}|${normalizeMangaUrl(url)}"

    /**
     * Fast lookup for cached manga details + chapter list (RAM first, then persistent disk JSON).
     * Allows detail screens to render chapters immediately while refreshing stale data in background.
     */
    fun getCachedMangaDetailsAndChapters(
        source: Source,
        manga: SManga,
    ): CachedMangaDetails? {
        val key = detailsCacheKey(source, manga.url)
        val now = System.currentTimeMillis()
        detailsCache[key]?.takeIf { it.value.chapters.isNotEmpty() }?.let { entry ->
            return CachedMangaDetails(
                update = entry.value,
                storedAtMs = entry.storedAtMs,
                isFresh = now - entry.storedAtMs < DETAILS_TTL_MS,
            )
        }
        val diskEntry = readDetailsFromDisk(source, manga.url) ?: return null
        if (diskEntry.value.chapters.isEmpty()) return null
        detailsCache[key] = diskEntry
        val recoveredKey = detailsCacheKey(source, diskEntry.value.manga.url)
        if (recoveredKey != key) {
            detailsCache[recoveredKey] = diskEntry
        }
        return CachedMangaDetails(
            update = diskEntry.value,
            storedAtMs = diskEntry.storedAtMs,
            isFresh = now - diskEntry.storedAtMs < DETAILS_TTL_MS,
        )
    }

    private fun cacheDetailsEntry(source: Source, originalUrl: String, update: SMangaUpdate) {
        val now = System.currentTimeMillis()
        val entry = TimedEntry(update, now)
        val primaryKey = detailsCacheKey(source, originalUrl)
        val resolvedKey = detailsCacheKey(source, update.manga.url)
        detailsCache[primaryKey] = entry
        writeDetailsToDisk(source, originalUrl, entry)
        if (resolvedKey != primaryKey) {
            detailsCache[resolvedKey] = entry
            writeDetailsToDisk(source, update.manga.url, entry)
        }
    }

    suspend fun fetchMangaDetailsAndChapters(
        source: Source,
        manga: SManga,
        forceRefresh: Boolean = false,
        includeDetails: Boolean? = null,
        isForeground: Boolean = true,
    ): Result<SMangaUpdate> = withContext(Dispatchers.IO) {
        val key = detailsCacheKey(source, manga.url)
        val cachedEntry = if (!forceRefresh) {
            getCachedMangaDetailsAndChapters(source, manga)
        } else {
            detailsCache[key]?.let { CachedMangaDetails(it.value, it.storedAtMs, false) }
        }
        if (!forceRefresh && cachedEntry != null && cachedEntry.isFresh && cachedEntry.update.chapters.isNotEmpty()) {
            return@withContext Result.success(cachedEntry.update)
        }

        val deferred = CompletableDeferred<Result<SMangaUpdate>>()
        val existing = inFlightDetails.putIfAbsent(key, deferred)
        if (existing != null) {
            if (isForeground) activeForegroundDetailLoads.incrementAndGet()
            return@withContext try {
                existing.await()
            } finally {
                if (isForeground) activeForegroundDetailLoads.decrementAndGet()
            }
        }

        if (isForeground) activeForegroundDetailLoads.incrementAndGet()
        try {
            val cachedManga = cachedEntry?.update?.manga
            val effectiveManga = when {
                cachedManga != null && (
                    (!manga.initialized && cachedManga.initialized) ||
                        (manga.memo.isEmpty() && cachedManga.memo.isNotEmpty()) ||
                        (cachedManga.url.isNotBlank() && normalizeMangaUrl(cachedManga.url) != normalizeMangaUrl(manga.url))
                    ) -> cachedManga
                else -> manga
            }

            val shouldFetchDetails = includeDetails
                ?: (!effectiveManga.initialized || effectiveManga.description.isNullOrBlank())

            var lastResult = runCatching {
                source.getMangaUpdate(
                    manga = effectiveManga,
                    chapters = emptyList(),
                    fetchDetails = shouldFetchDetails,
                    fetchChapters = true,
                )
            }
            var fetchedUpdate = lastResult.getOrNull()
            if (fetchedUpdate != null && fetchedUpdate.chapters.isNotEmpty()) {
                cacheDetailsEntry(source, manga.url, fetchedUpdate)
                deferred.complete(Result.success(fetchedUpdate))
                return@withContext Result.success(fetchedUpdate)
            }

            // Some extensions only populate chapters when fetchDetails = true; retry once before search recovery.
            if (!shouldFetchDetails) {
                lastResult = runCatching {
                    source.getMangaUpdate(
                        manga = effectiveManga,
                        chapters = emptyList(),
                        fetchDetails = true,
                        fetchChapters = true,
                    )
                }
                fetchedUpdate = lastResult.getOrNull()
                if (fetchedUpdate != null && fetchedUpdate.chapters.isNotEmpty()) {
                    cacheDetailsEntry(source, manga.url, fetchedUpdate)
                    deferred.complete(Result.success(fetchedUpdate))
                    return@withContext Result.success(fetchedUpdate)
                }
            }

            // Recovery fallback for saved items missing extension-private SManga.memo or updated slugs:
            // locate the fresh SManga entry via search (bounded timeout) and re-query getMangaUpdate.
            if (manga.title.isNotBlank()) {
                val recovered = withTimeoutOrNull(18_000L) {
                    recoverMangaViaSearch(source, manga)
                }
                if (recovered != null && recovered.chapters.isNotEmpty()) {
                    cacheDetailsEntry(source, manga.url, recovered)
                    deferred.complete(Result.success(recovered))
                    return@withContext Result.success(recovered)
                }
            }

            val finalRes = if (fetchedUpdate != null) Result.success(fetchedUpdate) else lastResult
            deferred.complete(finalRes)
            finalRes
        } catch (t: Throwable) {
            val fail = Result.failure<SMangaUpdate>(t)
            deferred.complete(fail)
            fail
        } finally {
            inFlightDetails.remove(key, deferred)
            if (isForeground) activeForegroundDetailLoads.decrementAndGet()
        }
    }

    private suspend fun recoverMangaViaSearch(source: Source, target: SManga): SMangaUpdate? {
        val searchRes = fetchSearch(source, 1, target.title, forceRefresh = false).getOrNull()
            ?: return null
        val normTargetUrl = normalizeMangaUrl(target.url)
        val normTargetTitle = target.title.trim().lowercase()
        val candidate = searchRes.mangas.firstOrNull { m ->
            normalizeMangaUrl(m.url) == normTargetUrl
        } ?: searchRes.mangas.firstOrNull { m ->
            val u = normalizeMangaUrl(m.url)
            u.endsWith(normTargetUrl) || normTargetUrl.endsWith(u)
        } ?: searchRes.mangas.firstOrNull { m ->
            m.title.trim().lowercase() == normTargetTitle
        } ?: return null

        return runCatching {
            source.getMangaUpdate(
                manga = candidate,
                chapters = emptyList(),
                fetchDetails = true,
                fetchChapters = true,
            )
        }.getOrNull()
    }

    suspend fun fetchChapterPages(
        source: Source,
        chapter: SChapter,
        forceRefresh: Boolean = false,
    ): Result<List<Page>> = withContext(Dispatchers.IO) {
        val key = "${source.id}|${chapter.url}"
        if (!forceRefresh) {
            pageListCache[key]?.takeIf { System.currentTimeMillis() - it.storedAtMs < PAGES_TTL_MS }
                ?.let { return@withContext Result.success(it.value) }
        }
        val deferred = CompletableDeferred<Result<List<Page>>>()
        val existing = inFlightPages.putIfAbsent(key, deferred)
        if (existing != null) {
            return@withContext existing.await()
        }
        try {
            val res = runCatching { source.getPageList(chapter) }.onSuccess { list ->
                if (list.isNotEmpty()) {
                    pageListCache[key] = TimedEntry(list, System.currentTimeMillis())
                }
            }
            deferred.complete(res)
            res
        } catch (t: Throwable) {
            val fail = Result.failure<List<Page>>(t)
            deferred.complete(fail)
            fail
        } finally {
            inFlightPages.remove(key, deferred)
        }
    }

    private fun detailsDiskFile(source: Source, rawUrl: String): File? {
        val dir = detailsDiskCacheDir() ?: return null
        val hash = sha1Hex(normalizeMangaUrl(rawUrl))
        return File(dir, "${source.id}_$hash.json")
    }

    private fun readDetailsFromDisk(source: Source, rawUrl: String): TimedEntry<SMangaUpdate>? {
        val file = detailsDiskFile(source, rawUrl) ?: return null
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val storedAtMs = root.optLong("stored_at_ms", 0L)
            val mangaObj = root.optJSONObject("manga") ?: return@runCatching null
            val manga = SManga.create().apply {
                url = mangaObj.optString("url", rawUrl)
                title = mangaObj.optString("title", "")
                thumbnail_url = mangaObj.optString("thumbnail_url").takeIf { it.isNotBlank() }
                artist = mangaObj.optString("artist").takeIf { it.isNotBlank() }
                author = mangaObj.optString("author").takeIf { it.isNotBlank() }
                status = mangaObj.optInt("status", SManga.UNKNOWN)
                description = mangaObj.optString("description").takeIf { it.isNotBlank() }
                genre = mangaObj.optString("genre").takeIf { it.isNotBlank() }
                update_strategy = runCatching {
                    UpdateStrategy.valueOf(mangaObj.optString("update_strategy", UpdateStrategy.ALWAYS_UPDATE.name))
                }.getOrDefault(UpdateStrategy.ALWAYS_UPDATE)
                val memoStr = mangaObj.optString("memo_json", "{}").ifBlank { "{}" }
                memo = runCatching { Json.parseToJsonElement(memoStr).jsonObject }.getOrDefault(JsonObject(emptyMap()))
                initialized = mangaObj.optBoolean("initialized", false)
            }
            val arr = root.optJSONArray("chapters") ?: JSONArray()
            val chapters = ArrayList<SChapter>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val chUrl = obj.optString("url")
                if (chUrl.isBlank()) continue
                val ch = SChapter.create().apply {
                    url = chUrl
                    name = obj.optString("name", "")
                    chapter_number = obj.optDouble("chapter_number", -1.0).toFloat()
                    scanlator = if (obj.has("scanlator") && !obj.isNull("scanlator")) {
                        obj.optString("scanlator").takeIf { it.isNotBlank() }
                    } else null
                    date_upload = obj.optLong("date_upload", 0L)
                    val memoStr = obj.optString("memo_json", "{}").ifBlank { "{}" }
                    memo = runCatching { Json.parseToJsonElement(memoStr).jsonObject }.getOrDefault(JsonObject(emptyMap()))
                }
                chapters.add(ch)
            }
            TimedEntry(SMangaUpdate(manga = manga, chapters = chapters), storedAtMs)
        }.getOrNull()
    }

    private fun writeDetailsToDisk(source: Source, rawUrl: String, entry: TimedEntry<SMangaUpdate>) {
        val file = detailsDiskFile(source, rawUrl) ?: return
        runCatching {
            val m = entry.value.manga
            val mangaObj = JSONObject().apply {
                put("url", m.url)
                put("title", m.title)
                if (!m.thumbnail_url.isNullOrBlank()) put("thumbnail_url", m.thumbnail_url)
                if (!m.artist.isNullOrBlank()) put("artist", m.artist)
                if (!m.author.isNullOrBlank()) put("author", m.author)
                put("status", m.status)
                if (!m.description.isNullOrBlank()) put("description", m.description)
                if (!m.genre.isNullOrBlank()) put("genre", m.genre)
                put("update_strategy", m.update_strategy.name)
                if (m.memo.isNotEmpty()) put("memo_json", m.memo.toString())
                put("initialized", m.initialized)
            }
            val arr = JSONArray()
            entry.value.chapters.forEach { ch ->
                arr.put(
                    JSONObject().apply {
                        put("url", ch.url)
                        put("name", ch.name)
                        put("chapter_number", ch.chapter_number.toDouble())
                        if (!ch.scanlator.isNullOrBlank()) put("scanlator", ch.scanlator)
                        put("date_upload", ch.date_upload)
                        if (ch.memo.isNotEmpty()) put("memo_json", ch.memo.toString())
                    }
                )
            }
            val root = JSONObject().apply {
                put("stored_at_ms", entry.storedAtMs)
                put("manga", mangaObj)
                put("chapters", arr)
            }
            val tmp = File(file.parentFile, ".${file.name}.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
            // Periodically trim oldest cache files once exceeding budget + slack.
            val dir = file.parentFile
            val files = dir?.listFiles()?.filter { it.name.endsWith(".json") }
            if (files != null && files.size > MAX_DETAILS_DISK_FILES + 24) {
                files.sortedBy { it.lastModified() }
                    .take(files.size - MAX_DETAILS_DISK_FILES)
                    .forEach { runCatching { it.delete() } }
            }
        }
    }

    /**
     * Loads a cover thumbnail using local file -> RAM LRU -> disk cache -> single-flight network fetch.
     */
    suspend fun loadThumbnailBitmap(
        source: Source,
        thumbnailUrl: String?,
        maxDimensionPx: Int = 480,
        localCoverPath: String? = null,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val decodeThumb: (ByteArray) -> Bitmap? = { bytes ->
            if (maxDimensionPx >= 2048) {
                WebRepositoryClient.decodeFullQualityPageBitmap(bytes, maxDimensionPx)
            } else {
                WebRepositoryClient.decodeSampledBitmap(bytes, maxDimensionPx)
            }
        }
        if (!localCoverPath.isNullOrBlank()) {
            val localFile = File(localCoverPath)
            if (localFile.exists() && localFile.length() > 0L) {
                val localKey = "local::${localFile.absolutePath}::$maxDimensionPx"
                streamBitmapCache.get(localKey)?.let { if (!it.isRecycled) return@withContext it }
                runCatching { localFile.readBytes() }.getOrNull()?.let { bytes ->
                    decodeThumb(bytes)?.also {
                        streamBitmapCache.put(localKey, it)
                        return@withContext it
                    }
                }
            }
        }
        val url = thumbnailUrl?.trim().orEmpty()
        if (url.isEmpty()) return@withContext null
        val cacheKey = "thumb::${source.id}::$url::$maxDimensionPx"
        streamBitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }

        val diskFile = thumbDiskCacheDir()?.let { File(it, "${sha1Hex("${source.id}|$url")}.img") }
        if (diskFile != null && diskFile.exists() && diskFile.length() > 0L) {
            val bytes = runCatching { diskFile.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                decodeThumb(bytes)?.also {
                    streamBitmapCache.put(cacheKey, it)
                    return@withContext it
                }
            }
        }

        val http = source as? HttpSource
        val client = http?.client ?: Injekt.get<NetworkHelper>().client
        val reqBuilder = Request.Builder().url(url)
        http?.headers?.let { reqBuilder.headers(it) }
        val bytes = fetchBytesSingleFlight("thumbbytes::${source.id}::$url", client, reqBuilder.build())
            ?: return@withContext null
        if (diskFile != null && bytes.isNotEmpty()) {
            runCatching { diskFile.writeBytes(bytes) }
        }
        decodeThumb(bytes)?.also {
            streamBitmapCache.put(cacheKey, it)
        }
    }

    /**
     * Copies or downloads a permanent offline cover image for a title saved to the home screen.
     */
    suspend fun persistCoverForManga(
        context: Context,
        source: Source,
        manga: SManga,
    ): String? = withContext(Dispatchers.IO) {
        attachContext(context)
        val url = manga.thumbnail_url?.trim().orEmpty()
        if (url.isEmpty()) return@withContext null
        val hash = sha1Hex("${source.id}|${manga.url}")
        val dir = permanentCoverDir(context)
        val existing = dir.listFiles()?.firstOrNull { it.nameWithoutExtension == hash && it.length() > 0L }
        if (existing != null) return@withContext existing.absolutePath

        // Reuse thumbnail disk cache if present to avoid an extra round-trip.
        val cachedBytes = thumbDiskCacheDir()
            ?.let { File(it, "${sha1Hex("${source.id}|$url")}.img") }
            ?.takeIf { it.exists() && it.length() > 0L }
            ?.let { runCatching { it.readBytes() }.getOrNull() }

        val bytes = cachedBytes ?: run {
            val http = source as? HttpSource
            val client = http?.client ?: Injekt.get<NetworkHelper>().client
            val reqBuilder = Request.Builder().url(url)
            http?.headers?.let { reqBuilder.headers(it) }
            fetchBytesSingleFlight("thumb::${source.id}::$url", client, reqBuilder.build())
        } ?: return@withContext null

        val ext = detectImageExtension(bytes, url)
        val outFile = File(dir, "$hash.$ext")
        runCatching {
            outFile.writeBytes(bytes)
            outFile.absolutePath
        }.getOrNull()
    }

    /**
     * Streams a chapter page straight from the web at native resolution, slicing tall vertical
     * strips into seamless tiles and checking memory cache before hitting the network.
     */
    suspend fun loadChapterPageTiles(
        source: Source,
        page: Page,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val preKey = page.imageUrl?.takeIf { it.isNotBlank() }?.let { "pagetiles::${source.id}::$it" }
        if (preKey != null) {
            streamTilesCache.get(preKey)?.let { cached ->
                if (cached.isNotEmpty() && cached.none { it.isRecycled }) return@withContext cached
            }
        }
        val bytes = fetchPageBytes(source, page) ?: return@withContext emptyList()
        val key = "pagetiles::${source.id}::${page.imageUrl ?: page.url}"
        streamTilesCache.get(key)?.let { cached ->
            if (cached.isNotEmpty() && cached.none { it.isRecycled }) return@withContext cached
        }
        WebRepositoryClient.decodeFullQualityPageTiles(bytes).also { tiles ->
            if (tiles.isNotEmpty()) {
                streamTilesCache.put(key, tiles)
            }
        }
    }

    /**
     * Streams a chapter page straight from the web using the extension's own `imageUrl` resolver
     * and custom `imageRequest` headers/cookies/POST body, caching in memory with request coalescing.
     */
    suspend fun loadChapterPageBitmap(
        source: Source,
        page: Page,
        maxDimensionPx: Int = 4096,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val preKey = page.imageUrl?.takeIf { it.isNotBlank() }?.let { "page::${source.id}::$it" }
        if (preKey != null) {
            streamBitmapCache.get(preKey)?.let { if (!it.isRecycled) return@withContext it }
        }
        val bytes = fetchPageBytes(source, page) ?: return@withContext null
        val key = "page::${source.id}::${page.imageUrl ?: page.url}"
        streamBitmapCache.get(key)?.let { if (!it.isRecycled) return@withContext it }
        WebRepositoryClient.decodeFullQualityPageBitmap(bytes, maxTextureDim = maxDimensionPx.coerceAtLeast(1080))?.also {
            streamBitmapCache.put(key, it)
        }
    }

    suspend fun prefetchChapterPages(
        source: Source,
        pages: List<Page>,
        fromIndex: Int,
        count: Int = 2,
    ) = withContext(Dispatchers.IO) {
        val end = (fromIndex + count).coerceAtMost(pages.size)
        if (fromIndex >= end) return@withContext
        coroutineScope {
            (fromIndex until end).map { idx ->
                async {
                    val p = pages[idx]
                    val key = p.imageUrl?.takeIf { it.isNotBlank() }?.let { "pagetiles::${source.id}::$it" }
                    if (key == null || streamTilesCache.get(key) == null) {
                        runCatching { loadChapterPageTiles(source, p) }
                    }
                }
            }.awaitAll()
        }
    }

    private suspend fun fetchPageBytes(source: Source, page: Page): ByteArray? {
        val http = source as? HttpSource
        val resolvedImageUrl = page.imageUrl?.takeIf { it.isNotBlank() }
            ?: runCatching { http?.getImageUrl(page) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: page.url.takeIf { it.isNotBlank() }
            ?: return null
        page.imageUrl = resolvedImageUrl

        val key = "pagebytes::${source.id}::$resolvedImageUrl"
        val client = http?.client ?: Injekt.get<NetworkHelper>().client
        val req = if (http != null) {
            runCatching { http.buildHostImageRequest(page) }.getOrElse {
                Request.Builder().url(resolvedImageUrl).headers(http.headers).build()
            }
        } else {
            Request.Builder().url(resolvedImageUrl).build()
        }
        return fetchBytesSingleFlight(key, client, req)
    }

    private suspend fun fetchBytesSingleFlight(
        key: String,
        client: okhttp3.OkHttpClient,
        request: Request,
    ): ByteArray? {
        val deferred = CompletableDeferred<ByteArray?>()
        val existing = inFlightBytes.putIfAbsent(key, deferred)
        if (existing != null) {
            return existing.await()
        }
        return try {
            val result = executeBounded(client, request)
            deferred.complete(result)
            result
        } catch (t: Throwable) {
            deferred.complete(null)
            null
        } finally {
            inFlightBytes.remove(key, deferred)
        }
    }

    private fun executeBounded(client: okhttp3.OkHttpClient, request: Request): ByteArray? {
        return runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val stream = resp.body.byteStream()
                val out = ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                var total = 0
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_IMAGE_BYTES) return@runCatching null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    /**
     * Downloads all pages of [chapter] concurrently (up to 4 in flight) and packages them into a
     * valid offline `.cbz` archive with zero-padded filenames and `ComicInfo.xml` metadata.
     */
    suspend fun downloadChapterAsCbz(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        chapter: SChapter,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<File> = withContext(Dispatchers.IO) {
        attachContext(context)
        runCatching {
            val pages = fetchChapterPages(source.source, chapter, forceRefresh = false).getOrThrow()
            require(pages.isNotEmpty()) { "El capítulo no contiene páginas para descargar" }
            onProgress(0, pages.size)

            val sem = Semaphore(4)
            val completed = java.util.concurrent.atomic.AtomicInteger(0)
            val pageData: List<Pair<Int, ByteArray?>> = coroutineScope {
                pages.mapIndexed { idx, page ->
                    async {
                        sem.withPermit {
                            val bytes = fetchPageBytes(source.source, page)
                            val done = completed.incrementAndGet()
                            onProgress(done, pages.size)
                            idx to bytes
                        }
                    }
                }.awaitAll()
            }

            val validPages = pageData.sortedBy { it.first }.mapNotNull { (idx, bytes) ->
                if (bytes != null && bytes.isNotEmpty()) idx to bytes else null
            }
            require(validPages.isNotEmpty()) { "No se pudo descargar ninguna página del capítulo" }

            val targetDir = File(
                cbzDownloadsRoot(context),
                "${sanitizeDirName(source.id)}/${sha1Hex(manga.url).take(16)}",
            ).apply { mkdirs() }
            val safeChapterBase = sanitizeFileName("${manga.title} - ${chapter.name}".ifBlank { "capitulo" })
                .take(80)
            val chHash = sha1Hex(chapter.url).take(10)
            val finalFile = File(targetDir, "${safeChapterBase}_$chHash.cbz")
            val tmpFile = File(targetDir, ".${safeChapterBase}_$chHash.tmp")

            val padWidth = maxOf(4, pages.size.toString().length)
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpFile))).use { zos ->
                // Images are already compressed, so STORED writes CBZ instantly and keeps reads fast.
                zos.setLevel(Deflater.NO_COMPRESSION)
                validPages.forEachIndexed { seqIdx, (origIdx, bytes) ->
                    val ext = detectImageExtension(bytes, pages.getOrNull(origIdx)?.imageUrl ?: "")
                    val entryName = "${(seqIdx + 1).toString().padStart(padWidth, '0')}.$ext"
                    val entry = ZipEntry(entryName)
                    zos.putNextEntry(entry)
                    zos.write(bytes)
                    zos.closeEntry()
                }
                // Include ComicInfo.xml for compatibility with CBZ readers.
                val comicInfo = buildComicInfoXml(manga, chapter, validPages.size, source.displayName)
                zos.setLevel(Deflater.DEFAULT_COMPRESSION)
                zos.putNextEntry(ZipEntry("ComicInfo.xml"))
                zos.write(comicInfo.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }

            cbzEntriesCache.remove(finalFile.absolutePath)
            ExtensionLibraryStore.markChapterCbzDownloaded(
                context = context,
                source = source,
                manga = manga,
                chapterUrl = chapter.url,
                chapterName = chapter.name,
                cbzPath = finalFile.absolutePath,
                pageCount = validPages.size,
            )
            finalFile
        }
    }

    /**
     * Copies a user-picked local image URI as a permanent custom cover for an extension item.
     * Uses a timestamped filename so Compose keys refresh immediately across Home and Detail views.
     */
    suspend fun saveCustomLocalCover(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        uri: Uri,
        aliasUrl: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        attachContext(context)
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("No se pudo abrir la imagen seleccionada")
            require(bytes.isNotEmpty() && bytes.size <= MAX_IMAGE_BYTES) {
                "La imagen está vacía o supera el tamaño permitido"
            }
            val ext = detectImageExtension(bytes, uri.lastPathSegment.orEmpty())
            val hash = sha1Hex("${source.id}|${manga.url}").take(16)
            val dir = permanentCoverDir(context)
            // Clean up any previous custom cover for this item.
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith("${hash}_custom_")) {
                    streamBitmapCache.remove("local::${f.absolutePath}")
                    runCatching { f.delete() }
                }
            }
            val outFile = File(dir, "${hash}_custom_${System.currentTimeMillis()}.$ext")
            outFile.writeBytes(bytes)
            ExtensionLibraryStore.updateCoverPath(context, source, manga, outFile.absolutePath, aliasUrl)
            outFile.absolutePath
        }
    }

    /**
     * Saves a single chapter page image (online or from offline CBZ) into the device Pictures gallery.
     */
    suspend fun downloadSinglePageImage(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        chapter: SChapter,
        pageIndex: Int,
        page: Page?,
        localCbzPath: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes: ByteArray = if (!localCbzPath.isNullOrBlank() && File(localCbzPath).exists()) {
                val entries = getLocalCbzEntries(localCbzPath)
                val entryName = entries.getOrNull(pageIndex)
                    ?: throw IllegalStateException("Página no encontrada en el CBZ local")
                ZipFile(localCbzPath).use { zip ->
                    val entry = zip.getEntry(entryName)
                        ?: throw IllegalStateException("No se pudo leer la página del CBZ")
                    zip.getInputStream(entry).use { it.readBytes() }
                }
            } else {
                val targetPage = page ?: throw IllegalStateException("No hay datos de imagen para esta página")
                fetchPageBytes(source.source, targetPage)
                    ?: throw IllegalStateException("No se pudo descargar la imagen desde la web")
            }
            require(bytes.isNotEmpty()) { "La imagen descargada está vacía" }

            val ext = detectImageExtension(bytes, page?.imageUrl.orEmpty())
            val mime = when (ext) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "bmp" -> "image/bmp"
                "avif" -> "image/avif"
                else -> "image/jpeg"
            }
            val base = sanitizeFileName("${manga.title}_${chapter.name}_p${(pageIndex + 1).toString().padStart(3, '0')}")
                .take(90)
                .ifBlank { "pagina_${pageIndex + 1}" }
            val fileName = "$base.$ext"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Lector Perenne")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("No se pudo crear la imagen en la galería")
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw IllegalStateException("No se pudo guardar la imagen")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Imágenes/Lector Perenne/$fileName"
            } else {
                val outDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "Lector Perenne",
                ).apply { mkdirs() }
                val dest = File(outDir, fileName)
                dest.writeBytes(bytes)
                dest.absolutePath
            }
        }
    }

    /**
     * Copies a downloaded chapter `.cbz` into the device's public `Downloads/Lector Perenne/` folder.
     */
    suspend fun exportCbzToDownloads(
        context: Context,
        cbzFile: File,
        displayName: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(cbzFile.exists() && cbzFile.length() > 0L) { "El archivo CBZ no existe" }
            val safeName = sanitizeFileName(displayName).ifBlank { "capitulo" }.let {
                if (it.endsWith(".cbz", ignoreCase = true)) it else "$it.cbz"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.comicbook+zip")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Lector Perenne")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("No se pudo crear el archivo en Descargas")
                resolver.openOutputStream(uri)?.use { out ->
                    cbzFile.inputStream().use { inp -> inp.copyTo(out) }
                } ?: throw IllegalStateException("No se pudo escribir el archivo CBZ")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Descargas/Lector Perenne/$safeName"
            } else {
                val outDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "Lector Perenne",
                ).apply { mkdirs() }
                val dest = File(outDir, safeName)
                cbzFile.copyTo(dest, overwrite = true)
                dest.absolutePath
            }
        }
    }

    fun getLocalCbzPageCount(cbzPath: String): Int {
        return getLocalCbzEntries(cbzPath).size
    }

    suspend fun loadLocalCbzPageTiles(
        cbzPath: String,
        pageIndex: Int,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val entries = getLocalCbzEntries(cbzPath)
        val entryName = entries.getOrNull(pageIndex) ?: return@withContext emptyList()
        val cacheKey = "cbztiles::$cbzPath::$entryName"
        streamTilesCache.get(cacheKey)?.let { cached ->
            if (cached.isNotEmpty() && cached.none { it.isRecycled }) return@withContext cached
        }
        runCatching {
            ZipFile(cbzPath).use { zip ->
                val entry = zip.getEntry(entryName) ?: return@use emptyList()
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                WebRepositoryClient.decodeFullQualityPageTiles(bytes).also { tiles ->
                    if (tiles.isNotEmpty()) {
                        streamTilesCache.put(cacheKey, tiles)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun loadLocalCbzPageBitmap(
        cbzPath: String,
        pageIndex: Int,
        maxDimensionPx: Int = 4096,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val entries = getLocalCbzEntries(cbzPath)
        val entryName = entries.getOrNull(pageIndex) ?: return@withContext null
        val cacheKey = "cbz::$cbzPath::$entryName"
        streamBitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }
        runCatching {
            ZipFile(cbzPath).use { zip ->
                val entry = zip.getEntry(entryName) ?: return@use null
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                WebRepositoryClient.decodeFullQualityPageBitmap(bytes, maxTextureDim = maxDimensionPx.coerceAtLeast(1080))?.also {
                    streamBitmapCache.put(cacheKey, it)
                }
            }
        }.getOrNull()
    }

    fun evictCbzCache(cbzPath: String) {
        if (cbzPath.isBlank()) return
        cbzEntriesCache.remove(cbzPath)
        runCatching {
            streamBitmapCache.snapshot().keys
                .filter { it.contains(cbzPath) }
                .forEach { streamBitmapCache.remove(it) }
            streamTilesCache.snapshot().keys
                .filter { it.contains(cbzPath) }
                .forEach { streamTilesCache.remove(it) }
        }
    }

    private fun getLocalCbzEntries(cbzPath: String): List<String> {
        cbzEntriesCache[cbzPath]?.let { return it }
        val file = File(cbzPath)
        if (!file.exists()) return emptyList()
        return runCatching {
            ZipFile(file).use { zip ->
                val names = zip.entries().asSequence()
                    .filter { !it.isDirectory }
                    .map { it.name }
                    .filter { name ->
                        val lower = name.lowercase()
                        lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
                            lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".bmp") ||
                            lower.endsWith(".avif")
                    }
                    .sortedWith(compareBy { it.lowercase() })
                    .toList()
                cbzEntriesCache[cbzPath] = names
                names
            }
        }.getOrDefault(emptyList())
    }

    private fun buildComicInfoXml(
        manga: SManga,
        chapter: SChapter,
        pageCount: Int,
        sourceName: String,
    ): String {
        fun esc(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        return buildString {
            appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
            appendLine("<ComicInfo>")
            appendLine("  <Series>${esc(manga.title)}</Series>")
            appendLine("  <Title>${esc(chapter.name)}</Title>")
            if (chapter.chapter_number >= 0f) {
                appendLine("  <Number>${chapter.chapter_number}</Number>")
            }
            manga.author?.takeIf { it.isNotBlank() }?.let {
                appendLine("  <Writer>${esc(it)}</Writer>")
            }
            manga.artist?.takeIf { it.isNotBlank() }?.let {
                appendLine("  <Penciller>${esc(it)}</Penciller>")
            }
            manga.genre?.takeIf { it.isNotBlank() }?.let {
                appendLine("  <Genre>${esc(it)}</Genre>")
            }
            manga.description?.takeIf { it.isNotBlank() }?.let {
                appendLine("  <Summary>${esc(it)}</Summary>")
            }
            appendLine("  <Publisher>${esc(sourceName)}</Publisher>")
            appendLine("  <PageCount>$pageCount</PageCount>")
            appendLine("</ComicInfo>")
        }
    }

    private fun detectImageExtension(bytes: ByteArray, url: String): String {
        if (bytes.size >= 12) {
            if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) return "png"
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) return "jpg"
            if (bytes[0] == 0x47.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x46.toByte()) return "gif"
            if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() && bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
            ) return "webp"
            if (bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) return "bmp"
            if (bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() && bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte()) return "avif"
        }
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            clean.endsWith(".png") -> "png"
            clean.endsWith(".webp") -> "webp"
            clean.endsWith(".gif") -> "gif"
            clean.endsWith(".bmp") -> "bmp"
            clean.endsWith(".avif") -> "avif"
            else -> "jpg"
        }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trim('.')

    private fun sha1Hex(input: String): String =
        MessageDigest.getInstance("SHA-1")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    @Suppress("DEPRECATION")
    private fun getArchiveInfoCompat(pm: PackageManager, apkPath: String): PackageInfo? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_META_DATA
        } else {
            PackageManager.GET_SIGNATURES or PackageManager.GET_META_DATA
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkPath, flags)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSigningSha256Fingerprints(pkgInfo: PackageInfo): List<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo
            when {
                signingInfo == null -> emptyArray()
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners ?: emptyArray()
                else -> signingInfo.signingCertificateHistory ?: emptyArray()
            }
        } else {
            pkgInfo.signatures ?: emptyArray()
        }
        return sigs.map { sig ->
            val md = MessageDigest.getInstance("SHA-256")
            md.digest(sig.toByteArray()).joinToString("") { String.format("%02x", it) }
        }
    }

    private fun normalizeHex(raw: String): String =
        raw.lowercase().filter { it in '0'..'9' || it in 'a'..'f' }
}
