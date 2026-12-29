package app.lumen.epubreader.media

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Thread-safe PDF page renderer backed by Android's built-in [PdfRenderer]
 * with an in-memory LRU cache keyed by file path, page index, and target width.
 */
object PdfPageRenderer {
    private val renderMutex = Mutex()
    private var openPath: String? = null
    private var openPfd: ParcelFileDescriptor? = null
    private var openRenderer: PdfRenderer? = null

    private val maxCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / 6L).toInt().coerceIn(16384, 98304)
    private val pageCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    /**
     * Inspects a PDF file, returning its exact page count and optionally rendering
     * page 0 as a PNG cover thumbnail saved to [coverOutputFile].
     */
    suspend fun extractMetadataAndCover(
        pdfPath: String,
        coverOutputFile: File,
        coverWidthPx: Int = 480,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(pdfPath)
            if (!file.exists()) {
                throw IllegalStateException("Archivo PDF no encontrado")
            }
            renderMutex.withLock {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount
                        if (count <= 0) {
                            throw IllegalStateException("El PDF no contiene páginas")
                        }
                        renderer.openPage(0).use { page ->
                            val scale = coverWidthPx.toFloat() / page.width.coerceAtLeast(1).toFloat()
                            val targetW = coverWidthPx.coerceAtLeast(120)
                            val targetH = (page.height * scale).roundToInt().coerceIn(120, 1280)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            coverOutputFile.parentFile?.mkdirs()
                            FileOutputStream(coverOutputFile).use { out ->
                                bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
                            }
                            bmp.recycle()
                        }
                        count
                    }
                }
            }
        }
    }

    suspend fun getPageCount(pdfPath: String): Int = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            runCatching {
                ensureRenderer(pdfPath).pageCount
            }.getOrDefault(0)
        }
    }

    /**
     * Renders [pageIndex] into a crisp white-backed [Bitmap] scaled to [targetWidthPx]
     * with OOM fallback so high-DPI PDF pages stay sharp without crashing.
     */
    suspend fun renderPage(
        pdfPath: String,
        pageIndex: Int,
        targetWidthPx: Int = 2160,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val safeWidth = targetWidthPx.coerceIn(720, 3000)
        val bucketWidth = ((safeWidth + 63) / 64) * 64
        val cacheKey = "$pdfPath::$pageIndex::$bucketWidth"
        pageCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        renderMutex.withLock {
            pageCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }
            runCatching {
                val renderer = ensureRenderer(pdfPath)
                if (pageIndex !in 0 until renderer.pageCount) return@runCatching null
                renderer.openPage(pageIndex).use { page ->
                    val rawW = page.width.coerceAtLeast(1).toFloat()
                    val rawH = page.height.coerceAtLeast(1).toFloat()
                    var requestedW = bucketWidth
                    while (requestedW >= 720) {
                        var scale = requestedW.toFloat() / rawW
                        val maxHeight = 4096f
                        if (rawH * scale > maxHeight) {
                            scale = maxHeight / rawH
                        }
                        val targetW = (rawW * scale).roundToInt().coerceAtLeast(1)
                        val targetH = (rawH * scale).roundToInt().coerceAtLeast(1)
                        try {
                            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pageCache.put(cacheKey, bitmap)
                            return@use bitmap
                        } catch (_: OutOfMemoryError) {
                            requestedW /= 2
                        }
                    }
                    null
                }
            }.getOrNull()
        }
    }

    fun evictBook(pdfPath: String) {
        val snapshot = pageCache.snapshot()
        snapshot.keys.filter { it.startsWith("$pdfPath::") }.forEach { pageCache.remove(it) }
        if (openPath == pdfPath) {
            closeCurrentLocked()
        }
    }

    private fun ensureRenderer(pdfPath: String): PdfRenderer {
        val existing = openRenderer
        if (existing != null && openPath == pdfPath) {
            return existing
        }
        closeCurrentLocked()
        val file = File(pdfPath)
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        openPath = pdfPath
        openPfd = pfd
        openRenderer = renderer
        return renderer
    }

    private fun closeCurrentLocked() {
        runCatching { openRenderer?.close() }
        runCatching { openPfd?.close() }
        openRenderer = null
        openPfd = null
        openPath = null
    }
}
