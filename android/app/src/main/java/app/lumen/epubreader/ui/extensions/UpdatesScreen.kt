package app.lumen.epubreader.ui.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumen.epubreader.extensions.EpisodeSchedule
import app.lumen.epubreader.extensions.LoadedExtensionSource
import app.lumen.epubreader.extensions.SavedExtensionItem
import app.lumen.epubreader.extensions.UpdateChapterEntry
import app.lumen.epubreader.ui.components.BookInPlaceRefreshOrb
import app.lumen.epubreader.ui.components.BookRefreshActionButton
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.library.BookCoverImage
import app.lumen.epubreader.ui.theme.LocalGlassPalette

/**
 * Translucent Material 3 submenu showing the latest chapters added to repository items
 * that the user has liked or pinned to the home screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    entries: List<UpdateChapterEntry>,
    savedItems: Map<String, SavedExtensionItem>,
    loadedSources: List<LoadedExtensionSource>,
    lastRefreshedAtMs: Long,
    lastSeenAtMs: Long,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenChapter: (UpdateChapterEntry) -> Unit,
    onOpenItem: (UpdateChapterEntry) -> Unit,
    onBack: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val sourcesById = remember(loadedSources) { loadedSources.associateBy { it.id } }
    val trackedCount = remember(savedItems) {
        savedItems.values.count { it.isFavorite || it.savedToHome }
    }
    var filterTab by remember { mutableIntStateOf(0) } // 0 = Todos, 1 = No leídos, 2 = Recientes

    val filteredEntries = remember(entries, savedItems, filterTab, lastSeenAtMs) {
        val trackedEntries = entries.filter { e ->
            val item = savedItems[e.itemKey]
            item != null && (item.isFavorite || item.savedToHome)
        }
        when (filterTab) {
            1 -> trackedEntries.filter { e ->
                val ch = savedItems[e.itemKey]?.chapterProgress?.get(e.chapterUrl)
                ch?.isRead != true
            }
            2 -> trackedEntries.filter { e -> e.detectedAtMs > lastSeenAtMs }
            else -> trackedEntries
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = glass.menuText.copy(alpha = 0.08f),
        labelColor = glass.menuText,
        selectedContainerColor = Color(0xFF0B4674),
        selectedLabelColor = Color.White,
    )
    val updatesPullState = rememberPullToRefreshState()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Top glass header bar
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
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver",
                            tint = glass.menuText,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Actualizaciones",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                            maxLines = 1,
                        )
                        val subtitle = buildString {
                            append("$trackedCount ${if (trackedCount == 1) "seguido" else "seguidos"}")
                            if (isRefreshing) {
                                append(" · Comprobando…")
                            } else if (lastRefreshedAtMs > 0L) {
                                append(" · ${EpisodeSchedule.formatRelativeTimeEs(lastRefreshedAtMs)}")
                            } else {
                                append(" · Sin comprobar aún")
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.menuSecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BookRefreshActionButton(
                        isRefreshing = isRefreshing,
                        contentDescription = "Buscar actualizaciones",
                        onClick = onRefresh,
                    )
                }
            }

            // Filter pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
            ) {
                FilterChip(
                    selected = filterTab == 0,
                    onClick = { filterTab = 0 },
                    label = { Text("Todos") },
                    colors = chipColors,
                )
                FilterChip(
                    selected = filterTab == 1,
                    onClick = { filterTab = 1 },
                    label = { Text("No leídos") },
                    colors = chipColors,
                )
                FilterChip(
                    selected = filterTab == 2,
                    onClick = { filterTab = 2 },
                    label = { Text("Nuevos") },
                    colors = chipColors,
                )
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                state = updatesPullState,
                indicator = {},
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 8.dp,
                        bottom = 32.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                ) {
            if (trackedCount == 0) {
                item(key = "no_tracked") {
                    GlassSurface(
                        shape = RoundedCornerShape(glass.menuCornerRadius),
                        strong = true,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Update,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = "Aún no sigues ningún título",
                                style = MaterialTheme.typography.titleMedium,
                                color = glass.menuText,
                            )
                            Text(
                                text = "Marca con Me gusta o añade al inicio cualquier obra del repositorio para ver aquí sus últimos capítulos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.menuSecondaryText,
                            )
                        }
                    }
                }
            } else if (filteredEntries.isEmpty()) {
                item(key = "no_updates") {
                    GlassSurface(
                        shape = RoundedCornerShape(glass.menuCornerRadius),
                        strong = true,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Update,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = when (filterTab) {
                                    1 -> "No tienes capítulos pendientes"
                                    2 -> "Sin capítulos nuevos desde la última visita"
                                    else -> "Sin actualizaciones registradas todavía"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = glass.menuText,
                            )
                            Text(
                                text = "Pulsa Actualizar para consultar los últimos episodios de tus $trackedCount títulos seguidos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.menuSecondaryText,
                            )
                            Button(
                                onClick = onRefresh,
                                enabled = !isRefreshing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0B4674),
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Buscar actualizaciones")
                            }
                        }
                    }
                }
            } else {
                items(filteredEntries, key = { it.id }) { entry ->
                    val item = savedItems[entry.itemKey]
                    val source = sourcesById[entry.sourceId]
                    val displayTitle = item?.displayTitle ?: entry.mangaTitle
                    val chProg = item?.chapterProgress?.get(entry.chapterUrl)
                    val isRead = chProg?.isRead == true
                    val isNew = entry.detectedAtMs > lastSeenAtMs
                    val timeLabel = EpisodeSchedule.formatRelativeTimeEs(entry.sortTimeMs)

                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        onClick = { onOpenChapter(entry) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(50.dp)
                                    .height(72.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenItem(entry) },
                            ) {
                                if (source != null) {
                                    ExtensionCoverImage(
                                        source = source,
                                        thumbnailUrl = item?.thumbnailUrl,
                                        localCoverPath = item?.localCoverPath,
                                        title = displayTitle,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    BookCoverImage(
                                        coverPath = item?.localCoverPath,
                                        title = displayTitle,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                if (isNew) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(3.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF64B5F6))
                                            .border(0.7.dp, Color.White, CircleShape),
                                    )
                                }
                            }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenItem(entry) },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = displayTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isRead) glass.menuSecondaryText else glass.menuText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isNew) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xFF0B4674))
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        ) {
                                            Text("NUEVO", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                                Text(
                                    text = entry.chapterName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = if (isRead) glass.menuSecondaryText else MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = listOf("MG · ${entry.extensionName}", timeLabel)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.menuSecondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            IconButton(
                                onClick = { onOpenChapter(entry) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = if (isRead) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isRead) "Capítulo leído" else "Abrir capítulo",
                                    tint = if (isRead) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
            }
        }
        }

        BookInPlaceRefreshOrb(
            state = updatesPullState,
            isRefreshing = isRefreshing,
            orbSize = 70.dp,
            iconSize = 50.dp,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
