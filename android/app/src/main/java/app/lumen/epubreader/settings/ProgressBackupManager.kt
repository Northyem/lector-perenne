package app.lumen.epubreader.settings

import android.content.Context
import app.lumen.epubreader.bridge.BookFormat
import app.lumen.epubreader.bridge.LibraryBook
import app.lumen.epubreader.bridge.LumenBridge
import app.lumen.epubreader.extensions.ExtensionLibraryStore
import app.lumen.epubreader.extensions.SavedExtensionItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

data class LocalProgressBackupRecord(
    val title: String,
    val format: String,
    val progressPercent: Int,
    val overallProgress: Float,
    val chapterIndex: Int,
    val blockIndex: Int,
    val segmentIndex: Int,
    val pageIndex: Int,
    val scrollFraction: Float,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("format", format)
        put("progress_percent", progressPercent)
        put("overall_progress", overallProgress.toDouble())
        put("chapter_index", chapterIndex)
        put("block_index", blockIndex)
        put("segment_index", segmentIndex)
        put("page_index", pageIndex)
        put("scroll_fraction", scrollFraction.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject): LocalProgressBackupRecord? {
            val title = obj.optString("title").trim()
            if (title.isEmpty()) return null
            val overall = obj.optDouble("overall_progress", -1.0).toFloat()
            val pct = obj.optInt("progress_percent", if (overall >= 0f) (overall * 100f).roundToInt() else 0)
                .coerceIn(0, 100)
            return LocalProgressBackupRecord(
                title = title,
                format = obj.optString("format", BookFormat.EPUB.wire).ifBlank { BookFormat.EPUB.wire },
                progressPercent = pct,
                overallProgress = if (overall >= 0f) overall.coerceIn(0f, 1f) else (pct / 100f),
                chapterIndex = obj.optInt("chapter_index", 0).coerceAtLeast(0),
                blockIndex = obj.optInt("block_index", 0).coerceAtLeast(0),
                segmentIndex = obj.optInt("segment_index", 0).coerceAtLeast(0),
                pageIndex = obj.optInt("page_index", 0).coerceAtLeast(0),
                scrollFraction = obj.optDouble("scroll_fraction", 0.0).toFloat().coerceIn(0f, 1f),
            )
        }
    }
}

data class OnlineChapterBackupRecord(
    val chapterUrl: String,
    val chapterName: String,
    val pageIndex: Int,
    val totalPages: Int,
    val isRead: Boolean,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("url", chapterUrl)
        if (chapterName.isNotBlank()) put("name", chapterName)
        if (pageIndex > 0) put("page", pageIndex)
        if (totalPages > 0) put("total_pages", totalPages)
        if (isRead) put("is_read", true)
    }

    companion object {
        fun fromJson(obj: JSONObject): OnlineChapterBackupRecord? {
            val url = obj.optString("url").trim()
            if (url.isEmpty()) return null
            return OnlineChapterBackupRecord(
                chapterUrl = url,
                chapterName = obj.optString("name"),
                pageIndex = obj.optInt("page", 0).coerceAtLeast(0),
                totalPages = obj.optInt("total_pages", 0).coerceAtLeast(0),
                isRead = obj.optBoolean("is_read", false),
            )
        }
    }
}

data class OnlineProgressBackupRecord(
    val title: String,
    val customTitle: String?,
    val sourceId: String,
    val extensionPackage: String,
    val extensionName: String,
    val mangaUrl: String,
    val progressPercent: Int,
    val overallProgress: Float,
    val lastChapterUrl: String?,
    val lastChapterName: String?,
    val lastChapterIndex: Int,
    val lastPageIndex: Int,
    val lastTotalPages: Int,
    val readChapters: List<OnlineChapterBackupRecord>,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        if (!customTitle.isNullOrBlank()) put("custom_title", customTitle)
        put("source_id", sourceId)
        if (extensionPackage.isNotBlank()) put("extension_package", extensionPackage)
        if (extensionName.isNotBlank()) put("extension_name", extensionName)
        put("manga_url", mangaUrl)
        put("progress_percent", progressPercent)
        put("overall_progress", overallProgress.toDouble())
        if (!lastChapterUrl.isNullOrBlank()) put("last_chapter_url", lastChapterUrl)
        if (!lastChapterName.isNullOrBlank()) put("last_chapter_name", lastChapterName)
        if (lastChapterIndex > 0) put("last_chapter_index", lastChapterIndex)
        if (lastPageIndex > 0) put("last_page_index", lastPageIndex)
        if (lastTotalPages > 0) put("last_total_pages", lastTotalPages)
        if (readChapters.isNotEmpty()) {
            val arr = JSONArray()
            readChapters.forEach { arr.put(it.toJson()) }
            put("read_chapters", arr)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): OnlineProgressBackupRecord? {
            val title = obj.optString("title").trim()
            val mangaUrl = obj.optString("manga_url").trim()
            val sourceId = obj.optString("source_id").trim()
            if (title.isEmpty() || mangaUrl.isEmpty() || sourceId.isEmpty()) return null
            val overall = obj.optDouble("overall_progress", -1.0).toFloat()
            val pct = obj.optInt("progress_percent", if (overall >= 0f) (overall * 100f).roundToInt() else 0)
                .coerceIn(0, 100)
            val chapters = mutableListOf<OnlineChapterBackupRecord>()
            val arr = obj.optJSONArray("read_chapters")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { OnlineChapterBackupRecord.fromJson(it) }?.let { chapters.add(it) }
                }
            }
            return OnlineProgressBackupRecord(
                title = title,
                customTitle = obj.optString("custom_title").takeIf { it.isNotBlank() },
                sourceId = sourceId,
                extensionPackage = obj.optString("extension_package"),
                extensionName = obj.optString("extension_name"),
                mangaUrl = mangaUrl,
                progressPercent = pct,
                overallProgress = if (overall >= 0f) overall.coerceIn(0f, 1f) else (pct / 100f),
                lastChapterUrl = obj.optString("last_chapter_url").takeIf { it.isNotBlank() },
                lastChapterName = obj.optString("last_chapter_name").takeIf { it.isNotBlank() },
                lastChapterIndex = obj.optInt("last_chapter_index", 0).coerceAtLeast(0),
                lastPageIndex = obj.optInt("last_page_index", 0).coerceAtLeast(0),
                lastTotalPages = obj.optInt("last_total_pages", 0).coerceAtLeast(0),
                readChapters = chapters,
            )
        }
    }
}

data class RestoreBackupResult(
    val localRestored: Int,
    val localPending: Int,
    val onlineRestored: Int,
) {
    val totalInBackup: Int get() = localRestored + localPending + onlineRestored
}

/**
 * Minimal, progress-only Home library backup & recovery engine.
 * Saves strictly the work names, percentages, and exact reading positions
 * needed to recover progress — no covers, descriptions, settings, or extra metadata.
 */
object ProgressBackupManager {
    private const val SCHEMA_VERSION = 1
    private const val PENDING_FILE_NAME = "pending_backup_progress.json"
    private val pendingLock = Any()

    fun suggestedBackupFileName(): String {
        val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US)
        return "LectorPerenne-progreso-${fmt.format(Date())}.json"
    }

    fun exportHomeProgressJson(
        books: List<LibraryBook>,
        savedExtensionItems: Map<String, SavedExtensionItem>,
    ): String {
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val localArray = JSONArray()
        books.forEach { book ->
            val pos = book.position
            val overall = pos.overallProgress.coerceIn(0f, 1f)
            val rec = LocalProgressBackupRecord(
                title = book.title,
                format = book.format.wire,
                progressPercent = (overall * 100f).roundToInt().coerceIn(0, 100),
                overallProgress = overall,
                chapterIndex = pos.chapterIndex,
                blockIndex = pos.blockIndex,
                segmentIndex = pos.segmentIndex,
                pageIndex = pos.pageIndex,
                scrollFraction = pos.scrollFraction.coerceIn(0f, 1f),
            )
            localArray.put(rec.toJson())
        }

        val onlineArray = JSONArray()
        savedExtensionItems.values
            .filter { it.savedToHome }
            .sortedBy { it.displayTitle.lowercase() }
            .forEach { item ->
                val overall = item.overallProgress.coerceIn(0f, 1f)
                val chapters = item.chapterProgress.values
                    .filter { it.isRead || it.lastPageIndex > 0 }
                    .map { ch ->
                        OnlineChapterBackupRecord(
                            chapterUrl = ch.chapterUrl,
                            chapterName = ch.chapterName,
                            pageIndex = ch.lastPageIndex,
                            totalPages = ch.totalPages,
                            isRead = ch.isRead,
                        )
                    }
                val rec = OnlineProgressBackupRecord(
                    title = item.title,
                    customTitle = item.customTitle?.takeIf { it.isNotBlank() },
                    sourceId = item.sourceId,
                    extensionPackage = item.extensionPackage,
                    extensionName = item.extensionName,
                    mangaUrl = item.mangaUrl,
                    progressPercent = (overall * 100f).roundToInt().coerceIn(0, 100),
                    overallProgress = overall,
                    lastChapterUrl = item.lastChapterUrl,
                    lastChapterName = item.lastChapterName,
                    lastChapterIndex = item.lastChapterIndex,
                    lastPageIndex = item.lastPageIndex,
                    lastTotalPages = item.lastTotalPages,
                    readChapters = chapters,
                )
                onlineArray.put(rec.toJson())
            }

        val root = JSONObject().apply {
            put("app", "Lector Perenne")
            put("schema", SCHEMA_VERSION)
            put("exported_at", isoFmt.format(Date()))
            put("local_items", localArray)
            put("online_items", onlineArray)
        }
        return root.toString(2)
    }

    fun restoreFromJson(
        context: Context,
        jsonText: String,
        currentBooks: List<LibraryBook>,
    ): Result<RestoreBackupResult> = runCatching {
        val root = JSONObject(jsonText.trim())
        val localArr = root.optJSONArray("local_items") ?: JSONArray()
        val onlineArr = root.optJSONArray("online_items") ?: JSONArray()

        val localRecords = buildList {
            for (i in 0 until localArr.length()) {
                localArr.optJSONObject(i)?.let { LocalProgressBackupRecord.fromJson(it) }?.let { add(it) }
            }
        }
        val onlineRecords = buildList {
            for (i in 0 until onlineArr.length()) {
                onlineArr.optJSONObject(i)?.let { OnlineProgressBackupRecord.fromJson(it) }?.let { add(it) }
            }
        }

        if (localRecords.isEmpty() && onlineRecords.isEmpty()) {
            throw IllegalArgumentException("El archivo no contiene datos de progreso válidos de Lector Perenne")
        }

        var localRestored = 0
        val unmatchedLocal = mutableListOf<LocalProgressBackupRecord>()

        for (rec in localRecords) {
            val matched = findMatchingLocalBook(currentBooks, rec)
            if (matched != null) {
                val res = LumenBridge.updateProgress(
                    bookId = matched.id,
                    chapterIndex = rec.chapterIndex,
                    blockIndex = rec.blockIndex,
                    segmentIndex = rec.segmentIndex,
                    pageIndex = rec.pageIndex,
                    scrollFraction = rec.scrollFraction,
                )
                if (res.isSuccess) {
                    localRestored++
                } else {
                    unmatchedLocal.add(rec)
                }
            } else {
                unmatchedLocal.add(rec)
            }
        }

        if (unmatchedLocal.isNotEmpty()) {
            mergePendingLocalRecords(context, unmatchedLocal)
        }

        val onlineRestored = if (onlineRecords.isNotEmpty()) {
            ExtensionLibraryStore.restoreProgressBackupItems(context, onlineRecords)
        } else {
            0
        }

        RestoreBackupResult(
            localRestored = localRestored,
            localPending = unmatchedLocal.size,
            onlineRestored = onlineRestored,
        )
    }

    /**
     * When the user imports a local book after previously restoring a backup,
     * automatically applies its pending reading progress if its title matches.
     */
    fun applyPendingProgressIfPresent(context: Context, book: LibraryBook): Boolean {
        val pending = loadPendingLocalRecords(context)
        if (pending.isEmpty()) return false
        val targetNorm = normalizeTitle(book.title)
        val idx = pending.indexOfFirst {
            normalizeTitle(it.title) == targetNorm && it.format.equals(book.format.wire, ignoreCase = true)
        }.takeIf { it >= 0 } ?: pending.indexOfFirst {
            normalizeTitle(it.title) == targetNorm
        }
        if (idx < 0) return false

        val rec = pending[idx]
        val applied = LumenBridge.updateProgress(
            bookId = book.id,
            chapterIndex = rec.chapterIndex,
            blockIndex = rec.blockIndex,
            segmentIndex = rec.segmentIndex,
            pageIndex = rec.pageIndex,
            scrollFraction = rec.scrollFraction,
        ).isSuccess

        if (applied) {
            val remaining = pending.toMutableList().apply { removeAt(idx) }
            savePendingLocalRecords(context, remaining)
        }
        return applied
    }

    fun pendingLocalCount(context: Context): Int = loadPendingLocalRecords(context).size

    private fun findMatchingLocalBook(
        books: List<LibraryBook>,
        rec: LocalProgressBackupRecord,
    ): LibraryBook? {
        val targetNorm = normalizeTitle(rec.title)
        return books.firstOrNull {
            normalizeTitle(it.title) == targetNorm && it.format.wire.equals(rec.format, ignoreCase = true)
        } ?: books.firstOrNull {
            normalizeTitle(it.title) == targetNorm
        }
    }

    private fun normalizeTitle(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun pendingFile(context: Context): File = File(context.filesDir, PENDING_FILE_NAME)

    private fun loadPendingLocalRecords(context: Context): List<LocalProgressBackupRecord> = synchronized(pendingLock) {
        val f = pendingFile(context)
        if (!f.exists()) return@synchronized emptyList()
        runCatching {
            val arr = JSONArray(f.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { LocalProgressBackupRecord.fromJson(it) }?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun mergePendingLocalRecords(context: Context, incoming: List<LocalProgressBackupRecord>) = synchronized(pendingLock) {
        val existing = loadPendingLocalRecords(context).toMutableList()
        incoming.forEach { rec ->
            val keyNorm = normalizeTitle(rec.title)
            existing.removeAll {
                normalizeTitle(it.title) == keyNorm && it.format.equals(rec.format, ignoreCase = true)
            }
            existing.add(rec)
        }
        savePendingLocalRecords(context, existing)
    }

    private fun savePendingLocalRecords(context: Context, records: List<LocalProgressBackupRecord>) = synchronized(pendingLock) {
        val f = pendingFile(context)
        if (records.isEmpty()) {
            runCatching { f.delete() }
            return@synchronized
        }
        val arr = JSONArray()
        records.forEach { arr.put(it.toJson()) }
        runCatching {
            val tmp = File(f.parentFile, "${f.name}.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(f)) {
                f.writeText(arr.toString())
                tmp.delete()
            }
        }
    }
}
