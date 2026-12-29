package app.lumen.epubreader.bridge

import org.json.JSONArray
import org.json.JSONObject

/**
 * JNI bridge to the native Rust `liblumen_jni.so` EPUB engine.
 */
object LumenBridge {
    init {
        System.loadLibrary("lumen_jni")
    }

    private external fun nativeInit(dataDir: String): String
    private external fun nativeListBooks(): String
    private external fun nativeImportEpubBytes(bytes: ByteArray, hintName: String): String
    private external fun nativeDeleteBook(bookId: String): String
    private external fun nativeOpenBook(bookId: String): String
    private external fun nativeGetChapter(bookId: String, chapterIndex: Int): String
    private external fun nativeGetPlaybackPlan(
        bookId: String,
        chapterIndex: Int,
        preferMediaOverlay: Boolean
    ): String
    private external fun nativeReadResourceBytes(bookId: String, resourcePath: String): ByteArray?
    private external fun nativeExtractResourceToCache(bookId: String, resourcePath: String): String
    private external fun nativeSearchBook(bookId: String, query: String, maxResults: Int): String
    private external fun nativeUpdateProgress(
        bookId: String,
        chapterIndex: Int,
        blockIndex: Int,
        segmentIndex: Int,
        pageIndex: Int,
        scrollFraction: Float
    ): String
    private external fun nativeAddBookmark(
        bookId: String,
        chapterIndex: Int,
        chapterTitle: String,
        blockIndex: Int,
        excerpt: String,
        note: String
    ): String
    private external fun nativeDeleteBookmark(bookId: String, bookmarkId: String): String
    private external fun nativeGetSettings(): String
    private external fun nativeSaveSettings(settingsJson: String): String
    private external fun nativeApplyPreset(preset: String): String
    private external fun nativeGetThemeTokens(): String
    private external fun nativeToggleFavorite(bookId: String): String
    private external fun nativeListCategories(): String
    private external fun nativeCreateCategory(name: String, colorHex: String): String
    private external fun nativeRenameCategory(
        categoryId: String,
        newName: String,
        newColorHex: String
    ): String
    private external fun nativeDeleteCategory(categoryId: String): String
    private external fun nativeSetBookCategories(bookId: String, categoryIdsJson: String): String
    private external fun nativeReorderCategories(categoryIdsJson: String): String
    private external fun nativeImportKeiyoushiBytes(
        sourceUrl: String,
        fetchUrl: String,
        indexBytes: ByteArray,
        extListBytes: ByteArray?
    ): String
    private external fun nativeListKeiyoushiCatalogs(): String
    private external fun nativeLoadKeiyoushiCatalog(sourceUrl: String): String
    private external fun nativeDeleteKeiyoushiCatalog(sourceUrl: String): String
    private external fun nativeReadComicPageBytes(bookId: String, pageIndex: Int): ByteArray?
    private external fun nativeRewriteRepoFetchUrl(rawUrl: String): String
    private external fun nativeImportWebGallery(
        sourceUrl: String,
        fetchUrl: String,
        body: String,
        contentType: String,
        titleOverride: String
    ): String
    private external fun nativeUpdateBookExternalMeta(
        bookId: String,
        pageCount: Int,
        coverFilePath: String
    ): String

    private val initLock = Any()

    @Volatile
    private var initializedDir: String? = null

    @Volatile
    private var cachedInitCount: Int = 0

    fun init(dataDir: String): Result<Int> {
        if (initializedDir == dataDir) return Result.success(cachedInitCount)
        return synchronized(initLock) {
            if (initializedDir == dataDir) return@synchronized Result.success(cachedInitCount)
            parseInt(nativeInit(dataDir)).onSuccess { count ->
                cachedInitCount = count
                initializedDir = dataDir
            }
        }
    }

    fun listBooks(): Result<List<LibraryBook>> = parseArray(nativeListBooks()) {
        LibraryBook.fromJson(it)
    }

    fun importEpubBytes(bytes: ByteArray, hintName: String): Result<LibraryBook> =
        parseObject(nativeImportEpubBytes(bytes, hintName)) {
            LibraryBook.fromJson(it)
        }

    fun readComicPageBytes(bookId: String, pageIndex: Int): ByteArray? =
        nativeReadComicPageBytes(bookId, pageIndex)

    fun rewriteRepoFetchUrl(rawUrl: String): Result<String> =
        parseString(nativeRewriteRepoFetchUrl(rawUrl))

    fun importWebGallery(
        sourceUrl: String,
        fetchUrl: String,
        body: String,
        contentType: String,
        titleOverride: String = ""
    ): Result<WebGalleryImportResult> = parseObject(
        nativeImportWebGallery(sourceUrl, fetchUrl, body, contentType, titleOverride)
    ) { obj ->
        val book = LibraryBook.fromJson(obj.getJSONObject("book"))
        val docArr = obj.optJSONArray("document_urls")
        val docs = if (docArr != null) {
            buildList(docArr.length()) {
                for (i in 0 until docArr.length()) add(docArr.optString(i))
            }
        } else emptyList()
        WebGalleryImportResult(book, docs)
    }

    fun updateBookExternalMeta(
        bookId: String,
        pageCount: Int,
        coverFilePath: String = ""
    ): Result<LibraryBook> = parseObject(
        nativeUpdateBookExternalMeta(bookId, pageCount, coverFilePath)
    ) { LibraryBook.fromJson(it) }

    fun deleteBook(bookId: String): Result<Boolean> = parseBool(nativeDeleteBook(bookId))

    fun openBook(bookId: String): Result<BookDetails> = parseObject(nativeOpenBook(bookId)) {
        BookDetails.fromJson(it)
    }

    fun getChapter(bookId: String, chapterIndex: Int): Result<ChapterContent> =
        parseObject(nativeGetChapter(bookId, chapterIndex)) {
            ChapterContent.fromJson(it)
        }

    fun getPlaybackPlan(
        bookId: String,
        chapterIndex: Int,
        preferMediaOverlay: Boolean
    ): Result<ChapterPlaybackPlan> = parseObject(
        nativeGetPlaybackPlan(bookId, chapterIndex, preferMediaOverlay)
    ) { ChapterPlaybackPlan.fromJson(it) }

    fun readResourceBytes(bookId: String, resourcePath: String): ByteArray? =
        nativeReadResourceBytes(bookId, resourcePath)

    fun extractResourceToCache(bookId: String, resourcePath: String): Result<String> =
        parseString(nativeExtractResourceToCache(bookId, resourcePath))

    fun searchBook(bookId: String, query: String, maxResults: Int = 50): Result<List<SearchResult>> =
        parseArray(nativeSearchBook(bookId, query, maxResults)) { SearchResult.fromJson(it) }

    fun updateProgress(
        bookId: String,
        chapterIndex: Int,
        blockIndex: Int,
        segmentIndex: Int,
        pageIndex: Int,
        scrollFraction: Float
    ): Result<ReadingPosition> = parseObject(
        nativeUpdateProgress(bookId, chapterIndex, blockIndex, segmentIndex, pageIndex, scrollFraction)
    ) { ReadingPosition.fromJson(it) }

    fun addBookmark(
        bookId: String,
        chapterIndex: Int,
        chapterTitle: String,
        blockIndex: Int,
        excerpt: String,
        note: String
    ): Result<Bookmark> = parseObject(
        nativeAddBookmark(bookId, chapterIndex, chapterTitle, blockIndex, excerpt, note)
    ) { Bookmark.fromJson(it) }

    fun deleteBookmark(bookId: String, bookmarkId: String): Result<Boolean> =
        parseBool(nativeDeleteBookmark(bookId, bookmarkId))

    fun getSettings(): Result<ReaderSettings> = parseObject(nativeGetSettings()) {
        ReaderSettings.fromJson(it)
    }

    fun saveSettings(settings: ReaderSettings): Result<ReaderSettings> =
        parseObject(nativeSaveSettings(settings.toJson())) {
            ReaderSettings.fromJson(it)
        }

    fun applyPreset(preset: String): Result<ReaderSettings> =
        parseObject(nativeApplyPreset(preset)) {
            ReaderSettings.fromJson(it)
        }

    fun getThemeTokens(): Result<ThemeTokens> = parseObject(nativeGetThemeTokens()) {
        ThemeTokens.fromJson(it)
    }

    fun toggleFavorite(bookId: String): Result<Boolean> = parseBool(nativeToggleFavorite(bookId))

    fun listCategories(): Result<List<BookCategory>> = parseArray(nativeListCategories()) {
        BookCategory.fromJson(it)
    }

    fun createCategory(name: String, colorHex: String): Result<BookCategory> =
        parseObject(nativeCreateCategory(name, colorHex)) { BookCategory.fromJson(it) }

    fun renameCategory(
        categoryId: String,
        newName: String,
        newColorHex: String
    ): Result<BookCategory> = parseObject(
        nativeRenameCategory(categoryId, newName, newColorHex)
    ) { BookCategory.fromJson(it) }

    fun deleteCategory(categoryId: String): Result<Boolean> =
        parseBool(nativeDeleteCategory(categoryId))

    fun reorderCategories(orderedIds: List<String>): Result<List<BookCategory>> =
        parseArray(nativeReorderCategories(JSONArray(orderedIds).toString())) {
            BookCategory.fromJson(it)
        }

    fun importKeiyoushiBytes(
        sourceUrl: String,
        fetchUrl: String,
        indexBytes: ByteArray,
        extListBytes: ByteArray? = null,
    ): Result<KeiyoushiDecodeOutcome> = parseObject(
        nativeImportKeiyoushiBytes(sourceUrl, fetchUrl, indexBytes, extListBytes)
    ) { obj ->
        when (obj.optString("status")) {
            "need_extension_list" -> KeiyoushiDecodeOutcome.NeedExtensionList(
                extensionListUrl = obj.getString("extension_list_url")
            )
            "ready" -> KeiyoushiDecodeOutcome.Ready(
                catalog = KeiyoushiCatalog.fromJson(obj.getJSONObject("catalog"))
            )
            else -> throw IllegalStateException("Respuesta desconocida al decodificar catálogo")
        }
    }

    fun listKeiyoushiCatalogs(): Result<List<KeiyoushiCatalogSummary>> =
        parseArray(nativeListKeiyoushiCatalogs()) { KeiyoushiCatalogSummary.fromJson(it) }

    fun loadKeiyoushiCatalog(sourceUrl: String): Result<KeiyoushiCatalog> =
        parseObject(nativeLoadKeiyoushiCatalog(sourceUrl)) { KeiyoushiCatalog.fromJson(it) }

    fun deleteKeiyoushiCatalog(sourceUrl: String): Result<Boolean> =
        parseBool(nativeDeleteKeiyoushiCatalog(sourceUrl))

    fun setBookCategories(bookId: String, categoryIds: List<String>): Result<List<String>> =
        runCatching {
            val idsJson = JSONArray(categoryIds).toString()
            val root = JSONObject(nativeSetBookCategories(bookId, idsJson))
            if (!root.optBoolean("ok", false)) {
                throw IllegalStateException(root.optString("error", "Error inesperado"))
            }
            val arr = root.getJSONArray("data")
            buildList(arr.length()) {
                for (i in 0 until arr.length()) add(arr.getString(i))
            }
        }

    private fun <T> parseObject(raw: String, mapper: (JSONObject) -> T): Result<T> = runCatching {
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) {
            throw IllegalStateException(root.optString("error", "Error inesperado"))
        }
        mapper(root.getJSONObject("data"))
    }

    private fun <T> parseArray(raw: String, mapper: (JSONObject) -> T): Result<List<T>> = runCatching {
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) {
            throw IllegalStateException(root.optString("error", "Error inesperado"))
        }
        val arr: JSONArray = root.getJSONArray("data")
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                add(mapper(arr.getJSONObject(i)))
            }
        }
    }

    private fun parseString(raw: String): Result<String> = runCatching {
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) {
            throw IllegalStateException(root.optString("error", "Error inesperado"))
        }
        root.getString("data")
    }

    private fun parseInt(raw: String): Result<Int> = runCatching {
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) {
            throw IllegalStateException(root.optString("error", "Error inesperado"))
        }
        root.getInt("data")
    }

    private fun parseBool(raw: String): Result<Boolean> = runCatching {
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) {
            throw IllegalStateException(root.optString("error", "Error inesperado"))
        }
        root.getBoolean("data")
    }
}
