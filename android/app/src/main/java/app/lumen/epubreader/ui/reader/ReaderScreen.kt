package app.lumen.epubreader.ui.reader

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import app.lumen.epubreader.ui.theme.LumenMotion
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumen.epubreader.bridge.BlockKind
import app.lumen.epubreader.bridge.ChapterContent
import app.lumen.epubreader.bridge.ContentBlock
import app.lumen.epubreader.bridge.PageTurnMode
import app.lumen.epubreader.bridge.ReaderFontFamily
import app.lumen.epubreader.bridge.ReaderSettings
import app.lumen.epubreader.bridge.TextAlignMode
import app.lumen.epubreader.bridge.TextSpan
import app.lumen.epubreader.media.WebRepositoryClient
import app.lumen.epubreader.playback.PlaybackUiState
import app.lumen.epubreader.translation.GeminiNanoState
import app.lumen.epubreader.translation.GeminiNanoTranslator
import app.lumen.epubreader.translation.QuickTranslationOptionsDialog
import app.lumen.epubreader.translation.SourceLanguage
import app.lumen.epubreader.translation.TranslatePillButton
import app.lumen.epubreader.translation.TranslationDisplayMode
import app.lumen.epubreader.translation.TranslationEngineSetupDialog
import app.lumen.epubreader.translation.TranslationManager
import app.lumen.epubreader.translation.TranslationModelStatus
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(
    state: AppUiState,
    playbackState: PlaybackUiState,
    viewModel: ReaderViewModel,
) {
    val details = state.activeBook ?: return
    val chapter = state.currentChapter ?: return
    val settings = state.settings
    val pageTurnMode = state.activePageTurnMode
    val glass = LocalGlassPalette.current
    val scope = rememberCoroutineScope()
    val hostView = LocalView.current
    val context = LocalContext.current

    val translationPrefs by TranslationManager.prefs.collectAsState()
    val translationModelStatus by TranslationManager.modelStatus.collectAsState()
    val nanoState by GeminiNanoTranslator.state.collectAsState()

    val engineTag = translationPrefs.engineCacheTag()
    val bookWantsTranslation = translationPrefs.isEnabledForBook(details.book.id)
    val engineReadyNow = TranslationManager.isActiveEngineReadyNow(
        prefs = translationPrefs,
        mlKitStatus = translationModelStatus,
        nanoState = nanoState,
    )
    val translationActive = bookWantsTranslation && engineReadyNow
    val isEngineBusy = translationModelStatus is TranslationModelStatus.Downloading ||
        nanoState is GeminiNanoState.Downloading
    // Solo resaltar bloque/mostrar original de TTS cuando la reproducción está realmente activa o abierta
    val isPlaybackHighlighting = playbackState.isPlaying || state.showPlaybackMiniBar

    var showTranslateSetupDialog by remember { mutableStateOf(false) }
    var setupDialogSource by remember { mutableStateOf(translationPrefs.sourceLanguage) }
    var showQuickTranslateOptions by remember { mutableStateOf(false) }

    // Mapa ligero O(N) con los últimos 2 párrafos previos de cada bloque para contexto de traducción
    val contextByBlockIndex = remember(chapter) {
        val map = HashMap<Int, List<String>>(chapter.blocks.size)
        val recent = ArrayDeque<String>(3)
        for (blk in chapter.blocks) {
            val isText = blk.kind is BlockKind.Heading ||
                blk.kind is BlockKind.Blockquote ||
                blk.kind is BlockKind.ListItem ||
                blk.kind is BlockKind.Paragraph
            if (isText && blk.plainText.isNotBlank()) {
                if (recent.isNotEmpty()) {
                    map[blk.index] = recent.toList()
                }
                if (recent.size >= 2) recent.removeFirst()
                recent.addLast(blk.plainText.trim())
            }
        }
        map
    }

    val translatedChapterTitle by produceState(
        initialValue = if (translationActive) {
            TranslationManager.getCachedTranslation(chapter.title, translationPrefs.sourceLanguage, engineTag) ?: chapter.title
        } else chapter.title,
        key1 = translationActive,
        key2 = "${translationPrefs.sourceLanguage.mlKitCode}::$engineTag",
        key3 = chapter.title,
    ) {
        value = if (!translationActive) chapter.title
        else TranslationManager.translate(chapter.title, translationPrefs.sourceLanguage, emptyList())
    }

    LaunchedEffect(details.book.id, translationPrefs.sourceLanguage, translationPrefs.engineMode) {
        TranslationManager.ensureInitialized(context)
        if (translationModelStatus is TranslationModelStatus.Unknown) {
            TranslationManager.refreshModelStatus(translationPrefs.sourceLanguage)
        }
        if (nanoState is GeminiNanoState.Unknown) {
            GeminiNanoTranslator.checkAvailability()
        }
    }

    // Redundant Compose-level wake lock complementing MainActivity FLAG_KEEP_SCREEN_ON.
    DisposableEffect(hostView, settings.keepScreenOn) {
        val prev = hostView.keepScreenOn
        hostView.keepScreenOn = settings.keepScreenOn
        onDispose {
            hostView.keepScreenOn = prev
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availWidthDp = maxWidth.value.coerceAtMost(settings.maxContentWidthDp)
        val innerWidthDp = (availWidthDp - settings.marginHorizontalDp * 2f).coerceAtLeast(180f)
        val innerHeightDp = (maxHeight.value - settings.marginVerticalDp * 2f - 108f).coerceAtLeast(220f)
        val translationHeightMultiplier = when {
            translationActive && translationPrefs.displayMode == TranslationDisplayMode.BILINGUAL -> 1.75f
            translationActive -> 1.12f
            else -> 1.0f
        }

        val pages = remember(
            chapter,
            settings.fontSizeSp,
            settings.lineSpacing,
            settings.paragraphSpacingDp,
            innerWidthDp.roundToInt() / 16,
            innerHeightDp.roundToInt() / 24,
            translationHeightMultiplier,
        ) {
            paginateChapterBlocks(
                blocks = chapter.blocks,
                settings = settings,
                innerWidthDp = innerWidthDp,
                innerHeightDp = innerHeightDp,
                heightMultiplier = translationHeightMultiplier,
            )
        }

        val pageCount = max(1, pages.size)
        val verticalPagerState = rememberPagerState(initialPage = 0) { pageCount }
        val horizontalPagerState = rememberPagerState(initialPage = 0) { pageCount }
        val scrollListState = rememberLazyListState()

        var lastHandledSignal by remember { mutableIntStateOf(state.pageTurnSignal) }

        // Handle explicit jump targets (bookmarks, search results, saved reading position).
        LaunchedEffect(state.jumpToBlockIndex, chapter.chapterIndex, pages.size, pageTurnMode) {
            val targetBlock = state.jumpToBlockIndex ?: return@LaunchedEffect
            val targetPage = pages.indexOfFirst { page -> page.any { it.index >= targetBlock } }
                .takeIf { it >= 0 } ?: 0
            when (pageTurnMode) {
                PageTurnMode.VERTICAL_PAGED -> verticalPagerState.scrollToPage(targetPage)
                PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> horizontalPagerState.scrollToPage(targetPage)
                PageTurnMode.VERTICAL_SCROLL -> {
                    val idx = chapter.blocks.indexOfFirst { it.index >= targetBlock }.takeIf { it >= 0 } ?: 0
                    scrollListState.scrollToItem(idx)
                }
            }
            viewModel.clearJumpTarget()
        }

        // Auto-turn pages / auto-scroll to keep the active spoken sentence visible during playback.
        LaunchedEffect(playbackState.activeBlockIndex, playbackState.isPlaying, settings.playbackAutoScroll) {
            if (!settings.playbackAutoScroll || !playbackState.isPlaying) return@LaunchedEffect
            val activeBlock = playbackState.activeBlockIndex
            if (activeBlock < 0 || playbackState.chapterIndex != chapter.chapterIndex) return@LaunchedEffect
            val targetPage = pages.indexOfFirst { page -> page.any { it.index == activeBlock } }
                .takeIf { it >= 0 } ?: return@LaunchedEffect
            when (pageTurnMode) {
                PageTurnMode.VERTICAL_PAGED -> {
                    if (verticalPagerState.currentPage != targetPage) {
                        verticalPagerState.animateScrollToPage(targetPage, animationSpec = LumenMotion.pageTurnSpec)
                    }
                }
                PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> {
                    if (horizontalPagerState.currentPage != targetPage) {
                        horizontalPagerState.animateScrollToPage(targetPage, animationSpec = LumenMotion.pageTurnSpec)
                    }
                }
                PageTurnMode.VERTICAL_SCROLL -> {
                    val listIdx = chapter.blocks.indexOfFirst { it.index == activeBlock }
                    if (listIdx >= 0) {
                        scrollListState.animateScrollToItem(listIdx)
                    }
                }
            }
        }

        // Handle hardware volume key page turning.
        LaunchedEffect(state.pageTurnSignal) {
            if (state.pageTurnSignal == lastHandledSignal) return@LaunchedEffect
            val forward = state.pageTurnSignal > lastHandledSignal
            lastHandledSignal = state.pageTurnSignal
            when (pageTurnMode) {
                PageTurnMode.VERTICAL_PAGED -> {
                    val cur = verticalPagerState.currentPage
                    if (forward && cur + 1 < pageCount) {
                        verticalPagerState.animateScrollToPage(cur + 1, animationSpec = LumenMotion.pageTurnSpec)
                    } else if (forward && chapter.chapterIndex + 1 < details.spine.size) {
                        viewModel.loadChapter(chapter.chapterIndex + 1, targetBlockIndex = 0)
                    } else if (!forward && cur > 0) {
                        verticalPagerState.animateScrollToPage(cur - 1, animationSpec = LumenMotion.pageTurnSpec)
                    } else if (!forward && chapter.chapterIndex > 0) {
                        viewModel.loadChapter(chapter.chapterIndex - 1, targetBlockIndex = 0)
                    }
                }
                PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> {
                    val cur = horizontalPagerState.currentPage
                    if (forward && cur + 1 < pageCount) {
                        horizontalPagerState.animateScrollToPage(cur + 1, animationSpec = LumenMotion.pageTurnSpec)
                    } else if (forward && chapter.chapterIndex + 1 < details.spine.size) {
                        viewModel.loadChapter(chapter.chapterIndex + 1, targetBlockIndex = 0)
                    } else if (!forward && cur > 0) {
                        horizontalPagerState.animateScrollToPage(cur - 1, animationSpec = LumenMotion.pageTurnSpec)
                    } else if (!forward && chapter.chapterIndex > 0) {
                        viewModel.loadChapter(chapter.chapterIndex - 1, targetBlockIndex = 0)
                    }
                }
                PageTurnMode.VERTICAL_SCROLL -> {
                    val cur = scrollListState.firstVisibleItemIndex
                    val target = if (forward) (cur + 2).coerceAtMost(chapter.blocks.lastIndex.coerceAtLeast(0))
                    else (cur - 2).coerceAtLeast(0)
                    scrollListState.animateScrollToItem(target)
                }
            }
        }

        val currentPageIdx = when (pageTurnMode) {
            PageTurnMode.VERTICAL_PAGED -> verticalPagerState.currentPage
            PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> horizontalPagerState.currentPage
            PageTurnMode.VERTICAL_SCROLL -> {
                val totalItems = chapter.blocks.size.coerceAtLeast(1)
                val first = scrollListState.firstVisibleItemIndex
                ((first.toFloat() / totalItems) * pageCount).roundToInt().coerceIn(0, pageCount - 1)
            }
        }
        val overallPct = (((chapter.chapterIndex + (currentPageIdx + 1).toFloat() / pageCount) /
            details.spine.size.coerceAtLeast(1)) * 100f).roundToInt().coerceIn(0, 100)

        // Persist reading progress smoothly as user reads.
        LaunchedEffect(chapter.chapterIndex, currentPageIdx, scrollListState.firstVisibleItemIndex) {
            val frac = (currentPageIdx + 1).toFloat() / pageCount.toFloat()
            val blockIdx = when (pageTurnMode) {
                PageTurnMode.VERTICAL_SCROLL -> chapter.blocks.getOrNull(scrollListState.firstVisibleItemIndex)?.index ?: 0
                else -> pages.getOrNull(currentPageIdx)?.firstOrNull()?.index ?: 0
            }
            viewModel.scheduleSaveProgress(
                chapterIndex = chapter.chapterIndex,
                blockIndex = blockIdx,
                segmentIndex = playbackState.cueIndex,
                pageIndex = currentPageIdx,
                scrollFraction = frac.coerceIn(0f, 1f),
            )
        }

        // Ventana y precarga contextual según el límite configurable de párrafos traducidos (predeterminado: 10)
        val paragraphLimit = translationPrefs.translatedParagraphLimit
        val prefetchAnchorIdx = when (pageTurnMode) {
            PageTurnMode.VERTICAL_SCROLL -> {
                val headerOffset = if (settings.showChapterHeader) 1 else 0
                (scrollListState.firstVisibleItemIndex - headerOffset).coerceAtLeast(0)
            }
            else -> {
                val firstBlk = pages.getOrNull(currentPageIdx)?.firstOrNull()?.index
                if (firstBlk != null) chapter.blocks.indexOfFirst { it.index >= firstBlk }.coerceAtLeast(0) else 0
            }
        }
        val allowedTranslationBlockIndices: Set<Int>? = remember(chapter, prefetchAnchorIdx, paragraphLimit, translationActive) {
            if (!translationActive || paragraphLimit <= 0) {
                null
            } else {
                val allowed = HashSet<Int>(paragraphLimit * 2)
                var accumulated = 0
                for (i in prefetchAnchorIdx until chapter.blocks.size) {
                    val blk = chapter.blocks[i]
                    val isText = blk.kind is BlockKind.Heading ||
                        blk.kind is BlockKind.Blockquote ||
                        blk.kind is BlockKind.ListItem ||
                        blk.kind is BlockKind.Paragraph
                    if (!isText || blk.plainText.isBlank()) continue
                    val weight = TranslationManager.countTextParagraphLines(blk.plainText)
                    if (allowed.isNotEmpty() && accumulated + weight > paragraphLimit) break
                    allowed.add(blk.index)
                    accumulated += weight
                    if (accumulated >= paragraphLimit) break
                }
                allowed
            }
        }
        LaunchedEffect(
            chapter.chapterIndex,
            prefetchAnchorIdx,
            paragraphLimit,
            translationActive,
            translationPrefs.sourceLanguage,
            engineTag,
        ) {
            if (!translationActive) return@LaunchedEffect
            val maxBlocksToScan = if (paragraphLimit > 0) paragraphLimit.coerceAtLeast(1) else 24
            val upcoming = buildList {
                if (chapter.title.isNotBlank()) add(chapter.title to emptyList<String>())
                var count = 0
                for (i in prefetchAnchorIdx until chapter.blocks.size) {
                    val blk = chapter.blocks[i]
                    if (blk.kind !is BlockKind.Image && blk.kind !is BlockKind.Rule && blk.plainText.isNotBlank()) {
                        val weight = TranslationManager.countTextParagraphLines(blk.plainText)
                        if (count > 0 && count + weight > maxBlocksToScan) break
                        add(blk.plainText to contextByBlockIndex[blk.index].orEmpty())
                        count += weight
                        if (count >= maxBlocksToScan) break
                    }
                }
            }
            TranslationManager.prefetchParagraphsWithContext(
                items = upcoming,
                source = translationPrefs.sourceLanguage,
            )
        }

        val handleTapZone: (Float, Float, Float, Float) -> Unit = { x, y, w, h ->
            if (!settings.tapZonesEnabled || pageTurnMode == PageTurnMode.VERTICAL_SCROLL) {
                viewModel.toggleChrome()
            } else {
                val isVertical = pageTurnMode == PageTurnMode.VERTICAL_PAGED
                val ratio = if (isVertical) y / h.coerceAtLeast(1f) else x / w.coerceAtLeast(1f)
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
                        val pager = if (pageTurnMode == PageTurnMode.VERTICAL_PAGED) {
                            verticalPagerState
                        } else horizontalPagerState
                        if (forward) {
                            if (pager.currentPage + 1 < pageCount) {
                                pager.animateScrollToPage(pager.currentPage + 1, animationSpec = LumenMotion.pageTurnSpec)
                            } else if (chapter.chapterIndex + 1 < details.spine.size) {
                                viewModel.loadChapter(chapter.chapterIndex + 1, targetBlockIndex = 0)
                            }
                        } else {
                            if (pager.currentPage > 0) {
                                pager.animateScrollToPage(pager.currentPage - 1, animationSpec = LumenMotion.pageTurnSpec)
                            } else if (chapter.chapterIndex > 0) {
                                viewModel.loadChapter(chapter.chapterIndex - 1, targetBlockIndex = 0)
                            }
                        }
                    }
                }
            }
        }

        // Main reading surface with configurable tap zones (center tap toggles menus in every mode)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(settings.tapZonesEnabled, settings.invertTapZones, pageTurnMode, pageCount, chapter.chapterIndex) {
                    detectTapGestures { offset ->
                        handleTapZone(offset.x, offset.y, size.width.toFloat(), size.height.toFloat())
                    }
                },
        ) {
            when (pageTurnMode) {
                PageTurnMode.VERTICAL_PAGED -> {
                    VerticalPager(
                        state = verticalPagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIndex ->
                        PagedChapterSurface(
                            blocks = pages.getOrElse(pageIndex) { emptyList() },
                            chapter = chapter,
                            displayChapterTitle = translatedChapterTitle,
                            pageIndex = pageIndex,
                            pageCount = pageCount,
                            settings = settings,
                            playbackState = playbackState,
                            isPlaybackHighlighting = isPlaybackHighlighting,
                            translateEnabled = translationActive,
                            allowedTranslationBlockIndices = allowedTranslationBlockIndices,
                            sourceLanguage = translationPrefs.sourceLanguage,
                            translationDisplayMode = translationPrefs.displayMode,
                            engineTag = engineTag,
                            contextByBlockIndex = contextByBlockIndex,
                            onLoadImage = { viewModel.loadResourceBytes(it) },
                            onTapBlock = { viewModel.toggleChrome() },
                            onLongPressBlock = { blockIdx ->
                                viewModel.playback.playFromBlock(blockIdx)
                                viewModel.setShowPlaybackSheet(false)
                            },
                        )
                    }
                }

                PageTurnMode.HORIZONTAL_PAGED, PageTurnMode.HORIZONTAL_RTL -> {
                    HorizontalPager(
                        state = horizontalPagerState,
                        reverseLayout = pageTurnMode == PageTurnMode.HORIZONTAL_PAGED,
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIndex ->
                        PagedChapterSurface(
                            blocks = pages.getOrElse(pageIndex) { emptyList() },
                            chapter = chapter,
                            displayChapterTitle = translatedChapterTitle,
                            pageIndex = pageIndex,
                            pageCount = pageCount,
                            settings = settings,
                            playbackState = playbackState,
                            isPlaybackHighlighting = isPlaybackHighlighting,
                            translateEnabled = translationActive,
                            allowedTranslationBlockIndices = allowedTranslationBlockIndices,
                            sourceLanguage = translationPrefs.sourceLanguage,
                            translationDisplayMode = translationPrefs.displayMode,
                            engineTag = engineTag,
                            contextByBlockIndex = contextByBlockIndex,
                            onLoadImage = { viewModel.loadResourceBytes(it) },
                            onTapBlock = { viewModel.toggleChrome() },
                            onLongPressBlock = { blockIdx ->
                                viewModel.playback.playFromBlock(blockIdx)
                            },
                        )
                    }
                }

                PageTurnMode.VERTICAL_SCROLL -> {
                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(top = if (settings.showProgressHud) 34.dp else 0.dp),
                    ) {
                        LazyColumn(
                            state = scrollListState,
                            contentPadding = PaddingValues(
                                start = settings.marginHorizontalDp.dp,
                                end = settings.marginHorizontalDp.dp,
                                top = (settings.marginVerticalDp + 16f).dp,
                                bottom = (settings.marginVerticalDp + 96f).dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = settings.maxContentWidthDp.dp)
                                .fillMaxWidth(),
                        ) {
                            if (settings.showChapterHeader) {
                                item(key = "chapter_header") {
                                    Text(
                                        text = translatedChapterTitle.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.readerSecondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                }
                            }
                            items(chapter.blocks, key = { it.index }) { block ->
                                ReaderBlockItem(
                                    block = block,
                                    settings = settings,
                                    isActivePlaybackBlock = isPlaybackHighlighting &&
                                        playbackState.activeBlockIndex == block.index &&
                                        playbackState.chapterIndex == chapter.chapterIndex,
                                    highlightStart = playbackState.activeCharStart,
                                    highlightEnd = playbackState.activeCharEnd,
                                    translateEnabled = translationActive,
                                    allowLiveTranslation = allowedTranslationBlockIndices == null ||
                                        block.index in allowedTranslationBlockIndices,
                                    sourceLanguage = translationPrefs.sourceLanguage,
                                    translationDisplayMode = translationPrefs.displayMode,
                                    engineTag = engineTag,
                                    contextParagraphs = contextByBlockIndex[block.index].orEmpty(),
                                    onLoadImage = { viewModel.loadResourceBytes(it) },
                                    onTap = { viewModel.toggleChrome() },
                                    onLongPress = { viewModel.playback.playFromBlock(block.index) },
                                )
                            }
                            item(key = "chapter_footer_nav") {
                                ChapterAdvanceFooter(
                                    chapterIndex = chapter.chapterIndex,
                                    chapterCount = details.spine.size,
                                    onPrevChapter = { viewModel.loadChapter(chapter.chapterIndex - 1, 0) },
                                    onNextChapter = { viewModel.loadChapter(chapter.chapterIndex + 1, 0) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Minimal ambient reading HUD anchored at the TOP when chrome is tucked away
        AnimatedVisibility(
            visible = !state.showChrome && settings.showProgressHud,
            enter = LumenMotion.ambientHudEnter,
            exit = LumenMotion.ambientHudExit,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(glass.menuSurface.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (translationActive) "NL · ${translationPrefs.engineMode.shortBadge} · $translatedChapterTitle" else "NL · $translatedChapterTitle",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.menuText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Text(
                    text = "Cap. ${chapter.chapterIndex + 1}/${details.spine.size} · p. ${currentPageIdx + 1}/$pageCount · $overallPct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.menuText,
                )
            }
        }

        // Floating translucent Material Design 3 Top Bar (displays full reading info at the top)
        AnimatedVisibility(
            visible = state.showChrome,
            enter = LumenMotion.topBarEnter,
            exit = LumenMotion.topBarExit,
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
                            text = translatedChapterTitle.ifBlank { details.book.title },
                            style = MaterialTheme.typography.titleSmall,
                            color = glass.menuText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Cap. ${chapter.chapterIndex + 1}/${details.spine.size} · Pág. ${currentPageIdx + 1}/$pageCount · $overallPct% · ~${chapter.estimatedReadMinutes} min",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.menuSecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { viewModel.toggleFavorite(details.book.id) }) {
                        Icon(
                            imageVector = if (details.book.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (details.book.isFavorite) "Quitar de favoritos" else "Marcar como favorito",
                            tint = if (details.book.isFavorite) Color(0xFFFF6B6B) else glass.menuText,
                        )
                    }
                    IconButton(onClick = { viewModel.startOrTogglePlayback() }) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) {
                                Icons.Rounded.Pause
                            } else if (chapter.hasMediaOverlays) {
                                Icons.Rounded.Headphones
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = "Alternar reproducción de EPUB",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = { viewModel.addBookmarkForCurrentChapter() }) {
                        Icon(
                            Icons.Rounded.BookmarkAdd,
                            contentDescription = "Guardar marcador",
                            tint = glass.menuText,
                        )
                    }
                    IconButton(onClick = { viewModel.setShowTocSheet(true) }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.FormatListBulleted,
                            contentDescription = "Índice y búsqueda",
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

        // Bottom dock: Reading HUD + floating Playback mini-bar that glides smoothly downward
        // into the bottom slot whenever tapping the center of the screen hides the other menus.
        val bottomDockPad = if (glass.menuCompactMode) 6.dp else 10.dp
        val density = LocalDensity.current
        var bottomHudHeightPx by remember { mutableIntStateOf(0) }
        val bottomHudHeightDp = if (bottomHudHeightPx > 0) {
            with(density) { bottomHudHeightPx.toDp() }
        } else {
            if (glass.menuCompactMode) 52.dp else 60.dp
        }
        val playbackLiftDp by animateDpAsState(
            targetValue = if (state.showChrome) bottomHudHeightDp + 8.dp else 0.dp,
            animationSpec = if (state.showChrome) {
                LumenMotion.fluidSpec(durationMillis = 400)
            } else {
                LumenMotion.fluidSpec(durationMillis = 460)
            },
            label = "playback_mini_bar_descent",
        )

        AnimatedVisibility(
            visible = state.showChrome,
            enter = LumenMotion.bottomBarEnter,
            exit = LumenMotion.bottomBarExit,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = bottomDockPad),
        ) {
            GlassSurface(
                shape = RoundedCornerShape(glass.menuCornerRadius),
                strong = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (size.height > 0) bottomHudHeightPx = size.height
                    },
            ) {
                val chapterProgress = if (details.spine.isNotEmpty()) {
                    (chapter.chapterIndex + (currentPageIdx + 1).toFloat() / pageCount) /
                        details.spine.size.toFloat()
                } else 0f

                Column(
                    modifier = Modifier.padding(
                        horizontal = 12.dp,
                        vertical = if (glass.menuCompactMode) 4.dp else 8.dp,
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TranslatePillButton(
                            active = translationActive,
                            isDownloading = isEngineBusy,
                            badgeText = translationPrefs.engineMode.shortBadge,
                            onClick = {
                                if (bookWantsTranslation) {
                                    TranslationManager.setBookTranslationEnabled(context, details.book.id, false)
                                } else {
                                    scope.launch {
                                        if (TranslationManager.checkActiveEngineReady(context)) {
                                            TranslationManager.setBookTranslationEnabled(context, details.book.id, true)
                                        } else {
                                            setupDialogSource = translationPrefs.sourceLanguage
                                            showTranslateSetupDialog = true
                                        }
                                    }
                                }
                            },
                            onLongClick = { showQuickTranslateOptions = true },
                            modifier = Modifier.padding(end = 4.dp),
                        )

                        IconButton(
                            enabled = chapter.chapterIndex > 0,
                            onClick = { viewModel.loadChapter(chapter.chapterIndex - 1, 0) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = "Capítulo anterior",
                                tint = if (chapter.chapterIndex > 0) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.4f),
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = details.book.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = glass.menuText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { chapterProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth(0.9f)
                                    .height(4.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = glass.menuBorder.copy(alpha = 0.5f),
                            )
                        }

                        IconButton(
                            enabled = chapter.chapterIndex + 1 < details.spine.size,
                            onClick = { viewModel.loadChapter(chapter.chapterIndex + 1, 0) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Siguiente capítulo",
                                tint = if (chapter.chapterIndex + 1 < details.spine.size) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.4f),
                            )
                        }

                        GlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            onClick = { viewModel.cyclePageTurnMode() },
                            modifier = Modifier.padding(start = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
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

        AnimatedVisibility(
            visible = state.showPlaybackMiniBar || playbackState.isPlaying,
            enter = LumenMotion.bottomBarEnter,
            exit = LumenMotion.bottomBarExit,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = bottomDockPad)
                .offset { IntOffset(0, -playbackLiftDp.roundToPx()) },
        ) {
            PlaybackMiniBar(
                playback = playbackState,
                onTogglePlay = { viewModel.startOrTogglePlayback() },
                onPrevious = { viewModel.playback.previousCue() },
                onNext = { viewModel.playback.nextCue() },
                onExpand = { viewModel.setShowPlaybackSheet(true) },
                onClose = { viewModel.stopAndHidePlayback() },
            )
        }
    }

    if (showTranslateSetupDialog) {
        TranslationEngineSetupDialog(
            sourceLanguage = setupDialogSource,
            onEngineReady = {
                showTranslateSetupDialog = false
                TranslationManager.setBookTranslationEnabled(context, details.book.id, true)
            },
            onDismiss = { showTranslateSetupDialog = false },
        )
    }

    if (showQuickTranslateOptions) {
        QuickTranslationOptionsDialog(
            bookId = details.book.id,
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
            currentChapterIndex = chapter.chapterIndex,
            searchResults = state.searchResults,
            isSearching = state.isSearching,
            onSelectChapter = { chIdx, blockIdx -> viewModel.loadChapter(chIdx, blockIdx) },
            onAddBookmark = { note -> viewModel.addBookmarkForCurrentChapter(note) },
            onDeleteBookmark = { bmId -> viewModel.deleteBookmark(bmId) },
            onToggleFavorite = { viewModel.toggleFavorite(details.book.id) },
            onClassifyBook = { viewModel.openAssignCategoriesForBook(details.book) },
            onSearch = { q -> viewModel.searchCurrentBook(q) },
            onDismiss = { viewModel.setShowTocSheet(false) },
        )
    }

    if (state.showPlaybackSheet) {
        PlaybackControlSheet(
            playback = playbackState,
            settings = settings,
            onTogglePlay = { viewModel.startOrTogglePlayback() },
            onPreviousCue = { viewModel.playback.previousCue() },
            onNextCue = { viewModel.playback.nextCue() },
            onSeekCue = { viewModel.playback.jumpToCue(it) },
            onPrevChapter = {
                if (chapter.chapterIndex > 0) {
                    viewModel.loadChapter(chapter.chapterIndex - 1, 0, autoPlayPlayback = playbackState.isPlaying)
                }
            },
            onNextChapter = {
                if (chapter.chapterIndex + 1 < details.spine.size) {
                    viewModel.loadChapter(chapter.chapterIndex + 1, 0, autoPlayPlayback = playbackState.isPlaying)
                }
            },
            onUpdateSettings = { viewModel.updateSettings(it) },
            onTogglePreferMediaOverlay = { viewModel.togglePreferMediaOverlay(it) },
            onSetSleepTimer = { viewModel.playback.setSleepTimer(it) },
            onSelectVoice = { viewModel.playback.updateVoice(it) },
            onDismiss = { viewModel.setShowPlaybackSheet(false) },
        )
    }
}

@Composable
private fun PagedChapterSurface(
    blocks: List<ContentBlock>,
    chapter: ChapterContent,
    displayChapterTitle: String,
    pageIndex: Int,
    pageCount: Int,
    settings: ReaderSettings,
    playbackState: PlaybackUiState,
    isPlaybackHighlighting: Boolean,
    translateEnabled: Boolean = false,
    allowedTranslationBlockIndices: Set<Int>? = null,
    sourceLanguage: SourceLanguage = SourceLanguage.ENGLISH,
    translationDisplayMode: TranslationDisplayMode = TranslationDisplayMode.TRANSLATION_ONLY,
    engineTag: String = "mlkit2",
    contextByBlockIndex: Map<Int, List<String>> = emptyMap(),
    onLoadImage: (String) -> ByteArray?,
    onTapBlock: () -> Unit,
    onLongPressBlock: (Int) -> Unit,
) {
    val glass = LocalGlassPalette.current
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = if (settings.showProgressHud) 34.dp else 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = settings.maxContentWidthDp.dp)
                .padding(
                    start = settings.marginHorizontalDp.dp,
                    end = settings.marginHorizontalDp.dp,
                    top = (settings.marginVerticalDp + 10f).dp,
                    bottom = settings.marginVerticalDp.dp,
                )
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
        ) {
            if (settings.showChapterHeader) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = displayChapterTitle.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.readerSecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${pageIndex + 1} / $pageCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.readerSecondaryText,
                    )
                }
                Spacer(Modifier.height(4.dp))
            }

            blocks.forEach { block ->
                ReaderBlockItem(
                    block = block,
                    settings = settings,
                    isActivePlaybackBlock = isPlaybackHighlighting &&
                        playbackState.activeBlockIndex == block.index &&
                        playbackState.chapterIndex == chapter.chapterIndex,
                    highlightStart = playbackState.activeCharStart,
                    highlightEnd = playbackState.activeCharEnd,
                    translateEnabled = translateEnabled,
                    allowLiveTranslation = allowedTranslationBlockIndices == null ||
                        block.index in allowedTranslationBlockIndices,
                    sourceLanguage = sourceLanguage,
                    translationDisplayMode = translationDisplayMode,
                    engineTag = engineTag,
                    contextParagraphs = contextByBlockIndex[block.index].orEmpty(),
                    onLoadImage = onLoadImage,
                    onTap = onTapBlock,
                    onLongPress = { onLongPressBlock(block.index) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderBlockItem(
    block: ContentBlock,
    settings: ReaderSettings,
    isActivePlaybackBlock: Boolean,
    highlightStart: Int,
    highlightEnd: Int,
    translateEnabled: Boolean = false,
    allowLiveTranslation: Boolean = true,
    sourceLanguage: SourceLanguage = SourceLanguage.ENGLISH,
    translationDisplayMode: TranslationDisplayMode = TranslationDisplayMode.TRANSLATION_ONLY,
    engineTag: String = "mlkit2",
    contextParagraphs: List<String> = emptyList(),
    onLoadImage: (String) -> ByteArray?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val baseFontFamily = when (settings.fontFamily) {
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
        ReaderFontFamily.HUMANIST -> FontFamily.SansSerif
        ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val textAlign = when (settings.textAlign) {
        TextAlignMode.JUSTIFY -> TextAlign.Justify
        TextAlignMode.START -> TextAlign.Start
        TextAlignMode.CENTER -> TextAlign.Center
    }

    val isTranslatableKind = block.kind is BlockKind.Heading ||
        block.kind is BlockKind.Blockquote ||
        block.kind is BlockKind.ListItem ||
        block.kind is BlockKind.Paragraph

    val cachedImmediate = if (translateEnabled && isTranslatableKind) {
        TranslationManager.getCachedTranslation(block.plainText, sourceLanguage, engineTag)
    } else null

    val shouldTranslateNow = translateEnabled && isTranslatableKind && (cachedImmediate != null || allowLiveTranslation)

    val translatedText: String? by produceState(
        initialValue = cachedImmediate,
        key1 = shouldTranslateNow,
        key2 = "${block.index}::${sourceLanguage.mlKitCode}::$engineTag",
        key3 = block.plainText,
    ) {
        value = if (!shouldTranslateNow) {
            if (translateEnabled && isTranslatableKind) {
                TranslationManager.getCachedTranslation(block.plainText, sourceLanguage, engineTag)
            } else {
                null
            }
        } else {
            TranslationManager.getCachedTranslation(block.plainText, sourceLanguage, engineTag)
                ?: TranslationManager.translate(
                    text = block.plainText,
                    source = sourceLanguage,
                    contextParagraphs = contextParagraphs,
                )
        }
    }

    val isTranslatingNow = shouldTranslateNow && translatedText == null
    val hasDistinctTranslation = translateEnabled &&
        isTranslatableKind &&
        translatedText != null &&
        translatedText != block.plainText

    val originalStyled = remember(block, isActivePlaybackBlock, highlightStart, highlightEnd, glass.playbackHighlightBg) {
        buildStyledBlockText(block, isActivePlaybackBlock, highlightStart, highlightEnd, glass.playbackHighlightBg)
    }
    val primaryDisplayText: AnnotatedString = remember(block, hasDistinctTranslation, translatedText, originalStyled) {
        if (hasDistinctTranslation) {
            buildTranslatedBlockText(block, translatedText!!)
        } else {
            originalStyled
        }
    }
    // En modo bilingüe (o cuando TTS está reproduciendo activamente este bloque), mostramos también el original debajo.
    val showSecondaryOriginal = hasDistinctTranslation &&
        (translationDisplayMode == TranslationDisplayMode.BILINGUAL || isActivePlaybackBlock)

    val containerModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .combinedClickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null,
            onClick = onTap,
            onLongClick = onLongPress,
        )

    when (val kind = block.kind) {
        is BlockKind.Rule -> {
            HorizontalDivider(
                color = glass.glassBorder,
                thickness = 1.dp,
                modifier = Modifier.padding(vertical = 12.dp, horizontal = 32.dp),
            )
        }

        is BlockKind.Image -> {
            val bitmap: ImageBitmap? by produceState<ImageBitmap?>(initialValue = null, key1 = kind.src) {
                value = withContext(Dispatchers.IO) {
                    val bytes = onLoadImage(kind.src) ?: return@withContext null
                    WebRepositoryClient.decodeFullQualityPageBitmap(bytes)?.asImageBitmap()
                }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = kind.alt,
                    contentScale = ContentScale.FillWidth,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .padding(vertical = 6.dp),
                )
            } else if (kind.alt.isNotBlank()) {
                Text(
                    text = "[Imagen: ${kind.alt}]",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.readerSecondaryText,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }

        is BlockKind.Heading -> {
            val scale = when (kind.level) {
                1 -> 1.52f
                2 -> 1.28f
                3 -> 1.12f
                else -> 1.04f
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = containerModifier
                    .alpha(if (isTranslatingNow) 0.72f else 1f)
                    .padding(top = 10.dp, bottom = 4.dp),
            ) {
                Text(
                    text = primaryDisplayText,
                    fontFamily = baseFontFamily,
                    fontSize = (settings.fontSizeSp * scale).sp,
                    lineHeight = (settings.fontSizeSp * scale * 1.28f).sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (settings.letterSpacingEm * settings.fontSizeSp).sp,
                    textAlign = if (settings.textAlign == TextAlignMode.CENTER) TextAlign.Center else TextAlign.Start,
                    color = glass.readerText,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showSecondaryOriginal) {
                    Text(
                        text = originalStyled,
                        fontFamily = baseFontFamily,
                        fontSize = (settings.fontSizeSp * scale * 0.74f).sp,
                        lineHeight = (settings.fontSizeSp * scale * 0.96f).sp,
                        textAlign = if (settings.textAlign == TextAlignMode.CENTER) TextAlign.Center else TextAlign.Start,
                        color = glass.readerSecondaryText.copy(alpha = 0.82f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        is BlockKind.Blockquote -> {
            Row(
                modifier = containerModifier
                    .alpha(if (isTranslatingNow) 0.72f else 1f)
                    .background(glass.glassSurface.copy(alpha = 0.40f))
                    .border(0.6.dp, glass.glassBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(width = 3.dp, height = 28.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0B4674)),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = primaryDisplayText,
                        fontFamily = baseFontFamily,
                        fontSize = (settings.fontSizeSp * 0.96f).sp,
                        lineHeight = (settings.fontSizeSp * settings.lineSpacing * 0.96f).sp,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = (settings.letterSpacingEm * settings.fontSizeSp).sp,
                        style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Paragraph),
                        color = glass.readerSecondaryText,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (showSecondaryOriginal) {
                        Text(
                            text = originalStyled,
                            fontFamily = baseFontFamily,
                            fontSize = (settings.fontSizeSp * 0.80f).sp,
                            lineHeight = (settings.fontSizeSp * settings.lineSpacing * 0.80f).sp,
                            fontStyle = FontStyle.Italic,
                            color = glass.readerSecondaryText.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        is BlockKind.ListItem -> {
            Row(
                modifier = containerModifier
                    .alpha(if (isTranslatingNow) 0.72f else 1f)
                    .padding(start = 6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = if (kind.ordered) "${kind.index}." else "•",
                    fontSize = settings.fontSizeSp.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = primaryDisplayText,
                        fontFamily = baseFontFamily,
                        fontSize = settings.fontSizeSp.sp,
                        lineHeight = (settings.fontSizeSp * settings.lineSpacing).sp,
                        fontWeight = FontWeight(settings.fontWeight.coerceIn(300, 700)),
                        letterSpacing = (settings.letterSpacingEm * settings.fontSizeSp).sp,
                        style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Paragraph),
                        color = glass.readerText,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (showSecondaryOriginal) {
                        Text(
                            text = originalStyled,
                            fontFamily = baseFontFamily,
                            fontSize = (settings.fontSizeSp * 0.82f).sp,
                            lineHeight = (settings.fontSizeSp * settings.lineSpacing * 0.84f).sp,
                            color = glass.readerSecondaryText.copy(alpha = 0.80f),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        is BlockKind.Preformatted -> {
            GlassSurface(shape = RoundedCornerShape(12.dp), modifier = containerModifier) {
                Text(
                    text = block.plainText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = (settings.fontSizeSp * 0.84f).sp,
                    lineHeight = (settings.fontSizeSp * 1.25f).sp,
                    color = glass.readerText,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
        }

        BlockKind.Paragraph -> {
            val indent = if (settings.textAlign != TextAlignMode.CENTER && settings.paragraphIndentDp > 0f) {
                TextIndent(firstLine = settings.paragraphIndentDp.sp)
            } else {
                TextIndent.None
            }
            val paragraphStyle = MaterialTheme.typography.bodyLarge.copy(
                textIndent = indent,
                lineBreak = LineBreak.Paragraph,
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = containerModifier.alpha(if (isTranslatingNow) 0.72f else 1f),
            ) {
                Text(
                    text = primaryDisplayText,
                    fontFamily = baseFontFamily,
                    fontSize = settings.fontSizeSp.sp,
                    lineHeight = (settings.fontSizeSp * settings.lineSpacing).sp,
                    fontWeight = FontWeight(settings.fontWeight.coerceIn(300, 700)),
                    letterSpacing = (settings.letterSpacingEm * settings.fontSizeSp).sp,
                    textAlign = textAlign,
                    style = paragraphStyle,
                    color = glass.readerText,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showSecondaryOriginal) {
                    Text(
                        text = originalStyled,
                        fontFamily = baseFontFamily,
                        fontSize = (settings.fontSizeSp * 0.82f).sp,
                        lineHeight = (settings.fontSizeSp * settings.lineSpacing * 0.84f).sp,
                        letterSpacing = (settings.letterSpacingEm * settings.fontSizeSp * 0.8f).sp,
                        textAlign = textAlign,
                        style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Paragraph),
                        color = glass.readerSecondaryText.copy(alpha = 0.80f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(glass.glassSurface.copy(alpha = 0.28f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

private class BlockLineStyleAcc {
    var nonWsCount: Int = 0
    var allBold: Boolean = true
    var allItalic: Boolean = true
    var allUnderline: Boolean = true
    var allCode: Boolean = true

    fun record(span: TextSpan) {
        nonWsCount++
        if (!span.bold) allBold = false
        if (!span.italic) allItalic = false
        if (!span.underline) allUnderline = false
        if (!span.code) allCode = false
    }

    fun toSpanStyle(): SpanStyle? {
        if (nonWsCount == 0) return null
        if (!allBold && !allItalic && !allUnderline && !allCode) return null
        return SpanStyle(
            fontWeight = if (allBold) FontWeight.Bold else null,
            fontStyle = if (allItalic) FontStyle.Italic else null,
            textDecoration = if (allUnderline) TextDecoration.Underline else null,
            fontFamily = if (allCode) FontFamily.Monospace else null,
        )
    }
}

/**
 * Reconstruye el texto traducido replicando exactamente la estructura del bloque original:
 * saltos de línea/espacios iniciales y finales de `block.spans`, líneas en blanco (`\n\n`)
 * y estilos de línea/bloque (cursiva, negrita, subrayado, monoespaciado).
 */
private fun buildTranslatedBlockText(
    block: ContentBlock,
    translatedCore: String,
): AnnotatedString = buildAnnotatedString {
    val cleanTranslated = translatedCore.replace("\r\n", "\n")
    if (block.spans.isEmpty()) {
        append(cleanTranslated)
        return@buildAnnotatedString
    }

    val rawOriginal = buildString {
        for (span in block.spans) append(span.text)
    }
    val leadingWs = rawOriginal.takeWhile { it.isWhitespace() }
    val trailingWs = if (leadingWs.length >= rawOriginal.length) {
        ""
    } else {
        rawOriginal.takeLastWhile { it.isWhitespace() }
    }

    val coreStart = leadingWs.length
    val coreEnd = (rawOriginal.length - trailingWs.length).coerceAtLeast(coreStart)
    val lineStyles = mutableListOf(BlockLineStyleAcc())
    val wholeStyle = BlockLineStyleAcc()
    var cursor = 0
    for (span in block.spans) {
        for (ch in span.text) {
            if (cursor in coreStart until coreEnd) {
                if (ch == '\n') {
                    lineStyles.add(BlockLineStyleAcc())
                } else if (!ch.isWhitespace()) {
                    lineStyles.last().record(span)
                    wholeStyle.record(span)
                }
            }
            cursor++
        }
    }

    append(leadingWs)
    val translatedLines = cleanTranslated.split('\n')
    val usePerLineStyles = translatedLines.size == lineStyles.size
    val fallbackStyle = wholeStyle.toSpanStyle()
    translatedLines.forEachIndexed { idx, line ->
        if (idx > 0) append('\n')
        val start = length
        append(line)
        val end = length
        val style = if (usePerLineStyles) lineStyles[idx].toSpanStyle() else fallbackStyle
        if (style != null && end > start) {
            addStyle(style, start, end)
        }
    }
    append(trailingWs)
}

private fun buildStyledBlockText(
    block: ContentBlock,
    isActivePlaybackBlock: Boolean,
    highlightStart: Int,
    highlightEnd: Int,
    highlightColor: Color,
): AnnotatedString = buildAnnotatedString {
    if (block.spans.isEmpty()) {
        append(block.plainText)
    } else {
        for (span in block.spans) {
            val start = length
            append(span.text)
            val end = length
            if (span.bold || span.italic || span.underline || span.code || span.superscript || span.subscript) {
                addStyle(
                    SpanStyle(
                        fontWeight = if (span.bold) FontWeight.Bold else null,
                        fontStyle = if (span.italic) FontStyle.Italic else null,
                        textDecoration = if (span.underline) TextDecoration.Underline else null,
                        fontFamily = if (span.code) FontFamily.Monospace else null,
                        baselineShift = when {
                            span.superscript -> BaselineShift.Superscript
                            span.subscript -> BaselineShift.Subscript
                            else -> null
                        },
                        fontSize = if (span.superscript || span.subscript) 12.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
                    ),
                    start,
                    end,
                )
            }
        }
    }

    if (isActivePlaybackBlock && length > 0) {
        val hs = highlightStart.coerceIn(0, length)
        val he = highlightEnd.coerceIn(hs, length)
        val spanEnd = if (he > hs) he else length
        val spanStart = if (he > hs) hs else 0
        addStyle(
            SpanStyle(background = highlightColor),
            spanStart,
            spanEnd,
        )
    }
}

@Composable
private fun ChapterAdvanceFooter(
    chapterIndex: Int,
    chapterCount: Int,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (chapterIndex > 0) {
            GlassSurface(shape = RoundedCornerShape(16.dp), onClick = onPrevChapter) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = null)
                    Text("Anterior", style = MaterialTheme.typography.labelLarge)
                }
            }
        } else Spacer(Modifier.size(1.dp))

        if (chapterIndex + 1 < chapterCount) {
            GlassSurface(shape = RoundedCornerShape(16.dp), onClick = onNextChapter) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text("Siguiente capítulo", style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                }
            }
        }
    }
}

/**
 * Estimates block heights using the active typography & margin settings to group
 * chapter blocks cleanly into screen-sized pages for VerticalPaged & HorizontalPaged modes.
 */
private fun paginateChapterBlocks(
    blocks: List<ContentBlock>,
    settings: ReaderSettings,
    innerWidthDp: Float,
    innerHeightDp: Float,
    heightMultiplier: Float = 1.0f,
): List<List<ContentBlock>> {
    if (blocks.isEmpty()) return listOf(emptyList())

    val charsPerLine = (innerWidthDp / (settings.fontSizeSp * 0.52f)).coerceAtLeast(18f)
    val lineHeightDp = settings.fontSizeSp * settings.lineSpacing * 1.06f
    val pages = mutableListOf<MutableList<ContentBlock>>()
    var current = mutableListOf<ContentBlock>()
    var usedHeight = 0f

    for (block in blocks) {
        val estHeight = when (block.kind) {
            is BlockKind.Image -> 220f
            is BlockKind.Rule -> 28f
            is BlockKind.Heading -> {
                val lines = ceil(block.plainText.length / (charsPerLine * 0.72f)).coerceAtLeast(1f)
                (lines * lineHeightDp * 1.38f + 18f) * heightMultiplier
            }
            is BlockKind.Blockquote -> {
                val lines = ceil(block.plainText.length / (charsPerLine * 0.85f)).coerceAtLeast(1f)
                (lines * lineHeightDp + 28f) * heightMultiplier
            }
            else -> {
                val lines = ceil(block.plainText.length / charsPerLine).coerceAtLeast(1f)
                lines * lineHeightDp * heightMultiplier
            }
        } + settings.paragraphSpacingDp

        if (current.isNotEmpty() && usedHeight + estHeight > innerHeightDp) {
            pages.add(current)
            current = mutableListOf()
            usedHeight = 0f
        }
        current.add(block)
        usedHeight += estHeight
    }

    if (current.isNotEmpty()) pages.add(current)
    return pages
}
