package app.lumen.epubreader.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.security.MessageDigest

data class FetchedWebPayload(
    val finalUrl: String,
    val contentType: String,
    val bodyText: String,
)

/**
 * Lightweight HTTP client and disk cache for web image repositories (HTML galleries,
 * GitHub repositories/trees, JSON feeds, RSS/Atom/OPDS feeds, and direct image links).
 */
object WebRepositoryClient {
    private const val USER_AGENT = "LectorPerenne/1.0 (Android; Personal Reader)"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_LISTING_BYTES = 4 * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 32 * 1024 * 1024

    suspend fun fetchListing(fetchUrl: String): Result<FetchedWebPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = normalizeUrl(fetchUrl)
            var currentUrl = normalized
            var redirects = 0
            while (redirects < 6) {
                val conn = openConnection(currentUrl, accept = "application/json,application/xml,text/xml,text/html,image/*,*/*;q=0.8")
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location")
                            ?: throw IllegalStateException("Redirección sin destino (HTTP $code)")
                        currentUrl = URL(URL(currentUrl), loc).toString()
                        redirects++
                        continue
                    }
                    if (code !in 200..299) {
                        throw IllegalStateException("El servidor respondió HTTP $code")
                    }
                    val contentType = conn.contentType ?: ""
                    val lowerCt = contentType.lowercase()
                    if (lowerCt.startsWith("image/")) {
                        return@runCatching FetchedWebPayload(
                            finalUrl = currentUrl,
                            contentType = contentType,
                            bodyText = "",
                        )
                    }
                    val bytes = readBounded(conn, MAX_LISTING_BYTES)
                    val charset = extractCharset(contentType) ?: Charsets.UTF_8
                    return@runCatching FetchedWebPayload(
                        finalUrl = currentUrl,
                        contentType = contentType,
                        bodyText = String(bytes, charset),
                    )
                } finally {
                    conn.disconnect()
                }
            }
            throw IllegalStateException("Demasiadas redirecciones al abrir el enlace")
        }
    }

    suspend fun downloadBytes(rawUrl: String, maxBytes: Int = MAX_IMAGE_BYTES): Result<Pair<ByteArray, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                var currentUrl = normalizeUrl(rawUrl)
                var redirects = 0
                while (redirects < 6) {
                    val conn = openConnection(currentUrl, accept = "image/*,application/octet-stream,*/*;q=0.8")
                    try {
                        val code = conn.responseCode
                        if (code in 300..399) {
                            val loc = conn.getHeaderField("Location")
                                ?: throw IllegalStateException("Redirección sin destino (HTTP $code)")
                            currentUrl = URL(URL(currentUrl), loc).toString()
                            redirects++
                            continue
                        }
                        if (code !in 200..299) {
                            throw IllegalStateException("No se pudo descargar (HTTP $code)")
                        }
                        val ct = conn.contentType ?: ""
                        val bytes = readBounded(conn, maxBytes)
                        return@runCatching bytes to ct
                    } finally {
                        conn.disconnect()
                    }
                }
                throw IllegalStateException("Demasiadas redirecciones al descargar")
            }
        }

    /**
     * Loads an image for a web gallery, caching downloaded bytes under `dataDir/web_cache/<bookId>/<sha1>`.
     */
    suspend fun loadGalleryImageBitmap(
        dataDir: String,
        bookId: String,
        imageUrl: String,
        maxDimensionPx: Int = 4096,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val bytes = loadOrFetchGalleryBytes(dataDir, bookId, imageUrl) ?: return@withContext null
        decodeFullQualityPageBitmap(bytes, maxTextureDim = maxDimensionPx.coerceAtLeast(1080))
    }

    /**
     * Loads a web gallery image at full native quality, slicing tall vertical strips into
     * lossless horizontal tiles so GPU texture limits never force downsampling.
     */
    suspend fun loadGalleryImageTiles(
        dataDir: String,
        bookId: String,
        imageUrl: String,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val bytes = loadOrFetchGalleryBytes(dataDir, bookId, imageUrl) ?: return@withContext emptyList()
        decodeFullQualityPageTiles(bytes)
    }

    private suspend fun loadOrFetchGalleryBytes(
        dataDir: String,
        bookId: String,
        imageUrl: String,
    ): ByteArray? {
        val cacheDir = File(dataDir, "web_cache/$bookId").apply { mkdirs() }
        val cacheFile = File(cacheDir, sha1Hex(imageUrl) + ".img")
        return if (cacheFile.exists() && cacheFile.length() > 0L) {
            runCatching { cacheFile.readBytes() }.getOrNull()
        } else {
            val downloaded = downloadBytes(imageUrl).getOrNull()?.first
            if (downloaded != null && downloaded.isNotEmpty()) {
                runCatching { cacheFile.writeBytes(downloaded) }
            }
            downloaded
        }
    }

    /**
     * Downloads the first image of a web gallery into `dataDir/covers/<bookId>.<ext>`
     * so library cards display a crisp offline cover thumbnail.
     */
    suspend fun downloadAndCacheCover(
        dataDir: String,
        bookId: String,
        imageUrl: String,
    ): File? = withContext(Dispatchers.IO) {
        val (bytes, contentType) = downloadBytes(imageUrl).getOrNull() ?: return@withContext null
        if (bytes.isEmpty()) return@withContext null
        val ext = guessImageExtension(contentType, imageUrl)
        val coversDir = File(dataDir, "covers").apply { mkdirs() }
        val outFile = File(coversDir, "$bookId.$ext")
        runCatching {
            outFile.writeBytes(bytes)
            // Also seed page cache for immediate page-0 loading.
            val cacheDir = File(dataDir, "web_cache/$bookId").apply { mkdirs() }
            File(cacheDir, sha1Hex(imageUrl) + ".img").writeBytes(bytes)
            outFile
        }.getOrNull()
    }

    /**
     * Safely decodes a cover/thumbnail byte array using `inSampleSize` so list grids stay fast.
     */
    fun decodeSampledBitmap(bytes: ByteArray, maxDimensionPx: Int = 1800): Bitmap? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return@runCatching null

            var sampleSize = 1
            val largest = maxOf(width, height)
            while (largest / sampleSize > maxDimensionPx) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }

    /**
     * Decodes a reader page at native resolution (`inSampleSize = 1`) whenever it fits within
     * [maxTextureDim] and 16 MP, retrying with larger `inSampleSize` only on OOM or GPU limits.
     */
    fun decodeFullQualityPageBitmap(bytes: ByteArray, maxTextureDim: Int = 4096): Bitmap? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return@runCatching null

            var sampleSize = 1
            val maxPixels = 16_000_000L
            while (
                width / sampleSize > maxTextureDim ||
                height / sampleSize > maxTextureDim ||
                (width / sampleSize).toLong() * (height / sampleSize).toLong() > maxPixels
            ) {
                sampleSize *= 2
            }

            while (sampleSize <= 16) {
                try {
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize.coerceAtLeast(1)
                        inScaled = false
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    return@runCatching BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                } catch (_: OutOfMemoryError) {
                    sampleSize *= 2
                }
            }
            null
        }.getOrNull()
    }

    /**
     * Decodes a reader page at native width quality. Normal pages return a single full-resolution
     * bitmap (`sampleSize = 1`). Tall webtoon strips (`height > maxTextureDim` or `> 16 MP`) are
     * sliced into seamless horizontal tiles via [BitmapRegionDecoder] so every pixel stays crisp.
     */
    fun decodeFullQualityPageTiles(
        bytes: ByteArray,
        maxTileHeight: Int = 2048,
        maxTextureDim: Int = 4096,
    ): List<Bitmap> {
        if (bytes.isEmpty()) return emptyList()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return emptyList()

        // Fast path: standard manga/comic pages fit in a single GPU texture at native resolution.
        if (width <= maxTextureDim && height <= maxTextureDim && width.toLong() * height.toLong() <= 16_000_000L) {
            return listOfNotNull(decodeFullQualityPageBitmap(bytes, maxTextureDim))
        }

        // Tall webtoon strip or ultra-high-res scan: slice horizontally keeping full native width.
        var sampleSize = 1
        while (width / sampleSize > maxTextureDim) {
            sampleSize *= 2
        }

        val decoder = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)
            } else {
                @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
            }
        }.getOrNull()

        if (decoder != null) {
            try {
                while (sampleSize <= 8) {
                    val tiles = mutableListOf<Bitmap>()
                    try {
                        val effectiveW = (width / sampleSize).coerceAtLeast(1)
                        val maxPixelsPerTile = 12_000_000L
                        val targetOutTileH = minOf(
                            maxTileHeight,
                            (maxPixelsPerTile / effectiveW).toInt().coerceAtLeast(512),
                        )
                        val srcSliceH = (targetOutTileH * sampleSize).coerceAtLeast(512)
                        val opts = BitmapFactory.Options().apply {
                            inSampleSize = sampleSize
                            inScaled = false
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                        var top = 0
                        while (top < height) {
                            val bottom = minOf(top + srcSliceH, height)
                            val tile = decoder.decodeRegion(Rect(0, top, width, bottom), opts)
                            if (tile != null) {
                                tiles.add(tile)
                            }
                            top = bottom
                        }
                        if (tiles.isNotEmpty()) {
                            return tiles
                        }
                        break
                    } catch (_: OutOfMemoryError) {
                        tiles.forEach { if (!it.isRecycled) it.recycle() }
                        tiles.clear()
                        sampleSize *= 2
                    } catch (_: Throwable) {
                        tiles.forEach { if (!it.isRecycled) it.recycle() }
                        tiles.clear()
                        break
                    }
                }
            } finally {
                runCatching { decoder.recycle() }
            }
        }

        // Fallback for formats unsupported by BitmapRegionDecoder (e.g., animated GIF or exotic AVIF).
        return listOfNotNull(decodeFullQualityPageBitmap(bytes, maxTextureDim))
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Introduce un enlace válido" }
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val parsed = URL(withScheme)
        require(parsed.host.isNotBlank()) { "El enlace no contiene un dominio válido" }
        return parsed.toString()
    }

    private fun openConnection(urlStr: String, accept: String): HttpURLConnection {
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = false
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", USER_AGENT)
        conn.setRequestProperty("Accept", accept)
        return conn
    }

    private fun readBounded(conn: HttpURLConnection, limitBytes: Int): ByteArray {
        conn.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > limitBytes) {
                    throw IllegalStateException("El recurso supera el límite permitido (${limitBytes / (1024 * 1024)} MB)")
                }
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    private fun extractCharset(contentType: String): Charset? {
        val parts = contentType.split(';')
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.startsWith("charset=", ignoreCase = true)) {
                val name = trimmed.substringAfter('=').trim().trim('"')
                return runCatching { Charset.forName(name) }.getOrNull()
            }
        }
        return null
    }

    private fun guessImageExtension(contentType: String, url: String): String {
        val lowerCt = contentType.lowercase()
        return when {
            lowerCt.contains("png") -> "png"
            lowerCt.contains("webp") -> "webp"
            lowerCt.contains("gif") -> "gif"
            lowerCt.contains("bmp") -> "bmp"
            lowerCt.contains("avif") -> "avif"
            else -> {
                val lowerUrl = url.substringBefore('?').substringBefore('#').lowercase()
                when {
                    lowerUrl.endsWith(".png") -> "png"
                    lowerUrl.endsWith(".webp") -> "webp"
                    lowerUrl.endsWith(".gif") -> "gif"
                    lowerUrl.endsWith(".bmp") -> "bmp"
                    lowerUrl.endsWith(".avif") -> "avif"
                    else -> "jpg"
                }
            }
        }
    }

    private fun sha1Hex(input: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        val digest = md.digest(input.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) {
                append(String.format("%02x", b))
            }
        }
    }
}
