package app.lumen.epubreader.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import app.lumen.epubreader.ui.theme.LumenMotion
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lumen.epubreader.bridge.BookCategory
import app.lumen.epubreader.bridge.BookDetails
import app.lumen.epubreader.bridge.BookFormat
import app.lumen.epubreader.bridge.SearchResult
import app.lumen.epubreader.ui.components.BookLosingPagesLoader
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import app.lumen.epubreader.ui.theme.parseHexColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TocDrawerSheet(
    details: BookDetails,
    categories: List<BookCategory>,
    currentChapterIndex: Int,
    searchResults: List<SearchResult>,
    isSearching: Boolean,
    onSelectChapter: (Int, Int?) -> Unit,
    onAddBookmark: (String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onToggleFavorite: () -> Unit,
    onClassifyBook: () -> Unit,
    onSearch: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEpub = details.book.format == BookFormat.EPUB
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var bookmarkNote by remember { mutableStateOf("") }
    val tabs = remember(isEpub) {
        if (isEpub) listOf("Índice", "Marcadores", "Buscar", "Info")
        else listOf("Páginas", "Marcadores", "Info")
    }
    val activeTabName = tabs.getOrElse(selectedTab) { tabs.first() }

    val bookCategories = remember(details.book.categoryIds, categories) {
        val map = categories.associateBy { it.id }
        details.book.categoryIds.mapNotNull { map[it] }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glass.menuSurfaceStrong,
        contentColor = glass.menuText,
        scrimColor = Color(0x6604101B),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 600.dp)
                .padding(bottom = 18.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                Text(
                    text = details.book.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = details.book.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.menuSecondaryText,
                )
            }

            TabRow(
                selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp),
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                    )
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { LumenMotion.tabTransition(forward = targetState > initialState) },
                modifier = Modifier.weight(1f, fill = false),
                label = "toc_tab",
            ) { tabIdx ->
                val tabName = tabs.getOrElse(tabIdx) { tabs.first() }
                when (tabName) {
                "Índice", "Páginas" -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(details.toc) { item ->
                            val isActive = item.chapterIndex == currentChapterIndex
                            val hasOverlay = item.chapterIndex?.let { idx ->
                                details.spine.getOrNull(idx)?.mediaOverlayPath != null
                            } ?: false
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isActive) Color(0xFF0B4674).copy(alpha = 0.85f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        item.chapterIndex?.let { onSelectChapter(it, null) }
                                    }
                                    .padding(
                                        start = (14 + item.level * 14).dp,
                                        end = 14.dp,
                                        top = 12.dp,
                                        bottom = 12.dp,
                                    ),
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isActive) Color.White else glass.menuText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (hasOverlay) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Rounded.Headphones,
                                        contentDescription = "Audio integrado",
                                        tint = if (isActive) Color.White else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                "Marcadores" -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = bookmarkNote,
                                onValueChange = { bookmarkNote = it },
                                placeholder = { Text("Nota opcional…") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    onAddBookmark(bookmarkNote.trim())
                                    bookmarkNote = ""
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0B4674),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Guardar marcador", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (details.book.bookmarks.isEmpty()) {
                            Text(
                                text = "Aún no hay marcadores. Guarda un pasaje de este capítulo arriba.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.menuSecondaryText,
                                modifier = Modifier.padding(vertical = 20.dp),
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.heightIn(max = 360.dp),
                            ) {
                                items(details.book.bookmarks, key = { it.id }) { bm ->
                                    GlassSurface(
                                        shape = RoundedCornerShape(14.dp),
                                        onClick = { onSelectChapter(bm.chapterIndex, bm.blockIndex) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    bm.chapterTitle,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    bm.excerpt,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (bm.note.isNotEmpty()) {
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        bm.note,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = glass.menuSecondaryText,
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Eliminar marcador",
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

                "Buscar" -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                onSearch(it)
                            },
                            placeholder = { Text("Buscar dentro del libro…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (isSearching) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                BookLosingPagesLoader(size = 44.dp)
                            }
                        } else if (searchQuery.isNotBlank() && searchResults.isEmpty()) {
                            Text(
                                "No se encontraron coincidencias para “$searchQuery”.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.menuSecondaryText,
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.heightIn(max = 360.dp),
                            ) {
                                items(searchResults) { hit ->
                                    GlassSurface(
                                        shape = RoundedCornerShape(14.dp),
                                        onClick = { onSelectChapter(hit.chapterIndex, hit.blockIndex) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                hit.chapterTitle,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Spacer(Modifier.height(3.dp))
                                            val annotated = buildAnnotatedString {
                                                append(hit.snippet)
                                                val s = hit.matchStart.coerceIn(0, hit.snippet.length)
                                                val e = hit.matchEnd.coerceIn(s, hit.snippet.length)
                                                if (e > s) {
                                                    addStyle(
                                                        SpanStyle(
                                                            background = glass.playbackHighlightBg,
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                        s,
                                                        e,
                                                    )
                                                }
                                            }
                                            Text(annotated, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "Info" -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onToggleFavorite) {
                                Icon(
                                    imageVector = if (details.book.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (details.book.isFavorite) Color(0xFFFF6B6B) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (details.book.isFavorite) "En favoritos" else "Añadir a favoritos")
                            }
                            OutlinedButton(onClick = onClassifyBook) {
                                Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Clasificar")
                            }
                        }
                        if (bookCategories.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                bookCategories.forEach { cat ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(parseHexColor(cat.colorHex).copy(alpha = 0.85f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        MetaRow("Título", details.book.title)
                        MetaRow("Autor", details.book.author)
                        MetaRow("Formato", details.book.format.badge)
                        MetaRow("Idioma", details.book.language.uppercase())
                        details.book.publisher?.let { MetaRow("Editorial", it) }
                        MetaRow(if (isEpub) "Capítulos" else "Páginas", "${details.book.chapterCount}")
                        details.book.sourceUrl?.let { MetaRow("Enlace", it) }
                        if (isEpub) {
                            MetaRow(
                                "Audio integrado",
                                if (details.book.hasMediaOverlays) "Incluye pistas SMIL sincronizadas" else "Usa lectura en voz alta (TTS)"
                            )
                        }
                        if (details.book.fileSizeBytes > 0L) {
                            MetaRow(
                                "Tamaño",
                                String.format("%.1f KB", details.book.fileSizeBytes / 1024f)
                            )
                        }
                        details.book.description?.let { desc ->
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.menuSecondaryText,
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    val glass = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = glass.menuSecondaryText,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = glass.menuText,
        )
    }
}
