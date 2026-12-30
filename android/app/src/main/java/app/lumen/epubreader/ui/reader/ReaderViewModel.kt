package app.lumen.epubreader.ui.reader

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.lumen.epubreader.bridge.BookCategory
import app.lumen.epubreader.bridge.BookDetails
import app.lumen.epubreader.bridge.BookFormat
import app.lumen.epubreader.bridge.ChapterContent
import app.lumen.epubreader.bridge.KeiyoushiCatalog
import app.lumen.epubreader.bridge.KeiyoushiCatalogSummary
import app.lumen.epubreader.bridge.KeiyoushiDecodeOutcome
import app.lumen.epubreader.bridge.KeiyoushiExtension
import app.lumen.epubreader.bridge.LibraryBook
import app.lumen.epubreader.bridge.LumenBridge
import app.lumen.epubreader.bridge.PageTurnMode
import app.lumen.epubreader.bridge.ReaderSettings
import app.lumen.epubreader.bridge.SearchResult
import app.lumen.epubreader.bridge.ThemeTokens
import app.lumen.epubreader.extensions.ExtensionLibraryStore
import app.lumen.epubreader.extensions.ExtensionManager
import app.lumen.epubreader.extensions.ExtensionUpdatesStore
import app.lumen.epubreader.extensions.InstalledExtensionRecord
import app.lumen.epubreader.extensions.LoadedExtensionSource
import app.lumen.epubreader.extensions.SavedExtensionItem
import app.lumen.epubreader.extensions.UpdateChapterEntry
import app.lumen.epubreader.settings.PerFilePageModeStore
import app.lumen.epubreader.media.PdfPageRenderer
import app.lumen.epubreader.media.WebRepositoryClient
import app.lumen.epubreader.playback.PlaybackController
import app.lumen.epubreader.playback.PlaybackUiState
import app.lumen.epubreader.translation.TranslationManager
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.URL
import kotlin.math.max

enum class ScreenDestination {
    LIBRARY,
    READER,
    EXTENSIONS,
    EXTENSION_READER,
    UPDATES,
}

sealed class NavBackEntry {
    data object Library : NavBackEntry()
    data object Updates : NavBackEntry()
    data class ExtensionGrid(val sourceId: String?) : NavBackEntry()
    data class ExtensionDetail(
        val sourceId: String,
        val manga: SManga,
        val restoreLibraryQuery: String? = null,
    ) : NavBackEntry()
}

data class ActiveExtensionStream(
    val source: LoadedExtensionSource,
    val manga: SManga,
    val chapters: List<SChapter>,
    val chapterIndex: Int,
)

data class ChapterDownloadProgress(
    val done: Int,
    val total: Int,
)

data class RepoSearchHit(
    val source: LoadedExtensionSource,
    val manga: SManga,
)

data class CatalogExtensionHit(
    val catalogUrl: String,
    val catalogName: String,
    val extension: KeiyoushiExtension,
)

data class PendingExtensionCategories(
    val key: String,
    val title: String,
    val categoryIds: List<String>,
    val source: LoadedExtensionSource? = null,
    val manga: SManga? = null,
    val aliasUrl: String? = null,
)

sealed class LibraryFilter {
    data object All : LibraryFilter()
    data object Favorites : LibraryFilter()
    data object Unclassified : LibraryFilter()
    data class Category(val categoryId: String) : LibraryFilter()
}

data class AppUiState(
    val initialized: Boolean = false,
    val isLoading: Boolean = true,
    val importProgressText: String? = null,
    val destination: ScreenDestination = ScreenDestination.LIBRARY,
    val navBackStack: List<NavBackEntry> = emptyList(),
    val books: List<LibraryBook> = emptyList(),
    val categories: List<BookCategory> = emptyList(),
    val selectedFilter: LibraryFilter = LibraryFilter.All,
    val filterHistory: List<LibraryFilter> = emptyList(),
    val libraryQuery: String = "",
    val settings: ReaderSettings = ReaderSettings(),
    val activePageTurnMode: PageTurnMode = PageTurnMode.VERTICAL_SCROLL,
    val themeTokens: ThemeTokens = ThemeTokens(),
    val activeBook: BookDetails? = null,
    val currentChapter: ChapterContent? = null,
    val currentChapterIndex: Int = 0,
    val jumpToBlockIndex: Int? = null,
    val pageTurnSignal: Int = 0,
    val showChrome: Boolean = true,
    val showCustomizationSheet: Boolean = false,
    val showTocSheet: Boolean = false,
    val showPlaybackSheet: Boolean = false,
    val showPlaybackMiniBar: Boolean = false,
    val showCategoryManager: Boolean = false,
    val showWebRepoDialog: Boolean = false,
    val showBackupDialog: Boolean = false,
    val pendingBackupRestoreCount: Int = 0,
    val webRepoLoading: Boolean = false,
    val webRepoError: String? = null,
    val webRepoDiscoveredDocs: List<String> = emptyList(),
    val webGalleryRefreshNonce: Int = 0,
    val keiyoushiCatalogs: List<KeiyoushiCatalogSummary> = emptyList(),
    val activeKeiyoushiCatalog: KeiyoushiCatalog? = null,
    val showKeiyoushiSheet: Boolean = false,
    val keiyoushiRefreshing: Boolean = false,
    val keiyoushiOfflineNotice: String? = null,
    val installedExtensions: List<InstalledExtensionRecord> = emptyList(),
    val loadedExtensionSources: List<LoadedExtensionSource> = emptyList(),
    val installingExtensionPackage: String? = null,
    val browserSourceId: String? = null,
    val browserSelectedManga: SManga? = null,
    val browserBrowseMode: Int = 0,
    val browserSearchQuery: String = "",
    val browserAppliedQuery: String = "",
    val activeStreamSession: ActiveExtensionStream? = null,
    val savedExtensionItems: Map<String, SavedExtensionItem> = emptyMap(),
    val updateEntries: List<UpdateChapterEntry> = emptyList(),
    val updatesLastRefreshedAtMs: Long = 0L,
    val updatesLastSeenAtMs: Long = 0L,
    val isRefreshingUpdates: Boolean = false,
    val isRefreshingHome: Boolean = false,
    val downloadingChapters: Map<String, ChapterDownloadProgress> = emptyMap(),
    val bookPendingCategories: LibraryBook? = null,
    val extensionPendingCategories: PendingExtensionCategories? = null,
    val repoSearchHits: List<RepoSearchHit> = emptyList(),
    val catalogSearchHits: List<CatalogExtensionHit> = emptyList(),
    val isRepoSearching: Boolean = false,
    val searchResults: List<SearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class ReaderViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    val playback = PlaybackController(application) { nextChapterIndex ->
        advancePlaybackToChapter(nextChapterIndex)
    }
    val playbackState: StateFlow<PlaybackUiState> = playback.state

    private val imageCache = mutableMapOf<String, ByteArray>()
    private val cachedCatalogsByUrl = mutableMapOf<String, KeiyoushiCatalog>()
    private var dataDirPath: String = ""
    private var saveSettingsJob: Job? = null
    private var saveProgressJob: Job? = null
    private var saveExtProgressJob: Job? = null
    private var repoSearchJob: Job? = null
    private var extensionLoadJob: Job? = null

    init {
        initializeEngine()
        viewModelScope.launch {
            ExtensionLibraryStore.items.collect { map ->
                _uiState.update { it.copy(savedExtensionItems = map) }
            }
        }
        viewModelScope.launch {
            ExtensionUpdatesStore.entries.collect { list ->
                _uiState.update { it.copy(updateEntries = list) }
            }
        }
        viewModelScope.launch {
            ExtensionUpdatesStore.lastRefreshedAtMs.collect { ts ->
                _uiState.update { it.copy(updatesLastRefreshedAtMs = ts) }
            }
        }
        viewModelScope.launch {
            ExtensionUpdatesStore.lastSeenAtMs.collect { ts ->
                _uiState.update { it.copy(updatesLastSeenAtMs = ts) }
            }
        }
    }

    private fun initializeEngine() {
        val appCtx = getApplication<Application>()
        dataDirPath = appCtx.filesDir.absolutePath + "/lumen_data"

        // Si LumenApplication ya terminó el snapshot en RAM, poblar Frame 0 sin mostrar carga.
        val instant = app.lumen.epubreader.LumenApplication.peekWarmStartupSnapshot()
        if (instant != null && instant.initError == null) {
            applyStartupSnapshot(instant)
            launchDeferredPhase2(appCtx, instant.savedExtensionItems)
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val snap = app.lumen.epubreader.LumenApplication.awaitStartupSnapshot(appCtx)
            if (snap.initError != null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "No se pudo iniciar Leer es vivir.: ${snap.initError}",
                    )
                }
                return@launch
            }
            applyStartupSnapshot(snap)
            launchDeferredPhase2(appCtx, snap.savedExtensionItems)
        }
    }

    private fun applyStartupSnapshot(snap: app.lumen.epubreader.StartupSnapshot) {
        val restoredFilter = decodeLibraryFilter(snap.settings.lastLibraryFilter, snap.categories)
        playback.updateSpeed(snap.settings.ttsSpeed)
        playback.updatePitch(snap.settings.ttsPitch)
        playback.updateVoice(snap.settings.ttsVoiceName)
        playback.setAutoAdvance(snap.settings.playbackAutoAdvance)

        _uiState.update {
            it.copy(
                initialized = true,
                isLoading = false,
                books = snap.books,
                categories = snap.categories,
                selectedFilter = restoredFilter,
                settings = snap.settings,
                themeTokens = snap.themeTokens,
                savedExtensionItems = snap.savedExtensionItems,
            )
        }
    }

    private fun launchDeferredPhase2(
        appCtx: Application,
        savedExtItems: Map<String, SavedExtensionItem>,
    ) {
        // Fase 2 (diferida en segundo plano): stores auxiliares, catálogos, extensiones y traductor
        extensionLoadJob = viewModelScope.launch(Dispatchers.IO) {
            app.lumen.epubreader.LumenApplication.ensureExtensionDependenciesRegistered(appCtx)
            ExtensionManager.attachContext(appCtx)
            PerFilePageModeStore.ensureLoaded(appCtx)
            ExtensionUpdatesStore.ensureLoaded(appCtx)

            val savedCatalogs = LumenBridge.listKeiyoushiCatalogs().getOrDefault(emptyList())
            val installedExts = ExtensionManager.listInstalled(appCtx)
            _uiState.update {
                it.copy(
                    keiyoushiCatalogs = savedCatalogs,
                    installedExtensions = installedExts,
                )
            }
            val loadedSources = ExtensionManager.loadAllSources(appCtx).getOrDefault(emptyList())
            _uiState.update { cur ->
                cur.copy(
                    loadedExtensionSources = loadedSources,
                    browserSourceId = cur.browserSourceId ?: loadedSources.firstOrNull()?.id,
                )
            }
            if (loadedSources.isNotEmpty()) {
                launch { ExtensionManager.prewarmSearchFilters(loadedSources) }
            }
            if (loadedSources.isNotEmpty() && savedExtItems.values.any { it.isFavorite || it.savedToHome }) {
                delay(1_200L)
                refreshUpdates(silent = true)
            }
        }

        // Precarga ligera del traductor una vez que la UI ya está dibujada y estable
        viewModelScope.launch(Dispatchers.IO) {
            delay(750L)
            TranslationManager.ensureInitialized(appCtx)
        }
    }

    fun updateLibraryQuery(query: String) {
        _uiState.update { it.copy(libraryQuery = query) }
        repoSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(
                    repoSearchHits = emptyList(),
                    catalogSearchHits = emptyList(),
                    isRepoSearching = false,
                )
            }
            return
        }
        repoSearchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(180L)
            executeRepositorySearch(trimmed)
        }
    }

    fun triggerRepositorySearchNow() {
        val trimmed = _uiState.value.libraryQuery.trim()
        if (trimmed.length < 2) return
        repoSearchJob?.cancel()
        repoSearchJob = viewModelScope.launch(Dispatchers.IO) {
            executeRepositorySearch(trimmed)
        }
    }

    /**
     * Launches an immediate repository search in the main app search bar for a tapped online title,
     * keeping the current detail screen on the back stack so system back returns seamlessly.
     */
    fun searchTitleInRepositories(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val s = _uiState.value
        val pushEntry: NavBackEntry? = when (s.destination) {
            ScreenDestination.EXTENSIONS -> {
                val srcId = s.browserSourceId
                val manga = s.browserSelectedManga
                if (srcId != null && manga != null) {
                    NavBackEntry.ExtensionDetail(
                        sourceId = srcId,
                        manga = manga,
                        restoreLibraryQuery = s.libraryQuery,
                    )
                } else {
                    NavBackEntry.ExtensionGrid(srcId)
                }
            }
            ScreenDestination.UPDATES -> NavBackEntry.Updates
            else -> null
        }
        val nextStack = if (pushEntry != null && s.navBackStack.lastOrNull() != pushEntry) {
            s.navBackStack + pushEntry
        } else {
            s.navBackStack
        }
        repoSearchJob?.cancel()
        _uiState.update { state ->
            state.copy(
                destination = ScreenDestination.LIBRARY,
                navBackStack = nextStack,
                libraryQuery = trimmed,
                browserSelectedManga = null,
                activeStreamSession = null,
                showCustomizationSheet = false,
                showCategoryManager = false,
                showWebRepoDialog = false,
                showKeiyoushiSheet = false,
            )
        }
        if (trimmed.length >= 2) {
            repoSearchJob = viewModelScope.launch(Dispatchers.IO) {
                executeRepositorySearch(trimmed)
            }
        } else {
            _uiState.update {
                it.copy(
                    repoSearchHits = emptyList(),
                    catalogSearchHits = emptyList(),
                    isRepoSearching = false,
                )
            }
        }
    }

    private suspend fun executeRepositorySearch(query: String) {
        val lowerQ = query.lowercase()
        val catalogSummaries = _uiState.value.keiyoushiCatalogs
        val rawSources = _uiState.value.loadedExtensionSources
        val sources = ExtensionManager.sortSourcesBySearchSpeed(rawSources)

        // Emit any instant (<1 ms) in-memory cached prefix hits immediately while live searches run.
        val seenKeys = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        val provisionalHits = buildList {
            for (src in sources) {
                for (m in ExtensionManager.findCachedSearchPrefixHits(src.source, query, limit = 6)) {
                    val k = "${src.id}::${m.url}"
                    if (seenKeys.add(k)) {
                        add(RepoSearchHit(src, m))
                    }
                }
            }
        }

        _uiState.update {
            it.copy(
                isRepoSearching = sources.isNotEmpty() || catalogSummaries.isNotEmpty(),
                repoSearchHits = provisionalHits,
                catalogSearchHits = emptyList(),
            )
        }

        val firstLiveArrived = java.util.concurrent.atomic.AtomicBoolean(false)

        coroutineScope {
            // 1) Search cached Keiyoushi protobuf catalogs in parallel with live HTTP searches.
            val catalogJob = async {
                val catalogHits = mutableListOf<CatalogExtensionHit>()
                for (summary in catalogSummaries) {
                    val catalog = synchronized(cachedCatalogsByUrl) { cachedCatalogsByUrl[summary.sourceUrl] }
                        ?: LumenBridge.loadKeiyoushiCatalog(summary.sourceUrl).getOrNull()?.also {
                            synchronized(cachedCatalogsByUrl) { cachedCatalogsByUrl[summary.sourceUrl] = it }
                        }
                        ?: continue
                    for (ext in catalog.extensions) {
                        val matched = ext.name.lowercase().contains(lowerQ) ||
                            ext.packageName.lowercase().contains(lowerQ) ||
                            ext.sources.any {
                                it.name.lowercase().contains(lowerQ) || it.homeUrl.lowercase().contains(lowerQ)
                            }
                        if (matched) {
                            catalogHits.add(CatalogExtensionHit(catalog.sourceUrl, catalog.name, ext))
                            if (catalogHits.size >= 24) break
                        }
                    }
                    if (catalogHits.size >= 24) break
                }
                _uiState.update { state ->
                    if (state.libraryQuery.trim().equals(query, ignoreCase = true)) {
                        state.copy(
                            catalogSearchHits = catalogHits,
                            isRepoSearching = if (sources.isEmpty()) false else state.isRepoSearching,
                        )
                    } else {
                        state
                    }
                }
            }

            if (sources.isEmpty()) {
                catalogJob.await()
                return@coroutineScope
            }

            // 2) Fire all installed extension searches immediately in parallel (fastest sources first)
            //    and stream each source's results to the UI the millisecond it finishes.
            val spinnerGraceJob = kotlinx.coroutines.CompletableDeferred<Unit>()
            val sourceJobs = sources.map { src ->
                async {
                    val res = withTimeoutOrNull(6_500L) {
                        ExtensionManager.fetchSearch(src.source, 1, query, forceRefresh = false).getOrNull()
                    }
                    val hits = res?.mangas.orEmpty().take(12).mapNotNull { m ->
                        val k = "${src.id}::${m.url}"
                        if (seenKeys.add(k)) RepoSearchHit(src, m) else null
                    }
                    if (hits.isNotEmpty()) {
                        if (firstLiveArrived.compareAndSet(false, true)) {
                            spinnerGraceJob.complete(Unit)
                        }
                        _uiState.update { state ->
                            if (state.libraryQuery.trim().equals(query, ignoreCase = true)) {
                                state.copy(repoSearchHits = state.repoSearchHits + hits)
                            } else {
                                state
                            }
                        }
                    }
                }
            }

            // Stop the loading indicator promptly once fast sources have responded instead of hanging
            // behind a single slow/Cloudflare source; any late-finishing source still merges cleanly.
            val graceWatcher = launch {
                spinnerGraceJob.await()
                delay(2_200L)
                _uiState.update { state ->
                    if (state.libraryQuery.trim().equals(query, ignoreCase = true)) {
                        state.copy(isRepoSearching = false)
                    } else {
                        state
                    }
                }
            }

            catalogJob.await()
            sourceJobs.awaitAll()
            graceWatcher.cancel()
        }

        _uiState.update { state ->
            if (state.libraryQuery.trim().equals(query, ignoreCase = true)) {
                state.copy(isRepoSearching = false)
            } else {
                state
            }
        }
    }

    fun selectLibraryFilter(filter: LibraryFilter) {
        val changed = _uiState.value.selectedFilter != filter
        _uiState.update { state ->
            if (state.selectedFilter == filter) {
                state
            } else {
                state.copy(
                    filterHistory = (state.filterHistory + state.selectedFilter).takeLast(12),
                    selectedFilter = filter,
                )
            }
        }
        if (changed) {
            persistLastLibraryFilter(filter)
        }
    }

    private fun persistLastLibraryFilter(filter: LibraryFilter) {
        val encoded = encodeLibraryFilter(filter)
        if (_uiState.value.settings.lastLibraryFilter == encoded) return
        updateSettings { it.copy(lastLibraryFilter = encoded) }
    }

    private fun encodeLibraryFilter(filter: LibraryFilter): String = when (filter) {
        LibraryFilter.All -> "all"
        LibraryFilter.Favorites -> "favorites"
        LibraryFilter.Unclassified -> "unclassified"
        is LibraryFilter.Category -> "cat:${filter.categoryId}"
    }

    private fun decodeLibraryFilter(raw: String, categories: List<BookCategory>): LibraryFilter =
        when {
            raw == "favorites" -> LibraryFilter.Favorites
            raw == "unclassified" -> LibraryFilter.Unclassified
            raw.startsWith("cat:") -> {
                val id = raw.removePrefix("cat:")
                if (categories.any { it.id == id }) LibraryFilter.Category(id) else LibraryFilter.All
            }
            else -> LibraryFilter.All
        }

    fun importEpubsFromUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    importProgressText = if (uris.size == 1) {
                        "Importando archivo…"
                    } else {
                        "Importando 1 de ${uris.size}…"
                    },
                )
            }

            var importedCount = 0
            var failedCount = 0
            var lastImported: LibraryBook? = null
            var lastError: String? = null

            uris.forEachIndexed { idx, uri ->
                if (uris.size > 1) {
                    _uiState.update {
                        it.copy(importProgressText = "Importando ${idx + 1} de ${uris.size}…")
                    }
                }
                val result = runCatching {
                    val displayName = resolveDisplayName(context, uri) ?: "documento"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("No se pudo abrir el archivo seleccionado")
                    val imported = LumenBridge.importEpubBytes(bytes, displayName).getOrThrow()
                    val enriched = enrichPdfMetadataIfNeeded(imported)
                    app.lumen.epubreader.settings.ProgressBackupManager.applyPendingProgressIfPresent(context, enriched)
                    enriched
                }
                result.onSuccess { book ->
                    importedCount++
                    lastImported = book
                }.onFailure { err ->
                    failedCount++
                    lastError = err.message
                }
            }

            val books = LumenBridge.listBooks().getOrDefault(emptyList())
            val remainingPending = app.lumen.epubreader.settings.ProgressBackupManager.pendingLocalCount(context)
            val summaryMessage = when {
                importedCount == 1 && failedCount == 0 ->
                    "Se importó “${lastImported?.title ?: "archivo"}” (${lastImported?.format?.badge ?: ""})"
                importedCount > 1 && failedCount == 0 ->
                    "Se importaron $importedCount archivos"
                importedCount > 0 && failedCount > 0 ->
                    "$importedCount importados, $failedCount no válidos"
                else -> null
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    importProgressText = null,
                    books = books,
                    pendingBackupRestoreCount = remainingPending,
                    statusMessage = summaryMessage,
                    errorMessage = if (importedCount == 0 && failedCount > 0) {
                        "No se pudo importar: ${lastError ?: "formato no válido (EPUB, PDF, CBZ o CBR)"}"
                    } else null,
                )
            }

            if (uris.size == 1 && importedCount == 1 && lastImported != null) {
                openBook(lastImported!!.id)
            }
        }
    }

    fun setShowBackupDialog(show: Boolean) {
        val appCtx = getApplication<Application>()
        _uiState.update {
            it.copy(
                showBackupDialog = show,
                showWebRepoDialog = if (show) false else it.showWebRepoDialog,
                showCategoryManager = if (show) false else it.showCategoryManager,
                showCustomizationSheet = if (show) false else it.showCustomizationSheet,
            )
        }
        if (show) {
            viewModelScope.launch(Dispatchers.IO) {
                val pending = app.lumen.epubreader.settings.ProgressBackupManager.pendingLocalCount(appCtx)
                _uiState.update { it.copy(pendingBackupRestoreCount = pending) }
            }
        }
    }

    fun exportHomeProgressBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val books = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
                val savedExt = ExtensionLibraryStore.ensureLoaded(context)
                val json = app.lumen.epubreader.settings.ProgressBackupManager.exportHomeProgressJson(books, savedExt)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: throw IllegalStateException("No se pudo escribir el archivo de copia")
                books.size + savedExt.values.count { it.savedToHome }
            }
            res.onSuccess { count ->
                _uiState.update {
                    it.copy(statusMessage = "Copia de progreso guardada ($count ${if (count == 1) "obra" else "obras"})")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = "No se pudo guardar la copia: ${err.message}")
                }
            }
        }
    }

    fun restoreHomeProgressBackupFromUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw IllegalStateException("No se pudo leer el archivo seleccionado")
                val currentBooks = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
                app.lumen.epubreader.settings.ProgressBackupManager.restoreFromJson(context, json, currentBooks).getOrThrow()
            }
            res.onSuccess { stats ->
                val refreshedBooks = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
                val refreshedExt = ExtensionLibraryStore.ensureLoaded(context)
                val pending = app.lumen.epubreader.settings.ProgressBackupManager.pendingLocalCount(context)
                val appliedNow = stats.localRestored + stats.onlineRestored
                val msg = buildString {
                    append("Progreso restaurado: $appliedNow ${if (appliedNow == 1) "obra aplicada" else "obras aplicadas"}")
                    if (stats.localPending > 0) {
                        append(" · ${stats.localPending} ${if (stats.localPending == 1) "pendiente" else "pendientes"} al importar")
                    }
                }
                _uiState.update {
                    it.copy(
                        books = refreshedBooks,
                        savedExtensionItems = refreshedExt,
                        pendingBackupRestoreCount = pending,
                        statusMessage = msg,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = "No se pudo restaurar la copia: ${err.message}")
                }
            }
        }
    }

    private suspend fun enrichPdfMetadataIfNeeded(book: LibraryBook): LibraryBook {
        if (book.format != BookFormat.PDF || dataDirPath.isBlank()) return book
        val coverFile = File(dataDirPath, "covers/${book.id}.png")
        val pageCount = PdfPageRenderer.extractMetadataAndCover(
            pdfPath = book.epubFilePath,
            coverOutputFile = coverFile,
        ).getOrNull() ?: return book
        return LumenBridge.updateBookExternalMeta(
            bookId = book.id,
            pageCount = pageCount,
            coverFilePath = coverFile.absolutePath,
        ).getOrDefault(book.copy(chapterCount = pageCount, coverFilePath = coverFile.absolutePath))
    }

    fun setShowWebRepoDialog(show: Boolean) {
        _uiState.update {
            it.copy(
                showWebRepoDialog = show,
                webRepoError = null,
                webRepoDiscoveredDocs = if (!show) emptyList() else it.webRepoDiscoveredDocs,
                showCustomizationSheet = if (show) false else it.showCustomizationSheet,
                showCategoryManager = if (show) false else it.showCategoryManager,
                showKeiyoushiSheet = if (show) false else it.showKeiyoushiSheet,
            )
        }
        if (show) {
            viewModelScope.launch(Dispatchers.IO) {
                val saved = LumenBridge.listKeiyoushiCatalogs().getOrDefault(emptyList())
                _uiState.update { it.copy(keiyoushiCatalogs = saved) }
            }
        }
    }

    fun setShowKeiyoushiSheet(show: Boolean) {
        _uiState.update {
            it.copy(
                showKeiyoushiSheet = show,
                keiyoushiOfflineNotice = if (!show) null else it.keiyoushiOfflineNotice,
            )
        }
    }

    private fun isProtobufCatalogUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return path.endsWith(".pb") || path.endsWith(".pb.gz") || path.endsWith(".proto.gz")
    }

    fun importKeiyoushiCatalog(rawUrl: String, isRefresh: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                if (isRefresh) {
                    it.copy(keiyoushiRefreshing = true, keiyoushiOfflineNotice = null)
                } else {
                    it.copy(webRepoLoading = true, webRepoError = null, webRepoDiscoveredDocs = emptyList())
                }
            }
            val normalizedUrl = runCatching { WebRepositoryClient.normalizeUrl(rawUrl) }.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        webRepoLoading = false,
                        keiyoushiRefreshing = false,
                        webRepoError = "Enlace inválido: ${err.message}",
                        errorMessage = if (isRefresh) "Enlace inválido: ${err.message}" else it.errorMessage,
                    )
                }
                return@launch
            }

            val result = runCatching {
                val (indexBytes, _) = WebRepositoryClient.downloadBytes(normalizedUrl, maxBytes = 16 * 1024 * 1024).getOrThrow()
                val firstOutcome = LumenBridge.importKeiyoushiBytes(
                    sourceUrl = normalizedUrl,
                    fetchUrl = normalizedUrl,
                    indexBytes = indexBytes,
                    extListBytes = null,
                ).getOrThrow()
                when (firstOutcome) {
                    is KeiyoushiDecodeOutcome.Ready -> firstOutcome.catalog
                    is KeiyoushiDecodeOutcome.NeedExtensionList -> {
                        val resolvedListUrl = URL(URL(normalizedUrl), firstOutcome.extensionListUrl).toString()
                        val (listBytes, _) = WebRepositoryClient.downloadBytes(resolvedListUrl, maxBytes = 24 * 1024 * 1024).getOrThrow()
                        val secondOutcome = LumenBridge.importKeiyoushiBytes(
                            sourceUrl = normalizedUrl,
                            fetchUrl = resolvedListUrl,
                            indexBytes = indexBytes,
                            extListBytes = listBytes,
                        ).getOrThrow()
                        when (secondOutcome) {
                            is KeiyoushiDecodeOutcome.Ready -> secondOutcome.catalog
                            is KeiyoushiDecodeOutcome.NeedExtensionList ->
                                throw IllegalStateException("El índice solicitó otra lista externa no resuelta")
                        }
                    }
                }
            }

            result.onSuccess { catalog ->
                cachedCatalogsByUrl[catalog.sourceUrl] = catalog
                val saved = LumenBridge.listKeiyoushiCatalogs().getOrDefault(_uiState.value.keiyoushiCatalogs)
                _uiState.update {
                    it.copy(
                        webRepoLoading = false,
                        keiyoushiRefreshing = false,
                        showWebRepoDialog = false,
                        keiyoushiCatalogs = saved,
                        activeKeiyoushiCatalog = catalog,
                        showKeiyoushiSheet = true,
                        keiyoushiOfflineNotice = null,
                        statusMessage = "Catálogo “${catalog.name}” cargado (${catalog.extensions.size} extensiones)",
                    )
                }
            }.onFailure { err ->
                // Spec requirement: on network/format error, display error AND preserve previous local cache.
                val cached = LumenBridge.loadKeiyoushiCatalog(normalizedUrl).getOrNull()
                if (cached != null) {
                    _uiState.update {
                        it.copy(
                            webRepoLoading = false,
                            keiyoushiRefreshing = false,
                            showWebRepoDialog = false,
                            activeKeiyoushiCatalog = cached,
                            showKeiyoushiSheet = true,
                            keiyoushiOfflineNotice = "Error al actualizar (${err.message}). Mostrando caché local guardado.",
                            errorMessage = "No se pudo actualizar: ${err.message} (caché conservado)",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            webRepoLoading = false,
                            keiyoushiRefreshing = false,
                            webRepoError = "No se pudo leer el catálogo: ${err.message}",
                            errorMessage = if (isRefresh) "No se pudo actualizar: ${err.message}" else it.errorMessage,
                        )
                    }
                }
            }
        }
    }

    fun openSavedKeiyoushiCatalog(sourceUrl: String) {
        viewModelScope.launch(Dispatchers.IO) {
            LumenBridge.loadKeiyoushiCatalog(sourceUrl).onSuccess { catalog ->
                _uiState.update {
                    it.copy(
                        showWebRepoDialog = false,
                        activeKeiyoushiCatalog = catalog,
                        showKeiyoushiSheet = true,
                        keiyoushiOfflineNotice = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(webRepoError = err.message) }
            }
        }
    }

    fun refreshActiveKeiyoushiCatalog() {
        val url = _uiState.value.activeKeiyoushiCatalog?.sourceUrl ?: return
        importKeiyoushiCatalog(url, isRefresh = true)
    }

    fun deleteSavedKeiyoushiCatalog(sourceUrl: String) {
        cachedCatalogsByUrl.remove(sourceUrl)
        viewModelScope.launch(Dispatchers.IO) {
            LumenBridge.deleteKeiyoushiCatalog(sourceUrl)
            val saved = LumenBridge.listKeiyoushiCatalogs().getOrDefault(emptyList())
            _uiState.update { state ->
                val closeActive = state.activeKeiyoushiCatalog?.sourceUrl == sourceUrl
                state.copy(
                    keiyoushiCatalogs = saved,
                    activeKeiyoushiCatalog = if (closeActive) null else state.activeKeiyoushiCatalog,
                    showKeiyoushiSheet = if (closeActive) false else state.showKeiyoushiSheet,
                    statusMessage = "Catálogo guardado eliminado",
                )
            }
        }
    }

    fun importWebRepository(rawUrl: String, titleOverride: String = "") {
        val trimmed = rawUrl.trim()
        if (isProtobufCatalogUrl(trimmed)) {
            importKeiyoushiCatalog(trimmed, isRefresh = false)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    webRepoLoading = true,
                    webRepoError = null,
                    webRepoDiscoveredDocs = emptyList(),
                )
            }
            val result = runCatching {
                val normalizedUrl = WebRepositoryClient.normalizeUrl(trimmed)
                val fetchUrl = LumenBridge.rewriteRepoFetchUrl(normalizedUrl).getOrDefault(normalizedUrl)
                val payload = WebRepositoryClient.fetchListing(fetchUrl).getOrThrow()
                val lowerCt = payload.contentType.lowercase()
                val looksBinaryProto = lowerCt.contains("protobuf") ||
                    lowerCt.contains("gzip") ||
                    (lowerCt.contains("octet-stream") && payload.bodyText.isNotEmpty())
                if (looksBinaryProto) {
                    importKeiyoushiCatalog(normalizedUrl, isRefresh = false)
                    return@launch
                }
                LumenBridge.importWebGallery(
                    sourceUrl = normalizedUrl,
                    fetchUrl = payload.finalUrl,
                    body = payload.bodyText,
                    contentType = payload.contentType,
                    titleOverride = titleOverride,
                ).getOrThrow()
            }

            result.onFailure { err ->
                _uiState.update {
                    it.copy(
                        webRepoLoading = false,
                        webRepoError = "No se pudo abrir el enlace: ${err.message}",
                    )
                }
                return@launch
            }

            val importResult = result.getOrThrow()
            var galleryBook = importResult.book
            if (galleryBook.pageUrls.isNotEmpty() && dataDirPath.isNotBlank()) {
                val coverFile = WebRepositoryClient.downloadAndCacheCover(
                    dataDir = dataDirPath,
                    bookId = galleryBook.id,
                    imageUrl = galleryBook.pageUrls.first(),
                )
                if (coverFile != null) {
                    galleryBook = LumenBridge.updateBookExternalMeta(
                        bookId = galleryBook.id,
                        pageCount = galleryBook.pageUrls.size,
                        coverFilePath = coverFile.absolutePath,
                    ).getOrDefault(galleryBook.copy(coverFilePath = coverFile.absolutePath))
                }
            }

            val books = LumenBridge.listBooks().getOrDefault(emptyList())
            val hasImages = galleryBook.pageUrls.isNotEmpty()
            val hasDocs = importResult.documentUrls.isNotEmpty()

            if (hasImages) {
                _uiState.update {
                    it.copy(
                        webRepoLoading = false,
                        showWebRepoDialog = false,
                        webRepoDiscoveredDocs = emptyList(),
                        books = books,
                        statusMessage = "Galería añadida (${galleryBook.pageUrls.size} ${if (galleryBook.pageUrls.size == 1) "imagen" else "imágenes"})",
                    )
                }
                openBook(galleryBook.id)
            } else if (hasDocs) {
                _uiState.update {
                    it.copy(
                        webRepoLoading = false,
                        books = books,
                        webRepoDiscoveredDocs = importResult.documentUrls,
                        webRepoError = null,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        webRepoLoading = false,
                        webRepoError = "No se encontraron imágenes ni libros compatibles en ese enlace.",
                    )
                }
            }
        }
    }

    fun importDocumentFromUrl(docUrl: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(webRepoLoading = true, webRepoError = null) }
            val result = runCatching {
                val (bytes, _) = WebRepositoryClient.downloadBytes(docUrl, maxBytes = 80 * 1024 * 1024).getOrThrow()
                val fileName = docUrl.substringAfterLast('/').substringBefore('?').ifBlank { "documento" }
                val imported = LumenBridge.importEpubBytes(bytes, fileName).getOrThrow()
                enrichPdfMetadataIfNeeded(imported)
            }
            result.onSuccess { book ->
                val books = LumenBridge.listBooks().getOrDefault(emptyList())
                _uiState.update {
                    it.copy(
                        webRepoLoading = false,
                        showWebRepoDialog = false,
                        webRepoDiscoveredDocs = emptyList(),
                        books = books,
                        statusMessage = "Descargado “${book.title}” (${book.format.badge})",
                    )
                }
                openBook(book.id)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        webRepoLoading = false,
                        webRepoError = "No se pudo descargar el documento: ${err.message}",
                    )
                }
            }
        }
    }

    fun refreshActiveWebGallery() {
        val currentBook = _uiState.value.activeBook?.book ?: return
        val sourceUrl = currentBook.sourceUrl ?: return
        if (currentBook.format != BookFormat.WEB_GALLERY) return

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(statusMessage = "Actualizando galería…") }
            val result = runCatching {
                val fetchUrl = LumenBridge.rewriteRepoFetchUrl(sourceUrl).getOrDefault(sourceUrl)
                val payload = WebRepositoryClient.fetchListing(fetchUrl).getOrThrow()
                LumenBridge.importWebGallery(
                    sourceUrl = sourceUrl,
                    fetchUrl = payload.finalUrl,
                    body = payload.bodyText,
                    contentType = payload.contentType,
                    titleOverride = currentBook.title,
                ).getOrThrow().book
            }
            result.onSuccess { refreshed ->
                val details = LumenBridge.openBook(refreshed.id).getOrNull()
                val books = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
                _uiState.update { state ->
                    state.copy(
                        books = books,
                        activeBook = details ?: state.activeBook?.copy(book = refreshed),
                        webGalleryRefreshNonce = state.webGalleryRefreshNonce + 1,
                        statusMessage = "Galería actualizada (${refreshed.pageUrls.size} imágenes)",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = "No se pudo actualizar la galería: ${err.message}")
                }
            }
        }
    }

    fun deleteBook(bookId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val target = _uiState.value.books.firstOrNull { it.id == bookId }
            if (target?.format == BookFormat.PDF) {
                PdfPageRenderer.evictBook(target.epubFilePath)
            }
            if (_uiState.value.activeBook?.book?.id == bookId) {
                playback.stop()
            }
            LumenBridge.deleteBook(bookId)
            PerFilePageModeStore.removeBook(getApplication(), bookId)
            val books = LumenBridge.listBooks().getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    books = books,
                    statusMessage = "Libro eliminado de la biblioteca",
                )
            }
        }
    }

    fun toggleFavorite(bookId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val isFav = LumenBridge.toggleFavorite(bookId).getOrElse { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
                return@launch
            }
            _uiState.update { state ->
                val updatedBooks = state.books.map { b ->
                    if (b.id == bookId) b.copy(isFavorite = isFav) else b
                }
                val updatedActive = state.activeBook?.let { d ->
                    if (d.book.id == bookId) d.copy(book = d.book.copy(isFavorite = isFav)) else d
                }
                val updatedPending = state.bookPendingCategories?.let { p ->
                    if (p.id == bookId) p.copy(isFavorite = isFav) else p
                }
                state.copy(
                    books = updatedBooks,
                    activeBook = updatedActive,
                    bookPendingCategories = updatedPending,
                    statusMessage = if (isFav) "Añadido a favoritos" else "Quitado de favoritos",
                )
            }
        }
    }

    fun setShowCategoryManager(show: Boolean) {
        _uiState.update {
            it.copy(
                showCategoryManager = show,
                showCustomizationSheet = if (show) false else it.showCustomizationSheet,
                bookPendingCategories = if (show) null else it.bookPendingCategories,
            )
        }
    }

    fun openAssignCategoriesForBook(book: LibraryBook?) {
        _uiState.update {
            it.copy(
                bookPendingCategories = book,
                showCategoryManager = if (book != null) false else it.showCategoryManager,
            )
        }
    }

    fun createCategory(name: String, colorHex: String) {
        viewModelScope.launch(Dispatchers.IO) {
            LumenBridge.createCategory(name, colorHex).onSuccess { cat ->
                val categories = LumenBridge.listCategories().getOrDefault(_uiState.value.categories)
                _uiState.update {
                    it.copy(
                        categories = categories,
                        statusMessage = "Clasificación “${cat.name}” creada",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun renameCategory(categoryId: String, newName: String, newColorHex: String) {
        viewModelScope.launch(Dispatchers.IO) {
            LumenBridge.renameCategory(categoryId, newName, newColorHex).onSuccess { cat ->
                val categories = LumenBridge.listCategories().getOrDefault(_uiState.value.categories)
                _uiState.update {
                    it.copy(
                        categories = categories,
                        statusMessage = "Clasificación actualizada: “${cat.name}”",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun moveCategory(categoryId: String, delta: Int) {
        val current = _uiState.value.categories.toMutableList()
        val idx = current.indexOfFirst { it.id == categoryId }
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, current.lastIndex)
        if (target == idx) return
        val moved = current.removeAt(idx)
        current.add(target, moved)
        val orderedIds = current.map { it.id }

        _uiState.update { it.copy(categories = current) }
        viewModelScope.launch(Dispatchers.IO) {
            LumenBridge.reorderCategories(orderedIds).onSuccess { saved ->
                _uiState.update { it.copy(categories = saved) }
            }.onFailure { err ->
                val reverted = LumenBridge.listCategories().getOrDefault(_uiState.value.categories)
                _uiState.update { it.copy(categories = reverted, errorMessage = err.message) }
            }
        }
    }

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            LumenBridge.deleteCategory(categoryId).onSuccess {
                ExtensionLibraryStore.removeCategoryFromAll(getApplication(), categoryId)
                val categories = LumenBridge.listCategories().getOrDefault(emptyList())
                val books = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
                val wasSelected = _uiState.value.selectedFilter == LibraryFilter.Category(categoryId)
                _uiState.update { state ->
                    val nextFilter = if (wasSelected) LibraryFilter.All else state.selectedFilter
                    val nextHistory = state.filterHistory.filterNot {
                        it == LibraryFilter.Category(categoryId)
                    }
                    state.copy(
                        categories = categories,
                        books = books,
                        selectedFilter = nextFilter,
                        filterHistory = nextHistory,
                        statusMessage = "Clasificación eliminada",
                    )
                }
                if (wasSelected) {
                    persistLastLibraryFilter(LibraryFilter.All)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun setBookCategories(bookId: String, categoryIds: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            LumenBridge.setBookCategories(bookId, categoryIds).onSuccess { savedIds ->
                _uiState.update { state ->
                    val updatedBooks = state.books.map { b ->
                        if (b.id == bookId) b.copy(categoryIds = savedIds) else b
                    }
                    val updatedActive = state.activeBook?.let { d ->
                        if (d.book.id == bookId) d.copy(book = d.book.copy(categoryIds = savedIds)) else d
                    }
                    state.copy(
                        books = updatedBooks,
                        activeBook = updatedActive,
                        bookPendingCategories = null,
                        statusMessage = "Clasificaciones guardadas",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun openBook(bookId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            imageCache.clear()
            var details = LumenBridge.openBook(bookId).getOrElse { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = "No se pudo abrir el archivo: ${err.message}")
                }
                return@launch
            }

            val perFileMode = PerFilePageModeStore.getForBook(getApplication(), bookId, details.book.format)

            if (details.book.format != BookFormat.EPUB) {
                playback.pause()
                if (details.book.format == BookFormat.PDF && details.book.coverFilePath == null) {
                    val enriched = enrichPdfMetadataIfNeeded(details.book)
                    if (enriched != details.book) {
                        details = LumenBridge.openBook(bookId).getOrDefault(details.copy(book = enriched))
                    }
                }
                val maxIdx = (max(details.book.chapterCount, details.spine.size) - 1).coerceAtLeast(0)
                val startPage = details.book.position.chapterIndex.coerceIn(0, maxIdx)
                val books = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
                val categories = LumenBridge.listCategories().getOrDefault(_uiState.value.categories)
                _uiState.update {
                    val stack = if (it.destination == ScreenDestination.LIBRARY) {
                        it.navBackStack + NavBackEntry.Library
                    } else {
                        it.navBackStack
                    }
                    it.copy(
                        isLoading = false,
                        destination = ScreenDestination.READER,
                        navBackStack = stack,
                        activePageTurnMode = perFileMode,
                        books = books,
                        categories = categories,
                        activeBook = details,
                        currentChapter = null,
                        currentChapterIndex = startPage,
                        jumpToBlockIndex = null,
                        showChrome = true,
                        showTocSheet = false,
                        showCustomizationSheet = false,
                        showPlaybackSheet = false,
                        showPlaybackMiniBar = false,
                        showCategoryManager = false,
                        showWebRepoDialog = false,
                        bookPendingCategories = null,
                        searchResults = emptyList(),
                    )
                }
                return@launch
            }

            val startChapter = details.book.position.chapterIndex
                .coerceIn(0, (details.spine.size - 1).coerceAtLeast(0))
            val chapter = LumenBridge.getChapter(bookId, startChapter).getOrElse { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = "No se pudo cargar el capítulo: ${err.message}")
                }
                return@launch
            }
            val plan = LumenBridge.getPlaybackPlan(
                bookId,
                startChapter,
                _uiState.value.settings.preferMediaOverlay
            ).getOrNull()
            if (plan != null) {
                playback.loadPlan(
                    bookId = bookId,
                    bookTitle = details.book.title,
                    bookAuthor = details.book.author,
                    bookCoverPath = details.book.coverFilePath,
                    plan = plan,
                    startCueIndex = details.book.position.segmentIndex,
                    autoPlay = false,
                )
            }

            val books = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
            val categories = LumenBridge.listCategories().getOrDefault(_uiState.value.categories)
            _uiState.update {
                val stack = if (it.destination == ScreenDestination.LIBRARY) {
                    it.navBackStack + NavBackEntry.Library
                } else {
                    it.navBackStack
                }
                it.copy(
                    isLoading = false,
                    destination = ScreenDestination.READER,
                    navBackStack = stack,
                    activePageTurnMode = perFileMode,
                    books = books,
                    categories = categories,
                    activeBook = details,
                    currentChapter = chapter,
                    currentChapterIndex = startChapter,
                    jumpToBlockIndex = details.book.position.blockIndex.takeIf { idx -> idx > 0 },
                    showChrome = true,
                    showTocSheet = false,
                    showCustomizationSheet = false,
                    showPlaybackSheet = false,
                    showCategoryManager = false,
                    showWebRepoDialog = false,
                    bookPendingCategories = null,
                    searchResults = emptyList(),
                )
            }
        }
    }

    fun syncVisualPageIndex(pageIndex: Int) {
        _uiState.update { state ->
            if (state.currentChapterIndex == pageIndex) state
            else state.copy(currentChapterIndex = pageIndex)
        }
    }

    suspend fun loadVisualPageTiles(book: LibraryBook, pageIndex: Int, targetWidthPx: Int): List<Bitmap> {
        return when (book.format) {
            BookFormat.PDF -> {
                val supersampled = (targetWidthPx * 2).coerceIn(1440, 2800)
                listOfNotNull(PdfPageRenderer.renderPage(book.epubFilePath, pageIndex, supersampled))
            }
            BookFormat.CBZ, BookFormat.CBR -> {
                val key = "${book.id}::comic_p_$pageIndex"
                val cached = synchronized(imageCache) { imageCache[key] }
                val bytes = cached ?: LumenBridge.readComicPageBytes(book.id, pageIndex)?.also { loaded ->
                    synchronized(imageCache) {
                        if (imageCache.size > 12) imageCache.clear()
                        imageCache[key] = loaded
                    }
                }
                bytes?.let { WebRepositoryClient.decodeFullQualityPageTiles(it) } ?: emptyList()
            }
            BookFormat.WEB_GALLERY -> {
                val url = book.pageUrls.getOrNull(pageIndex) ?: return emptyList()
                if (dataDirPath.isBlank()) return emptyList()
                WebRepositoryClient.loadGalleryImageTiles(
                    dataDir = dataDirPath,
                    bookId = book.id,
                    imageUrl = url,
                )
            }
            BookFormat.EPUB -> emptyList()
        }
    }

    suspend fun loadVisualPageBitmap(book: LibraryBook, pageIndex: Int, targetWidthPx: Int): Bitmap? {
        return when (book.format) {
            BookFormat.PDF -> PdfPageRenderer.renderPage(book.epubFilePath, pageIndex, (targetWidthPx * 2).coerceIn(1440, 2800))
            BookFormat.CBZ, BookFormat.CBR -> {
                val key = "${book.id}::comic_p_$pageIndex"
                val cached = synchronized(imageCache) { imageCache[key] }
                val bytes = cached ?: LumenBridge.readComicPageBytes(book.id, pageIndex)?.also { loaded ->
                    synchronized(imageCache) {
                        if (imageCache.size > 12) imageCache.clear()
                        imageCache[key] = loaded
                    }
                }
                bytes?.let { WebRepositoryClient.decodeFullQualityPageBitmap(it) }
            }
            BookFormat.WEB_GALLERY -> {
                val url = book.pageUrls.getOrNull(pageIndex) ?: return null
                if (dataDirPath.isBlank()) return null
                WebRepositoryClient.loadGalleryImageBitmap(
                    dataDir = dataDirPath,
                    bookId = book.id,
                    imageUrl = url,
                    maxDimensionPx = 4096,
                )
            }
            BookFormat.EPUB -> null
        }
    }

    fun addBookmarkForVisualPage(pageIndex: Int, note: String = "") {
        val details = _uiState.value.activeBook ?: return
        val label = "Página ${pageIndex + 1}"
        viewModelScope.launch(Dispatchers.IO) {
            val bm = LumenBridge.addBookmark(
                bookId = details.book.id,
                chapterIndex = pageIndex,
                chapterTitle = label,
                blockIndex = 0,
                excerpt = "${details.book.title} · $label",
                note = note,
            ).getOrNull() ?: return@launch

            _uiState.update { state ->
                val updated = state.activeBook?.let { d ->
                    d.copy(book = d.book.copy(bookmarks = listOf(bm) + d.book.bookmarks))
                }
                state.copy(activeBook = updated, statusMessage = "Marcador guardado ($label)")
            }
        }
    }

    fun installKeiyoushiExtension(ext: KeiyoushiExtension, expectedSigningKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(installingExtensionPackage = ext.packageName) }
            val appCtx = getApplication<Application>()
            val result = ExtensionManager.installExtension(appCtx, ext, expectedSigningKey)
            result.onSuccess { rec ->
                val installed = ExtensionManager.listInstalled(appCtx)
                val sources = ExtensionManager.loadAllSources(appCtx).getOrDefault(emptyList())
                _uiState.update {
                    it.copy(
                        installingExtensionPackage = null,
                        installedExtensions = installed,
                        loadedExtensionSources = sources,
                        statusMessage = "Extensión “${rec.name}” lista para leer en línea",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        installingExtensionPackage = null,
                        errorMessage = "No se pudo instalar “${ext.name}”: ${err.message}",
                    )
                }
            }
        }
    }

    fun uninstallKeiyoushiExtension(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            ExtensionManager.uninstallExtension(appCtx, packageName)
            val installed = ExtensionManager.listInstalled(appCtx)
            val sources = ExtensionManager.loadAllSources(appCtx).getOrDefault(emptyList())
            _uiState.update { state ->
                val closingStream = state.activeStreamSession?.source?.extensionPackage == packageName
                state.copy(
                    installedExtensions = installed,
                    loadedExtensionSources = sources,
                    activeStreamSession = if (closingStream) null else state.activeStreamSession,
                    destination = if (closingStream) ScreenDestination.EXTENSIONS else state.destination,
                    statusMessage = "Extensión desinstalada",
                )
            }
        }
    }

    fun openExtensionBrowser(packageNameOrSourceId: String? = null, initialManga: SManga? = null) {
        val currentSources = _uiState.value.loadedExtensionSources
        val targetSourceId = packageNameOrSourceId?.let { key ->
            currentSources.firstOrNull { it.extensionPackage == key || it.id == key }?.id
        } ?: _uiState.value.browserSourceId?.takeIf { id -> currentSources.any { it.id == id } }
            ?: currentSources.firstOrNull()?.id
        _uiState.update { s ->
            val pushEntry: NavBackEntry? = when (s.destination) {
                ScreenDestination.LIBRARY -> NavBackEntry.Library
                ScreenDestination.UPDATES -> NavBackEntry.Updates
                ScreenDestination.EXTENSIONS -> if (s.browserSelectedManga == null && initialManga != null) {
                    NavBackEntry.ExtensionGrid(s.browserSourceId)
                } else {
                    null
                }
                else -> null
            }
            val nextStack = if (pushEntry != null && s.navBackStack.lastOrNull() != pushEntry) {
                s.navBackStack + pushEntry
            } else {
                s.navBackStack
            }
            val sourceChanged = targetSourceId != s.browserSourceId
            s.copy(
                destination = ScreenDestination.EXTENSIONS,
                navBackStack = nextStack,
                browserSourceId = targetSourceId,
                browserSelectedManga = initialManga,
                browserBrowseMode = if (sourceChanged && initialManga == null) 0 else s.browserBrowseMode,
                browserSearchQuery = if (sourceChanged && initialManga == null) "" else s.browserSearchQuery,
                browserAppliedQuery = if (sourceChanged && initialManga == null) "" else s.browserAppliedQuery,
                showKeiyoushiSheet = false,
                showWebRepoDialog = false,
                showCustomizationSheet = false,
                showCategoryManager = false,
            )
        }
    }

    fun selectBrowserSource(sourceId: String) {
        _uiState.update { s ->
            if (s.browserSourceId == sourceId && s.browserSelectedManga == null) return@update s
            s.copy(
                browserSourceId = sourceId,
                browserSelectedManga = null,
                browserBrowseMode = if (s.browserSourceId != sourceId) 0 else s.browserBrowseMode,
                browserSearchQuery = if (s.browserSourceId != sourceId) "" else s.browserSearchQuery,
                browserAppliedQuery = if (s.browserSourceId != sourceId) "" else s.browserAppliedQuery,
            )
        }
    }

    fun setBrowserBrowseMode(mode: Int) {
        _uiState.update { it.copy(browserBrowseMode = mode) }
    }

    fun setBrowserSearchQuery(query: String) {
        _uiState.update { it.copy(browserSearchQuery = query) }
    }

    fun setBrowserAppliedQuery(query: String) {
        _uiState.update { it.copy(browserAppliedQuery = query) }
    }

    fun openBrowserMangaDetail(sourceId: String, manga: SManga) {
        _uiState.update { s ->
            val gridEntry = NavBackEntry.ExtensionGrid(sourceId)
            val nextStack = if (s.destination == ScreenDestination.EXTENSIONS && s.browserSelectedManga == null && s.navBackStack.lastOrNull() != gridEntry) {
                s.navBackStack + gridEntry
            } else {
                s.navBackStack
            }
            s.copy(
                destination = ScreenDestination.EXTENSIONS,
                navBackStack = nextStack,
                browserSourceId = sourceId,
                browserSelectedManga = manga,
            )
        }
    }

    fun clearBrowserSelectedManga() {
        _uiState.update { it.copy(browserSelectedManga = null) }
    }

    fun openSavedExtensionItem(item: SavedExtensionItem) {
        val immediate = _uiState.value.loadedExtensionSources.firstOrNull { it.id == item.sourceId }
            ?: _uiState.value.loadedExtensionSources.firstOrNull { it.extensionPackage == item.extensionPackage }
        if (immediate != null) {
            openExtensionBrowser(immediate.id, initialManga = item.toSManga())
            return
        }
        val pendingJob = extensionLoadJob
        if (pendingJob != null && pendingJob.isActive) {
            viewModelScope.launch {
                pendingJob.join()
                val loaded = _uiState.value.loadedExtensionSources.firstOrNull { it.id == item.sourceId }
                    ?: _uiState.value.loadedExtensionSources.firstOrNull { it.extensionPackage == item.extensionPackage }
                if (loaded != null) {
                    openExtensionBrowser(loaded.id, initialManga = item.toSManga())
                } else {
                    _uiState.update {
                        it.copy(errorMessage = "La extensión “${item.extensionName}” no está instalada.")
                    }
                }
            }
            return
        }
        _uiState.update {
            it.copy(errorMessage = "La extensión “${item.extensionName}” no está instalada.")
        }
    }

    fun toggleExtensionFavorite(source: LoadedExtensionSource, manga: SManga, aliasUrl: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            val existingCover = SavedExtensionItem.findMatching(
                ExtensionLibraryStore.ensureLoaded(appCtx),
                source.id,
                manga.url,
                aliasUrl,
                manga.title,
            )?.localCoverPath
            val isFav = ExtensionLibraryStore.toggleFavorite(appCtx, source, manga, existingCover, aliasUrl)
            if (isFav && existingCover == null) {
                val savedCover = ExtensionManager.persistCoverForManga(appCtx, source.source, manga)
                if (savedCover != null) {
                    ExtensionLibraryStore.updateCoverPath(appCtx, source, manga, savedCover, aliasUrl)
                }
            }
            _uiState.update {
                it.copy(statusMessage = if (isFav) "Te gusta “${manga.title}”" else "Quitado de Me gusta")
            }
        }
    }

    fun toggleExtensionFavoriteByKey(key: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            val isFav = ExtensionLibraryStore.toggleFavoriteByKey(appCtx, key)
            _uiState.update {
                it.copy(statusMessage = if (isFav) "Añadido a favoritos" else "Quitado de favoritos")
            }
        }
    }

    fun toggleExtensionSavedToHome(source: LoadedExtensionSource, manga: SManga, aliasUrl: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            val existingCover = SavedExtensionItem.findMatching(
                ExtensionLibraryStore.ensureLoaded(appCtx),
                source.id,
                manga.url,
                aliasUrl,
                manga.title,
            )?.localCoverPath
            val saved = ExtensionLibraryStore.toggleSavedToHome(appCtx, source, manga, existingCover, aliasUrl)
            if (saved && existingCover == null) {
                val coverPath = ExtensionManager.persistCoverForManga(appCtx, source.source, manga)
                if (coverPath != null) {
                    ExtensionLibraryStore.updateCoverPath(appCtx, source, manga, coverPath, aliasUrl)
                }
            }
            _uiState.update {
                it.copy(
                    statusMessage = if (saved) "Guardado en la pantalla de inicio" else "Quitado de la pantalla de inicio"
                )
            }
        }
    }

    fun toggleExtensionChapterRead(
        source: LoadedExtensionSource,
        manga: SManga,
        chapter: SChapter,
        totalChapters: Int,
        aliasUrl: String? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val isNowRead = ExtensionLibraryStore.toggleChapterRead(
                context = getApplication(),
                source = source,
                manga = manga,
                chapterUrl = chapter.url,
                chapterName = chapter.name,
                totalChapters = totalChapters,
                aliasUrl = aliasUrl,
            )
            _uiState.update {
                it.copy(statusMessage = if (isNowRead) "Capítulo marcado como leído" else "Capítulo marcado como no leído")
            }
        }
    }

    fun toggleExtensionChapterFavorite(
        source: LoadedExtensionSource,
        manga: SManga,
        chapter: SChapter,
        aliasUrl: String? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val isFav = ExtensionLibraryStore.toggleChapterFavorite(
                context = getApplication(),
                source = source,
                manga = manga,
                chapterUrl = chapter.url,
                chapterName = chapter.name,
                aliasUrl = aliasUrl,
            )
            _uiState.update {
                it.copy(statusMessage = if (isFav) "Capítulo añadido a favoritos" else "Capítulo quitado de favoritos")
            }
        }
    }

    fun updateExtensionCustomTitle(
        source: LoadedExtensionSource,
        manga: SManga,
        customTitle: String?,
        aliasUrl: String? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val savedTitle = ExtensionLibraryStore.updateCustomTitle(
                context = getApplication(),
                source = source,
                manga = manga,
                customTitle = customTitle,
                aliasUrl = aliasUrl,
            )
            val isReset = customTitle.isNullOrBlank() || customTitle.trim() == manga.title.trim()
            _uiState.update {
                it.copy(
                    statusMessage = if (isReset) {
                        "Título original restaurado"
                    } else {
                        "Nombre actualizado a “$savedTitle”"
                    },
                )
            }
        }
    }

    fun setExtensionChaptersReadBatch(
        source: LoadedExtensionSource,
        manga: SManga,
        chapters: List<SChapter>,
        isRead: Boolean,
        totalChapters: Int,
        aliasUrl: String? = null,
    ) {
        if (chapters.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val count = ExtensionLibraryStore.setChaptersReadBatch(
                context = getApplication(),
                source = source,
                manga = manga,
                chapters = chapters.map { it.url to it.name },
                isRead = isRead,
                totalChapters = totalChapters,
                aliasUrl = aliasUrl,
            )
            _uiState.update {
                it.copy(
                    statusMessage = if (isRead) {
                        "$count ${if (count == 1) "capítulo marcado" else "capítulos marcados"} como leídos"
                    } else {
                        "$count ${if (count == 1) "capítulo marcado" else "capítulos marcados"} como no leídos"
                    },
                )
            }
        }
    }

    fun toggleExtensionChaptersFavoriteBatch(
        source: LoadedExtensionSource,
        manga: SManga,
        chapters: List<SChapter>,
        aliasUrl: String? = null,
    ) {
        if (chapters.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val nowFav = ExtensionLibraryStore.toggleChaptersFavoriteBatch(
                context = getApplication(),
                source = source,
                manga = manga,
                chapters = chapters.map { it.url to it.name },
                aliasUrl = aliasUrl,
            )
            _uiState.update {
                it.copy(
                    statusMessage = if (nowFav) {
                        "${chapters.size} ${if (chapters.size == 1) "capítulo añadido" else "capítulos añadidos"} a favoritos"
                    } else {
                        "${chapters.size} ${if (chapters.size == 1) "capítulo quitado" else "capítulos quitados"} de favoritos"
                    },
                )
            }
        }
    }

    fun downloadExtensionChaptersCbzBatch(
        source: LoadedExtensionSource,
        manga: SManga,
        chapters: List<SChapter>,
    ) {
        if (chapters.isEmpty()) return
        chapters.forEach { ch ->
            downloadExtensionChapterCbz(source, manga, ch)
        }
        _uiState.update {
            it.copy(statusMessage = "Descargando ${chapters.size} ${if (chapters.size == 1) "capítulo" else "capítulos"} en CBZ…")
        }
    }

    fun recordDetailChaptersForUpdates(
        source: LoadedExtensionSource,
        manga: SManga,
        chapters: List<SChapter>,
        aliasUrl: String? = null,
    ) {
        if (chapters.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            val existing = SavedExtensionItem.findMatching(
                ExtensionLibraryStore.ensureLoaded(appCtx),
                source.id,
                manga.url,
                aliasUrl,
                manga.title,
            ) ?: return@launch
            if (existing.isFavorite || existing.savedToHome) {
                ExtensionUpdatesStore.recordFetchedChapters(appCtx, existing, chapters)
            }
        }
    }

    fun openUpdatesScreen() {
        val appCtx = getApplication<Application>()
        _uiState.update { s ->
            val stack = if (s.destination == ScreenDestination.LIBRARY) {
                s.navBackStack + NavBackEntry.Library
            } else {
                s.navBackStack
            }
            s.copy(
                destination = ScreenDestination.UPDATES,
                navBackStack = stack,
                showCustomizationSheet = false,
                showCategoryManager = false,
                showWebRepoDialog = false,
                showKeiyoushiSheet = false,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            ExtensionUpdatesStore.markAllSeen(appCtx)
        }
    }

    @Volatile
    private var lastAutoUpdateCheckMs: Long = 0L

    fun refreshUpdatesOnAppOpen() {
        val s = _uiState.value
        if (!s.initialized || s.isRefreshingUpdates) return
        if (s.loadedExtensionSources.isEmpty()) return
        if (s.savedExtensionItems.values.none { it.isFavorite || it.savedToHome }) return
        val now = System.currentTimeMillis()
        if (now - lastAutoUpdateCheckMs < 120_000L) return
        refreshUpdates(silent = true)
    }

    fun refreshHome() {
        if (_uiState.value.isRefreshingHome) return
        viewModelScope.launch(Dispatchers.IO) {
            val startMs = System.currentTimeMillis()
            _uiState.update { it.copy(isRefreshingHome = true) }
            try {
                val appCtx = getApplication<Application>()
                val books = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
                val categories = LumenBridge.listCategories().getOrDefault(_uiState.value.categories)
                val savedExt = ExtensionLibraryStore.ensureLoaded(appCtx)
                val catalogs = LumenBridge.listKeiyoushiCatalogs().getOrDefault(_uiState.value.keiyoushiCatalogs)
                _uiState.update {
                    it.copy(
                        books = books,
                        categories = categories,
                        savedExtensionItems = savedExt,
                        keiyoushiCatalogs = catalogs,
                    )
                }

                val q = _uiState.value.libraryQuery.trim()
                if (q.length >= 2) {
                    executeRepositorySearch(q)
                }

                val sources = _uiState.value.loadedExtensionSources
                val hasTracked = savedExt.values.any { it.isFavorite || it.savedToHome }
                if (sources.isNotEmpty() && hasTracked && !_uiState.value.isRefreshingUpdates) {
                    val updJob = refreshUpdates(silent = true)
                    if (updJob != null) {
                        withTimeoutOrNull(4_500L) { updJob.join() }
                    }
                }
            } finally {
                val elapsed = System.currentTimeMillis() - startMs
                if (elapsed < 650L) {
                    delay(650L - elapsed)
                }
                _uiState.update { it.copy(isRefreshingHome = false) }
            }
        }
    }

    fun refreshUpdates(silent: Boolean = false): Job? {
        if (_uiState.value.isRefreshingUpdates) return null
        lastAutoUpdateCheckMs = System.currentTimeMillis()
        return viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            val tracked = ExtensionLibraryStore.ensureLoaded(appCtx).values
                .filter { it.isFavorite || it.savedToHome }
            ExtensionUpdatesStore.removeUntrackedEntries(appCtx, tracked.map { it.key }.toSet())
            if (tracked.isEmpty()) {
                ExtensionUpdatesStore.markRefreshed(appCtx)
                _uiState.update {
                    it.copy(
                        isRefreshingUpdates = false,
                        statusMessage = if (silent) it.statusMessage else "No hay títulos con Me gusta o fijados en inicio",
                    )
                }
                return@launch
            }

            _uiState.update { it.copy(isRefreshingUpdates = true) }
            val sourcesById = _uiState.value.loadedExtensionSources.associateBy { it.id }
            val sourcesByPkg = _uiState.value.loadedExtensionSources.groupBy { it.extensionPackage }
            val semaphore = Semaphore(2)
            var checkedCount = 0
            var newChaptersTotal = 0
            var failedCount = 0

            coroutineScope {
                tracked.map { item ->
                    async {
                        val src = sourcesById[item.sourceId]
                            ?: sourcesByPkg[item.extensionPackage]?.firstOrNull()
                            ?: return@async
                        semaphore.withPermit {
                            ExtensionManager.waitForForegroundIdle()
                            val res = ExtensionManager.fetchMangaDetailsAndChapters(
                                source = src.source,
                                manga = item.toSManga(),
                                forceRefresh = true,
                                includeDetails = !item.initialized || item.description.isBlank(),
                                isForeground = false,
                            )
                            res.onSuccess { update ->
                                checkedCount++
                                ExtensionLibraryStore.updateMetadataIfTracked(appCtx, src, item.mangaUrl, update.manga)
                                val latestItem = ExtensionLibraryStore.getByKey(appCtx, item.key) ?: item
                                newChaptersTotal += ExtensionUpdatesStore.recordFetchedChapters(
                                    context = appCtx,
                                    item = latestItem,
                                    chapters = update.chapters,
                                )
                            }.onFailure {
                                failedCount++
                            }
                        }
                    }
                }.awaitAll()
            }

            ExtensionUpdatesStore.markRefreshed(appCtx)
            if (_uiState.value.destination == ScreenDestination.UPDATES) {
                ExtensionUpdatesStore.markAllSeen(appCtx)
            }
            _uiState.update {
                val msg = if (silent) {
                    it.statusMessage
                } else {
                    buildString {
                        if (newChaptersTotal > 0) {
                            append("$newChaptersTotal ${if (newChaptersTotal == 1) "capítulo nuevo" else "capítulos nuevos"}")
                        } else {
                            append("Todo al día")
                        }
                        append(" · $checkedCount ${if (checkedCount == 1) "título revisado" else "títulos revisados"}")
                        if (failedCount > 0) append(" ($failedCount sin respuesta)")
                    }
                }
                it.copy(
                    isRefreshingUpdates = false,
                    statusMessage = msg,
                )
            }
        }
    }

    fun openUpdateEntryItem(entry: UpdateChapterEntry) {
        val item = _uiState.value.savedExtensionItems[entry.itemKey]
        if (item != null) {
            openSavedExtensionItem(item)
            return
        }
        val source = _uiState.value.loadedExtensionSources.firstOrNull { it.id == entry.sourceId } ?: return
        val fallbackManga = SManga.create().apply {
            url = entry.mangaUrl
            title = entry.mangaTitle
        }
        openExtensionBrowser(source.id, initialManga = fallbackManga)
    }

    fun openUpdateEntryChapter(entry: UpdateChapterEntry) {
        val item = _uiState.value.savedExtensionItems[entry.itemKey]
        val source = _uiState.value.loadedExtensionSources.firstOrNull { it.id == entry.sourceId }
            ?: item?.let { itItem ->
                _uiState.value.loadedExtensionSources.firstOrNull { it.extensionPackage == itItem.extensionPackage }
            }
        if (source == null) {
            _uiState.update {
                it.copy(errorMessage = "La extensión “${entry.extensionName}” no está instalada.")
            }
            return
        }
        val manga = item?.toSManga() ?: SManga.create().apply {
            url = entry.mangaUrl
            title = entry.mangaTitle
        }
        viewModelScope.launch(Dispatchers.IO) {
            val cached = ExtensionManager.getCachedMangaDetailsAndChapters(source.source, manga)
            val res = if (cached != null && cached.update.chapters.any { it.url == entry.chapterUrl }) {
                Result.success(cached.update)
            } else {
                _uiState.update { it.copy(isLoading = true, importProgressText = null) }
                val fetched = ExtensionManager.fetchMangaDetailsAndChapters(
                    source = source.source,
                    manga = cached?.update?.manga ?: manga,
                    forceRefresh = false,
                    includeDetails = false,
                    isForeground = true,
                )
                _uiState.update { it.copy(isLoading = false, importProgressText = null) }
                fetched
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                res.onSuccess { update ->
                    val idx = update.chapters.indexOfFirst { it.url == entry.chapterUrl }
                    if (idx >= 0) {
                        ExtensionLibraryStore.updateMetadataIfTracked(getApplication(), source, manga.url, update.manga)
                        openExtensionChapter(source, update.manga, update.chapters, idx, fromUpdates = true)
                    } else {
                        openExtensionBrowser(source.id, initialManga = update.manga)
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(errorMessage = "No se pudo abrir el capítulo: ${err.message}")
                    }
                }
            }
        }
    }

    fun replaceExtensionCoverFromUri(
        source: LoadedExtensionSource,
        manga: SManga,
        uri: Uri,
        aliasUrl: String? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = ExtensionManager.saveCustomLocalCover(getApplication(), source, manga, uri, aliasUrl)
            res.onSuccess {
                _uiState.update { it.copy(statusMessage = "Portada reemplazada") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = "No se pudo cambiar la portada: ${err.message}") }
            }
        }
    }

    fun downloadExtensionSingleImage(
        source: LoadedExtensionSource,
        manga: SManga,
        chapter: SChapter,
        pageIndex: Int,
        page: eu.kanade.tachiyomi.source.model.Page?,
        localCbzPath: String?,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = ExtensionManager.downloadSinglePageImage(
                context = getApplication(),
                source = source,
                manga = manga,
                chapter = chapter,
                pageIndex = pageIndex,
                page = page,
                localCbzPath = localCbzPath,
            )
            res.onSuccess { dest ->
                _uiState.update { it.copy(statusMessage = "Imagen guardada en $dest") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = "No se pudo guardar la imagen: ${err.message}") }
            }
        }
    }

    fun removeExtensionFromHome(key: String) {
        viewModelScope.launch(Dispatchers.IO) {
            ExtensionLibraryStore.removeFromHomeByKey(getApplication(), key)
            _uiState.update { it.copy(statusMessage = "Quitado de la pantalla de inicio") }
        }
    }

    fun openAssignCategoriesForExtension(source: LoadedExtensionSource, manga: SManga, aliasUrl: String? = null) {
        val appCtx = getApplication<Application>()
        val existing = SavedExtensionItem.findMatching(
            _uiState.value.savedExtensionItems,
            source.id,
            manga.url,
            aliasUrl,
            manga.title,
        ) ?: SavedExtensionItem.findMatching(
            ExtensionLibraryStore.ensureLoaded(appCtx),
            source.id,
            manga.url,
            aliasUrl,
            manga.title,
        )
        val key = existing?.key ?: SavedExtensionItem.keyFor(source.id, manga.url)
        val currentCats = existing?.categoryIds ?: emptyList()
        _uiState.update {
            it.copy(
                extensionPendingCategories = PendingExtensionCategories(
                    key = key,
                    title = existing?.displayTitle ?: manga.title.ifBlank { "Sin título" },
                    categoryIds = currentCats,
                    source = source,
                    manga = manga,
                    aliasUrl = aliasUrl,
                ),
                bookPendingCategories = null,
                showCategoryManager = false,
            )
        }
    }

    fun openAssignCategoriesForExtensionKey(key: String) {
        val item = _uiState.value.savedExtensionItems[key] ?: return
        _uiState.update {
            it.copy(
                extensionPendingCategories = PendingExtensionCategories(
                    key = key,
                    title = item.displayTitle,
                    categoryIds = item.categoryIds,
                ),
                bookPendingCategories = null,
                showCategoryManager = false,
            )
        }
    }

    fun dismissExtensionCategories() {
        _uiState.update { it.copy(extensionPendingCategories = null) }
    }

    fun saveExtensionCategories(categoryIds: List<String>) {
        val pending = _uiState.value.extensionPendingCategories ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            if (pending.source != null && pending.manga != null) {
                val existingCover = SavedExtensionItem.findMatching(
                    ExtensionLibraryStore.ensureLoaded(appCtx),
                    pending.source.id,
                    pending.manga.url,
                    pending.aliasUrl,
                    pending.manga.title,
                )?.localCoverPath
                ExtensionLibraryStore.setCategories(appCtx, pending.source, pending.manga, categoryIds, existingCover, pending.aliasUrl)
                if (existingCover == null && categoryIds.isNotEmpty()) {
                    val coverPath = ExtensionManager.persistCoverForManga(appCtx, pending.source.source, pending.manga)
                    if (coverPath != null) {
                        ExtensionLibraryStore.updateCoverPath(appCtx, pending.source, pending.manga, coverPath, pending.aliasUrl)
                    }
                }
            } else {
                ExtensionLibraryStore.setCategoriesByKey(appCtx, pending.key, categoryIds)
            }
            _uiState.update {
                it.copy(
                    extensionPendingCategories = null,
                    statusMessage = "Categorías guardadas",
                )
            }
        }
    }

    fun saveExtensionReadingProgress(
        source: LoadedExtensionSource,
        manga: SManga,
        chapter: SChapter,
        chapterIndex: Int,
        totalChapters: Int,
        pageIndex: Int,
        totalPages: Int,
    ) {
        saveExtProgressJob?.cancel()
        saveExtProgressJob = viewModelScope.launch(Dispatchers.IO) {
            delay(350L)
            ExtensionLibraryStore.saveChapterProgress(
                context = getApplication(),
                source = source,
                manga = manga,
                chapterUrl = chapter.url,
                chapterName = chapter.name,
                chapterIndex = chapterIndex,
                totalChapters = totalChapters,
                pageIndex = pageIndex,
                totalPages = totalPages,
            )
        }
    }

    fun downloadExtensionChapterCbz(
        source: LoadedExtensionSource,
        manga: SManga,
        chapter: SChapter,
    ) {
        val dlKey = "${source.id}::${chapter.url}"
        if (_uiState.value.downloadingChapters.containsKey(dlKey)) return

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(downloadingChapters = it.downloadingChapters + (dlKey to ChapterDownloadProgress(0, 0)))
            }
            val appCtx = getApplication<Application>()
            val result = ExtensionManager.downloadChapterAsCbz(
                context = appCtx,
                source = source,
                manga = manga,
                chapter = chapter,
            ) { done, total ->
                _uiState.update {
                    it.copy(downloadingChapters = it.downloadingChapters + (dlKey to ChapterDownloadProgress(done, total)))
                }
            }
            _uiState.update { state ->
                val remaining = state.downloadingChapters - dlKey
                result.fold(
                    onSuccess = { file ->
                        state.copy(
                            downloadingChapters = remaining,
                            statusMessage = "Capítulo descargado en CBZ (${file.length() / 1024} KB)",
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            downloadingChapters = remaining,
                            errorMessage = "Error al descargar CBZ: ${err.message}",
                        )
                    },
                )
            }
        }
    }

    fun exportExtensionChapterCbz(cbzPath: String, displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val res = ExtensionManager.exportCbzToDownloads(getApplication(), File(cbzPath), displayName)
            res.onSuccess { dest ->
                _uiState.update { it.copy(statusMessage = "CBZ guardado en $dest") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = "No se pudo exportar CBZ: ${err.message}") }
            }
        }
    }

    fun importExtensionChapterCbzToHome(cbzPath: String, displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(cbzPath)
            if (!file.exists()) {
                _uiState.update { it.copy(errorMessage = "No se encontró el archivo CBZ local") }
                return@launch
            }
            val fileName = if (displayName.endsWith(".cbz", ignoreCase = true)) displayName else "$displayName.cbz"
            val result = runCatching {
                val bytes = file.readBytes()
                LumenBridge.importEpubBytes(bytes, fileName).getOrThrow()
            }
            result.onSuccess { book ->
                val books = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
                _uiState.update {
                    it.copy(
                        books = books,
                        statusMessage = "CBZ añadido al inicio: “${book.title}”",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = "No se pudo añadir CBZ: ${err.message}") }
            }
        }
    }

    fun deleteExtensionChapterCbz(
        sourceId: String,
        mangaUrl: String,
        chapterUrl: String,
        aliasUrl: String? = null,
        mangaTitle: String? = null,
        knownCbzPath: String? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val removed = ExtensionLibraryStore.removeChapterCbzDownload(
                context = getApplication(),
                sourceId = sourceId,
                mangaUrl = mangaUrl,
                chapterUrl = chapterUrl,
                aliasUrl = aliasUrl,
                mangaTitle = mangaTitle,
                knownCbzPath = knownCbzPath,
            )
            _uiState.update {
                if (removed) {
                    it.copy(statusMessage = "Descarga CBZ eliminada")
                } else {
                    it.copy(errorMessage = "No se encontró el archivo CBZ para eliminar")
                }
            }
        }
    }

    fun openExtensionChapter(
        source: LoadedExtensionSource,
        manga: SManga,
        chapters: List<SChapter>,
        chapterIndex: Int,
        fromUpdates: Boolean = false,
    ) {
        playback.pause()
        val mode = PerFilePageModeStore.getForExtension(getApplication(), source.id, manga.url)
        _uiState.update { s ->
            val pushEntry: NavBackEntry? = when {
                fromUpdates -> NavBackEntry.Updates
                s.destination == ScreenDestination.EXTENSIONS -> NavBackEntry.ExtensionDetail(source.id, manga)
                s.destination == ScreenDestination.UPDATES -> NavBackEntry.Updates
                else -> null
            }
            val nextStack = if (pushEntry != null && s.navBackStack.lastOrNull() != pushEntry) {
                s.navBackStack + pushEntry
            } else {
                s.navBackStack
            }
            s.copy(
                destination = ScreenDestination.EXTENSION_READER,
                navBackStack = nextStack,
                activePageTurnMode = mode,
                activeStreamSession = ActiveExtensionStream(
                    source = source,
                    manga = manga,
                    chapters = chapters,
                    chapterIndex = chapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0)),
                ),
                showCustomizationSheet = false,
            )
        }
    }

    fun selectExtensionChapter(chapterIndex: Int) {
        _uiState.update { state ->
            val session = state.activeStreamSession ?: return@update state
            val clamped = chapterIndex.coerceIn(0, (session.chapters.size - 1).coerceAtLeast(0))
            state.copy(activeStreamSession = session.copy(chapterIndex = clamped))
        }
    }

    fun navigateToLibrary() {
        _uiState.update {
            it.copy(
                destination = ScreenDestination.LIBRARY,
                navBackStack = emptyList(),
                showCustomizationSheet = false,
                showTocSheet = false,
                showPlaybackSheet = false,
                showCategoryManager = false,
                showWebRepoDialog = false,
                showBackupDialog = false,
                showKeiyoushiSheet = false,
                activeStreamSession = null,
                browserSelectedManga = null,
                bookPendingCategories = null,
                extensionPendingCategories = null,
            )
        }
        refreshLibraryListsAsync()
    }

    private fun refreshLibraryListsAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            val books = LumenBridge.listBooks().getOrDefault(_uiState.value.books)
            val categories = LumenBridge.listCategories().getOrDefault(_uiState.value.categories)
            _uiState.update { it.copy(books = books, categories = categories) }
        }
    }

    /**
     * Handles system back button / gesture navigation strictly inside the app
     * so it always returns to the actual previous menu and never exits.
     */
    fun handleSystemBack() {
        val s = _uiState.value
        when {
            s.showBackupDialog -> {
                setShowBackupDialog(false)
            }
            s.showKeiyoushiSheet -> {
                if (!s.keiyoushiRefreshing) {
                    setShowKeiyoushiSheet(false)
                }
            }
            s.showWebRepoDialog -> {
                if (!s.webRepoLoading) {
                    setShowWebRepoDialog(false)
                }
            }
            s.extensionPendingCategories != null -> {
                _uiState.update { it.copy(extensionPendingCategories = null) }
            }
            s.bookPendingCategories != null -> {
                _uiState.update { it.copy(bookPendingCategories = null) }
            }
            s.showCategoryManager -> {
                _uiState.update { it.copy(showCategoryManager = false) }
            }
            s.showPlaybackSheet -> {
                _uiState.update { it.copy(showPlaybackSheet = false) }
            }
            s.showTocSheet -> {
                _uiState.update { it.copy(showTocSheet = false) }
            }
            s.showCustomizationSheet -> {
                _uiState.update { it.copy(showCustomizationSheet = false) }
            }
            s.navBackStack.isNotEmpty() -> {
                val target = s.navBackStack.last()
                val remaining = s.navBackStack.dropLast(1)
                when (target) {
                    is NavBackEntry.ExtensionDetail -> {
                        val queryToRestore = target.restoreLibraryQuery
                        if (queryToRestore != null) {
                            repoSearchJob?.cancel()
                        }
                        _uiState.update {
                            it.copy(
                                destination = ScreenDestination.EXTENSIONS,
                                navBackStack = remaining,
                                browserSourceId = target.sourceId,
                                browserSelectedManga = target.manga,
                                activeStreamSession = null,
                                libraryQuery = queryToRestore ?: it.libraryQuery,
                                repoSearchHits = if (queryToRestore != null && queryToRestore.trim().length < 2) emptyList() else it.repoSearchHits,
                                catalogSearchHits = if (queryToRestore != null && queryToRestore.trim().length < 2) emptyList() else it.catalogSearchHits,
                                isRepoSearching = if (queryToRestore != null && queryToRestore.trim().length < 2) false else it.isRepoSearching,
                            )
                        }
                        if (queryToRestore != null && queryToRestore.trim().length >= 2) {
                            val trimmedRestore = queryToRestore.trim()
                            repoSearchJob = viewModelScope.launch(Dispatchers.IO) {
                                executeRepositorySearch(trimmedRestore)
                            }
                        }
                    }
                    is NavBackEntry.ExtensionGrid -> {
                        _uiState.update {
                            it.copy(
                                destination = ScreenDestination.EXTENSIONS,
                                navBackStack = remaining,
                                browserSourceId = target.sourceId ?: it.browserSourceId,
                                browserSelectedManga = null,
                                activeStreamSession = null,
                            )
                        }
                    }
                    NavBackEntry.Updates -> {
                        _uiState.update {
                            it.copy(
                                destination = ScreenDestination.UPDATES,
                                navBackStack = remaining,
                                browserSelectedManga = null,
                                activeStreamSession = null,
                            )
                        }
                        viewModelScope.launch(Dispatchers.IO) {
                            ExtensionUpdatesStore.markAllSeen(getApplication())
                        }
                    }
                    NavBackEntry.Library -> {
                        _uiState.update {
                            it.copy(
                                destination = ScreenDestination.LIBRARY,
                                navBackStack = remaining,
                                browserSelectedManga = null,
                                activeStreamSession = null,
                            )
                        }
                        refreshLibraryListsAsync()
                    }
                }
            }
            s.destination == ScreenDestination.EXTENSION_READER -> {
                _uiState.update {
                    it.copy(destination = ScreenDestination.EXTENSIONS, activeStreamSession = null)
                }
            }
            s.destination == ScreenDestination.EXTENSIONS -> {
                if (s.browserSelectedManga != null) {
                    _uiState.update { it.copy(browserSelectedManga = null) }
                } else {
                    navigateToLibrary()
                }
            }
            s.destination == ScreenDestination.UPDATES || s.destination == ScreenDestination.READER -> {
                navigateToLibrary()
            }
            s.libraryQuery.isNotEmpty() -> {
                updateLibraryQuery("")
            }
            s.filterHistory.isNotEmpty() -> {
                val previous = s.filterHistory.last()
                _uiState.update {
                    it.copy(
                        selectedFilter = previous,
                        filterHistory = s.filterHistory.dropLast(1),
                    )
                }
                persistLastLibraryFilter(previous)
            }
            s.selectedFilter != LibraryFilter.All -> {
                _uiState.update { it.copy(selectedFilter = LibraryFilter.All) }
                persistLastLibraryFilter(LibraryFilter.All)
            }
            else -> {
                _uiState.update { it.copy(statusMessage = "Ya estás en la biblioteca principal") }
            }
        }
    }

    fun loadChapter(
        chapterIndex: Int,
        targetBlockIndex: Int? = null,
        autoPlayPlayback: Boolean = false,
    ) {
        val details = _uiState.value.activeBook ?: return
        val maxIdx = (details.spine.size - 1).coerceAtLeast(0)
        val clamped = chapterIndex.coerceIn(0, maxIdx)

        viewModelScope.launch(Dispatchers.IO) {
            val chapter = LumenBridge.getChapter(details.book.id, clamped).getOrElse { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
                return@launch
            }
            val plan = LumenBridge.getPlaybackPlan(
                details.book.id,
                clamped,
                _uiState.value.settings.preferMediaOverlay
            ).getOrNull()

            _uiState.update {
                it.copy(
                    currentChapter = chapter,
                    currentChapterIndex = clamped,
                    jumpToBlockIndex = targetBlockIndex,
                    showTocSheet = false,
                )
            }

            if (plan != null) {
                playback.loadPlan(
                    bookId = details.book.id,
                    bookTitle = details.book.title,
                    bookAuthor = details.book.author,
                    bookCoverPath = details.book.coverFilePath,
                    plan = plan,
                    startCueIndex = 0,
                    autoPlay = autoPlayPlayback,
                )
            }
            persistProgressImmediate(clamped, targetBlockIndex ?: 0, 0, 0, 0f)
        }
    }

    private fun advancePlaybackToChapter(nextChapterIndex: Int) {
        val details = _uiState.value.activeBook ?: return
        if (nextChapterIndex < details.spine.size) {
            loadChapter(nextChapterIndex, targetBlockIndex = 0, autoPlayPlayback = true)
        } else {
            playback.pause()
            _uiState.update { it.copy(statusMessage = "Has llegado al final del libro") }
        }
    }

    fun clearJumpTarget() {
        _uiState.update { it.copy(jumpToBlockIndex = null) }
    }

    fun loadResourceBytes(resourcePath: String): ByteArray? {
        val bookId = _uiState.value.activeBook?.book?.id ?: return null
        val key = "$bookId::$resourcePath"
        imageCache[key]?.let { return it }
        return LumenBridge.readResourceBytes(bookId, resourcePath)?.also {
            if (imageCache.size > 30) imageCache.clear()
            imageCache[key] = it
        }
    }

    fun toggleChrome() {
        _uiState.update { it.copy(showChrome = !it.showChrome) }
    }

    fun setShowCustomizationSheet(show: Boolean) {
        _uiState.update {
            it.copy(
                showCustomizationSheet = show,
                showTocSheet = if (show) false else it.showTocSheet,
                showPlaybackSheet = if (show) false else it.showPlaybackSheet,
                showCategoryManager = if (show) false else it.showCategoryManager,
            )
        }
    }

    fun setShowTocSheet(show: Boolean) {
        _uiState.update {
            it.copy(
                showTocSheet = show,
                showCustomizationSheet = if (show) false else it.showCustomizationSheet,
                showPlaybackSheet = if (show) false else it.showPlaybackSheet,
            )
        }
    }

    fun setShowPlaybackSheet(show: Boolean) {
        if (show) {
            playback.ensureTtsInitialized()
        }
        _uiState.update {
            it.copy(
                showPlaybackSheet = show,
                showCustomizationSheet = if (show) false else it.showCustomizationSheet,
                showTocSheet = if (show) false else it.showTocSheet,
            )
        }
    }

    fun startOrTogglePlayback() {
        val cur = _uiState.value
        if (cur.destination == ScreenDestination.READER && !playbackState.value.isPrepared && cur.activeBook != null) {
            loadChapter(cur.currentChapterIndex, autoPlayPlayback = true)
            _uiState.update { it.copy(showPlaybackMiniBar = true) }
            return
        }
        _uiState.update { it.copy(showPlaybackMiniBar = true) }
        playback.togglePlayPause()
    }

    fun stopAndHidePlayback() {
        playback.stop()
        _uiState.update {
            it.copy(showPlaybackMiniBar = false, showPlaybackSheet = false)
        }
    }

    fun togglePreferMediaOverlay(prefer: Boolean) {
        updateSettings { it.copy(preferMediaOverlay = prefer) }
        val details = _uiState.value.activeBook ?: return
        val wasPlaying = playbackState.value.isPlaying
        viewModelScope.launch(Dispatchers.IO) {
            val plan = LumenBridge.getPlaybackPlan(details.book.id, _uiState.value.currentChapterIndex, prefer)
                .getOrNull() ?: return@launch
            playback.loadPlan(
                bookId = details.book.id,
                bookTitle = details.book.title,
                bookAuthor = details.book.author,
                bookCoverPath = details.book.coverFilePath,
                plan = plan,
                startCueIndex = 0,
                autoPlay = wasPlaying,
            )
        }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        val updated = transform(_uiState.value.settings)
        _uiState.update { it.copy(settings = updated) }
        playback.updateSpeed(updated.ttsSpeed)
        playback.updatePitch(updated.ttsPitch)
        playback.setAutoAdvance(updated.playbackAutoAdvance)

        saveSettingsJob?.cancel()
        saveSettingsJob = viewModelScope.launch(Dispatchers.IO) {
            delay(80L)
            val saved = LumenBridge.saveSettings(updated).getOrNull() ?: updated
            val tokens = LumenBridge.getThemeTokens().getOrDefault(_uiState.value.themeTokens)
            _uiState.update { it.copy(settings = saved, themeTokens = tokens) }
        }
    }

    fun applyThemePreset(presetKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = LumenBridge.applyPreset(presetKey).getOrNull() ?: return@launch
            val tokens = LumenBridge.getThemeTokens().getOrDefault(_uiState.value.themeTokens)
            _uiState.update { it.copy(settings = saved, themeTokens = tokens) }
        }
    }

    fun onVolumeKeyPageTurn(forward: Boolean): Boolean {
        val s = _uiState.value
        val inReader = s.destination == ScreenDestination.READER || s.destination == ScreenDestination.EXTENSION_READER
        if (!inReader || !s.settings.volumeKeysTurnPages) return false
        _uiState.update { it.copy(pageTurnSignal = if (forward) it.pageTurnSignal + 1 else it.pageTurnSignal - 1) }
        return true
    }

    fun scheduleSaveProgress(
        chapterIndex: Int,
        blockIndex: Int,
        segmentIndex: Int,
        pageIndex: Int,
        scrollFraction: Float,
    ) {
        val bookId = _uiState.value.activeBook?.book?.id ?: return
        saveProgressJob?.cancel()
        saveProgressJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400L)
            persistProgressInternal(bookId, chapterIndex, blockIndex, segmentIndex, pageIndex, scrollFraction)
        }
    }

    private fun persistProgressImmediate(
        chapterIndex: Int,
        blockIndex: Int,
        segmentIndex: Int,
        pageIndex: Int,
        scrollFraction: Float,
    ) {
        val bookId = _uiState.value.activeBook?.book?.id ?: return
        persistProgressInternal(bookId, chapterIndex, blockIndex, segmentIndex, pageIndex, scrollFraction)
    }

    private fun persistProgressInternal(
        bookId: String,
        chapterIndex: Int,
        blockIndex: Int,
        segmentIndex: Int,
        pageIndex: Int,
        scrollFraction: Float,
    ) {
        val pos = LumenBridge.updateProgress(
            bookId,
            chapterIndex,
            blockIndex,
            segmentIndex,
            pageIndex,
            scrollFraction
        ).getOrNull() ?: return

        _uiState.update { state ->
            val updatedActive = state.activeBook?.let { details ->
                if (details.book.id == bookId) {
                    details.copy(book = details.book.copy(position = pos))
                } else details
            }
            val updatedBooks = state.books.map { b ->
                if (b.id == bookId) b.copy(position = pos) else b
            }
            state.copy(activeBook = updatedActive, books = updatedBooks)
        }
    }

    fun addBookmarkForCurrentChapter(note: String = "") {
        val details = _uiState.value.activeBook ?: return
        val chapter = _uiState.value.currentChapter ?: return
        val activeBlockIdx = playbackState.value.activeBlockIndex.takeIf { it >= 0 } ?: 0
        val excerpt = chapter.blocks.getOrNull(activeBlockIdx)?.plainText?.take(140)
            ?: chapter.blocks.firstOrNull { it.plainText.isNotEmpty() }?.plainText?.take(140)
            ?: chapter.title

        viewModelScope.launch(Dispatchers.IO) {
            val bm = LumenBridge.addBookmark(
                bookId = details.book.id,
                chapterIndex = chapter.chapterIndex,
                chapterTitle = chapter.title,
                blockIndex = activeBlockIdx,
                excerpt = excerpt,
                note = note,
            ).getOrNull() ?: return@launch

            _uiState.update { state ->
                val updated = state.activeBook?.let { d ->
                    d.copy(book = d.book.copy(bookmarks = listOf(bm) + d.book.bookmarks))
                }
                state.copy(activeBook = updated, statusMessage = "Marcador guardado")
            }
        }
    }

    fun deleteBookmark(bookmarkId: String) {
        val details = _uiState.value.activeBook ?: return
        viewModelScope.launch(Dispatchers.IO) {
            LumenBridge.deleteBookmark(details.book.id, bookmarkId)
            _uiState.update { state ->
                val updated = state.activeBook?.let { d ->
                    d.copy(
                        book = d.book.copy(
                            bookmarks = d.book.bookmarks.filterNot { it.id == bookmarkId }
                        )
                    )
                }
                state.copy(activeBook = updated)
            }
        }
    }

    fun searchCurrentBook(query: String) {
        val bookId = _uiState.value.activeBook?.book?.id ?: return
        if (query.trim().isEmpty()) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isSearching = true) }
            val results = LumenBridge.searchBook(bookId, query, 60).getOrDefault(emptyList())
            _uiState.update { it.copy(searchResults = results, isSearching = false) }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun setActivePageTurnMode(mode: PageTurnMode) {
        val state = _uiState.value
        val appCtx = getApplication<Application>()
        when (state.destination) {
            ScreenDestination.READER -> {
                val bookId = state.activeBook?.book?.id
                if (bookId != null) {
                    PerFilePageModeStore.setForBook(appCtx, bookId, mode)
                    _uiState.update { it.copy(activePageTurnMode = mode) }
                } else {
                    updateSettings { it.copy(pageTurnMode = mode) }
                    _uiState.update { it.copy(activePageTurnMode = mode) }
                }
            }
            ScreenDestination.EXTENSION_READER -> {
                val session = state.activeStreamSession
                if (session != null) {
                    PerFilePageModeStore.setForExtension(appCtx, session.source.id, session.manga.url, mode)
                }
                _uiState.update { it.copy(activePageTurnMode = mode) }
            }
            else -> {
                updateSettings { it.copy(pageTurnMode = mode) }
                _uiState.update { it.copy(activePageTurnMode = mode) }
            }
        }
    }

    fun cyclePageTurnMode() {
        val next = when (_uiState.value.activePageTurnMode) {
            PageTurnMode.VERTICAL_SCROLL -> PageTurnMode.HORIZONTAL_RTL
            PageTurnMode.HORIZONTAL_RTL -> PageTurnMode.HORIZONTAL_PAGED
            PageTurnMode.HORIZONTAL_PAGED -> PageTurnMode.VERTICAL_PAGED
            PageTurnMode.VERTICAL_PAGED -> PageTurnMode.VERTICAL_SCROLL
        }
        setActivePageTurnMode(next)
        _uiState.update { it.copy(statusMessage = "Paso de página: ${next.label}") }
    }

    override fun onCleared() {
        playback.release()
        super.onCleared()
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }
}
