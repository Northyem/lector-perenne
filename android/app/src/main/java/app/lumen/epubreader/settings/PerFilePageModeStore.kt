package app.lumen.epubreader.settings

import android.content.Context
import app.lumen.epubreader.bridge.BookFormat
import app.lumen.epubreader.bridge.PageTurnMode
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Atomic per-file persistence for page-turn mode so every imported book, comic, web gallery,
 * or extension title retains its own independent reading layout with format-specific defaults:
 * - EPUB / PDF -> VERTICAL_SCROLL
 * - CBZ / CBR -> HORIZONTAL_RTL (horizontal right-to-left)
 * - Repository items (WEB_GALLERY & extensions) -> HORIZONTAL_PAGED (horizontal left-to-right)
 */
object PerFilePageModeStore {
    private val lock = Any()
    private val overrides = ConcurrentHashMap<String, PageTurnMode>()

    @Volatile
    private var loaded = false

    private fun storeFile(context: Context): File =
        File(context.filesDir, "per_file_page_modes.json")

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val file = storeFile(context)
            if (file.exists()) {
                runCatching {
                    val obj = JSONObject(file.readText())
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val wire = obj.optString(k)
                        PageTurnMode.entries.firstOrNull { it.wire == wire }?.let {
                            overrides[k] = it
                        }
                    }
                }
            }
            loaded = true
        }
    }

    fun defaultForFormat(format: BookFormat): PageTurnMode = when (format) {
        BookFormat.EPUB, BookFormat.PDF -> PageTurnMode.VERTICAL_SCROLL
        BookFormat.CBZ, BookFormat.CBR -> PageTurnMode.HORIZONTAL_RTL
        BookFormat.WEB_GALLERY -> PageTurnMode.HORIZONTAL_PAGED
    }

    fun defaultForExtension(): PageTurnMode = PageTurnMode.HORIZONTAL_PAGED

    fun getForBook(context: Context, bookId: String, format: BookFormat): PageTurnMode {
        ensureLoaded(context)
        return overrides["book::$bookId"] ?: defaultForFormat(format)
    }

    fun getForExtension(context: Context, sourceId: String, mangaUrl: String): PageTurnMode {
        ensureLoaded(context)
        val norm = mangaUrl.trim().trimEnd('/').lowercase()
        return overrides["ext::$sourceId::$norm"]
            ?: overrides["ext::$sourceId::$mangaUrl"]
            ?: defaultForExtension()
    }

    fun setForBook(context: Context, bookId: String, mode: PageTurnMode) {
        ensureLoaded(context)
        synchronized(lock) {
            overrides["book::$bookId"] = mode
            saveLocked(context)
        }
    }

    fun setForExtension(context: Context, sourceId: String, mangaUrl: String, mode: PageTurnMode) {
        ensureLoaded(context)
        val norm = mangaUrl.trim().trimEnd('/').lowercase()
        synchronized(lock) {
            overrides["ext::$sourceId::$norm"] = mode
            saveLocked(context)
        }
    }

    fun removeBook(context: Context, bookId: String) {
        ensureLoaded(context)
        synchronized(lock) {
            if (overrides.remove("book::$bookId") != null) {
                saveLocked(context)
            }
        }
    }

    private fun saveLocked(context: Context) {
        val file = storeFile(context)
        val tmp = File(file.parentFile, ".${file.name}.tmp")
        val obj = JSONObject()
        overrides.forEach { (k, v) -> obj.put(k, v.wire) }
        runCatching {
            file.parentFile?.mkdirs()
            tmp.writeText(obj.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(obj.toString())
                tmp.delete()
            }
        }
    }
}
