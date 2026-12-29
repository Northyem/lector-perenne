package app.lumen.epubreader.ui.reader

import android.graphics.Bitmap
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
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import app.lumen.epubreader.bridge.BookFormat
import app.lumen.epubreader.bridge.PageTurnMode
import app.lumen.epubreader.translation.GeminiNanoState
import app.lumen.epubreader.translation.GeminiNanoTranslator
import app.lumen.epubreader.translation.PageOcrTranslationSheet
import app.lumen.epubreader.translation.QuickTranslationOptionsDialog
import app.lumen.epubreader.translation.TranslatePillButton
import app.lumen.epubreader.translation.TranslationEngineSetupDialog
import app.lumen.epubreader.translation.TranslationManager
import app.lumen.epubreader.translation.TranslationModelStatus
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Unified visual reader for PDF documents, CBZ/CBR comic archives, and web image galleries.
 * Supports Vertical Paged, Vertical Scroll, and Horizontal Paged modes, pinch/double-tap zoom,
 * tap zones, volume-key navigation, edge-to-edge scrolling beneath the transparent gesture bar,
 * on-the-fly offline OCR translation, and customizable translucent Material Design 3 menus.
 */
@Composable
fun VisualReaderScreen(
    state: AppUiState,
    viewModel: ReaderViewModel,
) {
    val details = state.activeBook ?: return
    val book = details.book
    val settings = state.settings
    val glass = LocalGlassPalette.current
    val scope = rememberCoroutineScope()
    val hostView = LocalView.current
    val density = LocalDensity.current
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

    LaunchedEffect(book.id, translationPrefs.sourceLanguage) {
        TranslationManager.ensureInitialized(context)
        if (translationModelStatus is TranslationModelStatus.Unknown) {
            TranslationManager.refreshModelStatus(translationPrefs.sourceLanguage)
        }
        if (nanoState is GeminiNanoState.Unknown) {
            GeminiNanoTranslator.checkAvailability()
        }
    }

    // Keep screen awake while reading PDFs, comics, or web galleries.
    DisposableEffect(hostView, settings.keepScreenOn) {
        val prev = hostView.keepScreenOn
        hostView.keepScreenOn = settings.keepScreenOn
        onDispose {
            hostView.keepScreenOn = prev
        }
    }

    val pageCount = max(
        1,
        when (book.format) {
            BookFormat.WEB_GALLERY -> max(book.pageUrls.size, book.chapterCount)
            else -> max(book.chapterCount, details.spine.size)
        },
    )
    val initialPage = state.currentChapterIndex.coerceIn(0, pageCount - 1)

    val verticalPagerState = rememberPagerState(initialPage = initialPage) { pageCount }
    val horizontalPagerState = rememberPagerState(initialPage = initialPage) { pageCount }
    val scrollListState = rememberLazyListState(initialFirstVisibleItemIndex = initialPage)

    var lastHandledSignal by remember { mutableIntStateOf(state.pageTurnSignal) }
    var currentZoom by remember { mutableFloatStateOf(1f) }
    var sliderDragging by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableFloatStateOf(initialPage.toFloat()) }

    val pageTurnMode = state.activePageTurnMode
    val activePageIdx = when (pageTurnMode) {
        PageTurnMode.VERTICAL_PAGED -> verticalPagerState.currentPage
        PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> horizontalPagerState.currentPage
        PageTurnMode.VERTICAL_SCROLL -> scrollListState.firstVisibleItemIndex.coerceIn(0, pageCount - 1)
    }

    suspend fun jumpToPage(target: Int, animate: Boolean = true) {
        val clamped = target.coerceIn(0, pageCount - 1)
        when (pageTurnMode) {
            PageTurnMode.VERTICAL_PAGED -> {
                if (animate) verticalPagerState.animateScrollToPage(clamped)
                else verticalPagerState.scrollToPage(clamped)
            }
            PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> {
                if (animate) horizontalPagerState.animateScrollToPage(clamped)
                else horizontalPagerState.scrollToPage(clamped)
            }
            PageTurnMode.VERTICAL_SCROLL -> {
                if (animate) scrollListState.animateScrollToItem(clamped)
                else scrollListState.scrollToItem(clamped)
            }
        }
        viewModel.syncVisualPageIndex(clamped)
    }

    // Respond to volume key page turns.
    LaunchedEffect(state.pageTurnSignal) {
        if (state.pageTurnSignal == lastHandledSignal) return@LaunchedEffect
        val forward = state.pageTurnSignal > lastHandledSignal
        lastHandledSignal = state.pageTurnSignal
        val target = if (forward) activePageIdx + 1 else activePageIdx - 1
        jumpToPage(target, animate = true)
    }

    // Persist reading position smoothly as user flips/scrolls pages.
    LaunchedEffect(activePageIdx, pageCount, book.id) {
        if (!sliderDragging) {
            sliderValue = activePageIdx.toFloat()
        }
        val frac = (activePageIdx + 1).toFloat() / pageCount.toFloat()
        viewModel.syncVisualPageIndex(activePageIdx)
        viewModel.scheduleSaveProgress(
            chapterIndex = activePageIdx,
            blockIndex = 0,
            segmentIndex = 0,
            pageIndex = activePageIdx,
            scrollFraction = frac.coerceIn(0f, 1f),
        )
    }

    val pagerSwipeEnabled = currentZoom <= 1.03f
    val displayPct = (((activePageIdx + 1).toFloat() / pageCount) * 100f).roundToInt().coerceIn(0, 100)
    val formatTag = when (book.format) {
        BookFormat.EPUB, BookFormat.PDF -> "NL"
        BookFormat.CBZ, BookFormat.CBR -> "CM"
        BookFormat.WEB_GALLERY -> "MG"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val targetRenderWidthPx = with(density) { maxWidth.toPx().roundToInt().coerceAtLeast(1080) }

        val onSingleTap: (Offset, Float, Float) -> Unit = { offset, width, height ->
            if (!settings.tapZonesEnabled || pageTurnMode == PageTurnMode.VERTICAL_SCROLL) {
                viewModel.toggleChrome()
            } else {
                val isVertical = pageTurnMode == PageTurnMode.VERTICAL_PAGED
                val ratio = if (isVertical) {
                    offset.y / height.coerceAtLeast(1f)
                } else {
                    offset.x / width.coerceAtLeast(1f)
                }
                if (ratio in 0.25f..0.75f) {
                    viewModel.toggleChrome()
                } else {
                    val rawForward = if (pageTurnMode == PageTurnMode.HORIZONTAL_PAGED) {
                        ratio < 0.25f
                    } else {
                        ratio > 0.75f
                    }
                    val forward = if (settings.invertTapZones) !rawForward else rawForward
                    scope.launch {
                        jumpToPage(if (forward) activePageIdx + 1 else activePageIdx - 1, animate = true)
                    }
                }
            }
        }

        // Main visual content surface: intentionally NO navigationBarsPadding() so images visibly extend beneath the gesture bar.
        when (pageTurnMode) {
            PageTurnMode.VERTICAL_PAGED -> {
                VerticalPager(
                    state = verticalPagerState,
                    userScrollEnabled = pagerSwipeEnabled,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize(),
                ) { pageIdx ->
                    ZoomableVisualPage(
                        bookId = book.id,
                        format = book.format,
                        pageIndex = pageIdx,
                        targetWidthPx = targetRenderWidthPx,
                        refreshNonce = state.webGalleryRefreshNonce,
                        loadTiles = { idx, width -> viewModel.loadVisualPageTiles(book, idx, width) },
                        onZoomChanged = { z ->
                            if (pageIdx == verticalPagerState.currentPage) currentZoom = z
                        },
                        onSingleTap = onSingleTap,
                    )
                }
            }

            PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> {
                HorizontalPager(
                    state = horizontalPagerState,
                    reverseLayout = pageTurnMode == PageTurnMode.HORIZONTAL_PAGED,
                    userScrollEnabled = pagerSwipeEnabled,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize(),
                ) { pageIdx ->
                    ZoomableVisualPage(
                        bookId = book.id,
                        format = book.format,
                        pageIndex = pageIdx,
                        targetWidthPx = targetRenderWidthPx,
                        refreshNonce = state.webGalleryRefreshNonce,
                        loadTiles = { idx, width -> viewModel.loadVisualPageTiles(book, idx, width) },
                        onZoomChanged = { z ->
                            if (pageIdx == horizontalPagerState.currentPage) currentZoom = z
                        },
                        onSingleTap = onSingleTap,
                    )
                }
            }

            PageTurnMode.VERTICAL_SCROLL -> {
                LazyColumn(
                    state = scrollListState,
                    contentPadding = PaddingValues(
                        start = settings.marginHorizontalDp.coerceAtMost(24f).dp,
                        end = settings.marginHorizontalDp.coerceAtMost(24f).dp,
                        top = 74.dp,
                        bottom = 112.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.coerceIn(2f, 24f).dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(settings.tapZonesEnabled) {
                            detectTapGestures { viewModel.toggleChrome() }
                        },
                ) {
                    items(count = pageCount, key = { "${book.id}_p_${it}_${state.webGalleryRefreshNonce}" }) { pageIdx ->
                        ContinuousScrollPageItem(
                            bookId = book.id,
                            pageIndex = pageIdx,
                            pageCount = pageCount,
                            targetWidthPx = targetRenderWidthPx,
                            refreshNonce = state.webGalleryRefreshNonce,
                            loadTiles = { idx, width -> viewModel.loadVisualPageTiles(book, idx, width) },
                        )
                    }
                }
            }
        }

        // Subtle ambient progress indicator anchored at the TOP when chrome is hidden
        AnimatedVisibility(
            visible = !state.showChrome && settings.showProgressHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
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
                    text = "$formatTag · ${book.title}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFF0F5FA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Text(
                    text = "${activePageIdx + 1}/$pageCount · $displayPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFF0F5FA),
                )
            }
        }

        // Floating translucent Top Bar
        AnimatedVisibility(
            visible = state.showChrome,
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = if (glass.menuCompactMode) 1.dp else 4.dp),
                ) {
                    IconButton(onClick = { viewModel.navigateToLibrary() }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver a la biblioteca",
                            tint = glass.menuText,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$formatTag · Pág. ${activePageIdx + 1}/$pageCount · $displayPct%",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.menuSecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (book.format == BookFormat.WEB_GALLERY) {
                        IconButton(onClick = { viewModel.refreshActiveWebGallery() }) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Actualizar galería web",
                                tint = glass.menuText,
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.toggleFavorite(book.id) }) {
                        Icon(
                            imageVector = if (book.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (book.isFavorite) "Quitar de favoritos" else "Marcar como favorito",
                            tint = if (book.isFavorite) Color(0xFFFF6B6B) else glass.menuText,
                        )
                    }
                    IconButton(onClick = { viewModel.addBookmarkForVisualPage(activePageIdx) }) {
                        Icon(
                            Icons.Rounded.BookmarkAdd,
                            contentDescription = "Guardar marcador",
                            tint = glass.menuText,
                        )
                    }
                    IconButton(onClick = { viewModel.setShowTocSheet(true) }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.FormatListBulleted,
                            contentDescription = "Páginas y marcadores",
                            tint = glass.menuText,
                        )
                    }
                    IconButton(onClick = { viewModel.setShowCustomizationSheet(true) }) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Personalizar lectura",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // Floating translucent Bottom Bar (clears transparent navigation bar cleanly)
        AnimatedVisibility(
            visible = state.showChrome,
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
                Column(
                    modifier = Modifier.padding(
                        horizontal = 12.dp,
                        vertical = if (glass.menuCompactMode) 4.dp else 8.dp,
                    )
                ) {
                    if (pageCount > 1) {
                        Slider(
                            value = sliderValue.coerceIn(0f, (pageCount - 1).toFloat()),
                            onValueChange = { v ->
                                sliderDragging = true
                                sliderValue = v
                            },
                            onValueChangeFinished = {
                                sliderDragging = false
                                val target = sliderValue.roundToInt().coerceIn(0, pageCount - 1)
                                scope.launch { jumpToPage(target, animate = false) }
                            },
                            valueRange = 0f..(pageCount - 1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = Color(0xFF0B4674),
                                inactiveTrackColor = glass.menuBorder.copy(alpha = 0.55f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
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
                            modifier = Modifier.padding(end = 4.dp),
                        )

                        IconButton(
                            enabled = activePageIdx > 0,
                            onClick = { scope.launch { jumpToPage(activePageIdx - 1, animate = true) } },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = "Página anterior",
                                tint = if (activePageIdx > 0) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.4f),
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f),
                        ) {
                            val displayPage = if (sliderDragging) sliderValue.roundToInt() + 1 else activePageIdx + 1
                            Text(
                                text = "Pág. $displayPage / $pageCount",
                                style = MaterialTheme.typography.labelLarge,
                                color = glass.menuText,
                            )
                            Spacer(Modifier.height(3.dp))
                            LinearProgressIndicator(
                                progress = { (displayPage.toFloat() / pageCount.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .height(3.5.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = glass.menuBorder.copy(alpha = 0.45f),
                            )
                        }

                        IconButton(
                            enabled = activePageIdx + 1 < pageCount,
                            onClick = { scope.launch { jumpToPage(activePageIdx + 1, animate = true) } },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Siguiente página",
                                tint = if (activePageIdx + 1 < pageCount) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.4f),
                            )
                        }

                        GlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            onClick = { viewModel.cyclePageTurnMode() },
                            modifier = Modifier.padding(start = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = when (pageTurnMode) {
                                        PageTurnMode.VERTICAL_PAGED -> Icons.Rounded.SwapVert
                                        PageTurnMode.VERTICAL_SCROLL -> Icons.Rounded.ViewStream
                                        PageTurnMode.HORIZONTAL_PAGED -> Icons.AutoMirrored.Rounded.ArrowForward
                                        PageTurnMode.HORIZONTAL_RTL -> Icons.AutoMirrored.Rounded.ArrowBack
                                    },
                                    contentDescription = "Cambiar método de paso de página",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showOcrTranslationSheet) {
            PageOcrTranslationSheet(
                documentKey = "book::${book.id}",
                pageIndex = activePageIdx,
                pageCount = pageCount,
                settings = settings,
                loadPageBitmaps = { idx -> viewModel.loadVisualPageTiles(book, idx, targetRenderWidthPx) },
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

    if (state.showTocSheet) {
        TocDrawerSheet(
            details = details,
            categories = state.categories,
            currentChapterIndex = activePageIdx,
            searchResults = emptyList(),
            isSearching = false,
            onSelectChapter = { pageIdx, _ ->
                viewModel.setShowTocSheet(false)
                scope.launch { jumpToPage(pageIdx, animate = false) }
            },
            onAddBookmark = { note -> viewModel.addBookmarkForVisualPage(activePageIdx, note) },
            onDeleteBookmark = { bmId -> viewModel.deleteBookmark(bmId) },
            onToggleFavorite = { viewModel.toggleFavorite(book.id) },
            onClassifyBook = { viewModel.openAssignCategoriesForBook(book) },
            onSearch = {},
            onDismiss = { viewModel.setShowTocSheet(false) },
        )
    }
}

@Composable
private fun ZoomableVisualPage(
    bookId: String,
    format: BookFormat,
    pageIndex: Int,
    targetWidthPx: Int,
    refreshNonce: Int,
    loadTiles: suspend (Int, Int) -> List<Bitmap>,
    onZoomChanged: (Float) -> Unit,
    onSingleTap: (Offset, Float, Float) -> Unit,
) {
    val glass = LocalGlassPalette.current
    var loading by remember(bookId, pageIndex, refreshNonce) { mutableStateOf(true) }
    val tiles: List<ImageBitmap> by produceState<List<ImageBitmap>>(
        initialValue = emptyList(),
        key1 = bookId,
        key2 = pageIndex,
        key3 = refreshNonce,
    ) {
        loading = true
        value = loadTiles(pageIndex, targetWidthPx).map { it.asImageBitmap() }
        loading = false
    }

    var scale by remember(bookId, pageIndex) { mutableFloatStateOf(1f) }
    var offset by remember(bookId, pageIndex) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale) { onZoomChanged(scale) }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(bookId, pageIndex) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    },
                    onTap = { pos ->
                        onSingleTap(pos, size.width.toFloat(), size.height.toFloat())
                    },
                )
            }
            .pointerInput(bookId, pageIndex) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val centroidSize = event.calculateCentroidSize(useCurrent = false)
                        val shouldHandlePinch = pressedCount >= 2 && (abs(zoomChange - 1f) > 0.01f || centroidSize > 0f)
                        val shouldHandlePan = scale > 1.03f && (abs(panChange.x) > 0.5f || abs(panChange.y) > 0.5f)
                        if (shouldHandlePinch || shouldHandlePan) {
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
                            event.changes.forEach {
                                if (it.positionChanged()) it.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        when {
            tiles.size == 1 -> {
                Image(
                    bitmap = tiles[0],
                    contentDescription = "Página ${pageIndex + 1} (${format.badge})",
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
            }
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
                            contentDescription = if (tileIdx == 0) "Página ${pageIndex + 1} (${format.badge})" else null,
                            contentScale = ContentScale.FillBounds,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(img.height.coerceAtLeast(1).toFloat()),
                        )
                    }
                }
            }
            loading -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Cargando página ${pageIndex + 1}…",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.readerSecondaryText,
                    )
                }
            }
            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Icon(
                        Icons.Rounded.BrokenImage,
                        contentDescription = null,
                        tint = glass.readerSecondaryText,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = "No se pudo cargar la página ${pageIndex + 1}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.readerSecondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinuousScrollPageItem(
    bookId: String,
    pageIndex: Int,
    pageCount: Int,
    targetWidthPx: Int,
    refreshNonce: Int,
    loadTiles: suspend (Int, Int) -> List<Bitmap>,
) {
    val glass = LocalGlassPalette.current
    var loading by remember(bookId, pageIndex, refreshNonce) { mutableStateOf(true) }
    val tiles: List<ImageBitmap> by produceState<List<ImageBitmap>>(
        initialValue = emptyList(),
        key1 = bookId,
        key2 = pageIndex,
        key3 = refreshNonce,
    ) {
        loading = true
        value = loadTiles(pageIndex, targetWidthPx).map { it.asImageBitmap() }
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(ratio),
                        )
                    }
                }
            }
            loading -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 320.dp),
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                ) {
                    Icon(
                        Icons.Rounded.BrokenImage,
                        contentDescription = null,
                        tint = glass.readerSecondaryText,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = "Página ${pageIndex + 1} no disponible",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.readerSecondaryText,
                    )
                }
            }
        }
    }
}
