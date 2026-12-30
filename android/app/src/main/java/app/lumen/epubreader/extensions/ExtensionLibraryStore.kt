package app.lumen.epubreader.extensions

import android.content.Context
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ChapterProgressRecord(
    val chapterUrl: String,
    val chapterName: String = "",
    val lastPageIndex: Int = 0,
    val totalPages: Int = 0,
    val isRead: Boolean = false,
    val isFavorite: Boolean = false,
    val updatedAtEpoch: Long = 0L,
    val localCbzPath: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("chapter_url", chapterUrl)
        put("chapter_name", chapterName)
        put("last_page_index", lastPageIndex)
        put("total_pages", totalPages)
        put("is_read", isRead)
        put("is_favorite", isFavorite)
        put("updated_at_epoch", updatedAtEpoch)
        if (!localCbzPath.isNullOrBlank()) put("local_cbz_path", localCbzPath)
    }

    companion object {
        fun fromJson(obj: JSONObject): ChapterProgressRecord = ChapterProgressRecord(
            chapterUrl = obj.optString("chapter_url"),
            chapterName = obj.optString("chapter_name"),
            lastPageIndex = obj.optInt("last_page_index", 0),
            totalPages = obj.optInt("total_pages", 0),
            isRead = obj.optBoolean("is_read", false),
            isFavorite = obj.optBoolean("is_favorite", false),
            updatedAtEpoch = obj.optLong("updated_at_epoch", 0L),
            localCbzPath = obj.optString("local_cbz_path").takeIf { it.isNotBlank() },
        )
    }
}

data class SavedExtensionItem(
    val key: String,
    val sourceId: String,
    val extensionPackage: String,
    val extensionName: String,
    val mangaUrl: String,
    val title: String,
    val author: String = "",
    val artist: String = "",
    val description: String = "",
    val genre: String = "",
    val status: Int = SManga.UNKNOWN,
    val thumbnailUrl: String? = null,
    val localCoverPath: String? = null,
    val savedToHome: Boolean = false,
    val isFavorite: Boolean = false,
    val categoryIds: List<String> = emptyList(),
    val lastChapterUrl: String? = null,
    val lastChapterName: String? = null,
    val lastChapterIndex: Int = 0,
    val lastPageIndex: Int = 0,
    val lastTotalPages: Int = 0,
    val overallProgress: Float = 0f,
    val chapterProgress: Map<String, ChapterProgressRecord> = emptyMap(),
    val addedAtEpoch: Long = 0L,
    val lastOpenedEpoch: Long = 0L,
    val updateStrategyName: String = UpdateStrategy.ALWAYS_UPDATE.name,
    val memoJson: String = "{}",
    val initialized: Boolean = false,
    val urlAliases: List<String> = emptyList(),
    val customTitle: String? = null,
) {
    val displayTitle: String
        get() = customTitle?.takeIf { it.isNotBlank() } ?: title

    fun toSManga(): SManga = SManga.create().apply {
        url = mangaUrl
        title = this@SavedExtensionItem.title
        author = this@SavedExtensionItem.author.ifBlank { null }
        artist = this@SavedExtensionItem.artist.ifBlank { null }
        description = this@SavedExtensionItem.description.ifBlank { null }
        genre = this@SavedExtensionItem.genre.ifBlank { null }
        status = this@SavedExtensionItem.status
        thumbnail_url = this@SavedExtensionItem.thumbnailUrl
        update_strategy = runCatching { UpdateStrategy.valueOf(updateStrategyName) }
            .getOrDefault(UpdateStrategy.ALWAYS_UPDATE)
        memo = runCatching { Json.parseToJsonElement(memoJson).jsonObject }
            .getOrDefault(JsonObject(emptyMap()))
        initialized = this@SavedExtensionItem.initialized
    }

    val downloadedCount: Int
        get() = chapterProgress.values.count { path ->
            val p = path.localCbzPath
            !p.isNullOrBlank() && File(p).exists()
        }

    fun matchesUrl(rawUrl: String): Boolean {
        val norm = normalizeUrl(rawUrl)
        if (norm.isEmpty()) return false
        val ownNorm = normalizeUrl(mangaUrl)
        if (ownNorm == norm) return true
        return urlAliases.any { normalizeUrl(it) == norm }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        put("source_id", sourceId)
        put("extension_package", extensionPackage)
        put("extension_name", extensionName)
        put("manga_url", mangaUrl)
        put("title", title)
        if (!customTitle.isNullOrBlank()) put("custom_title", customTitle)
        put("author", author)
        put("artist", artist)
        put("description", description)
        put("genre", genre)
        put("status", status)
        if (!thumbnailUrl.isNullOrBlank()) put("thumbnail_url", thumbnailUrl)
        if (!localCoverPath.isNullOrBlank()) put("local_cover_path", localCoverPath)
        put("saved_to_home", savedToHome)
        put("is_favorite", isFavorite)
        put("category_ids", JSONArray(categoryIds))
        if (!lastChapterUrl.isNullOrBlank()) put("last_chapter_url", lastChapterUrl)
        if (!lastChapterName.isNullOrBlank()) put("last_chapter_name", lastChapterName)
        put("last_chapter_index", lastChapterIndex)
        put("last_page_index", lastPageIndex)
        put("last_total_pages", lastTotalPages)
        put("overall_progress", overallProgress.toDouble())
        val chObj = JSONObject()
        chapterProgress.forEach { (k, v) -> chObj.put(k, v.toJson()) }
        put("chapter_progress", chObj)
        put("added_at_epoch", addedAtEpoch)
        put("last_opened_epoch", lastOpenedEpoch)
        put("update_strategy", updateStrategyName)
        put("memo_json", memoJson)
        put("initialized", initialized)
        if (urlAliases.isNotEmpty()) put("url_aliases", JSONArray(urlAliases))
    }

    companion object {
        fun keyFor(sourceId: String, mangaUrl: String): String = "$sourceId::$mangaUrl"

        fun normalizeUrl(raw: String): String = raw.trim().trimEnd('/').lowercase()

        /**
         * Resolves a tracked item across exact key, alias URLs (e.g. when `getMangaUpdate` or
         * `recoverMangaViaSearch` returns a slightly modified slug/trailing slash), or same-source title.
         */
        fun findMatching(
            items: Map<String, SavedExtensionItem>,
            sourceId: String,
            primaryUrl: String?,
            fallbackUrl: String? = null,
            title: String? = null,
        ): SavedExtensionItem? {
            if (!primaryUrl.isNullOrBlank()) {
                items[keyFor(sourceId, primaryUrl)]?.let { return it }
            }
            if (!fallbackUrl.isNullOrBlank()) {
                items[keyFor(sourceId, fallbackUrl)]?.let { return it }
            }
            val candidateUrls = listOfNotNull(primaryUrl, fallbackUrl)
                .map { normalizeUrl(it) }
                .filter { it.isNotEmpty() }
            if (candidateUrls.isNotEmpty()) {
                items.values.firstOrNull { item ->
                    item.sourceId == sourceId && candidateUrls.any { u -> item.matchesUrl(u) }
                }?.let { return it }
            }
            val normTitle = title?.trim()?.lowercase().orEmpty()
            if (normTitle.isNotEmpty()) {
                items.values.firstOrNull { item ->
                    item.sourceId == sourceId && item.title.trim().lowercase() == normTitle
                }?.let { return it }
            }
            return null
        }

        fun fromJson(obj: JSONObject): SavedExtensionItem {
            val catsArr = obj.optJSONArray("category_ids")
            val cats = buildList {
                if (catsArr != null) {
                    for (i in 0 until catsArr.length()) {
                        val s = catsArr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val aliasArr = obj.optJSONArray("url_aliases")
            val aliases = buildList {
                if (aliasArr != null) {
                    for (i in 0 until aliasArr.length()) {
                        val s = aliasArr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val chMap = linkedMapOf<String, ChapterProgressRecord>()
            val chObj = obj.optJSONObject("chapter_progress")
            if (chObj != null) {
                val keys = chObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val recObj = chObj.optJSONObject(k) ?: continue
                    val rec = ChapterProgressRecord.fromJson(recObj)
                    if (rec.chapterUrl.isNotBlank()) chMap[k] = rec
                }
            }
            val srcId = obj.optString("source_id")
            val url = obj.optString("manga_url")
            return SavedExtensionItem(
                key = obj.optString("key").ifBlank { keyFor(srcId, url) },
                sourceId = srcId,
                extensionPackage = obj.optString("extension_package"),
                extensionName = obj.optString("extension_name"),
                mangaUrl = url,
                title = obj.optString("title", "Sin título"),
                author = obj.optString("author"),
                artist = obj.optString("artist"),
                description = obj.optString("description"),
                genre = obj.optString("genre"),
                status = obj.optInt("status", SManga.UNKNOWN),
                thumbnailUrl = obj.optString("thumbnail_url").takeIf { it.isNotBlank() },
                localCoverPath = obj.optString("local_cover_path").takeIf { it.isNotBlank() },
                savedToHome = obj.optBoolean("saved_to_home", false),
                isFavorite = obj.optBoolean("is_favorite", false),
                categoryIds = cats,
                lastChapterUrl = obj.optString("last_chapter_url").takeIf { it.isNotBlank() },
                lastChapterName = obj.optString("last_chapter_name").takeIf { it.isNotBlank() },
                lastChapterIndex = obj.optInt("last_chapter_index", 0),
                lastPageIndex = obj.optInt("last_page_index", 0),
                lastTotalPages = obj.optInt("last_total_pages", 0),
                overallProgress = obj.optDouble("overall_progress", 0.0).toFloat().coerceIn(0f, 1f),
                chapterProgress = chMap,
                addedAtEpoch = obj.optLong("added_at_epoch", 0L),
                lastOpenedEpoch = obj.optLong("last_opened_epoch", 0L),
                updateStrategyName = obj.optString("update_strategy", UpdateStrategy.ALWAYS_UPDATE.name)
                    .ifBlank { UpdateStrategy.ALWAYS_UPDATE.name },
                memoJson = obj.optString("memo_json", "{}").ifBlank { "{}" },
                initialized = obj.optBoolean("initialized", false),
                urlAliases = aliases,
                customTitle = obj.optString("custom_title").takeIf { it.isNotBlank() },
            )
        }
    }
}

/**
 * Atomic JSON store persisting likes, home-screen pins, categories, custom covers,
 * chapter read/favorite states, reading progress, URL aliases, and downloaded CBZ paths.
 */
object ExtensionLibraryStore {
    private val lock = Any()
    private val _items = MutableStateFlow<Map<String, SavedExtensionItem>>(emptyMap())
    val items: StateFlow<Map<String, SavedExtensionItem>> = _items.asStateFlow()

    @Volatile
    private var loaded = false

    private fun storeFile(context: Context): File = File(context.filesDir, "extension_library.json")

    fun ensureLoaded(context: Context): Map<String, SavedExtensionItem> {
        if (loaded) return _items.value
        synchronized(lock) {
            if (loaded) return _items.value
            val file = storeFile(context)
            val parsed = linkedMapOf<String, SavedExtensionItem>()
            if (file.exists()) {
                runCatching {
                    val root = JSONObject(file.readText())
                    val arr = root.optJSONArray("items")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val item = SavedExtensionItem.fromJson(obj)
                            if (item.sourceId.isNotBlank() && item.mangaUrl.isNotBlank()) {
                                parsed[item.key] = item
                            }
                        }
                    }
                }
            }
            _items.value = parsed
            loaded = true
            return parsed
        }
    }

    private fun nowSec(): Long = System.currentTimeMillis() / 1000L

    private fun saveLocked(context: Context, map: Map<String, SavedExtensionItem>) {
        val file = storeFile(context)
        val tmp = File(file.parentFile, ".${file.name}.tmp")
        val arr = JSONArray()
        map.values.forEach { arr.put(it.toJson()) }
        val root = JSONObject().put("items", arr)
        runCatching {
            file.parentFile?.mkdirs()
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        }
        _items.value = map.toMap()
    }

    private fun mergeManga(
        existing: SavedExtensionItem?,
        source: LoadedExtensionSource,
        manga: SManga,
        localCoverPath: String? = null,
    ): SavedExtensionItem {
        val now = nowSec()
        val key = existing?.key ?: SavedExtensionItem.keyFor(source.id, manga.url)
        val incomingMemo = runCatching {
            if (manga.memo.isNotEmpty()) manga.memo.toString() else null
        }.getOrNull()
        val mergedAliases = buildSet {
            existing?.urlAliases?.forEach { if (it.isNotBlank()) add(it) }
            if (existing != null && existing.mangaUrl.isNotBlank()) add(existing.mangaUrl)
            if (manga.url.isNotBlank()) add(manga.url)
        }.filterNot { it == (existing?.mangaUrl ?: manga.url) }.distinct()

        return (existing ?: SavedExtensionItem(
            key = key,
            sourceId = source.id,
            extensionPackage = source.extensionPackage,
            extensionName = source.displayName,
            mangaUrl = manga.url,
            title = manga.title.ifBlank { "Sin título" },
            addedAtEpoch = now,
            lastOpenedEpoch = now,
        )).copy(
            extensionPackage = source.extensionPackage,
            extensionName = source.displayName,
            title = manga.title.ifBlank { existing?.title ?: "Sin título" },
            author = manga.author?.takeIf { it.isNotBlank() } ?: existing?.author.orEmpty(),
            artist = manga.artist?.takeIf { it.isNotBlank() } ?: existing?.artist.orEmpty(),
            description = manga.description?.takeIf { it.isNotBlank() } ?: existing?.description.orEmpty(),
            genre = manga.genre?.takeIf { it.isNotBlank() } ?: existing?.genre.orEmpty(),
            status = if (manga.status != SManga.UNKNOWN) manga.status else existing?.status ?: SManga.UNKNOWN,
            thumbnailUrl = manga.thumbnail_url?.takeIf { it.isNotBlank() } ?: existing?.thumbnailUrl,
            localCoverPath = localCoverPath?.takeIf { it.isNotBlank() } ?: existing?.localCoverPath,
            updateStrategyName = manga.update_strategy.name,
            memoJson = incomingMemo ?: existing?.memoJson ?: "{}",
            initialized = manga.initialized || (existing?.initialized == true),
            urlAliases = mergedAliases,
            customTitle = existing?.customTitle,
        )
    }

    private fun resolveExistingLocked(
        map: Map<String, SavedExtensionItem>,
        sourceId: String,
        primaryUrl: String?,
        fallbackUrl: String? = null,
        title: String? = null,
    ): SavedExtensionItem? = SavedExtensionItem.findMatching(map, sourceId, primaryUrl, fallbackUrl, title)

    /**
     * Updates cached metadata, URL aliases, and extension-private SManga.memo when a title is
     * already tracked in the store (saved to home, liked, categorized, or with reading history).
     */
    fun updateMetadataIfTracked(
        context: Context,
        source: LoadedExtensionSource,
        originalUrl: String,
        updatedManga: SManga,
    ) {
        ensureLoaded(context)
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, originalUrl, updatedManga.url, updatedManga.title)
                ?: return
            val merged = mergeManga(existing, source, updatedManga)
            map[existing.key] = merged
            saveLocked(context, map)
        }
    }

    fun get(context: Context, sourceId: String, mangaUrl: String): SavedExtensionItem? {
        ensureLoaded(context)
        return SavedExtensionItem.findMatching(_items.value, sourceId, mangaUrl)
    }

    fun getByKey(context: Context, key: String): SavedExtensionItem? {
        ensureLoaded(context)
        return _items.value[key]
    }

    fun toggleFavorite(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        localCoverPath: String? = null,
        aliasUrl: String? = null,
    ): Boolean {
        ensureLoaded(context)
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, aliasUrl, manga.title)
            val base = mergeManga(existing, source, manga, localCoverPath)
            val nextFav = !base.isFavorite
            map[base.key] = base.copy(isFavorite = nextFav)
            saveLocked(context, map)
            return nextFav
        }
    }

    fun toggleFavoriteByKey(context: Context, key: String): Boolean {
        ensureLoaded(context)
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = map[key] ?: return false
            val nextFav = !existing.isFavorite
            map[key] = existing.copy(isFavorite = nextFav)
            saveLocked(context, map)
            return nextFav
        }
    }

    fun toggleSavedToHome(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        localCoverPath: String? = null,
        aliasUrl: String? = null,
    ): Boolean {
        ensureLoaded(context)
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, aliasUrl, manga.title)
            val base = mergeManga(existing, source, manga, localCoverPath)
            val nextSaved = !base.savedToHome
            map[base.key] = base.copy(
                savedToHome = nextSaved,
                addedAtEpoch = if (nextSaved && base.addedAtEpoch == 0L) nowSec() else base.addedAtEpoch,
                lastOpenedEpoch = if (nextSaved) maxOf(base.lastOpenedEpoch, nowSec()) else base.lastOpenedEpoch,
            )
            saveLocked(context, map)
            return nextSaved
        }
    }

    fun removeFromHomeByKey(context: Context, key: String) {
        ensureLoaded(context)
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = map[key] ?: return
            map[key] = existing.copy(savedToHome = false)
            saveLocked(context, map)
        }
    }

    fun setCategories(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        categoryIds: List<String>,
        localCoverPath: String? = null,
        aliasUrl: String? = null,
    ): List<String> {
        ensureLoaded(context)
        val clean = categoryIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, aliasUrl, manga.title)
            val base = mergeManga(existing, source, manga, localCoverPath)
            map[base.key] = base.copy(
                categoryIds = clean,
                savedToHome = base.savedToHome || clean.isNotEmpty(),
            )
            saveLocked(context, map)
            return clean
        }
    }

    fun setCategoriesByKey(context: Context, key: String, categoryIds: List<String>): List<String> {
        ensureLoaded(context)
        val clean = categoryIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = map[key] ?: return emptyList()
            map[key] = existing.copy(categoryIds = clean)
            saveLocked(context, map)
            return clean
        }
    }

    fun removeCategoryFromAll(context: Context, categoryId: String) {
        ensureLoaded(context)
        synchronized(lock) {
            val current = _items.value
            var changed = false
            val updated = current.mapValues { (_, item) ->
                if (item.categoryIds.contains(categoryId)) {
                    changed = true
                    item.copy(categoryIds = item.categoryIds.filterNot { it == categoryId })
                } else {
                    item
                }
            }
            if (changed) saveLocked(context, updated)
        }
    }

    fun updateCoverPath(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        coverPath: String,
        aliasUrl: String? = null,
    ) {
        ensureLoaded(context)
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, aliasUrl, manga.title)
            val base = mergeManga(existing, source, manga, coverPath)
            map[base.key] = base.copy(localCoverPath = coverPath)
            saveLocked(context, map)
        }
    }

    fun toggleChapterRead(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        chapterUrl: String,
        chapterName: String,
        totalChapters: Int,
        aliasUrl: String? = null,
    ): Boolean {
        ensureLoaded(context)
        val now = nowSec()
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, aliasUrl, manga.title)
            val base = mergeManga(existing, source, manga)
            val prev = base.chapterProgress[chapterUrl]
            val nextRead = !(prev?.isRead ?: false)
            val nextRec = ChapterProgressRecord(
                chapterUrl = chapterUrl,
                chapterName = chapterName.ifBlank { prev?.chapterName.orEmpty() },
                lastPageIndex = if (nextRead && (prev?.totalPages ?: 0) > 0) (prev!!.totalPages - 1) else 0,
                totalPages = prev?.totalPages ?: 0,
                isRead = nextRead,
                isFavorite = prev?.isFavorite ?: false,
                updatedAtEpoch = now,
                localCbzPath = prev?.localCbzPath,
            )
            val nextChapters = base.chapterProgress.toMutableMap().apply { put(chapterUrl, nextRec) }
            val readCount = nextChapters.values.count { it.isRead }
            val overall = if (totalChapters > 0) {
                (readCount.toFloat() / totalChapters.toFloat()).coerceIn(0f, 1f)
            } else {
                if (nextRead) 1f else 0f
            }
            map[base.key] = base.copy(
                chapterProgress = nextChapters,
                overallProgress = overall,
            )
            saveLocked(context, map)
            return nextRead
        }
    }

    fun toggleChapterFavorite(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        chapterUrl: String,
        chapterName: String,
        aliasUrl: String? = null,
    ): Boolean {
        ensureLoaded(context)
        val now = nowSec()
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, aliasUrl, manga.title)
            val base = mergeManga(existing, source, manga)
            val prev = base.chapterProgress[chapterUrl]
            val nextFav = !(prev?.isFavorite ?: false)
            val nextRec = ChapterProgressRecord(
                chapterUrl = chapterUrl,
                chapterName = chapterName.ifBlank { prev?.chapterName.orEmpty() },
                lastPageIndex = prev?.lastPageIndex ?: 0,
                totalPages = prev?.totalPages ?: 0,
                isRead = prev?.isRead ?: false,
                isFavorite = nextFav,
                updatedAtEpoch = prev?.updatedAtEpoch ?: now,
                localCbzPath = prev?.localCbzPath,
            )
            val nextChapters = base.chapterProgress.toMutableMap().apply { put(chapterUrl, nextRec) }
            map[base.key] = base.copy(chapterProgress = nextChapters)
            saveLocked(context, map)
            return nextFav
        }
    }

    fun updateCustomTitle(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        customTitle: String?,
        aliasUrl: String? = null,
    ): String {
        ensureLoaded(context)
        val cleaned = customTitle?.trim()?.takeIf { it.isNotEmpty() && it != manga.title.trim() }
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, aliasUrl, manga.title)
            val base = mergeManga(existing, source, manga)
            val updated = base.copy(customTitle = cleaned)
            map[base.key] = updated
            saveLocked(context, map)
            return updated.displayTitle
        }
    }

    fun setChaptersReadBatch(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        chapters: List<Pair<String, String>>,
        isRead: Boolean,
        totalChapters: Int,
        aliasUrl: String? = null,
    ): Int {
        if (chapters.isEmpty()) return 0
        ensureLoaded(context)
        val now = nowSec()
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, aliasUrl, manga.title)
            val base = mergeManga(existing, source, manga)
            val nextChapters = base.chapterProgress.toMutableMap()
            var changed = 0
            chapters.forEach { (url, name) ->
                if (url.isBlank()) return@forEach
                val prev = nextChapters[url]
                nextChapters[url] = ChapterProgressRecord(
                    chapterUrl = url,
                    chapterName = name.ifBlank { prev?.chapterName.orEmpty() },
                    lastPageIndex = if (isRead && (prev?.totalPages ?: 0) > 0) (prev!!.totalPages - 1) else 0,
                    totalPages = prev?.totalPages ?: 0,
                    isRead = isRead,
                    isFavorite = prev?.isFavorite ?: false,
                    updatedAtEpoch = now,
                    localCbzPath = prev?.localCbzPath,
                )
                changed++
            }
            val readCount = nextChapters.values.count { it.isRead }
            val overall = if (totalChapters > 0) {
                (readCount.toFloat() / totalChapters.toFloat()).coerceIn(0f, 1f)
            } else {
                if (isRead) 1f else 0f
            }
            map[base.key] = base.copy(
                chapterProgress = nextChapters,
                overallProgress = overall,
            )
            saveLocked(context, map)
            return changed
        }
    }

    fun toggleChaptersFavoriteBatch(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        chapters: List<Pair<String, String>>,
        aliasUrl: String? = null,
    ): Boolean {
        if (chapters.isEmpty()) return false
        ensureLoaded(context)
        val now = nowSec()
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, aliasUrl, manga.title)
            val base = mergeManga(existing, source, manga)
            val nextChapters = base.chapterProgress.toMutableMap()
            val targetFav = chapters.any { (url, _) -> nextChapters[url]?.isFavorite != true }
            chapters.forEach { (url, name) ->
                if (url.isBlank()) return@forEach
                val prev = nextChapters[url]
                nextChapters[url] = ChapterProgressRecord(
                    chapterUrl = url,
                    chapterName = name.ifBlank { prev?.chapterName.orEmpty() },
                    lastPageIndex = prev?.lastPageIndex ?: 0,
                    totalPages = prev?.totalPages ?: 0,
                    isRead = prev?.isRead ?: false,
                    isFavorite = targetFav,
                    updatedAtEpoch = prev?.updatedAtEpoch ?: now,
                    localCbzPath = prev?.localCbzPath,
                )
            }
            map[base.key] = base.copy(chapterProgress = nextChapters)
            saveLocked(context, map)
            return targetFav
        }
    }

    fun saveChapterProgress(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        chapterUrl: String,
        chapterName: String,
        chapterIndex: Int,
        totalChapters: Int,
        pageIndex: Int,
        totalPages: Int,
    ) {
        ensureLoaded(context)
        val now = nowSec()
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, title = manga.title)
            val base = mergeManga(existing, source, manga)
            val prevCh = base.chapterProgress[chapterUrl]
            val safeTotal = totalPages.coerceAtLeast(1)
            val safePage = pageIndex.coerceIn(0, safeTotal - 1)
            val reachedEnd = totalPages > 0 && safePage >= safeTotal - 1
            val chRecord = ChapterProgressRecord(
                chapterUrl = chapterUrl,
                chapterName = chapterName.ifBlank { prevCh?.chapterName.orEmpty() },
                lastPageIndex = safePage,
                totalPages = totalPages,
                isRead = (prevCh?.isRead == true) || reachedEnd,
                isFavorite = prevCh?.isFavorite ?: false,
                updatedAtEpoch = now,
                localCbzPath = prevCh?.localCbzPath,
            )
            val nextChapters = base.chapterProgress.toMutableMap().apply { put(chapterUrl, chRecord) }
            val readChaptersCount = nextChapters.values.count { it.isRead }
            val chapterFrac = (safePage + 1).toFloat() / safeTotal.toFloat()
            val overall = if (totalChapters > 0) {
                ((readChaptersCount + if (reachedEnd) 0f else chapterFrac).coerceAtMost(totalChapters.toFloat()) / totalChapters.toFloat())
                    .coerceIn(0f, 1f)
            } else {
                chapterFrac.coerceIn(0f, 1f)
            }
            map[base.key] = base.copy(
                lastChapterUrl = chapterUrl,
                lastChapterName = chapterName,
                lastChapterIndex = chapterIndex.coerceAtLeast(0),
                lastPageIndex = safePage,
                lastTotalPages = totalPages,
                overallProgress = overall,
                chapterProgress = nextChapters,
                lastOpenedEpoch = now,
            )
            saveLocked(context, map)
        }
    }

    fun markChapterCbzDownloaded(
        context: Context,
        source: LoadedExtensionSource,
        manga: SManga,
        chapterUrl: String,
        chapterName: String,
        cbzPath: String,
        pageCount: Int,
    ) {
        ensureLoaded(context)
        val now = nowSec()
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val existing = resolveExistingLocked(map, source.id, manga.url, title = manga.title)
            val base = mergeManga(existing, source, manga)
            val prev = base.chapterProgress[chapterUrl]
            val nextChapters = base.chapterProgress.toMutableMap().apply {
                put(
                    chapterUrl,
                    ChapterProgressRecord(
                        chapterUrl = chapterUrl,
                        chapterName = chapterName.ifBlank { prev?.chapterName.orEmpty() },
                        lastPageIndex = prev?.lastPageIndex ?: 0,
                        totalPages = if (pageCount > 0) pageCount else (prev?.totalPages ?: 0),
                        isRead = prev?.isRead ?: false,
                        isFavorite = prev?.isFavorite ?: false,
                        updatedAtEpoch = prev?.updatedAtEpoch ?: now,
                        localCbzPath = cbzPath,
                    ),
                )
            }
            map[base.key] = base.copy(chapterProgress = nextChapters)
            saveLocked(context, map)
        }
    }

    fun removeChapterCbzDownload(
        context: Context,
        sourceId: String,
        mangaUrl: String,
        chapterUrl: String,
        aliasUrl: String? = null,
        mangaTitle: String? = null,
        knownCbzPath: String? = null,
    ): Boolean {
        ensureLoaded(context)
        val pathsToDelete = mutableSetOf<String>()
        if (!knownCbzPath.isNullOrBlank()) pathsToDelete.add(knownCbzPath)

        var updated = false
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            val normTargetCh = SavedExtensionItem.normalizeUrl(chapterUrl)
            var existing = resolveExistingLocked(map, sourceId, mangaUrl, aliasUrl, mangaTitle)
            if (existing == null && !knownCbzPath.isNullOrBlank()) {
                existing = map.values.firstOrNull { item ->
                    item.chapterProgress.values.any { it.localCbzPath == knownCbzPath }
                }
            }
            if (existing != null) {
                val nextChapters = existing.chapterProgress.toMutableMap()
                existing.chapterProgress.forEach { (k, rec) ->
                    val matchesChapter = k == chapterUrl ||
                        rec.chapterUrl == chapterUrl ||
                        (normTargetCh.isNotEmpty() && (
                            SavedExtensionItem.normalizeUrl(k) == normTargetCh ||
                                SavedExtensionItem.normalizeUrl(rec.chapterUrl) == normTargetCh
                            )) ||
                        (!knownCbzPath.isNullOrBlank() && rec.localCbzPath == knownCbzPath)
                    if (matchesChapter) {
                        rec.localCbzPath?.takeIf { it.isNotBlank() }?.let { pathsToDelete.add(it) }
                        if (rec.localCbzPath != null) {
                            nextChapters[k] = rec.copy(localCbzPath = null)
                            updated = true
                        }
                    }
                }
                if (updated) {
                    map[existing.key] = existing.copy(chapterProgress = nextChapters)
                    saveLocked(context, map)
                }
            }
        }

        var deletedFile = false
        pathsToDelete.forEach { p ->
            ExtensionManager.evictCbzCache(p)
            val f = File(p)
            if (f.exists()) {
                runCatching { f.setWritable(true) }
                if (runCatching { f.delete() }.getOrDefault(false)) {
                    deletedFile = true
                }
            }
        }
        return updated || deletedFile
    }

    fun getDownloadedCbzPath(context: Context, sourceId: String, mangaUrl: String, chapterUrl: String): String? {
        ensureLoaded(context)
        val path = SavedExtensionItem.findMatching(_items.value, sourceId, mangaUrl)
            ?.chapterProgress?.get(chapterUrl)?.localCbzPath ?: return null
        return path.takeIf { File(it).exists() && File(it).length() > 0L }
    }

    /**
     * Restores minimal progress records for Home online titles from a backup file.
     * Merges reading position, percentage, read chapters, and custom title cleanly into
     * existing entries without wiping covers/metadata, or creates Home entries on fresh installs.
     */
    fun restoreProgressBackupItems(
        context: Context,
        records: List<app.lumen.epubreader.settings.OnlineProgressBackupRecord>,
    ): Int {
        if (records.isEmpty()) return 0
        ensureLoaded(context)
        val now = nowSec()
        var restored = 0
        synchronized(lock) {
            val map = _items.value.toMutableMap()
            records.forEach { rec ->
                val existing = resolveExistingLocked(
                    map = map,
                    sourceId = rec.sourceId,
                    primaryUrl = rec.mangaUrl,
                    fallbackUrl = null,
                    title = rec.title,
                )
                val key = existing?.key ?: SavedExtensionItem.keyFor(rec.sourceId, rec.mangaUrl)
                val mergedChapters = (existing?.chapterProgress ?: emptyMap()).toMutableMap()
                rec.readChapters.forEach { ch ->
                    val prev = mergedChapters[ch.chapterUrl]
                    mergedChapters[ch.chapterUrl] = ChapterProgressRecord(
                        chapterUrl = ch.chapterUrl,
                        chapterName = ch.chapterName.ifBlank { prev?.chapterName.orEmpty() },
                        lastPageIndex = maxOf(ch.pageIndex, prev?.lastPageIndex ?: 0),
                        totalPages = if (ch.totalPages > 0) ch.totalPages else (prev?.totalPages ?: 0),
                        isRead = ch.isRead || (prev?.isRead == true),
                        isFavorite = prev?.isFavorite ?: false,
                        updatedAtEpoch = maxOf(prev?.updatedAtEpoch ?: 0L, now),
                        localCbzPath = prev?.localCbzPath,
                    )
                }

                val updated = if (existing != null) {
                    existing.copy(
                        savedToHome = true,
                        customTitle = rec.customTitle?.takeIf { it.isNotBlank() } ?: existing.customTitle,
                        lastChapterUrl = rec.lastChapterUrl ?: existing.lastChapterUrl,
                        lastChapterName = rec.lastChapterName ?: existing.lastChapterName,
                        lastChapterIndex = if (rec.lastChapterUrl != null) rec.lastChapterIndex else existing.lastChapterIndex,
                        lastPageIndex = if (rec.lastChapterUrl != null) rec.lastPageIndex else existing.lastPageIndex,
                        lastTotalPages = if (rec.lastTotalPages > 0) rec.lastTotalPages else existing.lastTotalPages,
                        overallProgress = rec.overallProgress.coerceIn(0f, 1f),
                        chapterProgress = mergedChapters,
                        lastOpenedEpoch = maxOf(existing.lastOpenedEpoch, now),
                    )
                } else {
                    SavedExtensionItem(
                        key = key,
                        sourceId = rec.sourceId,
                        extensionPackage = rec.extensionPackage,
                        extensionName = rec.extensionName.ifBlank { "Repositorio" },
                        mangaUrl = rec.mangaUrl,
                        title = rec.title,
                        customTitle = rec.customTitle?.takeIf { it.isNotBlank() },
                        savedToHome = true,
                        lastChapterUrl = rec.lastChapterUrl,
                        lastChapterName = rec.lastChapterName,
                        lastChapterIndex = rec.lastChapterIndex,
                        lastPageIndex = rec.lastPageIndex,
                        lastTotalPages = rec.lastTotalPages,
                        overallProgress = rec.overallProgress.coerceIn(0f, 1f),
                        chapterProgress = mergedChapters,
                        addedAtEpoch = now,
                        lastOpenedEpoch = now,
                    )
                }
                map[key] = updated
                restored++
            }
            if (restored > 0) {
                saveLocked(context, map)
            }
        }
        return restored
    }
}
