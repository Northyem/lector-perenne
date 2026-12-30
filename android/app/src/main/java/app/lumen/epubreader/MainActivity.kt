package app.lumen.epubreader

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.lumen.epubreader.bridge.BookFormat
import app.lumen.epubreader.extensions.SavedExtensionItem
import app.lumen.epubreader.playback.PlaybackService
import app.lumen.epubreader.settings.ProgressBackupManager
import app.lumen.epubreader.ui.components.BookLoadingOrb
import app.lumen.epubreader.ui.components.BookLosingPagesLoader
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.components.LumenBackdrop
import app.lumen.epubreader.ui.extensions.ExtensionBrowserScreen
import app.lumen.epubreader.ui.extensions.ExtensionChapterReaderScreen
import app.lumen.epubreader.ui.extensions.UpdatesScreen
import app.lumen.epubreader.ui.library.AssignCategoriesSheet
import app.lumen.epubreader.ui.library.AssignItemCategoriesSheet
import app.lumen.epubreader.ui.library.BackupRecoveryDialog
import app.lumen.epubreader.ui.library.CategoryManagerSheet
import app.lumen.epubreader.ui.library.KeiyoushiCatalogSheet
import app.lumen.epubreader.ui.library.LibraryScreen
import app.lumen.epubreader.ui.library.WebRepoDialog
import app.lumen.epubreader.ui.reader.CustomizationSheet
import app.lumen.epubreader.ui.reader.ReaderScreen
import app.lumen.epubreader.ui.reader.ReaderViewModel
import app.lumen.epubreader.ui.reader.ScreenDestination
import app.lumen.epubreader.ui.reader.VisualReaderScreen
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import app.lumen.epubreader.ui.theme.LumenMotion
import app.lumen.epubreader.ui.theme.LumenTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ReaderViewModel by viewModels()

    private val playbackReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                PlaybackService.BROADCAST_PREV -> viewModel.playback.previousCue()
                PlaybackService.BROADCAST_PLAY -> viewModel.playback.play()
                PlaybackService.BROADCAST_PAUSE -> viewModel.playback.pause()
                PlaybackService.BROADCAST_TOGGLE -> viewModel.startOrTogglePlayback()
                PlaybackService.BROADCAST_NEXT -> viewModel.playback.nextCue()
                PlaybackService.BROADCAST_STOP -> viewModel.stopAndHidePlayback()
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> viewModel.playback.pause()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge transparent system bars with solid #061624 default window background
        // for instant launch response; wallpaper transparency activates dynamically if enabled.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        applySystemBars(isDark = true)

        val filter = IntentFilter().apply {
            addAction(PlaybackService.BROADCAST_PREV)
            addAction(PlaybackService.BROADCAST_PLAY)
            addAction(PlaybackService.BROADCAST_PAUSE)
            addAction(PlaybackService.BROADCAST_TOGGLE)
            addAction(PlaybackService.BROADCAST_NEXT)
            addAction(PlaybackService.BROADCAST_STOP)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        }
        ContextCompat.registerReceiver(
            this,
            playbackReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val state by viewModel.uiState.collectAsState()
            val playback by viewModel.playbackState.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }
            var lastNotificationIsError by remember { mutableStateOf(false) }
            var appliedDarkBars by remember { mutableStateOf(true) }
            var appliedWallpaper by remember { mutableStateOf(false) }

            // Defer permission prompt until after first frame is already painted
            LaunchedEffect(state.initialized) {
                if (state.initialized && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
                    }
                }
            }

            // Intercept system back buttons/gestures so the app returns to the previous menu instead of exiting.
            BackHandler(enabled = true) {
                viewModel.handleSystemBack()
            }

            // Dynamically apply window flags: keep screen on, brightness override, blur radius, wallpaper & bars.
            LaunchedEffect(
                state.settings.keepScreenOn,
                state.settings.screenBrightnessOverride,
                state.settings.enableBlur,
                state.destination,
                playback.isPlaying,
                state.themeTokens.useWallpaperBackdrop,
                state.themeTokens.isDark,
            ) {
                applyKeepScreenOn()

                val lp = window.attributes
                val desiredBrightness = if (state.settings.screenBrightnessOverride >= 0.05f) {
                    state.settings.screenBrightnessOverride
                } else {
                    WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
                if (lp.screenBrightness != desiredBrightness) {
                    lp.screenBrightness = desiredBrightness
                    window.attributes = lp
                }

                val wantWallpaper = state.themeTokens.useWallpaperBackdrop
                if (wantWallpaper != appliedWallpaper) {
                    appliedWallpaper = wantWallpaper
                    if (wantWallpaper) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                        window.setBackgroundDrawable(ColorDrawable(0xFF061624.toInt()))
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val blurRadius = if (state.settings.enableBlur && wantWallpaper) 38 else 0
                    runCatching { window.setBackgroundBlurRadius(blurRadius) }
                }

                val wantDark = state.themeTokens.isDark
                if (wantDark != appliedDarkBars) {
                    appliedDarkBars = wantDark
                    enableEdgeToEdge(
                        statusBarStyle = if (wantDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                        navigationBarStyle = if (wantDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        window.isNavigationBarContrastEnforced = false
                        window.isStatusBarContrastEnforced = false
                    }
                }
                applySystemBars()
            }

            LaunchedEffect(state.statusMessage, state.errorMessage) {
                val isErr = state.errorMessage != null
                val msg = state.errorMessage ?: state.statusMessage
                if (msg != null) {
                    lastNotificationIsError = isErr
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = msg,
                        duration = SnackbarDuration.Short,
                    )
                    viewModel.clearMessages()
                }
            }

            val documentPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.importEpubsFromUris(this@MainActivity, uris)
                }
            }

            val backupCreateLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    viewModel.exportHomeProgressBackupToUri(this@MainActivity, uri)
                }
            }

            val backupRestoreLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.restoreHomeProgressBackupFromUri(this@MainActivity, uri)
                }
            }

            val supportedMimeTypes = remember {
                arrayOf(
                    "application/epub+zip",
                    "application/pdf",
                    "application/x-cbz",
                    "application/vnd.comicbook+zip",
                    "application/x-cbr",
                    "application/vnd.comicbook-rar",
                    "application/zip",
                    "application/x-rar-compressed",
                    "application/vnd.rar",
                    "application/octet-stream",
                )
            }

            LumenTheme(tokens = state.themeTokens) {
                val glass = LocalGlassPalette.current
                LumenBackdrop {
                    AnimatedContent(
                        targetState = state.destination,
                        transitionSpec = { LumenMotion.screenTransition() },
                        label = "lumen_destination",
                    ) { dest ->
                        when (dest) {
                            ScreenDestination.LIBRARY -> LibraryScreen(
                                state = state,
                                playbackState = playback,
                                onImportClick = { documentPicker.launch(supportedMimeTypes) },
                                onImportWebClick = { viewModel.setShowWebRepoDialog(true) },
                                onOpenExtensionsClick = { viewModel.openExtensionBrowser() },
                                onOpenUpdatesClick = { viewModel.openUpdatesScreen() },
                                onOpenBook = { viewModel.openBook(it) },
                                onDeleteBook = { viewModel.deleteBook(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onOpenSavedExtension = { item -> viewModel.openSavedExtensionItem(item) },
                                onToggleExtensionFavoriteByKey = { key -> viewModel.toggleExtensionFavoriteByKey(key) },
                                onClassifyExtensionByKey = { key -> viewModel.openAssignCategoriesForExtensionKey(key) },
                                onRemoveExtensionFromHome = { key -> viewModel.removeExtensionFromHome(key) },
                                onOpenRepoHit = { src, manga -> viewModel.openExtensionBrowser(src.id, initialManga = manga) },
                                onToggleRepoHitFavorite = { src, manga -> viewModel.toggleExtensionFavorite(src, manga) },
                                onToggleRepoHitSaveHome = { src, manga -> viewModel.toggleExtensionSavedToHome(src, manga) },
                                onOpenCatalogHit = { hit -> viewModel.openSavedKeiyoushiCatalog(hit.catalogUrl) },
                                onSelectFilter = { viewModel.selectLibraryFilter(it) },
                                onOpenCategoryManager = { viewModel.setShowCategoryManager(true) },
                                onClassifyBook = { viewModel.openAssignCategoriesForBook(it) },
                                onSearchQueryChange = { viewModel.updateLibraryQuery(it) },
                                onTriggerRepoSearch = { viewModel.triggerRepositorySearchNow() },
                                onRefreshHome = { viewModel.refreshHome() },
                                onOpenBackupClick = { viewModel.setShowBackupDialog(true) },
                                onOpenSettings = { viewModel.setShowCustomizationSheet(true) },
                                onResumePlayback = { viewModel.startOrTogglePlayback() },
                            )

                            ScreenDestination.UPDATES -> UpdatesScreen(
                                entries = state.updateEntries,
                                savedItems = state.savedExtensionItems,
                                loadedSources = state.loadedExtensionSources,
                                lastRefreshedAtMs = state.updatesLastRefreshedAtMs,
                                lastSeenAtMs = state.updatesLastSeenAtMs,
                                isRefreshing = state.isRefreshingUpdates,
                                onRefresh = { viewModel.refreshUpdates() },
                                onOpenChapter = { entry -> viewModel.openUpdateEntryChapter(entry) },
                                onOpenItem = { entry -> viewModel.openUpdateEntryItem(entry) },
                                onBack = { viewModel.handleSystemBack() },
                            )

                            ScreenDestination.READER -> {
                                val format = state.activeBook?.book?.format ?: BookFormat.EPUB
                                if (format == BookFormat.EPUB) {
                                    ReaderScreen(
                                        state = state,
                                        playbackState = playback,
                                        viewModel = viewModel,
                                    )
                                } else {
                                    VisualReaderScreen(
                                        state = state,
                                        viewModel = viewModel,
                                    )
                                }
                            }

                            ScreenDestination.EXTENSIONS -> ExtensionBrowserScreen(
                                installedExtensions = state.installedExtensions,
                                loadedSources = state.loadedExtensionSources,
                                selectedSourceId = state.browserSourceId,
                                selectedManga = state.browserSelectedManga,
                                browseMode = state.browserBrowseMode,
                                searchQuery = state.browserSearchQuery,
                                appliedQuery = state.browserAppliedQuery,
                                savedItems = state.savedExtensionItems,
                                downloadingChapters = state.downloadingChapters,
                                onSelectSource = { srcId -> viewModel.selectBrowserSource(srcId) },
                                onBrowseModeChange = { mode -> viewModel.setBrowserBrowseMode(mode) },
                                onSearchQueryChange = { q -> viewModel.setBrowserSearchQuery(q) },
                                onAppliedQueryChange = { q -> viewModel.setBrowserAppliedQuery(q) },
                                onOpenMangaDetail = { srcId, manga -> viewModel.openBrowserMangaDetail(srcId, manga) },
                                onBack = { viewModel.handleSystemBack() },
                                onUninstallExtension = { pkg -> viewModel.uninstallKeiyoushiExtension(pkg) },
                                onToggleFavorite = { src, manga, alias -> viewModel.toggleExtensionFavorite(src, manga, alias) },
                                onToggleSaveToHome = { src, manga, alias -> viewModel.toggleExtensionSavedToHome(src, manga, alias) },
                                onAssignCategories = { src, manga, alias -> viewModel.openAssignCategoriesForExtension(src, manga, alias) },
                                onUpdateCustomTitle = { src, manga, customTitle, alias ->
                                    viewModel.updateExtensionCustomTitle(src, manga, customTitle, alias)
                                },
                                onToggleChapterRead = { src, manga, ch, total, alias ->
                                    viewModel.toggleExtensionChapterRead(src, manga, ch, total, alias)
                                },
                                onToggleChapterFavorite = { src, manga, ch, alias ->
                                    viewModel.toggleExtensionChapterFavorite(src, manga, ch, alias)
                                },
                                onBatchSetChaptersRead = { src, manga, chs, isRead, total, alias ->
                                    viewModel.setExtensionChaptersReadBatch(src, manga, chs, isRead, total, alias)
                                },
                                onBatchToggleChaptersFavorite = { src, manga, chs, alias ->
                                    viewModel.toggleExtensionChaptersFavoriteBatch(src, manga, chs, alias)
                                },
                                onBatchDownloadChaptersCbz = { src, manga, chs ->
                                    viewModel.downloadExtensionChaptersCbzBatch(src, manga, chs)
                                },
                                onChaptersFetchedForUpdates = { src, manga, chs, alias ->
                                    viewModel.recordDetailChaptersForUpdates(src, manga, chs, alias)
                                },
                                onReplaceCover = { src, manga, uri, alias ->
                                    viewModel.replaceExtensionCoverFromUri(src, manga, uri, alias)
                                },
                                onDownloadChapterCbz = { src, manga, ch -> viewModel.downloadExtensionChapterCbz(src, manga, ch) },
                                onExportChapterCbz = { path, name -> viewModel.exportExtensionChapterCbz(path, name) },
                                onImportChapterCbzToHome = { path, name -> viewModel.importExtensionChapterCbzToHome(path, name) },
                                onDeleteChapterCbz = { srcId, mangaUrl, chUrl, alias, title, cbzPath ->
                                    viewModel.deleteExtensionChapterCbz(srcId, mangaUrl, chUrl, alias, title, cbzPath)
                                },
                                onOpenChapter = { src, manga, chapters, chIdx ->
                                    viewModel.openExtensionChapter(src, manga, chapters, chIdx)
                                },
                                onSearchTitleInRepos = { title -> viewModel.searchTitleInRepositories(title) },
                                onOpenCatalogImporter = { viewModel.setShowWebRepoDialog(true) },
                            )

                            ScreenDestination.EXTENSION_READER -> {
                                val session = state.activeStreamSession
                                if (session != null) {
                                    val activeCh = session.chapters.getOrNull(session.chapterIndex)
                                    val dlKey = activeCh?.let { "${session.source.id}::${it.url}" }
                                    val savedMatch = SavedExtensionItem.findMatching(
                                        items = state.savedExtensionItems,
                                        sourceId = session.source.id,
                                        primaryUrl = session.manga.url,
                                        title = session.manga.title,
                                    )
                                    ExtensionChapterReaderScreen(
                                        source = session.source,
                                        manga = session.manga,
                                        chapters = session.chapters,
                                        chapterIndex = session.chapterIndex,
                                        settings = state.settings,
                                        activePageTurnMode = state.activePageTurnMode,
                                        pageTurnSignal = state.pageTurnSignal,
                                        savedItem = savedMatch,
                                        downloadingProgress = dlKey?.let { state.downloadingChapters[it] },
                                        onSaveProgress = { ch, chIdx, totalCh, pageIdx, totalPages ->
                                            viewModel.saveExtensionReadingProgress(
                                                source = session.source,
                                                manga = session.manga,
                                                chapter = ch,
                                                chapterIndex = chIdx,
                                                totalChapters = totalCh,
                                                pageIndex = pageIdx,
                                                totalPages = totalPages,
                                            )
                                        },
                                        onDownloadCbz = { ch ->
                                            viewModel.downloadExtensionChapterCbz(session.source, session.manga, ch)
                                        },
                                        onDeleteCbz = { ch, cbzPath ->
                                            viewModel.deleteExtensionChapterCbz(
                                                sourceId = session.source.id,
                                                mangaUrl = session.manga.url,
                                                chapterUrl = ch.url,
                                                mangaTitle = session.manga.title,
                                                knownCbzPath = cbzPath,
                                            )
                                        },
                                        onDownloadCurrentImage = { ch, pageIdx, page, localCbz ->
                                            viewModel.downloadExtensionSingleImage(
                                                source = session.source,
                                                manga = session.manga,
                                                chapter = ch,
                                                pageIndex = pageIdx,
                                                page = page,
                                                localCbzPath = localCbz,
                                            )
                                        },
                                        onSelectChapter = { idx -> viewModel.selectExtensionChapter(idx) },
                                        onCyclePageTurnMode = { viewModel.cyclePageTurnMode() },
                                        onOpenSettings = { viewModel.setShowCustomizationSheet(true) },
                                        onBack = { viewModel.handleSystemBack() },
                                    )
                                }
                            }
                        }
                    }

                    if (state.showCustomizationSheet) {
                        CustomizationSheet(
                            settings = state.settings,
                            activePageTurnMode = state.activePageTurnMode,
                            onUpdatePageTurnMode = { mode -> viewModel.setActivePageTurnMode(mode) },
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onApplyPreset = { viewModel.applyThemePreset(it) },
                            onDismiss = { viewModel.setShowCustomizationSheet(false) },
                        )
                    }

                    if (state.showCategoryManager) {
                        val extCatLists = state.savedExtensionItems.values
                            .filter { it.savedToHome }
                            .map { it.categoryIds }
                        CategoryManagerSheet(
                            categories = state.categories,
                            books = state.books,
                            extraCategoryLists = extCatLists,
                            onCreateCategory = { name, color -> viewModel.createCategory(name, color) },
                            onRenameCategory = { id, name, color -> viewModel.renameCategory(id, name, color) },
                            onMoveCategory = { id, delta -> viewModel.moveCategory(id, delta) },
                            onDeleteCategory = { id -> viewModel.deleteCategory(id) },
                            onDismiss = { viewModel.setShowCategoryManager(false) },
                        )
                    }

                    if (state.showWebRepoDialog) {
                        WebRepoDialog(
                            isLoading = state.webRepoLoading,
                            discoveredDocuments = state.webRepoDiscoveredDocs,
                            savedCatalogs = state.keiyoushiCatalogs,
                            installedExtensionsCount = state.installedExtensions.size,
                            errorText = state.webRepoError,
                            onImportUrl = { url, title -> viewModel.importWebRepository(url, title) },
                            onImportDocumentUrl = { docUrl -> viewModel.importDocumentFromUrl(docUrl) },
                            onOpenSavedCatalog = { srcUrl -> viewModel.openSavedKeiyoushiCatalog(srcUrl) },
                            onDeleteSavedCatalog = { srcUrl -> viewModel.deleteSavedKeiyoushiCatalog(srcUrl) },
                            onOpenInstalledExtensions = { viewModel.openExtensionBrowser() },
                            onDismiss = { viewModel.setShowWebRepoDialog(false) },
                        )
                    }

                    if (state.showBackupDialog) {
                        val onlineHomeCount = state.savedExtensionItems.values.count { it.savedToHome }
                        BackupRecoveryDialog(
                            localBooksCount = state.books.size,
                            onlineHomeCount = onlineHomeCount,
                            pendingRestoreCount = state.pendingBackupRestoreCount,
                            onExportBackup = {
                                backupCreateLauncher.launch(ProgressBackupManager.suggestedBackupFileName())
                            },
                            onImportBackup = {
                                backupRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onDismiss = { viewModel.setShowBackupDialog(false) },
                        )
                    }

                    val activeCatalog = state.activeKeiyoushiCatalog
                    if (state.showKeiyoushiSheet && activeCatalog != null) {
                        KeiyoushiCatalogSheet(
                            catalog = activeCatalog,
                            installedExtensions = state.installedExtensions,
                            installingPackage = state.installingExtensionPackage,
                            isRefreshing = state.keiyoushiRefreshing,
                            offlineNotice = state.keiyoushiOfflineNotice,
                            onRefresh = { viewModel.refreshActiveKeiyoushiCatalog() },
                            onInstallExtension = { ext, signingKey ->
                                viewModel.installKeiyoushiExtension(ext, signingKey)
                            },
                            onOpenInstalledExtension = { pkg ->
                                viewModel.openExtensionBrowser(pkg)
                            },
                            onUninstallExtension = { pkg ->
                                viewModel.uninstallKeiyoushiExtension(pkg)
                            },
                            onOpenAsWebGallery = { homeUrl, title ->
                                viewModel.setShowKeiyoushiSheet(false)
                                viewModel.setShowWebRepoDialog(false)
                                viewModel.importWebRepository(homeUrl, title)
                            },
                            onNotify = { msg -> viewModel.showStatusMessage(msg) },
                            onDismiss = { viewModel.setShowKeiyoushiSheet(false) },
                        )
                    }

                    state.bookPendingCategories?.let { targetBook ->
                        AssignCategoriesSheet(
                            book = targetBook,
                            categories = state.categories,
                            onCreateCategory = { name, color -> viewModel.createCategory(name, color) },
                            onSaveCategories = { ids -> viewModel.setBookCategories(targetBook.id, ids) },
                            onDismiss = { viewModel.openAssignCategoriesForBook(null) },
                        )
                    }

                    state.extensionPendingCategories?.let { targetExt ->
                        AssignItemCategoriesSheet(
                            itemKey = targetExt.key,
                            itemTitle = targetExt.title,
                            initialCategoryIds = targetExt.categoryIds,
                            categories = state.categories,
                            onCreateCategory = { name, color -> viewModel.createCategory(name, color) },
                            onSaveCategories = { ids -> viewModel.saveExtensionCategories(ids) },
                            onDismiss = { viewModel.dismissExtensionCategories() },
                        )
                    }

                    AnimatedVisibility(
                        visible = state.isLoading && (state.initialized || state.importProgressText != null),
                        enter = LumenMotion.orbEnter,
                        exit = LumenMotion.orbExit,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            val progressLabel = state.importProgressText
                            if (progressLabel.isNullOrBlank()) {
                                BookLoadingOrb()
                            } else {
                                GlassSurface(shape = RoundedCornerShape(glass.menuCornerRadius), strong = true) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                                    ) {
                                        BookLosingPagesLoader(size = 54.dp)
                                        Text(
                                            text = progressLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = glass.menuText,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Floating translucent glass notification pill positioned at the bottom in a clear
                    // area above any active floating menus/bars so it never interrupts reading or controls.
                    val isEpubReader = state.destination == ScreenDestination.READER &&
                        (state.activeBook?.book?.format ?: BookFormat.EPUB) == BookFormat.EPUB
                    val hasHomeContinueBar = state.books.isNotEmpty() ||
                        state.savedExtensionItems.values.any { it.savedToHome }
                    val targetSnackbarBottom = when (state.destination) {
                        ScreenDestination.LIBRARY -> if (hasHomeContinueBar) 148.dp else 66.dp
                        ScreenDestination.READER -> {
                            val hasPlaybackBar = isEpubReader && (state.showPlaybackMiniBar || playback.isPlaying)
                            when {
                                state.showChrome && hasPlaybackBar -> 164.dp
                                state.showChrome || hasPlaybackBar -> 92.dp
                                else -> 22.dp
                            }
                        }
                        ScreenDestination.EXTENSION_READER -> 92.dp
                        ScreenDestination.EXTENSIONS -> if (state.browserSelectedManga != null) 88.dp else 24.dp
                        ScreenDestination.UPDATES -> 24.dp
                    }
                    val snackbarBottomPadding by animateDpAsState(
                        targetValue = targetSnackbarBottom,
                        animationSpec = LumenMotion.fluidSpec(340),
                        label = "snackbar_bottom_clearance",
                    )

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(bottom = snackbarBottomPadding, start = 18.dp, end = 18.dp),
                    ) { data ->
                        val isError = lastNotificationIsError
                        val accentColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        GlassSurface(
                            shape = RoundedCornerShape(glass.menuCornerRadius.coerceIn(18.dp, 24.dp)),
                            strong = true,
                            tonalElevation = 4.dp,
                            onClick = { data.dismiss() },
                            modifier = Modifier.widthIn(max = 420.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.16f)),
                                ) {
                                    Icon(
                                        imageVector = when {
                                            isError -> Icons.Rounded.ErrorOutline
                                            data.visuals.message.startsWith("Se ") ||
                                                data.visuals.message.contains("guardad") ||
                                                data.visuals.message.contains("descargad") ||
                                                data.visuals.message.contains("creada") ||
                                                data.visuals.message.contains("restaurad") ||
                                                data.visuals.message.contains("copia") ||
                                                data.visuals.message.contains("añadid") -> Icons.Rounded.CheckCircleOutline
                                            else -> Icons.Rounded.Info
                                        },
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                Text(
                                    text = data.visuals.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.menuText,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cerrar aviso",
                                    tint = glass.menuSecondaryText.copy(alpha = 0.8f),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { data.dismiss() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.refreshUpdatesOnAppOpen()
    }

    override fun onResume() {
        super.onResume()
        applySystemBars()
        applyKeepScreenOn()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applySystemBars()
            applyKeepScreenOn()
        }
    }

    private fun applySystemBars(isDark: Boolean = viewModel.uiState.value.themeTokens.isDark) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.isAppearanceLightStatusBars = !isDark
        controller.isAppearanceLightNavigationBars = !isDark
        // Always keep system navigation bars visible (no fullscreen lock) so gestures exit/switch apps cleanly.
        controller.show(WindowInsetsCompat.Type.navigationBars())
        controller.show(WindowInsetsCompat.Type.statusBars())
    }

    private fun applyKeepScreenOn() {
        val state = viewModel.uiState.value
        val isPlaying = viewModel.playbackState.value.isPlaying
        val isReading = state.destination == ScreenDestination.READER ||
            state.destination == ScreenDestination.EXTENSION_READER
        val keepAwake = (isReading && state.settings.keepScreenOn) ||
            (isPlaying && state.settings.keepScreenOn)
        if (keepAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (intent.action == Intent.ACTION_VIEW) {
            val clip = intent.clipData
            if (clip != null && clip.itemCount > 1) {
                val uris = buildList {
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i)?.uri?.let { add(it) }
                    }
                }
                viewModel.importEpubsFromUris(this, uris)
            } else {
                viewModel.importEpubsFromUris(this, listOf(uri))
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (viewModel.onVolumeKeyPageTurn(forward = true)) return true
                }
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (viewModel.onVolumeKeyPageTurn(forward = false)) return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(playbackReceiver) }
        super.onDestroy()
    }
}
