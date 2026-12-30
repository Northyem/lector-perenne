package app.lumen.epubreader.ui.library

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumen.epubreader.R
import app.lumen.epubreader.bridge.BookCategory
import app.lumen.epubreader.bridge.BookFormat
import app.lumen.epubreader.bridge.LibraryBook
import app.lumen.epubreader.extensions.LoadedExtensionSource
import app.lumen.epubreader.extensions.SavedExtensionItem
import app.lumen.epubreader.playback.PlaybackUiState
import app.lumen.epubreader.ui.components.BookInPlaceRefreshOrb
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.components.rememberInPlaceRefreshRowHeight
import app.lumen.epubreader.ui.extensions.ExtensionCoverImage
import app.lumen.epubreader.ui.reader.AppUiState
import app.lumen.epubreader.ui.reader.CatalogExtensionHit
import app.lumen.epubreader.ui.reader.LibraryFilter
import app.lumen.epubreader.ui.reader.RepoSearchHit
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import app.lumen.epubreader.ui.theme.LumenMotion
import app.lumen.epubreader.ui.theme.parseHexColor
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private sealed class HomeShelfEntry {
    abstract val sortKey: Long
    abstract val uniqueId: String

    data class Local(val book: LibraryBook) : HomeShelfEntry() {
        override val sortKey: Long get() = maxOf(book.lastOpenedEpoch, book.addedAtEpoch)
        override val uniqueId: String get() = "book::${book.id}"
    }

    data class Extension(val item: SavedExtensionItem) : HomeShelfEntry() {
        override val sortKey: Long get() = maxOf(item.lastOpenedEpoch, item.addedAtEpoch)
        override val uniqueId: String get() = "ext::${item.key}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: AppUiState,
    playbackState: PlaybackUiState,
    onImportClick: () -> Unit,
    onImportWebClick: () -> Unit,
    onOpenExtensionsClick: () -> Unit,
    onOpenUpdatesClick: () -> Unit,
    onOpenBook: (String) -> Unit,
    onDeleteBook: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenSavedExtension: (SavedExtensionItem) -> Unit,
    onToggleExtensionFavoriteByKey: (String) -> Unit,
    onClassifyExtensionByKey: (String) -> Unit,
    onRemoveExtensionFromHome: (String) -> Unit,
    onOpenRepoHit: (LoadedExtensionSource, SManga) -> Unit,
    onToggleRepoHitFavorite: (LoadedExtensionSource, SManga) -> Unit,
    onToggleRepoHitSaveHome: (LoadedExtensionSource, SManga) -> Unit,
    onOpenCatalogHit: (CatalogExtensionHit) -> Unit,
    onSelectFilter: (LibraryFilter) -> Unit,
    onOpenCategoryManager: () -> Unit,
    onClassifyBook: (LibraryBook) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onTriggerRepoSearch: () -> Unit,
    onRefreshHome: () -> Unit = {},
    onOpenBackupClick: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onResumePlayback: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    var pendingDelete by remember { mutableStateOf<LibraryBook?>(null) }
    var pendingRemoveExt by remember { mutableStateOf<SavedExtensionItem?>(null) }
    var showImportMenu by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }

    val categoryById = remember(state.categories) {
        state.categories.associateBy { it.id }
    }
    val sourcesById = remember(state.loadedExtensionSources) {
        state.loadedExtensionSources.associateBy { it.id }
    }

    val unseenUpdatesCount = remember(state.updateEntries, state.savedExtensionItems, state.updatesLastSeenAtMs) {
        state.updateEntries.count { entry ->
            val item = state.savedExtensionItems[entry.itemKey]
            item != null && (item.isFavorite || item.savedToHome) && entry.detectedAtMs > state.updatesLastSeenAtMs
        }
    }

    val homeExtensionItems = remember(state.savedExtensionItems) {
        state.savedExtensionItems.values
            .filter { it.savedToHome }
            .sortedByDescending { maxOf(it.lastOpenedEpoch, it.addedAtEpoch) }
    }

    val allEntries = remember(state.books, homeExtensionItems) {
        buildList<HomeShelfEntry> {
            state.books.forEach { add(HomeShelfEntry.Local(it)) }
            homeExtensionItems.forEach { add(HomeShelfEntry.Extension(it)) }
        }.sortedByDescending { it.sortKey }
    }

    val filteredEntries = remember(allEntries, state.libraryQuery, state.selectedFilter) {
        val byFilter = when (val f = state.selectedFilter) {
            LibraryFilter.All -> allEntries
            LibraryFilter.Favorites -> allEntries.filter { entry ->
                when (entry) {
                    is HomeShelfEntry.Local -> entry.book.isFavorite
                    is HomeShelfEntry.Extension -> entry.item.isFavorite
                }
            }
            LibraryFilter.Unclassified -> allEntries.filter { entry ->
                when (entry) {
                    is HomeShelfEntry.Local -> entry.book.categoryIds.isEmpty()
                    is HomeShelfEntry.Extension -> entry.item.categoryIds.isEmpty()
                }
            }
            is LibraryFilter.Category -> allEntries.filter { entry ->
                when (entry) {
                    is HomeShelfEntry.Local -> entry.book.categoryIds.contains(f.categoryId)
                    is HomeShelfEntry.Extension -> entry.item.categoryIds.contains(f.categoryId)
                }
            }
        }
        val q = state.libraryQuery.trim().lowercase()
        if (q.isEmpty()) byFilter
        else byFilter.filter { entry ->
            when (entry) {
                is HomeShelfEntry.Local ->
                    entry.book.title.lowercase().contains(q) || entry.book.author.lowercase().contains(q)
                is HomeShelfEntry.Extension ->
                    entry.item.displayTitle.lowercase().contains(q) ||
                        entry.item.title.lowercase().contains(q) ||
                        entry.item.author.lowercase().contains(q) ||
                        entry.item.extensionName.lowercase().contains(q)
            }
        }
    }

    val totalCount = allEntries.size
    val favoritesCount = remember(allEntries) {
        allEntries.count {
            when (it) {
                is HomeShelfEntry.Local -> it.book.isFavorite
                is HomeShelfEntry.Extension -> it.item.isFavorite
            }
        }
    }
    val unclassifiedCount = remember(allEntries) {
        allEntries.count {
            when (it) {
                is HomeShelfEntry.Local -> it.book.categoryIds.isEmpty()
                is HomeShelfEntry.Extension -> it.item.categoryIds.isEmpty()
            }
        }
    }

    val continueEntry = allEntries.firstOrNull()
    val hasRepoQuery = state.libraryQuery.trim().length >= 2

    val selectedFilterLabel = when (val f = state.selectedFilter) {
        LibraryFilter.All -> "Todos ($totalCount)"
        LibraryFilter.Favorites -> "Favoritos ($favoritesCount)"
        LibraryFilter.Unclassified -> "Sin clasificar ($unclassifiedCount)"
        is LibraryFilter.Category -> {
            val cat = categoryById[f.categoryId]
            val cCount = allEntries.count {
                when (it) {
                    is HomeShelfEntry.Local -> it.book.categoryIds.contains(f.categoryId)
                    is HomeShelfEntry.Extension -> it.item.categoryIds.contains(f.categoryId)
                }
            }
            "${cat?.name ?: "Clasificación"} ($cCount)"
        }
    }
    val selectedCategoryDotColor: Color? = when (val f = state.selectedFilter) {
        is LibraryFilter.Category -> categoryById[f.categoryId]?.let { parseHexColor(it.colorHex) }
        else -> null
    }

    val collectionTitle = when (val f = state.selectedFilter) {
        LibraryFilter.All -> "Colección"
        LibraryFilter.Favorites -> "Favoritos (${filteredEntries.size})"
        LibraryFilter.Unclassified -> "Sin clasificar (${filteredEntries.size})"
        is LibraryFilter.Category -> "${categoryById[f.categoryId]?.name ?: "Clasificación"} (${filteredEntries.size})"
    }

    val pullRefreshState = rememberPullToRefreshState()
    val searchFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var isSearchFocused by remember { mutableStateOf(false) }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var searchBarCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var filterPillWidthPx by remember { mutableIntStateOf(0) }

    BackHandler(enabled = showImportMenu || showFilterMenu) {
        showImportMenu = false
        showFilterMenu = false
    }
    BackHandler(enabled = isSearchFocused && state.libraryQuery.isEmpty() && !showImportMenu && !showFilterMenu) {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    // Full-screen container: intentionally NO navigationBarsPadding() so grid items visibly scroll behind the bottom edge.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .onGloballyPositioned { rootCoords = it }
            .pointerInput(isSearchFocused) {
                if (!isSearchFocused) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val root = rootCoords?.takeIf { it.isAttached }
                    val sb = searchBarCoords?.takeIf { it.isAttached }
                    val bounds: Rect? = if (root != null && sb != null) {
                        runCatching { root.localBoundingBoxOf(sb, clipBounds = false) }.getOrNull()
                    } else null
                    if (bounds == null || !bounds.contains(down.position)) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                }
            },
    ) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshingHome,
            onRefresh = onRefreshHome,
            state = pullRefreshState,
            indicator = {},
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 152.dp),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 12.dp,
                    bottom = if (continueEntry != null) 168.dp else 88.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Lector Perenne",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = glass.menuText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0B4674)),
                                )
                                Text(
                                    text = "$totalCount ${if (totalCount == 1) "título" else "títulos"} · Leer es vivir.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.menuSecondaryText,
                                )
                            }
                        }

                        // Upper-right controls: Import files/web links right next to Customization
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassSurface(
                                shape = RoundedCornerShape(22.dp),
                                strong = true,
                                onClick = {
                                    showFilterMenu = false
                                    showImportMenu = !showImportMenu
                                },
                                modifier = Modifier.height(42.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .background(Color(0xFF0B4674))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Importar archivos o repositorio web",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Importar",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                    )
                                }
                            }
                            GlassSurface(
                                shape = CircleShape,
                                onClick = onOpenSettings,
                                modifier = Modifier.size(42.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Palette,
                                        contentDescription = "Personalización y apariencia",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Snug centered compact search pill lowered for symmetrical top/bottom breathing room;
                    // smoothly expands to full width on tap and collapses on tap outside or clear.
                    val isSearchExpanded = isSearchFocused || state.libraryQuery.isNotEmpty()
                    val searchWidthFraction by animateFloatAsState(
                        targetValue = if (isSearchExpanded) 1f else 0.54f,
                        animationSpec = LumenMotion.expandSpec(durationMillis = 390),
                        label = "search_bar_width",
                    )
                    val searchContentBias by animateFloatAsState(
                        targetValue = if (isSearchExpanded) -1f else 0f,
                        animationSpec = LumenMotion.expandSpec(durationMillis = 390),
                        label = "search_content_bias",
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassSurface(
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .widthIn(min = 196.dp)
                                .fillMaxWidth(searchWidthFraction)
                                .height(46.dp)
                                .onGloballyPositioned { coords ->
                                    searchBarCoords = coords
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    searchFocusRequester.requestFocus()
                                    keyboardController?.show()
                                },
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                BasicTextField(
                                    value = state.libraryQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = glass.menuText),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = {
                                        onTriggerRepoSearch()
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .focusRequester(searchFocusRequester)
                                        .onFocusChanged { isSearchFocused = it.isFocused },
                                    decorationBox = { innerTextField ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(
                                                    start = if (isSearchExpanded) 16.dp else 12.dp,
                                                    end = if (state.libraryQuery.isNotEmpty()) 44.dp else 12.dp,
                                                ),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                modifier = Modifier
                                                    .align(BiasAlignment(searchContentBias, 0f))
                                                    .then(
                                                        if (state.libraryQuery.isNotEmpty()) Modifier.fillMaxWidth() else Modifier
                                                    ),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Search,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Box(
                                                    contentAlignment = Alignment.CenterStart,
                                                    modifier = if (state.libraryQuery.isNotEmpty()) {
                                                        Modifier.weight(1f)
                                                    } else {
                                                        Modifier.defaultMinSize(minWidth = 2.dp)
                                                    },
                                                ) {
                                                    if (state.libraryQuery.isEmpty()) {
                                                        Text(
                                                            text = "Buscar en biblioteca",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = glass.menuSecondaryText,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                            }
                                        }
                                    },
                                )

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isSearchExpanded,
                                    enter = fadeIn(LumenMotion.fluidSpec(260)),
                                    exit = fadeOut(LumenMotion.fluidSpec(180)),
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 2.dp),
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (state.libraryQuery.isNotEmpty()) {
                                                onSearchQueryChange("")
                                            } else {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                            }
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Limpiar búsqueda",
                                            tint = glass.menuText,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val isUnifiedLoading = state.isRefreshingHome || state.isRepoSearching

            // Single unified loading animation centered directly below the search bar during search
            if (hasRepoQuery) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val searchLoaderH = rememberInPlaceRefreshRowHeight(
                        state = pullRefreshState,
                        isRefreshing = isUnifiedLoading,
                        collapsedHeight = 0.dp,
                        expandedHeight = 62.dp,
                    )
                    if (searchLoaderH > 1.dp) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = searchLoaderH),
                        ) {
                            BookInPlaceRefreshOrb(
                                state = pullRefreshState,
                                isRefreshing = isUnifiedLoading,
                            )
                        }
                    }
                }
            }

            if (filteredEntries.isEmpty() && !hasRepoQuery) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val refreshRowH = rememberInPlaceRefreshRowHeight(
                        state = pullRefreshState,
                        isRefreshing = isUnifiedLoading,
                        collapsedHeight = 0.dp,
                        expandedHeight = 58.dp,
                    )
                    if (refreshRowH > 1.dp) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = refreshRowH),
                        ) {
                            BookInPlaceRefreshOrb(
                                state = pullRefreshState,
                                isRefreshing = isUnifiedLoading,
                            )
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    GlassSurface(
                        shape = RoundedCornerShape(glass.menuCornerRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(28.dp),
                        ) {
                            Icon(
                                imageVector = when (state.selectedFilter) {
                                    LibraryFilter.Favorites -> Icons.Rounded.FavoriteBorder
                                    else -> Icons.Rounded.Book
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = when {
                                    state.libraryQuery.isNotBlank() -> "No hay coincidencias locales"
                                    state.selectedFilter == LibraryFilter.Favorites -> "Aún no tienes favoritos"
                                    state.selectedFilter == LibraryFilter.Unclassified -> "Todo está clasificado"
                                    state.selectedFilter is LibraryFilter.Category -> "Esta clasificación está vacía"
                                    else -> "Tu estantería te espera"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.menuText,
                            )
                            Text(
                                text = when {
                                    state.selectedFilter == LibraryFilter.Favorites ->
                                        "Toca el corazón en cualquier libro o publicación para tenerlo siempre a mano."
                                    state.selectedFilter is LibraryFilter.Category ->
                                        "Toca el icono de etiqueta en un elemento para asignarlo aquí."
                                    else ->
                                        "Importa EPUB, PDF, CBZ o CBR, abre un repositorio web o guarda títulos desde tus extensiones."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.menuSecondaryText,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (state.selectedFilter == LibraryFilter.All) {
                                    Button(
                                        onClick = onImportClick,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF0B4674),
                                            contentColor = Color.White,
                                        ),
                                    ) {
                                        Text("Importar archivos")
                                    }
                                    OutlinedButton(onClick = onImportWebClick) {
                                        Text("Enlace web", color = glass.menuText)
                                    }
                                } else {
                                    OutlinedButton(onClick = { onSelectFilter(LibraryFilter.All) }) {
                                        Text("Ver todos", color = glass.menuText)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (filteredEntries.isNotEmpty()) {
                item(key = "collection_header", span = { GridItemSpan(maxLineSpan) }) {
                    val orbSlotHeight by animateDpAsState(
                        targetValue = if (!hasRepoQuery) {
                            val frac = if (isUnifiedLoading) 1f else pullRefreshState.distanceFraction.coerceIn(0f, 1f)
                            62.dp * frac
                        } else {
                            0.dp
                        },
                        animationSpec = LumenMotion.fluidSpring(dampingRatio = 0.90f, stiffness = 260f),
                        label = "home_orb_slot_height",
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (!hasRepoQuery && (orbSlotHeight > 0.5.dp || isUnifiedLoading)) {
                            val progress = (orbSlotHeight / 62.dp).coerceIn(0f, 1f)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(orbSlotHeight)
                                    .padding(bottom = 8.dp * progress),
                            ) {
                                BookInPlaceRefreshOrb(
                                    state = pullRefreshState,
                                    isRefreshing = isUnifiedLoading,
                                )
                            }
                        }
                        Text(
                            text = if (state.libraryQuery.isBlank()) collectionTitle else "En tu inicio (${filteredEntries.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = glass.menuSecondaryText,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 20.dp),
                        )
                    }
                }

                items(filteredEntries, key = { it.uniqueId }) { entry ->
                    Box(
                        modifier = Modifier.animateItem(
                            fadeInSpec = LumenMotion.fluidSpec(320),
                            placementSpec = LumenMotion.fluidSpring(dampingRatio = 0.88f, stiffness = 260f),
                            fadeOutSpec = LumenMotion.fluidSpec(220),
                        ),
                    ) {
                        when (entry) {
                            is HomeShelfEntry.Local -> {
                                val book = entry.book
                                val bookCats = book.categoryIds.mapNotNull { categoryById[it] }
                                LibraryBookCard(
                                    book = book,
                                    categories = bookCats,
                                    onOpen = { onOpenBook(book.id) },
                                    onToggleFavorite = { onToggleFavorite(book.id) },
                                    onClassify = { onClassifyBook(book) },
                                    onRequestDelete = { pendingDelete = book },
                                )
                            }
                            is HomeShelfEntry.Extension -> {
                                val item = entry.item
                                val itemCats = item.categoryIds.mapNotNull { categoryById[it] }
                                SavedExtensionCard(
                                    item = item,
                                    source = sourcesById[item.sourceId],
                                    categories = itemCats,
                                    onOpen = { onOpenSavedExtension(item) },
                                    onToggleFavorite = { onToggleExtensionFavoriteByKey(item.key) },
                                    onClassify = { onClassifyExtensionByKey(item.key) },
                                    onRequestRemove = { pendingRemoveExt = item },
                                )
                            }
                        }
                    }
                }
            }

            // Live search results inside added repositories (cached index.pb catalogs + installed extensions)
            if (hasRepoQuery) {
                if (state.catalogSearchHits.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "Extensiones en catálogos guardados (${state.catalogSearchHits.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = glass.menuSecondaryText,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    items(
                        state.catalogSearchHits,
                        key = { "cat::${it.catalogUrl}::${it.extension.packageName}" },
                        span = { GridItemSpan(maxLineSpan) },
                    ) { hit ->
                        GlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            onClick = { onOpenCatalogHit(hit) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = LumenMotion.fluidSpec(320),
                                    placementSpec = LumenMotion.fluidSpring(0.88f, 260f),
                                    fadeOutSpec = LumenMotion.fluidSpec(220),
                                ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Extension,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = hit.extension.name.ifBlank { hit.extension.packageName },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = glass.menuText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${hit.catalogName} · v${hit.extension.versionName.ifBlank { "?" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.menuSecondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text("Abrir", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                if (!state.isRepoSearching || state.repoSearchHits.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = when {
                                state.loadedExtensionSources.isEmpty() -> "Repositorios: sin extensiones instaladas"
                                else -> "En extensiones instaladas (${state.repoSearchHits.size})"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = glass.menuSecondaryText,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }

                items(
                    state.repoSearchHits,
                    key = { "hit::${it.source.id}::${it.manga.url}" },
                ) { hit ->
                    val saved = SavedExtensionItem.findMatching(
                        items = state.savedExtensionItems,
                        sourceId = hit.source.id,
                        primaryUrl = hit.manga.url,
                        title = hit.manga.title,
                    )
                    Box(
                        modifier = Modifier.animateItem(
                            fadeInSpec = LumenMotion.fluidSpec(320),
                            placementSpec = LumenMotion.fluidSpring(0.88f, 260f),
                            fadeOutSpec = LumenMotion.fluidSpec(220),
                        ),
                    ) {
                        RepoSearchHitCard(
                            hit = hit,
                            isLiked = saved?.isFavorite == true,
                            isSavedHome = saved?.savedToHome == true,
                            titleOverride = saved?.displayTitle,
                            onOpen = { onOpenRepoHit(hit.source, hit.manga) },
                            onToggleLike = { onToggleRepoHitFavorite(hit.source, hit.manga) },
                            onToggleSaveHome = { onToggleRepoHitSaveHome(hit.source, hit.manga) },
                        )
                    }
                }

                if (!state.isRepoSearching && state.loadedExtensionSources.isNotEmpty() && state.repoSearchHits.isEmpty() && state.catalogSearchHits.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        GlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "No se encontraron títulos en los repositorios añadidos para “${state.libraryQuery.trim()}”.",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.menuSecondaryText,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
            }
        }

        // Floating bar row sitting directly above Continue Reading: Updates on the left,
        // classification dropdown symmetrically centered in the middle, options on the right.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val hasUpdates = unseenUpdatesCount > 0
                GlassSurface(
                    shape = CircleShape,
                    strong = true,
                    onClick = onOpenUpdatesClick,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Update,
                            contentDescription = "Actualizaciones",
                            tint = if (hasUpdates) MaterialTheme.colorScheme.primary else glass.menuText,
                            modifier = Modifier.size(19.dp),
                        )
                        if (hasUpdates) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 7.dp, end = 7.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF4FC3F7))
                                    .border(1.dp, glass.menuSurfaceStrong, CircleShape),
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                ) {
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        strong = true,
                        onClick = {
                            showImportMenu = false
                            showFilterMenu = !showFilterMenu
                        },
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .onSizeChanged { if (it.width > 0) filterPillWidthPx = it.width },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            when {
                                selectedCategoryDotColor != null -> Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(selectedCategoryDotColor),
                                )
                                state.selectedFilter == LibraryFilter.Favorites -> Icon(
                                    Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    tint = Color(0xFFFF6B6B),
                                    modifier = Modifier.size(16.dp),
                                )
                                else -> Icon(
                                    Icons.AutoMirrored.Rounded.Label,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = selectedFilterLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = glass.menuText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                imageVector = if (showFilterMenu) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Desplegar clasificaciones",
                                tint = glass.menuSecondaryText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                GlassSurface(
                    shape = CircleShape,
                    strong = true,
                    onClick = onOpenCategoryManager,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Gestionar clasificaciones",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (continueEntry != null) {
                when (continueEntry) {
                    is HomeShelfEntry.Local -> {
                        val b = continueEntry.book
                        val prefix = when (b.format) {
                            BookFormat.EPUB, BookFormat.PDF -> "NL · "
                            BookFormat.CBZ, BookFormat.CBR -> "CM · "
                            BookFormat.WEB_GALLERY -> "MG · "
                        }
                        FloatingContinueReadingBar(
                            title = b.title,
                            author = b.author,
                            progress = b.position.overallProgress,
                            statusPrefix = prefix,
                            showListenButton = b.format == BookFormat.EPUB,
                            isPlayingThisBook = playbackState.isPlaying && playbackState.bookId == b.id,
                            coverContent = {
                                BookCoverImage(
                                    coverPath = b.coverFilePath,
                                    title = b.title,
                                    modifier = Modifier
                                        .width(42.dp)
                                        .height(62.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                            },
                            onOpen = { onOpenBook(b.id) },
                            onListen = {
                                if (playbackState.bookId == b.id) {
                                    onResumePlayback()
                                }
                                onOpenBook(b.id)
                            },
                        )
                    }
                    is HomeShelfEntry.Extension -> {
                        val item = continueEntry.item
                        FloatingContinueReadingBar(
                            title = item.displayTitle,
                            author = item.author.ifBlank { item.extensionName },
                            progress = item.overallProgress,
                            statusPrefix = "MG · ",
                            showListenButton = false,
                            isPlayingThisBook = false,
                            coverContent = {
                                val src = sourcesById[item.sourceId]
                                if (src != null) {
                                    ExtensionCoverImage(
                                        source = src,
                                        thumbnailUrl = item.thumbnailUrl,
                                        localCoverPath = item.localCoverPath,
                                        title = item.displayTitle,
                                        modifier = Modifier
                                            .width(42.dp)
                                            .height(62.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                } else {
                                    BookCoverImage(
                                        coverPath = item.localCoverPath,
                                        title = item.displayTitle,
                                        modifier = Modifier
                                            .width(42.dp)
                                            .height(62.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                }
                            },
                            onOpen = { onOpenSavedExtension(item) },
                            onListen = {},
                        )
                    }
                }
            }
        }

        // Tap-outside translucent scrim for floating menus
        androidx.compose.animation.AnimatedVisibility(
            visible = showImportMenu || showFilterMenu,
            enter = fadeIn(LumenMotion.fluidSpec(220)),
            exit = fadeOut(LumenMotion.fluidSpec(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.16f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        showImportMenu = false
                        showFilterMenu = false
                    },
            )
        }

        // Symmetrical full-width Import popup aligned cleanly with the 18dp grid edges
        androidx.compose.animation.AnimatedVisibility(
            visible = showImportMenu,
            enter = LumenMotion.topBarEnter,
            exit = LumenMotion.topBarExit,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp, start = 18.dp, end = 18.dp),
        ) {
            GlassSurface(
                shape = RoundedCornerShape(glass.menuCornerRadius.coerceIn(18.dp, 24.dp)),
                strong = true,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                ) {
                    ImportMenuTile(
                        icon = Icons.Rounded.FolderOpen,
                        label = "Local",
                        onClick = {
                            showImportMenu = false
                            onImportClick()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    ImportMenuTile(
                        icon = Icons.Rounded.Language,
                        label = "Internet",
                        onClick = {
                            showImportMenu = false
                            onImportWebClick()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    ImportMenuTile(
                        icon = Icons.Rounded.Restore,
                        label = "Recuperación",
                        onClick = {
                            showImportMenu = false
                            onOpenBackupClick()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Perfectly centered Classification filter popup sized just slightly wider than its trigger pill
        val filterDensity = LocalDensity.current
        val filterPillWidthDp = with(filterDensity) { filterPillWidthPx.toDp() }
        val minFilterMenuWidth = if (filterPillWidthPx > 0) {
            (filterPillWidthDp + 24.dp).coerceIn(174.dp, 212.dp)
        } else {
            184.dp
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = showFilterMenu,
            enter = LumenMotion.bottomBarEnter,
            exit = LumenMotion.bottomBarExit,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    bottom = if (continueEntry != null) 144.dp else 62.dp,
                    start = 24.dp,
                    end = 24.dp,
                ),
        ) {
            GlassSurface(
                shape = RoundedCornerShape(glass.menuCornerRadius.coerceIn(18.dp, 24.dp)),
                strong = true,
                tonalElevation = 4.dp,
                modifier = Modifier.widthIn(min = minFilterMenuWidth, max = 236.dp),
            ) {
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                ) {
                    LibraryFilterMenuRow(
                        label = "Todos ($totalCount)",
                        selected = state.selectedFilter == LibraryFilter.All,
                        accentColor = glass.menuText,
                        leading = {
                            Icon(
                                Icons.Rounded.Book,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp),
                            )
                        },
                        onClick = {
                            showFilterMenu = false
                            onSelectFilter(LibraryFilter.All)
                        },
                    )
                    LibraryFilterMenuRow(
                        label = "Favoritos ($favoritesCount)",
                        selected = state.selectedFilter == LibraryFilter.Favorites,
                        accentColor = glass.menuText,
                        leading = {
                            Icon(
                                Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = Color(0xFFFF6B6B),
                                modifier = Modifier.size(17.dp),
                            )
                        },
                        onClick = {
                            showFilterMenu = false
                            onSelectFilter(LibraryFilter.Favorites)
                        },
                    )
                    if (state.categories.isNotEmpty()) {
                        LibraryFilterMenuRow(
                            label = "Sin clasificar ($unclassifiedCount)",
                            selected = state.selectedFilter == LibraryFilter.Unclassified,
                            accentColor = glass.menuText,
                            leading = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Label,
                                    contentDescription = null,
                                    tint = glass.menuSecondaryText,
                                    modifier = Modifier.size(17.dp),
                                )
                            },
                            onClick = {
                                showFilterMenu = false
                                onSelectFilter(LibraryFilter.Unclassified)
                            },
                        )
                        HorizontalDivider(
                            color = glass.menuBorder.copy(alpha = 0.45f),
                            modifier = Modifier.padding(vertical = 4.dp, horizontal = 12.dp),
                        )
                        state.categories.forEach { cat ->
                            val isSel = state.selectedFilter == LibraryFilter.Category(cat.id)
                            val cCount = allEntries.count {
                                when (it) {
                                    is HomeShelfEntry.Local -> it.book.categoryIds.contains(cat.id)
                                    is HomeShelfEntry.Extension -> it.item.categoryIds.contains(cat.id)
                                }
                            }
                            LibraryFilterMenuRow(
                                label = "${cat.name} ($cCount)",
                                selected = isSel,
                                accentColor = glass.menuText,
                                leading = {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(parseHexColor(cat.colorHex)),
                                    )
                                },
                                onClick = {
                                    showFilterMenu = false
                                    onSelectFilter(LibraryFilter.Category(cat.id))
                                },
                            )
                        }
                    }
                    HorizontalDivider(
                        color = glass.menuBorder.copy(alpha = 0.45f),
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 12.dp),
                    )
                    LibraryFilterMenuRow(
                        label = if (state.categories.isEmpty()) "Crear clasificaciones" else "Gestionar clasificaciones",
                        selected = false,
                        accentColor = MaterialTheme.colorScheme.primary,
                        leading = {
                            Icon(
                                imageVector = if (state.categories.isEmpty()) Icons.Rounded.Add else Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp),
                            )
                        },
                        onClick = {
                            showFilterMenu = false
                            onOpenCategoryManager()
                        },
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = glass.menuSurfaceStrong,
            titleContentColor = glass.menuText,
            textContentColor = glass.menuSecondaryText,
            title = { Text("¿Eliminar libro?") },
            text = {
                Text("¿Quitar “${target.title}” y sus marcadores de tu biblioteca personal? El archivo original no se borrará.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteBook(target.id)
                        pendingDelete = null
                    }
                ) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancelar", color = glass.menuText)
                }
            },
        )
    }

    pendingRemoveExt?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemoveExt = null },
            containerColor = glass.menuSurfaceStrong,
            titleContentColor = glass.menuText,
            textContentColor = glass.menuSecondaryText,
            title = { Text("¿Quitar del inicio?") },
            text = {
                Text("¿Quitar “${target.title}” de la pantalla de inicio? Tu progreso y descargas CBZ se conservarán en la extensión.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveExtensionFromHome(target.key)
                        pendingRemoveExt = null
                    }
                ) {
                    Text("Quitar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveExt = null }) {
                    Text("Cancelar", color = glass.menuText)
                }
            },
        )
    }
}

@Composable
private fun ImportMenuTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassPalette.current
    val tileShape = RoundedCornerShape((glass.menuCornerRadius - 6.dp).coerceIn(14.dp, 18.dp))
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
        modifier = modifier
            .clip(tileShape)
            .background(glass.menuText.copy(alpha = 0.06f))
            .border(0.8.dp, glass.menuBorder, tileShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = glass.menuText,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun LibraryFilterMenuRow(
    label: String,
    selected: Boolean,
    accentColor: Color,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(18.dp),
        ) {
            leading()
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = accentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun FloatingContinueReadingBar(
    title: String,
    author: String,
    progress: Float,
    statusPrefix: String,
    showListenButton: Boolean,
    isPlayingThisBook: Boolean,
    coverContent: @Composable () -> Unit,
    onOpen: () -> Unit,
    onListen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassPalette.current
    val pct = (progress * 100f).roundToInt().coerceIn(0, 100)

    GlassSurface(
        shape = RoundedCornerShape(glass.menuCornerRadius),
        strong = true,
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            coverContent()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (pct > 0) "${statusPrefix}Continuar leyendo · $pct%" else "${statusPrefix}Listo para leer",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = glass.menuText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = author,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.menuSecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = glass.menuBorder.copy(alpha = 0.45f),
                )
            }

            val buttonCorner = (glass.menuCornerRadius - 7.dp).coerceIn(10.dp, 18.dp)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxHeight(),
            ) {
                if (showListenButton) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .width(52.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(buttonCorner))
                            .background(
                                if (isPlayingThisBook) Color(0xFF0B4674)
                                else glass.menuText.copy(alpha = 0.12f)
                            )
                            .border(
                                width = 0.8.dp,
                                color = glass.menuBorder,
                                shape = RoundedCornerShape(buttonCorner),
                            )
                            .clickable(onClick = onListen),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ear),
                            contentDescription = "Escuchar",
                            tint = if (isPlayingThisBook) Color.White else glass.menuText,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Escuchar",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isPlayingThisBook) Color.White else glass.menuText,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .width(70.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(buttonCorner))
                        .background(Color(0xFF0B4674))
                        .clickable(onClick = onOpen),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_open_book),
                        contentDescription = "Continuar leyendo",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Leer",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun LibraryBookCard(
    book: LibraryBook,
    categories: List<BookCategory>,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onClassify: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val pct = (book.position.overallProgress * 100f).roundToInt().coerceIn(0, 100)
    GlassSurface(
        shape = RoundedCornerShape(glass.menuCornerRadius.coerceAtMost(24.dp)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(glass.menuCornerRadius.coerceAtMost(24.dp)))
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onRequestDelete,
            ),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(15.dp)),
            ) {
                BookCoverImage(
                    coverPath = book.coverFilePath,
                    title = book.title,
                    modifier = Modifier.fillMaxSize(),
                )

                CardMiniCircleButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Icon(
                        imageVector = if (book.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (book.isFavorite) "Quitar de favoritos" else "Marcar como favorito",
                        tint = if (book.isFavorite) Color(0xFFFF6B6B) else Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }

                val cornerLabel = when (book.format) {
                    BookFormat.EPUB, BookFormat.PDF -> "NL"
                    BookFormat.CBZ, BookFormat.CBR -> "CM"
                    BookFormat.WEB_GALLERY -> "MG"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xB80B4674))
                        .border(0.7.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    if (book.hasMediaOverlays) {
                        Icon(
                            Icons.Rounded.Headphones,
                            contentDescription = "Audio integrado",
                            tint = Color.White,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                    Text(
                        text = cornerLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                ) {
                    CardMiniCircleButton(onClick = onClassify) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Label,
                            contentDescription = "Clasificar libro",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    CardMiniCircleButton(onClick = onRequestDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Eliminar libro",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = glass.menuText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = book.author,
                style = MaterialTheme.typography.bodySmall,
                color = glass.menuSecondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            CategoryBadgesRow(categories)
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LinearProgressIndicator(
                    progress = { book.position.overallProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .weight(1f)
                        .height(3.5.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = glass.menuBorder.copy(alpha = 0.45f),
                )
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.menuSecondaryText,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedExtensionCard(
    item: SavedExtensionItem,
    source: LoadedExtensionSource?,
    categories: List<BookCategory>,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onClassify: () -> Unit,
    onRequestRemove: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val pct = (item.overallProgress * 100f).roundToInt().coerceIn(0, 100)
    val offlineCount = item.downloadedCount

    GlassSurface(
        shape = RoundedCornerShape(glass.menuCornerRadius.coerceAtMost(24.dp)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(glass.menuCornerRadius.coerceAtMost(24.dp)))
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onRequestRemove,
            ),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(15.dp)),
            ) {
                if (source != null) {
                    ExtensionCoverImage(
                        source = source,
                        thumbnailUrl = item.thumbnailUrl,
                        localCoverPath = item.localCoverPath,
                        title = item.displayTitle,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    BookCoverImage(
                        coverPath = item.localCoverPath,
                        title = item.displayTitle,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                CardMiniCircleButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Icon(
                        imageVector = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Me gusta",
                        tint = if (item.isFavorite) Color(0xFFFF6B6B) else Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (offlineCount > 0) Color(0xCC2D6A4F) else Color(0xB80B4674))
                        .border(0.7.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "MG",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                ) {
                    CardMiniCircleButton(onClick = onClassify) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Label,
                            contentDescription = "Añadir a categorías",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    CardMiniCircleButton(onClick = onRequestRemove) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Quitar del inicio",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = item.displayTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = glass.menuText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.author.ifBlank { item.extensionName },
                style = MaterialTheme.typography.bodySmall,
                color = glass.menuSecondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            CategoryBadgesRow(categories)
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LinearProgressIndicator(
                    progress = { item.overallProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .weight(1f)
                        .height(3.5.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = glass.menuBorder.copy(alpha = 0.45f),
                )
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.menuSecondaryText,
                )
            }
        }
    }
}

@Composable
private fun RepoSearchHitCard(
    hit: RepoSearchHit,
    isLiked: Boolean,
    isSavedHome: Boolean,
    titleOverride: String? = null,
    onOpen: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleSaveHome: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val shownTitle = titleOverride?.takeIf { it.isNotBlank() } ?: hit.manga.title
    GlassSurface(
        shape = RoundedCornerShape(glass.menuCornerRadius.coerceAtMost(22.dp)),
        onClick = onOpen,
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
                    source = hit.source,
                    thumbnailUrl = hit.manga.thumbnail_url,
                    title = shownTitle,
                    modifier = Modifier.fillMaxSize(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp),
                ) {
                    CardMiniCircleButton(onClick = onToggleLike) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Me gusta",
                            tint = if (isLiked) Color(0xFFFF6B6B) else Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    CardMiniCircleButton(onClick = onToggleSaveHome) {
                        Icon(
                            imageVector = if (isSavedHome) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                            contentDescription = "Guardar en inicio",
                            tint = if (isSavedHome) Color(0xFF90CAF9) else Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = shownTitle,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = glass.menuText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = hit.source.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CategoryBadgesRow(categories: List<BookCategory>) {
    val glass = LocalGlassPalette.current
    Spacer(Modifier.height(6.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (categories.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                categories.take(2).forEach { cat ->
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(8.dp))
                            .background(parseHexColor(cat.colorHex).copy(alpha = 0.88f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = cat.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (categories.size > 2) {
                    Text(
                        text = "+${categories.size - 2}",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.menuSecondaryText,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private val bookCoverThumbnailCache = android.util.LruCache<String, ImageBitmap>(48)

private fun decodeCoverThumbnail(path: String, maxDimPx: Int = 512): ImageBitmap? {
    bookCoverThumbnailCache.get(path)?.let { return it }
    val file = File(path)
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    var w = bounds.outWidth
    var h = bounds.outHeight
    while (w / 2 >= maxDimPx || h / 2 >= maxDimPx) {
        sample *= 2
        w /= 2
        h /= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
    }
    val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap() ?: return null
    bookCoverThumbnailCache.put(path, decoded)
    return decoded
}

@Composable
fun BookCoverImage(
    coverPath: String?,
    title: String,
    modifier: Modifier = Modifier,
) {
    val cachedImmediate = remember(coverPath) { coverPath?.let { bookCoverThumbnailCache.get(it) } }
    val bitmap: ImageBitmap? by produceState<ImageBitmap?>(initialValue = cachedImmediate, key1 = coverPath) {
        if (value != null || coverPath == null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching { decodeCoverThumbnail(coverPath) }.getOrNull()
        }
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
            modifier = modifier.background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0B4674), Color(0xFF06233A)),
                )
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title.take(18),
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFFE6F2FC),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Composable
private fun CardMiniCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(Color(0x4506101B))
            .border(0.8.dp, Color.White.copy(alpha = 0.65f), CircleShape)
            .clickable(onClick = onClick),
    ) {
        content()
    }
}
