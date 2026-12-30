package app.lumen.epubreader.ui.extensions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import app.lumen.epubreader.ui.theme.LumenMotion
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lumen.epubreader.extensions.EpisodeSchedule
import app.lumen.epubreader.extensions.ExtensionLibraryStore
import app.lumen.epubreader.extensions.ExtensionManager
import app.lumen.epubreader.extensions.InstalledExtensionRecord
import app.lumen.epubreader.extensions.LoadedExtensionSource
import app.lumen.epubreader.extensions.NextEpisodeEstimate
import app.lumen.epubreader.extensions.SavedExtensionItem
import app.lumen.epubreader.ui.components.BookInPlaceRefreshOrb
import app.lumen.epubreader.ui.components.BookLoadingOrb
import app.lumen.epubreader.ui.components.BookLosingPagesLoader
import app.lumen.epubreader.ui.components.BookRefreshActionButton
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.reader.ChapterDownloadProgress
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Full-screen translucent browser for installed Keiyoushi / Mihon extensions.
 * Uses TTL caching, RAM+disk thumbnails, debounced search, likes, home-screen pinning,
 * category assignment, saved reading progress, and offline CBZ chapter downloads.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExtensionBrowserScreen(
    installedExtensions: List<InstalledExtensionRecord>,
    loadedSources: List<LoadedExtensionSource>,
    selectedSourceId: String?,
    selectedManga: SManga?,
    browseMode: Int,
    searchQuery: String,
    appliedQuery: String,
    savedItems: Map<String, SavedExtensionItem>,
    downloadingChapters: Map<String, ChapterDownloadProgress>,
    onSelectSource: (String) -> Unit,
    onBrowseModeChange: (Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAppliedQueryChange: (String) -> Unit,
    onOpenMangaDetail: (sourceId: String, manga: SManga) -> Unit,
    onBack: () -> Unit,
    onUninstallExtension: (packageName: String) -> Unit,
    onToggleFavorite: (LoadedExtensionSource, SManga, aliasUrl: String?) -> Unit,
    onToggleSaveToHome: (LoadedExtensionSource, SManga, aliasUrl: String?) -> Unit,
    onAssignCategories: (LoadedExtensionSource, SManga, aliasUrl: String?) -> Unit,
    onUpdateCustomTitle: (LoadedExtensionSource, SManga, customTitle: String?, aliasUrl: String?) -> Unit = { _, _, _, _ -> },
    onToggleChapterRead: (LoadedExtensionSource, SManga, SChapter, totalChapters: Int, aliasUrl: String?) -> Unit = { _, _, _, _, _ -> },
    onToggleChapterFavorite: (LoadedExtensionSource, SManga, SChapter, aliasUrl: String?) -> Unit = { _, _, _, _ -> },
    onBatchSetChaptersRead: (LoadedExtensionSource, SManga, List<SChapter>, isRead: Boolean, totalChapters: Int, aliasUrl: String?) -> Unit = { _, _, _, _, _, _ -> },
    onBatchToggleChaptersFavorite: (LoadedExtensionSource, SManga, List<SChapter>, aliasUrl: String?) -> Unit = { _, _, _, _ -> },
    onBatchDownloadChaptersCbz: (LoadedExtensionSource, SManga, List<SChapter>) -> Unit = { _, _, _ -> },
    onChaptersFetchedForUpdates: (LoadedExtensionSource, SManga, List<SChapter>, aliasUrl: String?) -> Unit = { _, _, _, _ -> },
    onReplaceCover: (LoadedExtensionSource, SManga, Uri, aliasUrl: String?) -> Unit = { _, _, _, _ -> },
    onDownloadChapterCbz: (LoadedExtensionSource, SManga, SChapter) -> Unit,
    onExportChapterCbz: (cbzPath: String, displayName: String) -> Unit,
    onImportChapterCbzToHome: (cbzPath: String, displayName: String) -> Unit,
    onDeleteChapterCbz: (
        sourceId: String,
        mangaUrl: String,
        chapterUrl: String,
        aliasUrl: String?,
        mangaTitle: String?,
        knownCbzPath: String?,
    ) -> Unit,
    onOpenChapter: (
        source: LoadedExtensionSource,
        manga: SManga,
        chapters: List<SChapter>,
        chapterIndex: Int,
    ) -> Unit,
    onSearchTitleInRepos: (String) -> Unit = {},
    onOpenCatalogImporter: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val effectiveSourceId = selectedSourceId?.takeIf { id -> loadedSources.any { it.id == id } }
        ?: loadedSources.firstOrNull()?.id
    val activeSource = remember(loadedSources, effectiveSourceId) {
        loadedSources.firstOrNull { it.id == effectiveSourceId }
    }

    var page by remember(activeSource?.id, browseMode, appliedQuery) { mutableIntStateOf(1) }
    var hasNextPage by remember(activeSource?.id, browseMode, appliedQuery) { mutableStateOf(false) }
    val mangaList = remember(activeSource?.id, browseMode, appliedQuery) { mutableStateListOf<SManga>() }
    var listLoading by remember(activeSource?.id, browseMode, appliedQuery) { mutableStateOf(false) }
    var gridRefreshing by remember(activeSource?.id, browseMode, appliedQuery) { mutableStateOf(false) }
    var listError by remember(activeSource?.id, browseMode, appliedQuery) { mutableStateOf<String?>(null) }

    var detailManga by remember(activeSource?.id, selectedManga?.url) { mutableStateOf<SManga?>(selectedManga) }
    var detailChapters by remember(activeSource?.id, selectedManga?.url) { mutableStateOf<List<SChapter>>(emptyList()) }
    var detailLoading by remember(activeSource?.id, selectedManga?.url) { mutableStateOf(false) }
    var detailRefreshing by remember(activeSource?.id, selectedManga?.url) { mutableStateOf(false) }
    var detailError by remember(activeSource?.id, selectedManga?.url) { mutableStateOf<String?>(null) }
    var detailRefreshNonce by remember(activeSource?.id, selectedManga?.url) { mutableIntStateOf(0) }

    var selectedChapterUrls by remember(activeSource?.id, selectedManga?.url) { mutableStateOf<Set<String>>(emptySet()) }
    var showEditTitleDialog by remember(activeSource?.id, selectedManga?.url) { mutableStateOf(false) }
    var showFullscreenCover by remember(activeSource?.id, selectedManga?.url) { mutableStateOf(false) }
    var showReplaceCoverDialog by remember(activeSource?.id, selectedManga?.url) { mutableStateOf(false) }

    // Exit chapter multi-select cleanly on back before navigating away
    BackHandler(enabled = selectedManga != null && selectedChapterUrls.isNotEmpty()) {
        selectedChapterUrls = emptySet()
    }

    // Debounced search inside extension browser for snappier UX.
    LaunchedEffect(browseMode, searchQuery) {
        if (browseMode != 2) return@LaunchedEffect
        val trimmed = searchQuery.trim()
        if (trimmed == appliedQuery) return@LaunchedEffect
        if (trimmed.isEmpty()) {
            onAppliedQueryChange("")
            return@LaunchedEffect
        }
        if (trimmed.length >= 2) {
            delay(180L)
            onAppliedQueryChange(trimmed)
        }
    }

    suspend fun loadPage(targetPage: Int, reset: Boolean, forceRefresh: Boolean = false) {
        val src = activeSource ?: return
        val startMs = System.currentTimeMillis()
        listLoading = true
        listError = null
        val res = when (browseMode) {
            1 -> ExtensionManager.fetchLatest(src.source, targetPage, forceRefresh = forceRefresh)
            2 -> if (appliedQuery.isBlank()) {
                ExtensionManager.fetchPopular(src.source, targetPage, forceRefresh = forceRefresh)
            } else {
                ExtensionManager.fetchSearch(src.source, targetPage, appliedQuery, forceRefresh = forceRefresh)
            }
            else -> ExtensionManager.fetchPopular(src.source, targetPage, forceRefresh = forceRefresh)
        }
        res.onSuccess { mp ->
            if (reset) mangaList.clear()
            val existingUrls = mangaList.map { it.url }.toHashSet()
            mp.mangas.forEach { m ->
                if (existingUrls.add(m.url)) mangaList.add(m)
            }
            hasNextPage = mp.hasNextPage
            page = targetPage
        }.onFailure { err ->
            listError = err.message ?: "Error al cargar contenido desde la fuente"
        }
        if (forceRefresh) {
            val elapsed = System.currentTimeMillis() - startMs
            if (elapsed < 550L) delay(550L - elapsed)
        }
        listLoading = false
    }

    LaunchedEffect(activeSource?.id, browseMode, appliedQuery, selectedManga?.url) {
        if (activeSource != null && selectedManga == null && mangaList.isEmpty()) {
            loadPage(1, reset = true, forceRefresh = false)
        }
    }

    LaunchedEffect(selectedManga?.url, activeSource?.id, detailRefreshNonce) {
        val src = activeSource ?: return@LaunchedEffect
        val m = selectedManga ?: return@LaunchedEffect
        val force = detailRefreshNonce > 0
        val startMs = System.currentTimeMillis()
        detailError = null

        val cached = withContext(Dispatchers.IO) {
            ExtensionManager.getCachedMangaDetailsAndChapters(src.source, m)
        }
        val hasExisting = if (cached != null && cached.update.chapters.isNotEmpty()) {
            detailManga = cached.update.manga
            detailChapters = cached.update.chapters
            detailLoading = false
            if (!force && cached.isFresh) {
                detailRefreshing = false
                return@LaunchedEffect
            }
            true
        } else {
            detailChapters.isNotEmpty()
        }

        if (hasExisting) {
            detailLoading = false
            detailRefreshing = true
        } else {
            detailLoading = true
            detailRefreshing = false
        }

        val targetManga = cached?.update?.manga ?: m
        val fetchDetails = force || !targetManga.initialized || targetManga.description.isNullOrBlank()
        ExtensionManager.fetchMangaDetailsAndChapters(
            source = src.source,
            manga = targetManga,
            forceRefresh = force,
            includeDetails = fetchDetails,
            isForeground = true,
        )
            .onSuccess { update ->
                detailManga = update.manga
                detailChapters = update.chapters
                detailError = null
                withContext(Dispatchers.IO) {
                    ExtensionLibraryStore.updateMetadataIfTracked(context, src, m.url, update.manga)
                }
                onChaptersFetchedForUpdates(src, update.manga, update.chapters, m.url)
            }
            .onFailure { err ->
                if (detailChapters.isEmpty()) {
                    detailError = err.message ?: "No se pudieron cargar los capítulos"
                } else {
                    detailError = "Mostrando caché local (${err.message ?: "sin conexión"})"
                }
            }
        if (force) {
            val elapsed = System.currentTimeMillis() - startMs
            if (elapsed < 550L) delay(550L - elapsed)
        }
        detailLoading = false
        detailRefreshing = false
    }

    val currentSavedDetail = if (selectedManga != null && activeSource != null) {
        val dm = detailManga ?: selectedManga
        SavedExtensionItem.findMatching(savedItems, activeSource.id, dm.url, selectedManga.url, dm.title)
    } else null

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = glass.menuText.copy(alpha = 0.08f),
        labelColor = glass.menuText,
        selectedContainerColor = Color(0xFF0B4674),
        selectedLabelColor = Color.White,
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Top glass bar
            GlassSurface(
                shape = RoundedCornerShape(glass.menuCornerRadius),
                strong = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    IconButton(onClick = {
                        if (selectedManga != null && selectedChapterUrls.isNotEmpty()) {
                            selectedChapterUrls = emptySet()
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver",
                            tint = glass.menuText,
                        )
                    }
                    val topBarDisplayTitle = if (selectedManga != null) {
                        currentSavedDetail?.displayTitle
                            ?: detailManga?.title?.ifBlank { selectedManga.title }
                            ?: "Detalles"
                    } else {
                        activeSource?.displayName ?: "Extensiones instaladas"
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = topBarDisplayTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (selectedManga != null) {
                                Modifier.combinedClickable(
                                    onClick = { onSearchTitleInRepos(topBarDisplayTitle) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        showEditTitleDialog = true
                                    },
                                )
                            } else {
                                Modifier
                            },
                        )
                        val topBarSubtitle = if (selectedManga != null) {
                            activeSource?.displayName.orEmpty()
                        } else {
                            "${loadedSources.size} ${if (loadedSources.size == 1) "fuente activa" else "fuentes activas"}"
                        }
                        if (topBarSubtitle.isNotBlank()) {
                            Text(
                                text = topBarSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.menuSecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (selectedManga != null) {
                        val detailHeaderRefreshing = detailRefreshing || (detailLoading && detailRefreshNonce > 0)
                        BookRefreshActionButton(
                            isRefreshing = detailHeaderRefreshing,
                            contentDescription = "Actualizar capítulos",
                            onClick = {
                                if (!detailRefreshing && !detailLoading) {
                                    detailRefreshing = true
                                    detailRefreshNonce++
                                }
                            },
                        )
                    } else if (activeSource != null) {
                        BookRefreshActionButton(
                            isRefreshing = gridRefreshing || listLoading,
                            contentDescription = "Recargar",
                            onClick = {
                                if (!listLoading && !gridRefreshing) {
                                    gridRefreshing = true
                                    scope.launch {
                                        loadPage(1, reset = true, forceRefresh = true)
                                        gridRefreshing = false
                                    }
                                }
                            },
                        )
                        IconButton(onClick = { onUninstallExtension(activeSource.extensionPackage) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Desinstalar extensión",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            if (loadedSources.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                ) {
                    GlassSurface(shape = RoundedCornerShape(glass.menuCornerRadius), strong = true) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(28.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = "Aún no tienes extensiones instaladas",
                                style = MaterialTheme.typography.titleMedium,
                                color = glass.menuText,
                            )
                            Text(
                                text = "Abre un catálogo index.pb desde “Repositorio web (URL)” y pulsa Instalar en la extensión que quieras explorar directamente en línea.",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.menuSecondaryText,
                            )
                            Button(
                                onClick = onOpenCatalogImporter,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0B4674),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Text("Abrir repositorio")
                            }
                        }
                    }
                }
                return@Column
            }

            if (selectedManga != null && activeSource != null) {
                val m = detailManga ?: selectedManga
                val aliasUrl = selectedManga.url
                val savedItem = SavedExtensionItem.findMatching(savedItems, activeSource.id, m.url, aliasUrl, m.title)
                val displayTitle = savedItem?.displayTitle ?: m.title
                val isFav = savedItem?.isFavorite == true
                val isSavedHome = savedItem?.savedToHome == true
                val catCount = savedItem?.categoryIds?.size ?: 0
                val lastChIdx = savedItem?.lastChapterUrl?.let { lastUrl ->
                    detailChapters.indexOfFirst { it.url == lastUrl }.takeIf { it >= 0 }
                }
                var infoExpanded by remember(activeSource.id, aliasUrl) { mutableStateOf(false) }

                val coverPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        onReplaceCover(activeSource, m, uri, aliasUrl)
                    }
                }

                if (showReplaceCoverDialog) {
                    AlertDialog(
                        onDismissRequest = { showReplaceCoverDialog = false },
                        containerColor = glass.menuSurfaceStrong,
                        title = {
                            Text("Reemplazar portada", color = glass.menuText, fontWeight = FontWeight.SemiBold)
                        },
                        text = {
                            Text(
                                "¿Quieres seleccionar un archivo de imagen local para reemplazar la portada?",
                                color = glass.menuSecondaryText,
                            )
                        },
                        dismissButton = {
                            TextButton(onClick = { showReplaceCoverDialog = false }) {
                                Text("Cancelar", color = glass.menuSecondaryText)
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showReplaceCoverDialog = false
                                    coverPicker.launch(arrayOf("image/*"))
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = glass.seedPrimary,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Text("Elegir archivo")
                            }
                        },
                    )
                }

                // Average-interval countdown estimate to the next episode
                val nextEstimate = remember(detailChapters, m.status) {
                    EpisodeSchedule.compute(detailChapters, m.status)
                }
                var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(nextEstimate) {
                    if (nextEstimate is NextEpisodeEstimate.Countdown) {
                        while (isActive) {
                            delay(60_000L)
                            nowEpochMs = System.currentTimeMillis()
                        }
                    }
                }

                // Multi-select + long-press vertical drag-selection state
                val detailListState = rememberLazyListState()
                val density = LocalDensity.current
                val currentChapters by rememberUpdatedState(detailChapters)
                val currentSelectedUrls by rememberUpdatedState(selectedChapterUrls)
                var isDragSelecting by remember { mutableStateOf(false) }
                var dragAnchorIdx by remember { mutableStateOf<Int?>(null) }
                var dragBaselineUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
                var dragSelectModeAdd by remember { mutableStateOf(true) }
                var lastDragPointerY by remember { mutableFloatStateOf(0f) }

                fun resolveChapterIndexAtY(pointerY: Float): Int? {
                    val info = detailListState.layoutInfo
                    val chapterItems = info.visibleItemsInfo.mapNotNull { item ->
                        val k = item.key as? String ?: return@mapNotNull null
                        if (!k.startsWith("ch_idx_")) return@mapNotNull null
                        val idx = k.removePrefix("ch_idx_").toIntOrNull() ?: return@mapNotNull null
                        Triple(idx, item.offset, item.offset + item.size)
                    }
                    if (chapterItems.isEmpty()) return null
                    chapterItems.firstOrNull { pointerY >= it.second && pointerY <= it.third }?.let { return it.first }
                    val first = chapterItems.first()
                    val last = chapterItems.last()
                    return if (pointerY < first.second) first.first else last.first
                }

                fun applyDragRangeAt(pointerY: Float) {
                    val anchor = dragAnchorIdx ?: return
                    val chList = currentChapters
                    if (chList.isEmpty()) return
                    val targetIdx = resolveChapterIndexAtY(pointerY) ?: return
                    val from = minOf(anchor, targetIdx).coerceIn(0, chList.lastIndex)
                    val to = maxOf(anchor, targetIdx).coerceIn(0, chList.lastIndex)
                    val rangeUrls = (from..to).mapNotNull { i -> chList.getOrNull(i)?.url?.takeIf { u -> u.isNotBlank() } }.toSet()
                    selectedChapterUrls = if (dragSelectModeAdd) {
                        dragBaselineUrls + rangeUrls
                    } else {
                        dragBaselineUrls - rangeUrls
                    }
                }

                LaunchedEffect(isDragSelecting) {
                    if (!isDragSelecting) return@LaunchedEffect
                    val edgePx = with(density) { 64.dp.toPx() }
                    val stepPx = with(density) { 14.dp.toPx() }
                    while (isActive && isDragSelecting) {
                        val viewportH = detailListState.layoutInfo.viewportSize.height.toFloat()
                        if (viewportH > 0f) {
                            when {
                                lastDragPointerY < edgePx -> {
                                    detailListState.scrollBy(-stepPx)
                                    applyDragRangeAt(lastDragPointerY)
                                }
                                lastDragPointerY > viewportH - edgePx -> {
                                    detailListState.scrollBy(stepPx)
                                    applyDragRangeAt(lastDragPointerY)
                                }
                            }
                        }
                        delay(16L)
                    }
                }

                val selectionActive = selectedChapterUrls.isNotEmpty()
                val detailPullState = rememberPullToRefreshState()
                val detailPullRefreshing = detailRefreshing || (detailLoading && detailRefreshNonce > 0)

                PullToRefreshBox(
                    isRefreshing = detailPullRefreshing,
                    onRefresh = {
                        if (!detailRefreshing && !detailLoading) {
                            detailRefreshing = true
                            detailRefreshNonce++
                        }
                    },
                    state = detailPullState,
                    indicator = {},
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = detailListState,
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = if (selectionActive) 168.dp else 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                        .pointerInput(activeSource.id, aliasUrl, detailChapters.size) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    val chList = currentChapters
                                    val hitIdx = resolveChapterIndexAtY(startOffset.y)
                                    if (hitIdx == null || hitIdx !in chList.indices) {
                                        dragAnchorIdx = null
                                        isDragSelecting = false
                                        return@detectDragGesturesAfterLongPress
                                    }
                                    val url = chList[hitIdx].url
                                    val base = currentSelectedUrls
                                    val addMode = !base.contains(url)
                                    dragAnchorIdx = hitIdx
                                    dragBaselineUrls = base
                                    dragSelectModeAdd = addMode
                                    lastDragPointerY = startOffset.y
                                    isDragSelecting = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedChapterUrls = if (addMode) base + url else base - url
                                },
                                onDrag = { change, _ ->
                                    if (dragAnchorIdx == null) return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    lastDragPointerY = change.position.y
                                    applyDragRangeAt(lastDragPointerY)
                                },
                                onDragEnd = {
                                    isDragSelecting = false
                                    dragAnchorIdx = null
                                },
                                onDragCancel = {
                                    isDragSelecting = false
                                    dragAnchorIdx = null
                                },
                            )
                        },
                ) {
                    item(key = "detail_header") {
                        GlassSurface(
                            shape = RoundedCornerShape(glass.menuCornerRadius),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(12.dp),
                            ) {
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val likeChipWidth = (maxWidth - 16.dp) / 3f
                                    val coverHeight = (likeChipWidth * 1.48f).coerceIn(148.dp, 180.dp)
                                    val coverShape = RoundedCornerShape(12.dp)

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .width(likeChipWidth)
                                                .height(coverHeight)
                                                .clip(coverShape)
                                                .border(0.8.dp, glass.menuBorder, coverShape)
                                                .combinedClickable(
                                                    onClick = { showFullscreenCover = true },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        showReplaceCoverDialog = true
                                                    },
                                                ),
                                        ) {
                                            ExtensionCoverImage(
                                                source = activeSource,
                                                thumbnailUrl = m.thumbnail_url,
                                                localCoverPath = savedItem?.localCoverPath,
                                                title = displayTitle,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(coverHeight),
                                        ) {
                                            // 1st priority: Edited / display title (tap to search in repositories, long-press to edit)
                                            Text(
                                                text = displayTitle,
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontSize = 22.sp,
                                                    lineHeight = 25.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                ),
                                                color = glass.menuText,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 4.dp)
                                                    .combinedClickable(
                                                        onClick = { onSearchTitleInRepos(displayTitle) },
                                                        onLongClick = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            showEditTitleDialog = true
                                                        },
                                                    ),
                                            )

                                            // 2nd priority: Author
                                            val authorLine = listOfNotNull(
                                                m.author?.takeIf { it.isNotBlank() },
                                                m.artist?.takeIf { it.isNotBlank() && it != m.author },
                                            ).joinToString(" · ")
                                            if (authorLine.isNotEmpty()) {
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = authorLine,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontSize = 14.5.sp,
                                                        lineHeight = 18.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                    color = glass.menuText.copy(alpha = 0.88f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(start = 4.dp),
                                                )
                                            }

                                            // 3rd priority: Original title (tap to search original title in repositories)
                                            if (!savedItem?.customTitle.isNullOrBlank()) {
                                                Spacer(Modifier.height(5.dp))
                                                Text(
                                                    text = "Original: ${m.title}",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontSize = 12.5.sp,
                                                        lineHeight = 16.sp,
                                                        fontWeight = FontWeight.Normal,
                                                    ),
                                                    color = glass.menuSecondaryText,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 4.dp)
                                                        .clickable { onSearchTitleInRepos(m.title) },
                                                )
                                            }

                                            Spacer(Modifier.weight(1f))

                                            // Bottom symmetrical pair: Publication status above "En inicio", hourglass countdown above "Categorías"
                                            val daysText = when (val est = nextEstimate) {
                                                is NextEpisodeEstimate.Countdown -> {
                                                    val remaining = est.nextReleaseAtMs - nowEpochMs
                                                    when {
                                                        remaining <= 0L -> "0d"
                                                        remaining < 86_400_000L -> "<1d"
                                                        else -> "${ceil(remaining.toDouble() / 86_400_000.0).toLong()}d"
                                                    }
                                                }
                                                is NextEpisodeEstimate.Hiatus -> "Pausa"
                                                NextEpisodeEstimate.Completed -> "Fin"
                                                NextEpisodeEstimate.Cancelled -> "Cancelado"
                                                NextEpisodeEstimate.Unknown -> if (detailLoading || detailRefreshing) "…" else "—"
                                            }
                                            val infoPillTone = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f)
                                            val infoPillShape = RoundedCornerShape(10.dp)
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(26.dp)
                                                        .clip(infoPillShape)
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                        .border(
                                                            width = 0.85.dp,
                                                            color = infoPillTone,
                                                            shape = infoPillShape,
                                                        )
                                                        .padding(horizontal = 6.dp),
                                                ) {
                                                    Text(
                                                        text = statusLabel(m.status),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 10.5.sp,
                                                        ),
                                                        color = infoPillTone,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(26.dp)
                                                        .clip(infoPillShape)
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                                        .border(
                                                            width = 0.85.dp,
                                                            color = infoPillTone,
                                                            shape = infoPillShape,
                                                        )
                                                        .padding(horizontal = 6.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.HourglassBottom,
                                                        contentDescription = "Días aproximados para el próximo episodio",
                                                        tint = infoPillTone,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = daysText,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 11.sp,
                                                        ),
                                                        color = infoPillTone,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Quick actions: Like, Save to Home Screen, Categories
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    DetailActionChip(
                                        icon = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        label = if (isFav) "Me gusta" else "Gustar",
                                        active = isFav,
                                        activeColor = Color(0xFFB33951),
                                        onClick = { onToggleFavorite(activeSource, m, aliasUrl) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    DetailActionChip(
                                        icon = if (isSavedHome) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                        label = if (isSavedHome) "En inicio" else "Al inicio",
                                        active = isSavedHome,
                                        activeColor = Color(0xFF0B4674),
                                        onClick = { onToggleSaveToHome(activeSource, m, aliasUrl) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    DetailActionChip(
                                        icon = Icons.AutoMirrored.Rounded.Label,
                                        label = if (catCount > 0) "Categ. ($catCount)" else "Categorías",
                                        active = catCount > 0,
                                        activeColor = Color(0xFF2D6A4F),
                                        onClick = { onAssignCategories(activeSource, m, aliasUrl) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                // Saved reading progress + Continue button
                                if (savedItem != null && savedItem.lastChapterUrl != null && lastChIdx != null) {
                                    val pct = (savedItem.overallProgress * 100f).roundToInt().coerceIn(0, 100)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LinearProgressIndicator(
                                            progress = { savedItem.overallProgress.coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(CircleShape),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = glass.menuBorder.copy(alpha = 0.45f),
                                        )
                                        Button(
                                            onClick = { onOpenChapter(activeSource, m, detailChapters, lastChIdx) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF0B4674),
                                                contentColor = Color.White,
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            val chLabel = savedItem.lastChapterName?.take(26).orEmpty().ifBlank { "capítulo" }
                                            Text(
                                                text = "Continuar ($pct%): $chLabel · Pág. ${savedItem.lastPageIndex + 1}",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Collapsible compact Information box (defaults to collapsed; indication=null avoids white ripple circle on expand)
                    val hasInfo = !m.description.isNullOrBlank() || !m.genre.isNullOrBlank()
                    if (hasInfo) {
                        item(key = "detail_info_collapsible") {
                            GlassSurface(
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { infoExpanded = !infoExpanded }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "Información",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = glass.menuText,
                                        )
                                        if (!infoExpanded) {
                                            Text(
                                                text = m.description?.trim().orEmpty().ifBlank { m.genre.orEmpty() },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = glass.menuSecondaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                                            )
                                        }
                                        val chevronDeg by animateFloatAsState(
                                            targetValue = if (infoExpanded) 180f else 0f,
                                            animationSpec = LumenMotion.expandSpec(),
                                            label = "info_chevron_deg",
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ExpandMore,
                                            contentDescription = if (infoExpanded) "Contraer información" else "Expandir información",
                                            tint = glass.menuSecondaryText,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .graphicsLayer { rotationZ = chevronDeg },
                                        )
                                    }
                                    AnimatedVisibility(
                                        visible = infoExpanded,
                                        enter = LumenMotion.collapsibleEnter,
                                        exit = LumenMotion.collapsibleExit,
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(top = 8.dp),
                                        ) {
                                            m.genre?.takeIf { it.isNotBlank() }?.let { genreStr ->
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                                ) {
                                                    genreStr.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(12)
                                                        .forEach { g ->
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .border(0.7.dp, glass.menuBorder, RoundedCornerShape(8.dp))
                                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                                            ) {
                                                                Text(g, fontSize = 10.sp, color = glass.menuSecondaryText)
                                                            }
                                                        }
                                                }
                                            }
                                            m.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                                Text(
                                                    text = desc,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = glass.menuSecondaryText,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "chapters_title") {
                        val offlineCount = savedItem?.downloadedCount ?: 0
                        val favChCount = savedItem?.chapterProgress?.values?.count { it.isFavorite } ?: 0
                        val detailOrbSlotH by animateDpAsState(
                            targetValue = 62.dp * if (detailPullRefreshing) 1f else detailPullState.distanceFraction.coerceIn(0f, 1f),
                            animationSpec = LumenMotion.fluidSpring(dampingRatio = 0.90f, stiffness = 260f),
                            label = "detail_orb_slot_height",
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        ) {
                            if (detailOrbSlotH > 0.5.dp || detailPullRefreshing) {
                                val progress = (detailOrbSlotH / 62.dp).coerceIn(0f, 1f)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(detailOrbSlotH)
                                        .padding(bottom = 8.dp * progress),
                                ) {
                                    BookInPlaceRefreshOrb(
                                        state = detailPullState,
                                        isRefreshing = detailPullRefreshing,
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 24.dp),
                            ) {
                                Text(
                                    text = buildString {
                                        if (detailLoading && detailChapters.isEmpty()) {
                                            append("Capítulos")
                                        } else {
                                            append("Capítulos (${detailChapters.size})")
                                            if (offlineCount > 0) append(" · $offlineCount CBZ")
                                            if (favChCount > 0) append(" · $favChCount ★")
                                        }
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = glass.menuText,
                                )
                                if (!detailLoading && detailChapters.isNotEmpty()) {
                                    Text(
                                        text = if (selectionActive) {
                                            "${selectedChapterUrls.size} sel."
                                        } else {
                                            "Mantén y desliza"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selectionActive) MaterialTheme.colorScheme.primary else glass.menuSecondaryText,
                                    )
                                }
                            }
                            if (detailError != null && detailChapters.isNotEmpty()) {
                                Text(
                                    text = detailError!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.menuSecondaryText,
                                )
                            }
                        }
                    }

                    if (detailLoading && detailChapters.isEmpty()) {
                        item(key = "chapters_loading") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            ) {
                                BookLoadingOrb(orbSize = 68.dp, iconSize = 48.dp)
                            }
                        }
                    } else if (detailError != null && detailChapters.isEmpty()) {
                        item(key = "chapters_error") {
                            Text(
                                text = detailError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    } else if (detailChapters.isEmpty()) {
                        item(key = "chapters_empty") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            ) {
                                Text(
                                    text = "Esta fuente no devolvió capítulos para este título.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.menuSecondaryText,
                                )
                                TextButton(onClick = {
                                    if (!detailRefreshing && !detailLoading) {
                                        detailRefreshing = true
                                        detailRefreshNonce++
                                    }
                                }) {
                                    Text("Reintentar")
                                }
                            }
                        }
                    } else {
                        itemsIndexed(detailChapters, key = { idx, _ -> "ch_idx_$idx" }) { idx, chapter ->
                            val chProg = savedItem?.chapterProgress?.get(chapter.url)
                            val isChRead = chProg?.isRead == true
                            val isChFav = chProg?.isFavorite == true
                            val isSelected = selectedChapterUrls.contains(chapter.url)
                            val cbzPath = remember(chProg?.localCbzPath) {
                                chProg?.localCbzPath?.takeIf {
                                    val f = File(it)
                                    f.exists() && f.length() > 0L
                                }
                            }
                            val dlKey = "${activeSource.id}::${chapter.url}"
                            val dlProgress = downloadingChapters[dlKey]
                            var showChapterMenu by remember(chapter.url) { mutableStateOf(false) }

                            val rowBorderMod = if (isSelected) {
                                Modifier.border(1.4.dp, Color(0xFF64B5F6), RoundedCornerShape(14.dp))
                            } else {
                                Modifier
                            }

                            GlassSurface(
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    if (selectionActive) {
                                        selectedChapterUrls = if (isSelected) {
                                            selectedChapterUrls - chapter.url
                                        } else {
                                            selectedChapterUrls + chapter.url
                                        }
                                    } else {
                                        onOpenChapter(activeSource, m, detailChapters, idx)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = LumenMotion.fluidSpec(320),
                                        placementSpec = LumenMotion.fluidSpring(dampingRatio = 0.88f, stiffness = 260f),
                                        fadeOutSpec = LumenMotion.fluidSpec(220),
                                    )
                                    .then(rowBorderMod),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .background(if (isSelected) Color(0x420B4674) else Color.Transparent)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = when {
                                            selectionActive && isSelected -> Icons.Rounded.CheckBox
                                            selectionActive -> Icons.Rounded.CheckBoxOutlineBlank
                                            cbzPath != null -> Icons.Rounded.OfflinePin
                                            isChRead -> Icons.Rounded.CheckCircle
                                            else -> Icons.AutoMirrored.Rounded.MenuBook
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            selectionActive && isSelected -> Color(0xFF64B5F6)
                                            selectionActive -> glass.menuSecondaryText
                                            cbzPath != null -> Color(0xFF4CAF50)
                                            isChRead -> glass.menuSecondaryText
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = chapter.name.ifBlank { "Capítulo ${idx + 1}" },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = if (isChRead) glass.menuSecondaryText else glass.menuText,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val metaLine = buildList {
                                            chapter.scanlator?.takeIf { it.isNotBlank() }?.let { add(it) }
                                            if (chProg != null) {
                                                if (isChRead) {
                                                    add("Leído")
                                                } else if (chProg.totalPages > 0) {
                                                    add("Pág. ${chProg.lastPageIndex + 1}/${chProg.totalPages}")
                                                }
                                            }
                                            val uploadMs = EpisodeSchedule.normalizeUploadMs(chapter.date_upload)
                                            if (uploadMs > 0L) {
                                                val rel = EpisodeSchedule.formatRelativeTimeEs(uploadMs)
                                                if (rel.isNotEmpty()) add(rel)
                                            }
                                            if (cbzPath != null) add("CBZ")
                                        }.joinToString(" · ")
                                        if (metaLine.isNotEmpty()) {
                                            Text(
                                                text = metaLine,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (cbzPath != null) Color(0xFF4CAF50) else glass.menuSecondaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    // Episode favorite toggle
                                    IconButton(
                                        onClick = { onToggleChapterFavorite(activeSource, m, chapter, aliasUrl) },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isChFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = if (isChFav) "Quitar capítulo de favoritos" else "Marcar capítulo favorito",
                                            tint = if (isChFav) Color(0xFFFF6B6B) else glass.menuSecondaryText,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }

                                    // Mark chapter as read / unread toggle
                                    IconButton(
                                        onClick = { onToggleChapterRead(activeSource, m, chapter, detailChapters.size, aliasUrl) },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isChRead) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = if (isChRead) "Marcar como no leído" else "Marcar como leído",
                                            tint = if (isChRead) Color(0xFF4CAF50) else glass.menuSecondaryText,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }

                                    when {
                                        dlProgress != null -> {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                CircularProgressIndicator(
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                                if (dlProgress.total > 0) {
                                                    Text(
                                                        text = "${dlProgress.done}/${dlProgress.total}",
                                                        fontSize = 9.sp,
                                                        color = glass.menuSecondaryText,
                                                    )
                                                }
                                            }
                                        }
                                        cbzPath != null -> {
                                            Box {
                                                IconButton(
                                                    onClick = { showChapterMenu = true },
                                                    modifier = Modifier.size(30.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.MoreVert,
                                                        contentDescription = "Opciones CBZ",
                                                        tint = glass.menuText,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = showChapterMenu,
                                                    onDismissRequest = { showChapterMenu = false },
                                                    containerColor = glass.menuSurfaceStrong,
                                                    shape = RoundedCornerShape(16.dp),
                                                ) {
                                                    val displayName = "$displayTitle - ${chapter.name}"
                                                    DropdownMenuItem(
                                                        text = { Text("Leer sin conexión (CBZ)", color = glass.menuText) },
                                                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary) },
                                                        onClick = {
                                                            showChapterMenu = false
                                                            onOpenChapter(activeSource, m, detailChapters, idx)
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Guardar CBZ en Descargas", color = glass.menuText) },
                                                        leadingIcon = { Icon(Icons.Rounded.SaveAlt, null, tint = MaterialTheme.colorScheme.primary) },
                                                        onClick = {
                                                            showChapterMenu = false
                                                            onExportChapterCbz(cbzPath, displayName)
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Añadir CBZ al inicio", color = glass.menuText) },
                                                        leadingIcon = { Icon(Icons.Rounded.Home, null, tint = MaterialTheme.colorScheme.primary) },
                                                        onClick = {
                                                            showChapterMenu = false
                                                            onImportChapterCbzToHome(cbzPath, displayName)
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Eliminar descarga CBZ", color = MaterialTheme.colorScheme.error) },
                                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                                                        onClick = {
                                                            showChapterMenu = false
                                                            onDeleteChapterCbz(
                                                                activeSource.id,
                                                                m.url,
                                                                chapter.url,
                                                                aliasUrl,
                                                                m.title,
                                                                cbzPath,
                                                            )
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                        else -> {
                                            IconButton(
                                                onClick = { onDownloadChapterCbz(activeSource, m, chapter) },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Download,
                                                    contentDescription = "Descargar en CBZ",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            } else {
                // Source switcher chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                ) {
                    loadedSources.forEach { src ->
                        val selected = src.id == selectedSourceId
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectSource(src.id)
                            },
                            label = {
                                Text(
                                    if (src.lang.isNotBlank()) "${src.displayName} (${src.lang.uppercase()})"
                                    else src.displayName
                                )
                            },
                            colors = chipColors,
                        )
                    }
                }

                // Mode tabs: Populares / Recientes / Buscar
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    FilterChip(
                        selected = browseMode == 0,
                        onClick = { onBrowseModeChange(0) },
                        label = { Text("Populares") },
                        colors = chipColors,
                    )
                    if (activeSource?.supportsLatest == true) {
                        FilterChip(
                            selected = browseMode == 1,
                            onClick = { onBrowseModeChange(1) },
                            label = { Text("Recientes") },
                            colors = chipColors,
                        )
                    }
                    FilterChip(
                        selected = browseMode == 2,
                        onClick = { onBrowseModeChange(2) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Buscar") },
                        colors = chipColors,
                    )
                }

                if (browseMode == 2) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Buscar título…", color = glass.menuSecondaryText) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onAppliedQueryChange(searchQuery.trim()) }),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = {
                                        onSearchQueryChange("")
                                        onAppliedQueryChange("")
                                    }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Limpiar", tint = glass.menuText)
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = glass.menuText,
                                unfocusedTextColor = glass.menuText,
                                cursorColor = MaterialTheme.colorScheme.primary,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = glass.menuBorder,
                                focusedContainerColor = glass.menuText.copy(alpha = 0.05f),
                                unfocusedContainerColor = glass.menuText.copy(alpha = 0.04f),
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { onAppliedQueryChange(searchQuery.trim()) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0B4674),
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Ir")
                        }
                    }
                }

                HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.35f))

                val gridPullState = rememberPullToRefreshState()
                val gridOrbSlotH by animateDpAsState(
                    targetValue = 62.dp * if (gridRefreshing) 1f else gridPullState.distanceFraction.coerceIn(0f, 1f),
                    animationSpec = LumenMotion.fluidSpring(dampingRatio = 0.90f, stiffness = 260f),
                    label = "grid_orb_slot_height",
                )
                PullToRefreshBox(
                    isRefreshing = gridRefreshing,
                    onRefresh = {
                        if (!listLoading && !gridRefreshing && activeSource != null) {
                            gridRefreshing = true
                            scope.launch {
                                loadPage(1, reset = true, forceRefresh = true)
                                gridRefreshing = false
                            }
                        }
                    },
                    state = gridPullState,
                    indicator = {},
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (gridOrbSlotH > 0.5.dp || gridRefreshing) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(gridOrbSlotH),
                            ) {
                                BookInPlaceRefreshOrb(
                                    state = gridPullState,
                                    isRefreshing = gridRefreshing,
                                )
                            }
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 142.dp),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) {
                    if (listError != null && mangaList.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            GlassSurface(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(20.dp),
                                ) {
                                    Text(
                                        text = listError!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    TextButton(onClick = { scope.launch { loadPage(1, reset = true, forceRefresh = true) } }) {
                                        Text("Reintentar")
                                    }
                                }
                            }
                        }
                    }

                    items(mangaList, key = { it.url }) { manga ->
                        val src = activeSource ?: return@items
                        val saved = SavedExtensionItem.findMatching(savedItems, src.id, manga.url, title = manga.title)
                        val liked = saved?.isFavorite == true
                        val pinned = saved?.savedToHome == true
                        val cardTitle = saved?.displayTitle ?: manga.title

                        GlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            onClick = { onOpenMangaDetail(src.id, manga) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(12.dp)),
                                ) {
                                    ExtensionCoverImage(
                                        source = src,
                                        thumbnailUrl = manga.thumbnail_url,
                                        localCoverPath = saved?.localCoverPath,
                                        title = cardTitle,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    // Top-right mini like button
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(5.dp)
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x99061624))
                                            .border(0.7.dp, Color(0x55FFFFFF), CircleShape)
                                            .clickable { onToggleFavorite(src, manga, null) },
                                    ) {
                                        Icon(
                                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = "Me gusta",
                                            tint = if (liked) Color(0xFFFF8A80) else Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    if (pinned) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(5.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xCC0B4674))
                                                .padding(horizontal = 5.dp, vertical = 2.dp),
                                        ) {
                                            Text("INICIO", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                    if (saved != null && saved.overallProgress > 0f) {
                                        LinearProgressIndicator(
                                            progress = { saved.overallProgress.coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .height(3.dp),
                                            color = Color(0xFF64B5F6),
                                            trackColor = Color(0x66000000),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = cardTitle,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                    color = glass.menuText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (listLoading && !gridRefreshing) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            ) {
                                BookLoadingOrb(orbSize = 64.dp, iconSize = 44.dp)
                            }
                        }
                    } else if (!listLoading && hasNextPage && activeSource != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            ) {
                                Button(
                                    onClick = { scope.launch { loadPage(page + 1, reset = false, forceRefresh = false) } },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF0B4674),
                                        contentColor = Color.White,
                                    ),
                                ) {
                                    Text("Cargar más")
                                }
                            }
                        }
                    }
                        }
                    }
                }
            }
        }

        // Floating multi-select action bar for chapters
        AnimatedVisibility(
            visible = selectedManga != null && activeSource != null && selectedChapterUrls.isNotEmpty(),
            enter = LumenMotion.bottomBarEnter,
            exit = LumenMotion.bottomBarExit,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            val src = activeSource
            val m = detailManga ?: selectedManga
            val aliasUrl = selectedManga?.url
            val selectedChapters = detailChapters.filter { selectedChapterUrls.contains(it.url) }
            if (src != null && m != null) {
                GlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    strong = true,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "${selectedChapters.size} ${if (selectedChapters.size == 1) "capítulo" else "capítulos"}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = glass.menuText,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                TextButton(
                                    onClick = {
                                        selectedChapterUrls = if (selectedChapterUrls.size == detailChapters.size) {
                                            emptySet()
                                        } else {
                                            detailChapters.map { it.url }.toSet()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = if (selectedChapterUrls.size == detailChapters.size) "Ninguno" else "Todo",
                                        fontSize = 12.sp,
                                    )
                                }
                                IconButton(
                                    onClick = { selectedChapterUrls = emptySet() },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Cancelar selección", tint = glass.menuText, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            DetailActionChip(
                                icon = Icons.Rounded.DoneAll,
                                label = "Leídos",
                                active = true,
                                activeColor = Color(0xFF2D6A4F),
                                onClick = {
                                    onBatchSetChaptersRead(src, m, selectedChapters, true, detailChapters.size, aliasUrl)
                                    selectedChapterUrls = emptySet()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            DetailActionChip(
                                icon = Icons.Rounded.RemoveDone,
                                label = "No leídos",
                                active = false,
                                activeColor = Color(0xFF0B4674),
                                onClick = {
                                    onBatchSetChaptersRead(src, m, selectedChapters, false, detailChapters.size, aliasUrl)
                                    selectedChapterUrls = emptySet()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            DetailActionChip(
                                icon = Icons.Rounded.Favorite,
                                label = "Fav.",
                                active = false,
                                activeColor = Color(0xFFB33951),
                                onClick = {
                                    onBatchToggleChaptersFavorite(src, m, selectedChapters, aliasUrl)
                                    selectedChapterUrls = emptySet()
                                },
                                modifier = Modifier.weight(0.75f),
                            )
                            DetailActionChip(
                                icon = Icons.Rounded.Download,
                                label = "CBZ",
                                active = true,
                                activeColor = Color(0xFF0B4674),
                                onClick = {
                                    onBatchDownloadChaptersCbz(src, m, selectedChapters)
                                    selectedChapterUrls = emptySet()
                                },
                                modifier = Modifier.weight(0.75f),
                            )
                        }
                    }
                }
            }
        }

        // Dialog to rename a repository item without losing its original source title
        if (showEditTitleDialog && selectedManga != null && activeSource != null) {
            val m = detailManga ?: selectedManga
            val aliasUrl = selectedManga.url
            val saved = SavedExtensionItem.findMatching(savedItems, activeSource.id, m.url, aliasUrl, m.title)
            var titleDraft by remember(showEditTitleDialog, saved?.customTitle, m.title) {
                mutableStateOf(saved?.displayTitle ?: m.title)
            }
            AlertDialog(
                onDismissRequest = { showEditTitleDialog = false },
                containerColor = glass.menuSurfaceStrong,
                title = {
                    Text("Editar nombre", color = glass.menuText, fontWeight = FontWeight.SemiBold)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = titleDraft,
                            onValueChange = { titleDraft = it },
                            label = { Text("Nombre visible", color = glass.menuSecondaryText) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = glass.menuText,
                                unfocusedTextColor = glass.menuText,
                                cursorColor = MaterialTheme.colorScheme.primary,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = glass.menuBorder,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!saved?.customTitle.isNullOrBlank()) {
                            Text(
                                text = "Original del repositorio: ${m.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.menuSecondaryText,
                            )
                        }
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!saved?.customTitle.isNullOrBlank()) {
                            TextButton(onClick = {
                                onUpdateCustomTitle(activeSource, m, null, aliasUrl)
                                showEditTitleDialog = false
                            }) {
                                Text("Restaurar")
                            }
                        }
                        TextButton(onClick = { showEditTitleDialog = false }) {
                            Text("Cancelar", color = glass.menuSecondaryText)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onUpdateCustomTitle(activeSource, m, titleDraft.trim(), aliasUrl)
                            showEditTitleDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4674),
                            contentColor = Color.White,
                        ),
                    ) {
                        Text("Guardar")
                    }
                },
            )
        }

        if (showFullscreenCover && selectedManga != null && activeSource != null) {
            val m = detailManga ?: selectedManga
            val aliasUrl = selectedManga.url
            val saved = SavedExtensionItem.findMatching(savedItems, activeSource.id, m.url, aliasUrl, m.title)
            val displayTitle = saved?.displayTitle ?: m.title
            FullscreenCoverDialog(
                source = activeSource,
                thumbnailUrl = m.thumbnail_url,
                localCoverPath = saved?.localCoverPath,
                title = displayTitle,
                onDismiss = { showFullscreenCover = false },
            )
        }
    }
}

@Composable
private fun FullscreenCoverDialog(
    source: LoadedExtensionSource,
    thumbnailUrl: String?,
    localCoverPath: String?,
    title: String,
    onDismiss: () -> Unit,
) {
    val fullBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = source.id,
        key2 = thumbnailUrl,
        key3 = localCoverPath,
    ) {
        value = ExtensionManager.loadThumbnailBitmap(
            source = source.source,
            thumbnailUrl = thumbnailUrl,
            maxDimensionPx = 4096,
            localCoverPath = localCoverPath,
        )?.asImageBitmap()
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = if (nextScale > 1.01f) {
            offset + panChange
        } else {
            Offset.Zero
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xEB040A10))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onDismiss() },
                        onDoubleTap = {
                            if (scale > 1.1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.2f
                            }
                        },
                    )
                },
        ) {
            if (fullBitmap != null) {
                Image(
                    bitmap = fullBitmap!!,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .transformable(state = transformState),
                )
            } else {
                BookLoadingOrb(accentColor = Color.White)
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xAA061624))
                    .border(0.8.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                    .clickable(onClick = onDismiss),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cerrar portada",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
            )
        }
    }
}

@Composable
private fun DetailActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassPalette.current
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) activeColor else glass.menuText.copy(alpha = 0.08f))
            .border(
                width = 0.8.dp,
                color = if (active) Color.Transparent else glass.menuBorder,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Color.White else glass.menuText,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) Color.White else glass.menuText,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ExtensionCoverImage(
    source: LoadedExtensionSource,
    thumbnailUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
    localCoverPath: String? = null,
) {
    val bitmap: ImageBitmap? by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = source.id,
        key2 = thumbnailUrl,
        key3 = localCoverPath,
    ) {
        value = ExtensionManager.loadThumbnailBitmap(
            source = source.source,
            thumbnailUrl = thumbnailUrl,
            localCoverPath = localCoverPath,
        )?.asImageBitmap()
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.background(
                Brush.linearGradient(colors = listOf(Color(0xFF0B4674), Color(0xFF06233A)))
            ),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(10.dp),
            ) {
                Icon(
                    Icons.Rounded.Book,
                    contentDescription = null,
                    tint = Color(0x88E6F2FC),
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = title.take(20),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFE6F2FC),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun statusLabel(status: Int): String = when (status) {
    SManga.ONGOING -> "En publicación"
    SManga.COMPLETED -> "Completado"
    SManga.LICENSED -> "Licenciado"
    SManga.PUBLISHING_FINISHED -> "Publicación finalizada"
    SManga.CANCELLED -> "Cancelado"
    SManga.ON_HIATUS -> "En pausa"
    else -> "Estado desconocido"
}
