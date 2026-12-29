package app.lumen.epubreader.ui.reader

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lumen.epubreader.bridge.PlaybackMode
import app.lumen.epubreader.bridge.ReaderSettings
import app.lumen.epubreader.playback.PlaybackUiState
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette

@Composable
fun PlaybackMiniBar(
    playback: PlaybackUiState,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (playback.totalCues > 0) {
        (playback.cueIndex + 1).toFloat() / playback.totalCues.toFloat()
    } else 0f

    val glass = LocalGlassPalette.current
    GlassSurface(
        shape = RoundedCornerShape(glass.menuCornerRadius),
        strong = true,
        onClick = onExpand,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (glass.menuCompactMode) 5.dp else 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0B4674)),
                ) {
                    Icon(
                        imageVector = if (playback.mode == PlaybackMode.MEDIA_OVERLAY) {
                            Icons.Rounded.Headphones
                        } else {
                            Icons.Rounded.GraphicEq
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playback.activeCueText.ifEmpty { playback.chapterTitle.ifEmpty { "Reproducción de EPUB" } },
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.menuText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(playback.mode.label)
                            if (playback.totalCues > 0) {
                                append(" · ${playback.cueIndex + 1}/${playback.totalCues}")
                            }
                            append(String.format(" · %.2f×", playback.speed))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.menuSecondaryText,
                        maxLines = 1,
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Frase anterior", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pausar reproducción" else "Iniciar reproducción",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente frase", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Detener reproducción", modifier = Modifier.size(16.dp))
                }
            }
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Transparent,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaybackControlSheet(
    playback: PlaybackUiState,
    settings: ReaderSettings,
    onTogglePlay: () -> Unit,
    onPreviousCue: () -> Unit,
    onNextCue: () -> Unit,
    onSeekCue: (Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onUpdateSettings: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onTogglePreferMediaOverlay: (Boolean) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onSelectVoice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = glass.menuText.copy(alpha = 0.08f),
        labelColor = glass.menuText,
        iconColor = glass.menuText,
        selectedContainerColor = Color(0xFF0B4674),
        selectedLabelColor = Color.White,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glass.menuSurfaceStrong,
        contentColor = glass.menuText,
        scrimColor = Color(0x6604101B),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reproducción de EPUB", style = MaterialTheme.typography.titleLarge, color = glass.menuText)
                    Text(
                        playback.chapterTitle.ifEmpty { playback.bookTitle },
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.menuSecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                GlassSurface(shape = CircleShape) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = if (playback.mode == PlaybackMode.MEDIA_OVERLAY) {
                                Icons.Rounded.Headphones
                            } else {
                                Icons.Rounded.RecordVoiceOver
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(playback.mode.label, style = MaterialTheme.typography.labelSmall, color = glass.menuText)
                    }
                }
            }

            if (playback.hasMediaOverlays) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.preferMediaOverlay,
                        onClick = { onTogglePreferMediaOverlay(true) },
                        label = { Text("Audio integrado SMIL") },
                        colors = chipColors,
                    )
                    FilterChip(
                        selected = !settings.preferMediaOverlay,
                        onClick = { onTogglePreferMediaOverlay(false) },
                        label = { Text("Lectura en voz alta") },
                        colors = chipColors,
                    )
                }
            }

            GlassSurface(shape = RoundedCornerShape(18.dp), useMenuStyle = false, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = playback.activeCueText.ifEmpty { "Pulsa reproducir para comenzar la narración del capítulo actual." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.readerText,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .background(glass.readerBackground)
                        .padding(14.dp),
                )
            }

            if (playback.error != null) {
                Text(
                    text = playback.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (playback.totalCues > 1) {
                Column {
                    Slider(
                        value = playback.cueIndex.toFloat(),
                        onValueChange = { onSeekCue(it.toInt()) },
                        valueRange = 0f..(playback.totalCues - 1).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = Color(0xFF0B4674),
                            inactiveTrackColor = glass.menuText.copy(alpha = 0.22f),
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Segmento ${playback.cueIndex + 1}", style = MaterialTheme.typography.labelSmall, color = glass.menuSecondaryText)
                        Text("${playback.totalCues} en total", style = MaterialTheme.typography.labelSmall, color = glass.menuSecondaryText)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrevChapter) {
                    Text("−Cap", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onPreviousCue, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Anterior", tint = glass.menuText, modifier = Modifier.size(30.dp))
                }
                GlassSurface(
                    shape = CircleShape,
                    onClick = onTogglePlay,
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.background(Color(0xFF0B4674)),
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playback.isPlaying) "Pausar" else "Reproducir",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                IconButton(onClick = onNextCue, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente", tint = glass.menuText, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = onNextChapter) {
                    Text("+Cap", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Velocidad de reproducción", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
                    Text(
                        String.format("%.2f×", settings.ttsSpeed),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = settings.ttsSpeed,
                    onValueChange = { s -> onUpdateSettings { it.copy(ttsSpeed = s) } },
                    valueRange = 0.5f..2.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = Color(0xFF0B4674),
                        inactiveTrackColor = glass.menuText.copy(alpha = 0.22f),
                    ),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.8f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        FilterChip(
                            selected = kotlin.math.abs(settings.ttsSpeed - spd) < 0.05f,
                            onClick = { onUpdateSettings { it.copy(ttsSpeed = spd) } },
                            label = { Text("${spd}×") },
                            colors = chipColors,
                        )
                    }
                }
            }

            if (playback.mode == PlaybackMode.TTS_READ_ALOUD) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Tono de voz", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
                        Text(
                            String.format("%.2f×", settings.ttsPitch),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = settings.ttsPitch,
                        onValueChange = { p -> onUpdateSettings { it.copy(ttsPitch = p) } },
                        valueRange = 0.6f..1.5f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = Color(0xFF0B4674),
                            inactiveTrackColor = glass.menuText.copy(alpha = 0.22f),
                        ),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Temporizador", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
                    if (playback.sleepTimerRemainingSec > 0) {
                        val m = playback.sleepTimerRemainingSec / 60
                        val s = playback.sleepTimerRemainingSec % 60
                        Text(
                            String.format("%02d:%02d restantes", m, s),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (playback.sleepTimerMinutes == -1) {
                        Text(
                            "Fin del capítulo",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "No", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m", -1 to "Fin de cap.")
                        .forEach { (mins, label) ->
                            FilterChip(
                                selected = playback.sleepTimerMinutes == mins,
                                onClick = { onSetSleepTimer(mins) },
                                label = { Text(label) },
                                colors = chipColors,
                            )
                        }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Avanzar capítulo automáticamente", style = MaterialTheme.typography.bodyLarge, color = glass.menuText)
                Switch(
                    checked = settings.playbackAutoAdvance,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(playbackAutoAdvance = c) } },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Seguir texto al reproducir", style = MaterialTheme.typography.bodyLarge, color = glass.menuText)
                Switch(
                    checked = settings.playbackAutoScroll,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(playbackAutoScroll = c) } },
                )
            }

            if (playback.mode == PlaybackMode.TTS_READ_ALOUD && playback.availableVoices.isNotEmpty()) {
                Text("Voz sin conexión", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = playback.selectedVoiceName.isEmpty(),
                        onClick = { onSelectVoice("") },
                        label = { Text("Predeterminada del sistema") },
                        colors = chipColors,
                    )
                    playback.availableVoices.take(8).forEach { voice ->
                        FilterChip(
                            selected = playback.selectedVoiceName == voice.name,
                            onClick = { onSelectVoice(voice.name) },
                            label = { Text(voice.displayLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = chipColors,
                        )
                    }
                }
            }
        }
    }
}
