package app.lumen.epubreader.ui.extensions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lumen.epubreader.bridge.PageTurnMode
import app.lumen.epubreader.bridge.ReaderSettings
import app.lumen.epubreader.extensions.ExtensionManager
import app.lumen.epubreader.extensions.LoadedExtensionSource
import app.lumen.epubreader.extensions.SavedExtensionItem
import app.lumen.epubreader.translation.GeminiNanoState
import app.lumen.epubreader.translation.GeminiNanoTranslator
import app.lumen.epubreader.translation.PageOcrTranslationSheet
import app.lumen.epubreader.translation.QuickTranslationOptionsDialog
import app.lumen.epubreader.translation.TranslatePillButton
import app.lumen.epubreader.translation.TranslationEngineSetupDialog
import app.lumen.epubreader.translation.TranslationManager
import app.lumen.epubreader.translation.TranslationModelStatus
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.reader.ChapterDownloadProgress
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Reader for extension chapters supporting both instant offline `.cbz` archives and
 * high-speed online streaming with background page prefetching, progress persistence/resume,
 * per-file page-turn mode (default horizontal LTR), separate image download, on-the-fly OCR translation, and glass menus.
 */
@Composable
fun ExtensionChapterReaderScreen(
    source: LoadedExtensionSource,
    manga: SManga,
    chapters: List<SChapter>,
    chapterIndex: Int,
    settings: ReaderSettings,
    activePageTurnMode: PageTurnMode = PageTurnMode.HORIZONTAL_PAGED,
    pageTurnSignal: Int,
    savedItem: SavedExtensionItem? = null,
    downloadingProgress: ChapterDownloadProgress? = null,
    onSaveProgress: (chapter: SChapter, chapterIndex: Int, totalChapters: Int, pageIndex: Int, totalPages: Int) -> Unit = { _, _, _, _, _ -> },
    onDownloadCbz: (chapter: SChapter) -> Unit = {},
    onDeleteCbz: (chapter: SChapter, localCbzPath: String) -> Unit = { _, _ -> },
    onDownloadCurrentImage: (chapter: SChapter, pageIndex: Int, page: Page?, localCbzPath: String?) -> Unit = { _, _, _, _ -> },
    onSelectChapter: (Int) -> Unit,
    onCyclePageTurnMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val hostView = LocalView.current
    val context = LocalContext.current

    val translationPrefs by TranslationManager.prefs.collectAsState()
    val translationModelStatus by TranslationManager.modelStatus.collectAsState()
    val nanoState by GeminiNanoTranslator.state.collectAsState()
    val isEngineBusy = translationModelStatus is TranslationModelStatus.Downloading ||
        nanoState is GeminiNanoState.Downloading

    var showOcrTranslationSheet by remember { mutableStateOf(false) }
    var showTranslateSetupDialog by remember { mutableStateOf(false) }
    var setupDialogSource by remember { mutableStateOf(translationPrefs.sourceLanguage) }
    var showQuickTranslateOptions by remember { mutableStateOf(false) }

    LaunchedEffect(source.id, manga.url, translationPrefs.sourceLanguage) {
        TranslationManager.ensureInitialized(context)
        if (translationModelStatus is TranslationModelStatus.Unknown) {
            TranslationManager.refreshModelStatus(translationPrefs.sourceLanguage)
        }
        if (nanoState is GeminiNanoState.Unknown) {
            GeminiNanoTranslator.checkAvailability()
        }
    }

    DisposableEffect(hostView, settings.keepScreenOn) {
        val prev = hostView.keepScreenOn
        hostView.keepScreenOn = settings.keepScreenOn
        onDispose { hostView.keepScreenOn = prev }
    }

    val activeChapter = chapters.getOrNull(chapterIndex) ?: return
    val savedChapterRecord = savedItem?.chapterProgress?.get(activeChapter.url)
        ?: savedItem?.chapterProgress?.entries?.firstOrNull { (k, v) ->
            val normTarget = SavedExtensionItem.normalizeUrl(activeChapter.url)
            normTarget.isNotEmpty() && (
                SavedExtensionItem.normalizeUrl(k) == normTarget ||
                    SavedExtensionItem.normalizeUrl(v.chapterUrl) == normTarget
                )
        }?.value
    val localCbzPath = savedChapterRecord?.localCbzPath?.takeIf { File(it).exists() && File(it).length() > 0L }

    var showChrome by remember { mutableStateOf(true) }
    var showDeleteCbzDialog by remember { mutableStateOf(false) }
    var pages by remember(source.id, activeChapter.url) { mutableStateOf<List<Page>>(emptyList()) }
    var localCbzCount by remember(source.id, activeChapter.url, localCbzPath) { mutableIntStateOf(0) }
    var pagesLoading by remember(source.id, activeChapter.url, localCbzPath) { mutableStateOf(true) }
    var pagesError by remember(source.id, activeChapter.url, localCbzPath) { mutableStateOf<String?>(null) }

    LaunchedEffect(source.id, activeChapter.url, localCbzPath) {
        pagesLoading = true
        pagesError = null
        if (localCbzPath != null) {
            val count = withContext(Dispatchers.IO) { ExtensionManager.getLocalCbzPageCount(localCbzPath) }
            if (count > 0) {
                localCbzCount = count
                pages = emptyList()
                pagesLoading = false
                return@LaunchedEffect
            }
        }
        ExtensionManager.fetchChapterPages(source.source, activeChapter, forceRefresh = false)
            .onSuccess { list ->
                pages = list
                localCbzCount = 0
                if (list.isEmpty()) pagesError = "Este capítulo no devolvió páginas."
            }
            .onFailure { err ->
                pagesError = err.message ?: "No se pudieron obtener las páginas del capítulo"
            }
        pagesLoading = false
    }

    val totalPages = if (localCbzPath != null && localCbzCount > 0) localCbzCount else pages.size
    val pageCount = max(1, totalPages)
    val verticalPagerState = rememberPagerState(initialPage = 0) { pageCount }
    val horizontalPagerState = rememberPagerState(initialPage = 0) { pageCount }
    val scrollListState = rememberLazyListState()

    var lastHandledSignal by remember { mutableIntStateOf(pageTurnSignal) }
    var currentZoom by remember { mutableFloatStateOf(1f) }
    var sliderDragging by remember { mutableStateOf(false) }
    var sliderValue by remember(activeChapter.url) { mutableFloatStateOf(0f) }
    var restoredChapterUrl by remember { mutableStateOf<String?>(null) }

    val activePageIdx = when (activePageTurnMode) {
        PageTurnMode.VERTICAL_PAGED -> verticalPagerState.currentPage
        PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> horizontalPagerState.currentPage
        PageTurnMode.VERTICAL_SCROLL -> scrollListState.firstVisibleItemIndex.coerceIn(0, pageCount - 1)
    }

    suspend fun jumpToPage(target: Int, animate: Boolean = true) {
        val clamped = target.coerceIn(0, pageCount - 1)
        when (activePageTurnMode) {
            PageTurnMode.VERTICAL_PAGED -> if (animate) verticalPagerState.animateScrollToPage(clamped) else verticalPagerState.scrollToPage(clamped)
            PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> if (animate) horizontalPagerState.animateScrollToPage(clamped) else horizontalPagerState.scrollToPage(clamped)
            PageTurnMode.VERTICAL_SCROLL -> if (animate) scrollListState.animateScrollToItem(clamped) else scrollListState.scrollToItem(clamped)
        }
    }

    // Resume saved reading position once the chapter's pages are ready.
    LaunchedEffect(activeChapter.url, totalPages, pagesLoading) {
        if (pagesLoading || totalPages <= 0) return@LaunchedEffect
        if (restoredChapterUrl == activeChapter.url) return@LaunchedEffect
        restoredChapterUrl = activeChapter.url
        val resumeIdx = savedChapterRecord?.lastPageIndex?.takeIf { !savedChapterRecord.isRead } ?: 0
        val clamped = resumeIdx.coerceIn(0, totalPages - 1)
        verticalPagerState.scrollToPage(clamped)
        horizontalPagerState.scrollToPage(clamped)
        scrollListState.scrollToItem(clamped)
        sliderValue = clamped.toFloat()
    }

    LaunchedEffect(pageTurnSignal) {
        if (pageTurnSignal == lastHandledSignal) return@LaunchedEffect
        val forward = pageTurnSignal > lastHandledSignal
        lastHandledSignal = pageTurnSignal
        jumpToPage(if (forward) activePageIdx + 1 else activePageIdx - 1, animate = true)
    }

    // Persist reading progress smoothly as user reads/scrolls.
    LaunchedEffect(activePageIdx, totalPages, pagesLoading, activeChapter.url) {
        if (!sliderDragging) sliderValue = activePageIdx.toFloat()
        if (!pagesLoading && totalPages > 0 && restoredChapterUrl == activeChapter.url) {
            onSaveProgress(activeChapter, chapterIndex, chapters.size, activePageIdx, totalPages)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Background page prefetching for online chapters so full-quality page turns feel instantaneous.
        LaunchedEffect(activePageIdx, pages, localCbzPath) {
            if (localCbzPath == null && pages.isNotEmpty()) {
                ExtensionManager.prefetchChapterPages(
                    source = source.source,
                    pages = pages,
                    fromIndex = activePageIdx + 1,
                    count = 2,
                )
            }
        }

        val onSingleTap: (Offset, Float, Float) -> Unit = { offset, w, h ->
            if (!settings.tapZonesEnabled || activePageTurnMode == PageTurnMode.VERTICAL_SCROLL) {
                showChrome = !showChrome
            } else {
                val isVert = activePageTurnMode == PageTurnMode.VERTICAL_PAGED
                val ratio = if (isVert) offset.y / h.coerceAtLeast(1f) else offset.x / w.coerceAtLeast(1f)
                if (ratio in 0.25f..0.75f) {
                    showChrome = !showChrome
                } else {
                    val rawFwd = if (activePageTurnMode == PageTurnMode.HORIZONTAL_PAGED) {
                        ratio < 0.25f
                    } else {
                        ratio > 0.75f
                    }
                    val fwd = if (settings.invertTapZones) !rawFwd else rawFwd
                    scope.launch { jumpToPage(if (fwd) activePageIdx + 1 else activePageIdx - 1, animate = true) }
                }
            }
        }

        when {
            pagesLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    GlassSurface(shape = RoundedCornerShape(glass.menuCornerRadius), strong = true) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = if (localCbzPath != null) "Abriendo CBZ sin conexión…" else "Cargando capítulo…",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.menuText,
                            )
                        }
                    }
                }
            }
            pagesError != null && totalPages == 0 -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    GlassSurface(
                        shape = RoundedCornerShape(glass.menuCornerRadius),
                        strong = true,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(38.dp))
                            Text(pagesError!!, style = MaterialTheme.typography.bodySmall, color = glass.menuText)
                        }
                    }
                }
            }
            else -> {
                val swipeEnabled = currentZoom <= 1.03f
                when (activePageTurnMode) {
                    PageTurnMode.VERTICAL_PAGED -> {
                        VerticalPager(
                            state = verticalPagerState,
                            userScrollEnabled = swipeEnabled,
                            beyondViewportPageCount = 1,
                            modifier = Modifier.fillMaxSize(),
                        ) { idx ->
                            ReaderZoomablePage(
                                source = source,
                                localCbzPath = localCbzPath,
                                page = pages.getOrNull(idx),
                                pageIndex = idx,
                                onZoomChanged = { z -> if (idx == verticalPagerState.currentPage) currentZoom = z },
                                onSingleTap = onSingleTap,
                            )
                        }
                    }
                    PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> {
                        HorizontalPager(
                            state = horizontalPagerState,
                            reverseLayout = activePageTurnMode == PageTurnMode.HORIZONTAL_PAGED,
                            userScrollEnabled = swipeEnabled,
                            beyondViewportPageCount = 1,
                            modifier = Modifier.fillMaxSize(),
                        ) { idx ->
                            ReaderZoomablePage(
                                source = source,
                                localCbzPath = localCbzPath,
                                page = pages.getOrNull(idx),
                                pageIndex = idx,
                                onZoomChanged = { z -> if (idx == horizontalPagerState.currentPage) currentZoom = z },
                                onSingleTap = onSingleTap,
                            )
                        }
                    }
                    PageTurnMode.VERTICAL_SCROLL -> {
                        LazyColumn(
                            state = scrollListState,
                            contentPadding = PaddingValues(
                                start = settings.marginHorizontalDp.coerceAtMost(20f).dp,
                                end = settings.marginHorizontalDp.coerceAtMost(20f).dp,
                                top = 74.dp,
                                bottom = 112.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.coerceIn(0f, 20f).dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) { detectTapGestures { showChrome = !showChrome } },
                        ) {
                            items(count = totalPages, key = { "${activeChapter.url}_p_$it" }) { idx ->
                                ReaderScrollPageItem(
                                    source = source,
                                    localCbzPath = localCbzPath,
                                    page = pages.getOrNull(idx),
                                    pageIndex = idx,
                                    pageCount = totalPages,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Ambient reading info at TOP when menus are hidden
        AnimatedVisibility(
            visible = !showChrome && settings.showProgressHud && totalPages > 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            val pct = (((activePageIdx + 1).toFloat() / pageCount) * 100f).roundToInt().coerceIn(0, 100)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color(0x8806101B))
                    .padding(horizontal = 14.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "MG · ${activeChapter.name.ifBlank { savedItem?.displayTitle ?: manga.title }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFF0F5FA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Text(
                    text = "${activePageIdx + 1}/$pageCount · $pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFF0F5FA),
                )
            }
        }

        // Top floating bar (appears when tapping center of screen; exposes separate image download & CBZ download)
        AnimatedVisibility(
            visible = showChrome,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = if (glass.menuCompactMode) 6.dp else 10.dp),
        ) {
            GlassSurface(
                shape = RoundedCornerShape(glass.menuCornerRadius),
                strong = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val pct = (((activePageIdx + 1).toFloat() / pageCount) * 100f).roundToInt().coerceIn(0, 100)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = if (glass.menuCompactMode) 1.dp else 4.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = glass.menuText)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeChapter.name.ifBlank { savedItem?.displayTitle ?: manga.title },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (localCbzPath != null) {
                                "MG · Pág. ${activePageIdx + 1}/$pageCount · $pct% · CBZ offline"
                            } else {
                                "MG · Pág. ${activePageIdx + 1}/$pageCount · $pct% · ${source.displayName}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (localCbzPath != null) Color(0xFF4CAF50) else glass.menuSecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (totalPages > 0) {
                        IconButton(
                            onClick = {
                                onDownloadCurrentImage(
                                    activeChapter,
                                    activePageIdx,
                                    pages.getOrNull(activePageIdx),
                                    localCbzPath,
                                )
                            }
                        ) {
                            Icon(
                                Icons.Rounded.Image,
                                contentDescription = "Descargar esta imagen",
                                tint = glass.menuText,
                            )
                        }
                    }
                    if (downloadingProgress != null) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp).size(20.dp),
                        )
                    } else if (localCbzPath != null) {
                        IconButton(onClick = { showDeleteCbzDialog = true }) {
                            Icon(
                                Icons.Rounded.OfflinePin,
                                contentDescription = "Eliminar descarga CBZ",
                                tint = Color(0xFF4CAF50),
                            )
                        }
                    } else {
                        IconButton(onClick = { onDownloadCbz(activeChapter) }) {
                            Icon(
                                Icons.Rounded.Download,
                                contentDescription = "Descargar capítulo en CBZ",
                                tint = glass.menuText,
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Personalizar", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Bottom floating dock (clears transparent navigation bar cleanly)
        AnimatedVisibility(
            visible = showChrome,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = if (glass.menuCompactMode) 6.dp else 10.dp),
        ) {
            GlassSurface(
                shape = RoundedCornerShape(glass.menuCornerRadius),
                strong = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = if (glass.menuCompactMode) 4.dp else 8.dp)) {
                    if (totalPages > 1) {
                        Slider(
                            value = sliderValue.coerceIn(0f, (totalPages - 1).toFloat()),
                            onValueChange = {
                                sliderDragging = true
                                sliderValue = it
                            },
                            onValueChangeFinished = {
                                sliderDragging = false
                                val t = sliderValue.roundToInt().coerceIn(0, totalPages - 1)
                                scope.launch { jumpToPage(t, animate = false) }
                            },
                            valueRange = 0f..(totalPages - 1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = Color(0xFF0B4674),
                                inactiveTrackColor = glass.menuBorder.copy(alpha = 0.55f),
                            ),
                            modifier = Modifier.fillMaxWidth().height(24.dp),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        TranslatePillButton(
                            active = showOcrTranslationSheet,
                            isDownloading = isEngineBusy,
                            badgeText = translationPrefs.engineMode.shortBadge,
                            onClick = {
                                scope.launch {
                                    if (TranslationManager.checkActiveEngineReady(context)) {
                                        showOcrTranslationSheet = true
                                    } else {
                                        setupDialogSource = translationPrefs.sourceLanguage
                                        showTranslateSetupDialog = true
                                    }
                                }
                            },
                            onLongClick = { showQuickTranslateOptions = true },
                            cornerRadius = 12.dp,
                            compact = true,
                            modifier = Modifier.padding(end = 2.dp),
                        )
                        IconButton(
                            enabled = chapterIndex < chapters.lastIndex,
                            onClick = { onSelectChapter(chapterIndex + 1) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Capítulo anterior",
                                tint = if (chapterIndex < chapters.lastIndex) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                            )
                        }
                        IconButton(
                            enabled = activePageIdx > 0,
                            onClick = { scope.launch { jumpToPage(activePageIdx - 1) } },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = "Página anterior",
                                tint = if (activePageIdx > 0) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f),
                        ) {
                            val displayP = if (sliderDragging) sliderValue.roundToInt() + 1 else activePageIdx + 1
                            Text(
                                text = "Pág. $displayP / $pageCount",
                                style = MaterialTheme.typography.labelLarge,
                                color = glass.menuText,
                            )
                            Spacer(Modifier.height(2.dp))
                            LinearProgressIndicator(
                                progress = { (displayP.toFloat() / pageCount.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(0.8f).height(3.dp).clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = glass.menuBorder.copy(alpha = 0.45f),
                            )
                        }
                        IconButton(
                            enabled = activePageIdx + 1 < pageCount,
                            onClick = { scope.launch { jumpToPage(activePageIdx + 1) } },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Siguiente página",
                                tint = if (activePageIdx + 1 < pageCount) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                            )
                        }
                        IconButton(
                            enabled = chapterIndex > 0,
                            onClick = { onSelectChapter(chapterIndex - 1) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "Siguiente capítulo",
                                tint = if (chapterIndex > 0) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                            )
                        }
                        GlassSurface(
                            shape = RoundedCornerShape(12.dp),
                            onClick = onCyclePageTurnMode,
                            modifier = Modifier.padding(start = 2.dp),
                        ) {
                            Icon(
                                imageVector = when (activePageTurnMode) {
                                    PageTurnMode.VERTICAL_PAGED -> Icons.Rounded.SwapVert
                                    PageTurnMode.VERTICAL_SCROLL -> Icons.Rounded.ViewStream
                                    PageTurnMode.HORIZONTAL_PAGED -> Icons.AutoMirrored.Rounded.ArrowForward
                                    PageTurnMode.HORIZONTAL_RTL -> Icons.AutoMirrored.Rounded.ArrowBack
                                },
                                contentDescription = "Cambiar modo",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(6.dp).size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        if (showOcrTranslationSheet && pageCount > 0) {
            PageOcrTranslationSheet(
                documentKey = "ext::${source.id}::${activeChapter.url}",
                pageIndex = activePageIdx,
                pageCount = pageCount,
                settings = settings,
                loadPageBitmaps = { idx ->
                    when {
                        localCbzPath != null -> ExtensionManager.loadLocalCbzPageTiles(localCbzPath, idx)
                        else -> pages.getOrNull(idx)?.let { p ->
                            ExtensionManager.loadChapterPageTiles(source.source, p)
                        }.orEmpty()
                    }
                },
                onNavigatePage = { targetIdx ->
                    scope.launch { jumpToPage(targetIdx, animate = false) }
                },
                onRequestSetup = { lang ->
                    showOcrTranslationSheet = false
                    setupDialogSource = lang
                    showTranslateSetupDialog = true
                },
                onDismiss = { showOcrTranslationSheet = false },
            )
        }

        if (showTranslateSetupDialog) {
            TranslationEngineSetupDialog(
                sourceLanguage = setupDialogSource,
                onEngineReady = {
                    showTranslateSetupDialog = false
                    showOcrTranslationSheet = true
                },
                onDismiss = { showTranslateSetupDialog = false },
            )
        }

        if (showQuickTranslateOptions) {
            QuickTranslationOptionsDialog(
                bookId = null,
                onRequestSetup = { lang ->
                    setupDialogSource = lang
                    showTranslateSetupDialog = true
                },
                onDismiss = { showQuickTranslateOptions = false },
            )
        }

        if (showDeleteCbzDialog && localCbzPath != null) {
            AlertDialog(
                onDismissRequest = { showDeleteCbzDialog = false },
                shape = RoundedCornerShape(glass.menuCornerRadius.coerceAtMost(24.dp)),
                containerColor = glass.menuSurfaceStrong,
                title = {
                    Text("Eliminar descarga CBZ", color = glass.menuText)
                },
                text = {
                    Text(
                        "¿Quieres eliminar la copia sin conexión de “${activeChapter.name.ifBlank { "este capítulo" }}”?",
                        color = glass.menuSecondaryText,
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteCbzDialog = false }) {
                        Text("Cancelar", color = glass.menuSecondaryText)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteCbz(activeChapter, localCbzPath)
                            showDeleteCbzDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF9E2A2B),
                            contentColor = Color.White,
                        ),
                    ) {
                        Text("Eliminar")
                    }
                },
            )
        }
    }
}

@Composable
private fun ReaderZoomablePage(
    source: LoadedExtensionSource,
    localCbzPath: String?,
    page: Page?,
    pageIndex: Int,
    onZoomChanged: (Float) -> Unit,
    onSingleTap: (Offset, Float, Float) -> Unit,
) {
    val glass = LocalGlassPalette.current
    var loading by remember(source.id, localCbzPath, page?.url, pageIndex) { mutableStateOf(true) }
    val tiles: List<ImageBitmap> by produceState<List<ImageBitmap>>(
        initialValue = emptyList(),
        key1 = localCbzPath ?: source.id,
        key2 = page?.url ?: pageIndex,
        key3 = pageIndex,
    ) {
        loading = true
        value = when {
            localCbzPath != null -> ExtensionManager.loadLocalCbzPageTiles(localCbzPath, pageIndex)
            page != null -> ExtensionManager.loadChapterPageTiles(source.source, page)
            else -> emptyList()
        }.map { it.asImageBitmap() }
        loading = false
    }

    var scale by remember(pageIndex) { mutableFloatStateOf(1f) }
    var offset by remember(pageIndex) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(scale) { onZoomChanged(scale) }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(pageIndex) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    },
                    onTap = { pos -> onSingleTap(pos, size.width.toFloat(), size.height.toFloat()) },
                )
            }
            .pointerInput(pageIndex) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val centroidSize = event.calculateCentroidSize(useCurrent = false)
                        val handlePinch = pressedCount >= 2 && (abs(zoomChange - 1f) > 0.01f || centroidSize > 0f)
                        val handlePan = scale > 1.03f && (abs(panChange.x) > 0.5f || abs(panChange.y) > 0.5f)
                        if (handlePinch || handlePan) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 3.5f)
                            scale = newScale
                            if (newScale <= 1.02f) {
                                offset = Offset.Zero
                            } else {
                                val maxX = (size.width * (newScale - 1f)) * 0.5f
                                val maxY = (size.height * (newScale - 1f)) * 0.5f
                                offset = Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + panChange.y).coerceIn(-maxY, maxY),
                                )
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        when {
            tiles.size == 1 -> Image(
                bitmap = tiles[0],
                contentDescription = "Página ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
            tiles.size > 1 -> {
                val totalW = tiles.maxOf { it.width }.coerceAtLeast(1).toFloat()
                val totalH = tiles.sumOf { it.height }.coerceAtLeast(1).toFloat()
                val contentRatio = totalW / totalH
                val boxRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else contentRatio
                val (fitW, fitH) = if (contentRatio > boxRatio) {
                    maxWidth to (maxWidth / contentRatio)
                } else {
                    (maxHeight * contentRatio) to maxHeight
                }
                Column(
                    modifier = Modifier
                        .size(width = fitW, height = fitH)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                ) {
                    tiles.forEachIndexed { tileIdx, img ->
                        Image(
                            bitmap = img,
                            contentDescription = if (tileIdx == 0) "Página ${pageIndex + 1}" else null,
                            contentScale = ContentScale.FillBounds,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(img.height.coerceAtLeast(1).toFloat()),
                        )
                    }
                }
            }
            loading -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Text("Cargando página ${pageIndex + 1}…", style = MaterialTheme.typography.bodySmall, color = glass.readerSecondaryText)
            }
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = glass.readerSecondaryText, modifier = Modifier.size(40.dp))
                Text("No se pudo cargar la página ${pageIndex + 1}", style = MaterialTheme.typography.bodySmall, color = glass.readerSecondaryText)
            }
        }
    }
}

@Composable
private fun ReaderScrollPageItem(
    source: LoadedExtensionSource,
    localCbzPath: String?,
    page: Page?,
    pageIndex: Int,
    pageCount: Int,
) {
    val glass = LocalGlassPalette.current
    var loading by remember(source.id, localCbzPath, page?.url, pageIndex) { mutableStateOf(true) }
    val tiles: List<ImageBitmap> by produceState<List<ImageBitmap>>(
        initialValue = emptyList(),
        key1 = localCbzPath ?: source.id,
        key2 = page?.url ?: pageIndex,
        key3 = pageIndex,
    ) {
        loading = true
        value = when {
            localCbzPath != null -> ExtensionManager.loadLocalCbzPageTiles(localCbzPath, pageIndex)
            page != null -> ExtensionManager.loadChapterPageTiles(source.source, page)
            else -> emptyList()
        }.map { it.asImageBitmap() }
        loading = false
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(glass.menuSurface.copy(alpha = 0.25f)),
    ) {
        when {
            tiles.isNotEmpty() -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    tiles.forEachIndexed { tileIdx, img ->
                        val ratio = (img.width.toFloat() / img.height.coerceAtLeast(1).toFloat()).coerceIn(0.05f, 6f)
                        Image(
                            bitmap = img,
                            contentDescription = if (tileIdx == 0) "Página ${pageIndex + 1} de $pageCount" else null,
                            contentScale = if (tiles.size == 1) ContentScale.FillWidth else ContentScale.FillBounds,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier.fillMaxWidth().aspectRatio(ratio),
                        )
                    }
                }
            }
            loading -> Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp),
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            }
            else -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(vertical = 44.dp),
            ) {
                Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = glass.readerSecondaryText, modifier = Modifier.size(34.dp))
                Text("Página ${pageIndex + 1} no disponible", style = MaterialTheme.typography.bodySmall, color = glass.readerSecondaryText)
            }
        }
    }
}
