package app.lumen.epubreader.extensions

import android.content.Context
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class UpdateChapterEntry(
    val id: String,
    val itemKey: String,
    val sourceId: String,
    val extensionName: String,
    val mangaUrl: String,
    val mangaTitle: String,
    val chapterUrl: String,
    val chapterName: String,
    val chapterNumber: Float = -1f,
    val dateUploadMs: Long = 0L,
    val detectedAtMs: Long = 0L,
) {
    val sortTimeMs: Long
        get() = maxOf(dateUploadMs, detectedAtMs)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("item_key", itemKey)
        put("source_id", sourceId)
        put("extension_name", extensionName)
        put("manga_url", mangaUrl)
        put("manga_title", mangaTitle)
        put("chapter_url", chapterUrl)
        put("chapter_name", chapterName)
        put("chapter_number", chapterNumber.toDouble())
        put("date_upload_ms", dateUploadMs)
        put("detected_at_ms", detectedAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): UpdateChapterEntry = UpdateChapterEntry(
            id = obj.optString("id"),
            itemKey = obj.optString("item_key"),
            sourceId = obj.optString("source_id"),
            extensionName = obj.optString("extension_name"),
            mangaUrl = obj.optString("manga_url"),
            mangaTitle = obj.optString("manga_title"),
            chapterUrl = obj.optString("chapter_url"),
            chapterName = obj.optString("chapter_name"),
            chapterNumber = obj.optDouble("chapter_number", -1.0).toFloat(),
            dateUploadMs = obj.optLong("date_upload_ms", 0L),
            detectedAtMs = obj.optLong("detected_at_ms", 0L),
        )
    }
}

sealed class NextEpisodeEstimate {
    data class Countdown(
        val nextReleaseAtMs: Long,
        val avgIntervalMs: Long,
        val sampleCount: Int,
    ) : NextEpisodeEstimate()

    data class Hiatus(val avgIntervalMs: Long) : NextEpisodeEstimate()
    data object Completed : NextEpisodeEstimate()
    data object Cancelled : NextEpisodeEstimate()
    data object Unknown : NextEpisodeEstimate()
}

object EpisodeSchedule {
    private const val MIN_VALID_EPOCH_MS = 946_684_800_000L // 2000-01-01
    private const val ONE_HOUR_MS = 3_600_000L
    private const val ONE_DAY_MS = 86_400_000L
    private const val MAX_INTERVAL_MS = 180L * ONE_DAY_MS
    private const val MAX_FUTURE_SKEW_MS = 7L * ONE_DAY_MS

    fun normalizeUploadMs(raw: Long): Long {
        if (raw <= 0L) return 0L
        return if (raw < 10_000_000_000L) raw * 1000L else raw
    }

    fun compute(
        chapters: List<SChapter>,
        mangaStatus: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): NextEpisodeEstimate {
        when (mangaStatus) {
            SManga.COMPLETED, SManga.PUBLISHING_FINISHED -> return NextEpisodeEstimate.Completed
            SManga.CANCELLED -> return NextEpisodeEstimate.Cancelled
        }

        val validDates = chapters
            .map { normalizeUploadMs(it.date_upload) }
            .filter { it in MIN_VALID_EPOCH_MS..(nowMs + MAX_FUTURE_SKEW_MS) }
            .sortedDescending()

        if (validDates.size < 2) {
            return if (mangaStatus == SManga.ON_HIATUS) {
                NextEpisodeEstimate.Hiatus(0L)
            } else {
                NextEpisodeEstimate.Unknown
            }
        }

        // Collapse batch releases uploaded within 1 hour into a single release event.
        val releaseEvents = mutableListOf<Long>()
        for (ts in validDates) {
            val prev = releaseEvents.lastOrNull()
            if (prev == null || (prev - ts) > ONE_HOUR_MS) {
                releaseEvents.add(ts)
            }
            if (releaseEvents.size >= 20) break
        }

        if (releaseEvents.size < 2) {
            return if (mangaStatus == SManga.ON_HIATUS) {
                NextEpisodeEstimate.Hiatus(0L)
            } else {
                NextEpisodeEstimate.Unknown
            }
        }

        val rawIntervals = mutableListOf<Long>()
        for (i in 0 until releaseEvents.size - 1) {
            val diff = releaseEvents[i] - releaseEvents[i + 1]
            if (diff in ONE_HOUR_MS..MAX_INTERVAL_MS) {
                rawIntervals.add(diff)
            }
        }

        if (rawIntervals.isEmpty()) {
            return if (mangaStatus == SManga.ON_HIATUS) {
                NextEpisodeEstimate.Hiatus(0L)
            } else {
                NextEpisodeEstimate.Unknown
            }
        }

        val filtered = if (rawIntervals.size >= 3) {
            val sorted = rawIntervals.sorted()
            val median = sorted[sorted.size / 2]
            val upper = (median * 3.5).toLong().coerceAtLeast(ONE_DAY_MS)
            rawIntervals.filter { it <= upper }.ifEmpty { rawIntervals }
        } else {
            rawIntervals
        }

        val avgIntervalMs = filtered.sum() / filtered.size
        if (avgIntervalMs < ONE_HOUR_MS) return NextEpisodeEstimate.Unknown

        if (mangaStatus == SManga.ON_HIATUS) {
            return NextEpisodeEstimate.Hiatus(avgIntervalMs)
        }

        val latestUploadMs = releaseEvents.first()
        return NextEpisodeEstimate.Countdown(
            nextReleaseAtMs = latestUploadMs + avgIntervalMs,
            avgIntervalMs = avgIntervalMs,
            sampleCount = filtered.size + 1,
        )
    }

    fun formatCountdown(remainingMs: Long): String {
        val totalSec = (remainingMs / 1000L).coerceAtLeast(0L)
        val days = totalSec / 86_400L
        val hours = (totalSec % 86_400L) / 3_600L
        val minutes = (totalSec % 3_600L) / 60L
        val seconds = totalSec % 60L
        return when {
            days > 0L -> "${days}d ${hours}h ${minutes.toString().padStart(2, '0')}m"
            hours > 0L -> "${hours}h ${minutes.toString().padStart(2, '0')}m ${seconds.toString().padStart(2, '0')}s"
            else -> "${minutes}m ${seconds.toString().padStart(2, '0')}s"
        }
    }

    fun formatIntervalShort(intervalMs: Long): String {
        val hours = intervalMs / ONE_HOUR_MS
        val days = intervalMs.toDouble() / ONE_DAY_MS.toDouble()
        return when {
            intervalMs < ONE_DAY_MS -> "${hours.coerceAtLeast(1L)}h"
            days < 10.0 && kotlin.math.abs(days - days.toLong()) >= 0.2 -> String.format(java.util.Locale.US, "%.1fd", days)
            else -> "${kotlin.math.round(days).toLong().coerceAtLeast(1L)}d"
        }
    }

    fun formatRelativeTimeEs(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (timestampMs <= 0L) return ""
        val diff = (nowMs - timestampMs).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        val hours = diff / ONE_HOUR_MS
        val days = diff / ONE_DAY_MS
        return when {
            minutes < 2L -> "Ahora"
            minutes < 60L -> "Hace $minutes min"
            hours < 24L -> "Hace $hours h"
            days == 1L -> "Ayer"
            days < 30L -> "Hace $days d"
            days < 365L -> "Hace ${days / 30L} mes"
            else -> "Hace ${days / 365L} año"
        }
    }
}

/**
 * Persists recently detected chapters for liked or home-pinned repository items
 * so the "Actualizaciones" submenu stays fast and available offline.
 */
object ExtensionUpdatesStore {
    private const val MAX_ENTRIES = 160
    private val lock = Any()

    private val _entries = MutableStateFlow<List<UpdateChapterEntry>>(emptyList())
    val entries: StateFlow<List<UpdateChapterEntry>> = _entries.asStateFlow()

    private val _lastRefreshedAtMs = MutableStateFlow(0L)
    val lastRefreshedAtMs: StateFlow<Long> = _lastRefreshedAtMs.asStateFlow()

    private val _lastSeenAtMs = MutableStateFlow(0L)
    val lastSeenAtMs: StateFlow<Long> = _lastSeenAtMs.asStateFlow()

    private val knownChapterUrls = mutableMapOf<String, Set<String>>()

    @Volatile
    private var loaded = false

    private fun storeFile(context: Context): File = File(context.filesDir, "extension_updates.json")

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val file = storeFile(context)
            val parsedEntries = mutableListOf<UpdateChapterEntry>()
            var lastRefresh = 0L
            var lastSeen = 0L
            if (file.exists()) {
                runCatching {
                    val root = JSONObject(file.readText())
                    lastRefresh = root.optLong("last_refreshed_at_ms", 0L)
                    lastSeen = root.optLong("last_seen_at_ms", 0L)
                    val arr = root.optJSONArray("entries")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val e = UpdateChapterEntry.fromJson(obj)
                            if (e.chapterUrl.isNotBlank() && e.itemKey.isNotBlank()) {
                                parsedEntries.add(e)
                            }
                        }
                    }
                    val knownObj = root.optJSONObject("known_urls")
                    if (knownObj != null) {
                        val keys = knownObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val urlsArr = knownObj.optJSONArray(k) ?: continue
                            val urls = buildSet {
                                for (i in 0 until urlsArr.length()) {
                                    val u = urlsArr.optString(i)
                                    if (u.isNotBlank()) add(u)
                                }
                            }
                            if (urls.isNotEmpty()) knownChapterUrls[k] = urls
                        }
                    }
                }
            }
            _entries.value = parsedEntries.sortedByDescending { it.sortTimeMs }.take(MAX_ENTRIES)
            _lastRefreshedAtMs.value = lastRefresh
            _lastSeenAtMs.value = lastSeen
            loaded = true
        }
    }

    private fun saveLocked(context: Context) {
        val file = storeFile(context)
        val tmp = File(file.parentFile, ".${file.name}.tmp")
        val arr = JSONArray()
        _entries.value.forEach { arr.put(it.toJson()) }
        val knownObj = JSONObject()
        knownChapterUrls.forEach { (k, urls) ->
            knownObj.put(k, JSONArray(urls.take(400)))
        }
        val root = JSONObject()
            .put("last_refreshed_at_ms", _lastRefreshedAtMs.value)
            .put("last_seen_at_ms", _lastSeenAtMs.value)
            .put("entries", arr)
            .put("known_urls", knownObj)
        runCatching {
            file.parentFile?.mkdirs()
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        }
    }

    /**
     * Records freshly fetched chapters for a tracked item. On the first check for an item,
     * seeds up to 3 latest chapters so the Updates feed is immediately informative.
     * Returns the count of newly discovered chapters beyond the previous baseline.
     */
    fun recordFetchedChapters(
        context: Context,
        item: SavedExtensionItem,
        chapters: List<SChapter>,
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        if (chapters.isEmpty()) return 0
        ensureLoaded(context)
        synchronized(lock) {
            val prevKnown = knownChapterUrls[item.key]
            val currentUrls = chapters.map { it.url }.filter { it.isNotBlank() }.toSet()
            val orderedByRecency = chapters.sortedWith(
                compareByDescending<SChapter> { EpisodeSchedule.normalizeUploadMs(it.date_upload) }
                    .thenByDescending { it.chapter_number },
            )

            val toAdd = if (prevKnown == null) {
                orderedByRecency.take(3)
            } else {
                orderedByRecency.filter { it.url.isNotBlank() && it.url !in prevKnown }.take(15)
            }

            knownChapterUrls[item.key] = ((prevKnown ?: emptySet()) + currentUrls)

            val mapById = _entries.value.associateByTo(linkedMapOf()) { it.id }
            toAdd.forEach { ch ->
                val id = "${item.sourceId}::${item.mangaUrl}::${ch.url}"
                val existing = mapById[id]
                val uploadMs = EpisodeSchedule.normalizeUploadMs(ch.date_upload)
                mapById[id] = UpdateChapterEntry(
                    id = id,
                    itemKey = item.key,
                    sourceId = item.sourceId,
                    extensionName = item.extensionName,
                    mangaUrl = item.mangaUrl,
                    mangaTitle = item.displayTitle,
                    chapterUrl = ch.url,
                    chapterName = ch.name.ifBlank { "Capítulo" },
                    chapterNumber = ch.chapter_number,
                    dateUploadMs = uploadMs,
                    detectedAtMs = existing?.detectedAtMs ?: nowMs,
                )
            }

            _entries.value = mapById.values
                .sortedByDescending { it.sortTimeMs }
                .take(MAX_ENTRIES)
            saveLocked(context)
            return if (prevKnown == null) 0 else toAdd.size
        }
    }

    fun markRefreshed(context: Context, nowMs: Long = System.currentTimeMillis()) {
        ensureLoaded(context)
        synchronized(lock) {
            _lastRefreshedAtMs.value = nowMs
            saveLocked(context)
        }
    }

    fun markAllSeen(context: Context, nowMs: Long = System.currentTimeMillis()) {
        ensureLoaded(context)
        synchronized(lock) {
            _lastSeenAtMs.value = nowMs
            saveLocked(context)
        }
    }

    fun removeUntrackedEntries(context: Context, activeTrackedKeys: Set<String>) {
        ensureLoaded(context)
        synchronized(lock) {
            val before = _entries.value.size
            val next = _entries.value.filter { it.itemKey in activeTrackedKeys }
            val knownRemoved = knownChapterUrls.keys.filter { it !in activeTrackedKeys }
            knownRemoved.forEach { knownChapterUrls.remove(it) }
            if (next.size != before || knownRemoved.isNotEmpty()) {
                _entries.value = next
                saveLocked(context)
            }
        }
    }
}
