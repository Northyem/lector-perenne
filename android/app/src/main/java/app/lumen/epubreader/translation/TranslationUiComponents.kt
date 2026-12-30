package app.lumen.epubreader.translation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lumen.epubreader.bridge.ReaderFontFamily
import app.lumen.epubreader.bridge.ReaderSettings
import app.lumen.epubreader.ui.components.BookLosingPagesLoader
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Botón compacto translúcido para la barra inferior del lector, simétrico al selector de paso de página.
 * - Toque corto: activa/desactiva la traducción (o abre la hoja OCR en PDF/visual).
 * - Pulsación larga: abre el selector rápido de motor (MKL / NPU), límite de párrafos, idioma y modo.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TranslatePillButton(
    active: Boolean,
    isDownloading: Boolean,
    badgeText: String = "MKL",
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    cornerRadius: Dp = 14.dp,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassPalette.current
    val bgColor = if (active) glass.seedPrimary else glass.menuSurface
    val borderColor = if (active) MaterialTheme.colorScheme.primary else glass.menuBorder
    val contentTint = if (active) Color.White else MaterialTheme.colorScheme.primary

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(bgColor)
            .border(0.8.dp, borderColor, RoundedCornerShape(cornerRadius))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(
                horizontal = if (compact) 6.dp else 9.dp,
                vertical = 6.dp,
            ),
    ) {
        if (isDownloading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = contentTint,
                modifier = Modifier.size(16.dp),
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Translate,
                    contentDescription = if (active) "Traducción al español activa ($badgeText)" else "Traducir al español",
                    tint = contentTint,
                    modifier = Modifier.size(if (compact) 15.dp else 16.dp),
                )
                if (active) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 10.sp else 11.sp,
                        ),
                        color = contentTint,
                    )
                }
            }
        }
    }
}

/**
 * Diálogo unificado para preparar el motor de traducción elegido:
 * - Rápido (ML Kit, ~30 MB)
 * - NPU (Gemini Nano vía Android AICore, 0 MB extra)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranslationEngineSetupDialog(
    sourceLanguage: SourceLanguage,
    onEngineReady: () -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val prefs by TranslationManager.prefs.collectAsState()
    val mlKitStatus by TranslationManager.modelStatus.collectAsState()
    val nanoState by GeminiNanoTranslator.state.collectAsState()

    val isBusy = mlKitStatus is TranslationModelStatus.Downloading ||
        nanoState is GeminiNanoState.Downloading

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = glass.menuText.copy(alpha = 0.08f),
        labelColor = glass.menuText,
        iconColor = glass.menuText,
        selectedContainerColor = glass.seedPrimary,
        selectedLabelColor = Color.White,
        selectedLeadingIconColor = Color.White,
    )

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassSurface(
            shape = RoundedCornerShape(glass.menuCornerRadius),
            strong = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .padding(18.dp)
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "Configurar traductor (${sourceLanguage.shortCode} → ES)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = glass.menuText,
                        modifier = Modifier.weight(1f),
                    )
                    if (!isBusy) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = glass.menuText)
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TranslationEngineMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.engineMode == mode,
                            enabled = !isBusy,
                            onClick = { TranslationManager.setEngineMode(context, mode) },
                            label = { Text(mode.labelEs, style = MaterialTheme.typography.labelMedium) },
                            colors = chipColors,
                        )
                    }
                }

                HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.4f))

                when (prefs.engineMode) {
                    TranslationEngineMode.FAST_MLKIT -> {
                        Text(
                            text = "Descarga el paquete compacto ${sourceLanguage.labelEs} → Español (~30 MB, una sola vez). " +
                                "Traduce al instante sin conexión y casi sin consumir batería.",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.menuSecondaryText,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("Descargar solo por Wi-Fi", style = MaterialTheme.typography.bodyMedium, color = glass.menuText)
                                Text(
                                    "Desactívalo si prefieres usar datos móviles",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = glass.menuSecondaryText,
                                )
                            }
                            Switch(
                                checked = prefs.wifiOnlyDownload,
                                enabled = !isBusy,
                                onCheckedChange = { TranslationManager.setWifiOnlyDownload(context, it) },
                            )
                        }

                        if (mlKitStatus is TranslationModelStatus.Downloading) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "Descargando paquete ${sourceLanguage.shortCode} → ES…",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.menuSecondaryText,
                            )
                        }
                        if (mlKitStatus is TranslationModelStatus.Error) {
                            Text(
                                (mlKitStatus as TranslationModelStatus.Error).message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(enabled = !isBusy, onClick = onDismiss) {
                                Text("Cancelar", color = glass.menuSecondaryText)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                enabled = !isBusy,
                                onClick = {
                                    scope.launch {
                                        if (mlKitStatus is TranslationModelStatus.Ready) {
                                            onEngineReady()
                                        } else {
                                            val res = TranslationManager.ensureModelDownloaded(sourceLanguage, prefs.wifiOnlyDownload)
                                            if (res.isSuccess) onEngineReady()
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = glass.seedPrimary,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (mlKitStatus is TranslationModelStatus.Ready) "Usar ML Kit" else "Descargar (~30 MB)")
                            }
                        }
                    }

                    TranslationEngineMode.NPU_GEMINI_NANO -> {
                        Text(
                            text = "Usa Gemini Nano integrado en Android AICore (acelerado por NPU, 0 MB extra en la app) " +
                                "con contexto breve para mantener género, pronombres y naturalidad.",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.menuSecondaryText,
                        )

                        GeminiNanoStatusCard(
                            nanoState = nanoState,
                            onActivate = {
                                scope.launch {
                                    val res = GeminiNanoTranslator.ensureReady()
                                    if (res.isSuccess) onEngineReady()
                                }
                            },
                            onRecheck = {
                                scope.launch {
                                    GeminiNanoTranslator.clearNotice()
                                    GeminiNanoTranslator.checkAvailability()
                                }
                            },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(enabled = !isBusy, onClick = onDismiss) {
                                Text("Cerrar", color = glass.menuSecondaryText)
                            }
                            if (nanoState is GeminiNanoState.Available) {
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = onEngineReady,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = glass.seedPrimary,
                                        contentColor = Color.White,
                                    ),
                                ) {
                                    Text("Empezar a traducir")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Diálogo de opciones rápidas de traducción (accesible por pulsación larga en el botón de traducir).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickTranslationOptionsDialog(
    bookId: String? = null,
    onRequestSetup: (SourceLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by TranslationManager.prefs.collectAsState()
    val mlKitStatus by TranslationManager.modelStatus.collectAsState()
    val nanoState by GeminiNanoTranslator.state.collectAsState()

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = glass.menuText.copy(alpha = 0.08f),
        labelColor = glass.menuText,
        iconColor = glass.menuText,
        selectedContainerColor = glass.seedPrimary,
        selectedLabelColor = Color.White,
        selectedLeadingIconColor = Color.White,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassSurface(
            shape = RoundedCornerShape(glass.menuCornerRadius),
            strong = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .padding(20.dp)
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Traducción al español",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = glass.menuText)
                    }
                }

                if (bookId != null) {
                    val enabled = prefs.isEnabledForBook(bookId)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Traducir este libro", style = MaterialTheme.typography.bodyLarge, color = glass.menuText)
                            Text(
                                text = "Traduce párrafos sobre la marcha al leer",
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.menuSecondaryText,
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { turnOn ->
                                if (turnOn) {
                                    scope.launch {
                                        if (TranslationManager.checkActiveEngineReady(context)) {
                                            TranslationManager.setBookTranslationEnabled(context, bookId, true)
                                        } else {
                                            onDismiss()
                                            onRequestSetup(prefs.sourceLanguage)
                                        }
                                    }
                                } else {
                                    TranslationManager.setBookTranslationEnabled(context, bookId, false)
                                }
                            },
                        )
                    }
                }

                Text("Motor de traducción", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TranslationEngineMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.engineMode == mode,
                            onClick = {
                                TranslationManager.setEngineMode(context, mode)
                                scope.launch {
                                    if (!TranslationManager.checkActiveEngineReady(context)) {
                                        onDismiss()
                                        onRequestSetup(prefs.sourceLanguage)
                                    }
                                }
                            },
                            label = { Text(mode.labelEs) },
                            colors = chipColors,
                        )
                    }
                }
                Text(
                    text = prefs.engineMode.descriptionEs,
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.menuSecondaryText,
                )

                Text("Modo de lectura traducida", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TranslationDisplayMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.displayMode == mode,
                            onClick = { TranslationManager.setDisplayMode(context, mode) },
                            label = { Text(mode.labelEs) },
                            colors = chipColors,
                        )
                    }
                }

                Text("Idioma de origen (→ Español)", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SourceLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = prefs.sourceLanguage == lang,
                            onClick = {
                                TranslationManager.setSourceLanguage(context, lang)
                                scope.launch {
                                    if (!TranslationManager.checkActiveEngineReady(context) && (bookId == null || prefs.isEnabledForBook(bookId))) {
                                        onDismiss()
                                        onRequestSetup(lang)
                                    }
                                }
                            },
                            label = { Text("${lang.labelEs} (${lang.shortCode})") },
                            colors = chipColors,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Omitir texto ya en español", style = MaterialTheme.typography.bodyMedium, color = glass.menuText)
                        Text(
                            text = "Evita retraducir citas o capítulos escritos en español",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.menuSecondaryText,
                        )
                    }
                    Switch(
                        checked = prefs.skipAlreadySpanish,
                        onCheckedChange = { TranslationManager.setSkipAlreadySpanish(context, it) },
                    )
                }

                HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.45f))

                ParagraphLimitControl(
                    currentLimit = prefs.translatedParagraphLimit,
                    onLimitChange = { TranslationManager.setTranslatedParagraphLimit(context, it) },
                )

                HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.45f))

                val readyNow = TranslationManager.isActiveEngineReadyNow(prefs, mlKitStatus, nanoState)
                val statusLabel = when (prefs.engineMode) {
                    TranslationEngineMode.FAST_MLKIT -> when (mlKitStatus) {
                        is TranslationModelStatus.Ready -> "ML Kit (MKL) ${prefs.sourceLanguage.shortCode}→ES listo"
                        is TranslationModelStatus.Downloading -> "Descargando ML Kit…"
                        else -> "ML Kit no descargado"
                    }
                    TranslationEngineMode.NPU_GEMINI_NANO -> when (val s = nanoState) {
                        is GeminiNanoState.Available -> "${s.modelName} listo en NPU"
                        is GeminiNanoState.Downloading -> "Descargando Gemini Nano…"
                        is GeminiNanoState.Downloadable -> "Gemini Nano disponible para activar"
                        is GeminiNanoState.Unavailable -> "NPU no disponible en este equipo"
                        else -> "Comprobando NPU…"
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (readyNow) Icons.Rounded.OfflinePin else Icons.Rounded.Download,
                            contentDescription = null,
                            tint = if (readyNow) Color(0xFF4CAF50) else glass.menuSecondaryText,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(statusLabel, style = MaterialTheme.typography.labelMedium, color = glass.menuSecondaryText)
                    }
                    if (!readyNow) {
                        TextButton(onClick = {
                            onDismiss()
                            onRequestSetup(prefs.sourceLanguage)
                        }) {
                            Text("Configurar", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

private enum class OcrSheetViewMode(val labelEs: String) {
    TRANSLATED("Traducción"),
    BILINGUAL("Bilingüe"),
    ORIGINAL("Original"),
}

/**
 * Hoja translúcida de traducción sobre la marcha mediante OCR en el dispositivo
 * para PDFs, cómics (CBZ/CBR), galerías web y capítulos de extensiones.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageOcrTranslationSheet(
    documentKey: String,
    pageIndex: Int,
    pageCount: Int,
    settings: ReaderSettings,
    loadPageBitmaps: suspend (Int) -> List<Bitmap>,
    onNavigatePage: (Int) -> Unit,
    onRequestSetup: (SourceLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val context = LocalContext.current
    val prefs by TranslationManager.prefs.collectAsState()
    val mlKitStatus by TranslationManager.modelStatus.collectAsState()
    val nanoState by GeminiNanoTranslator.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val engineTag = prefs.engineCacheTag()
    val engineReadyNow = TranslationManager.isActiveEngineReadyNow(prefs, mlKitStatus, nanoState)

    var viewMode by remember {
        mutableStateOf(
            if (prefs.displayMode == TranslationDisplayMode.BILINGUAL) OcrSheetViewMode.BILINGUAL
            else OcrSheetViewMode.TRANSLATED
        )
    }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var isProcessing by remember { mutableStateOf(true) }
    var result by remember(documentKey, pageIndex, prefs.sourceLanguage, engineTag, prefs.translatedParagraphLimit) {
        mutableStateOf(
            TranslationManager.getCachedPageOcrTranslation(
                documentKey,
                pageIndex,
                prefs.sourceLanguage,
                engineTag,
                prefs.translatedParagraphLimit,
            )
        )
    }
    var copiedNotice by remember { mutableStateOf(false) }
    var showQuickOptions by remember { mutableStateOf(false) }

    LaunchedEffect(
        documentKey,
        pageIndex,
        prefs.sourceLanguage,
        engineTag,
        prefs.translatedParagraphLimit,
        engineReadyNow,
        refreshNonce,
    ) {
        if (!TranslationManager.checkActiveEngineReady(context)) {
            isProcessing = false
            result = PageOcrTranslationResult(
                pageIndex = pageIndex,
                sourceLanguage = prefs.sourceLanguage,
                engineTag = engineTag,
                paragraphs = emptyList(),
                errorMessage = "El motor ${prefs.engineMode.labelEs} aún no está listo. Configúralo para traducir.",
            )
            return@LaunchedEffect
        }

        val cached = if (refreshNonce == 0) {
            TranslationManager.getCachedPageOcrTranslation(
                documentKey,
                pageIndex,
                prefs.sourceLanguage,
                engineTag,
                prefs.translatedParagraphLimit,
            )
        } else null

        if (cached != null) {
            result = cached
            isProcessing = false
        } else {
            isProcessing = true
            val bitmaps = runCatching { loadPageBitmaps(pageIndex) }.getOrDefault(emptyList())
            val res = TranslationManager.ocrAndTranslatePage(
                documentKey = documentKey,
                pageIndex = pageIndex,
                bitmaps = bitmaps,
                source = prefs.sourceLanguage,
                forceRefresh = refreshNonce > 0,
            )
            result = res
            isProcessing = false
        }

        if (pageIndex + 1 < pageCount) {
            TranslationManager.prefetchOcrPage(
                documentKey = documentKey,
                pageIndex = pageIndex + 1,
                source = prefs.sourceLanguage,
                loadBitmaps = { loadPageBitmaps(pageIndex + 1) },
            )
        }
    }

    LaunchedEffect(copiedNotice) {
        if (copiedNotice) {
            delay(1_800)
            copiedNotice = false
        }
    }

    val bodyFontFamily = when (settings.fontFamily) {
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
        ReaderFontFamily.HUMANIST -> FontFamily.SansSerif
        ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = glass.menuText.copy(alpha = 0.08f),
        labelColor = glass.menuText,
        selectedContainerColor = glass.seedPrimary,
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
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 300.dp, max = 600.dp)
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Translate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Traducción · Pág. ${pageIndex + 1}/$pageCount",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = glass.menuText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${prefs.sourceLanguage.shortCode} → ES · ${prefs.engineMode.labelEs}",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.menuSecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = { showQuickOptions = true },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Cambiar motor u opciones", tint = glass.menuText, modifier = Modifier.size(19.dp))
                }

                IconButton(
                    enabled = !isProcessing && (result?.paragraphs?.isNotEmpty() == true),
                    onClick = {
                        val paragraphs = result?.paragraphs.orEmpty()
                        val textToCopy = when (viewMode) {
                            OcrSheetViewMode.TRANSLATED -> paragraphs.joinToString("\n\n") { it.translated }
                            OcrSheetViewMode.ORIGINAL -> paragraphs.joinToString("\n\n") { it.original }
                            OcrSheetViewMode.BILINGUAL -> paragraphs.joinToString("\n\n") { "${it.translated}\n(${it.original})" }
                        }
                        if (textToCopy.isNotBlank()) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Traducción", textToCopy))
                            copiedNotice = true
                        }
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = if (copiedNotice) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = "Copiar traducción",
                        tint = if (copiedNotice) Color(0xFF4CAF50) else glass.menuText,
                        modifier = Modifier.size(19.dp),
                    )
                }

                IconButton(
                    enabled = !isProcessing,
                    onClick = { refreshNonce++ },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Volver a analizar", tint = glass.menuText, modifier = Modifier.size(19.dp))
                }

                IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = glass.menuText, modifier = Modifier.size(19.dp))
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OcrSheetViewMode.entries.forEach { mode ->
                    FilterChip(
                        selected = viewMode == mode,
                        onClick = { viewMode = mode },
                        label = { Text(mode.labelEs, style = MaterialTheme.typography.labelMedium) },
                        colors = chipColors,
                    )
                }
                if (copiedNotice) {
                    Spacer(Modifier.weight(1f))
                    Text("Copiado", style = MaterialTheme.typography.labelSmall, color = Color(0xFF4CAF50))
                }
            }

            HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.4f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 160.dp, max = 380.dp),
            ) {
                when {
                    isProcessing -> {
                        val loadingMsg = if (prefs.engineMode == TranslationEngineMode.NPU_GEMINI_NANO) {
                            "Leyendo página y traduciendo con Gemini Nano (NPU)…"
                        } else {
                            "Reconociendo texto y traduciendo al español…"
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                        ) {
                            BookLosingPagesLoader(size = 52.dp)
                            Text(
                                text = loadingMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.menuSecondaryText,
                            )
                        }
                    }

                    result?.errorMessage != null -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                        ) {
                            Text(
                                text = result?.errorMessage ?: "No se pudo traducir esta página.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.menuText,
                            )
                            if (!engineReadyNow) {
                                Button(
                                    onClick = { onRequestSetup(prefs.sourceLanguage) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = glass.seedPrimary,
                                        contentColor = Color.White,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Configurar motor")
                                }
                            } else {
                                OutlinedButton(onClick = { refreshNonce++ }) {
                                    Text("Reintentar", color = glass.menuText)
                                }
                            }
                        }
                    }

                    result?.paragraphs.isNullOrEmpty() -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                        ) {
                            Text(
                                text = "No se detectó texto legible en esta página (por ejemplo, una ilustración o portada).",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.menuSecondaryText,
                            )
                        }
                    }

                    else -> {
                        val paragraphs = result!!.paragraphs
                        val scrollState = rememberScrollState()
                        LaunchedEffect(pageIndex) {
                            scrollState.scrollTo(0)
                        }
                        SelectionContainer {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(scrollState)
                                    .padding(vertical = 4.dp),
                            ) {
                                paragraphs.forEach { para ->
                                    val baseSize = settings.fontSizeSp.coerceIn(14f, 24f)
                                    when (viewMode) {
                                        OcrSheetViewMode.TRANSLATED -> {
                                            Text(
                                                text = para.translated,
                                                fontFamily = bodyFontFamily,
                                                fontSize = baseSize.sp,
                                                lineHeight = (baseSize * settings.lineSpacing.coerceIn(1.25f, 1.9f)).sp,
                                                color = glass.menuText,
                                            )
                                        }

                                        OcrSheetViewMode.ORIGINAL -> {
                                            Text(
                                                text = para.original,
                                                fontFamily = bodyFontFamily,
                                                fontSize = baseSize.sp,
                                                lineHeight = (baseSize * settings.lineSpacing.coerceIn(1.25f, 1.9f)).sp,
                                                color = glass.menuText,
                                            )
                                        }

                                        OcrSheetViewMode.BILINGUAL -> {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = para.translated,
                                                    fontFamily = bodyFontFamily,
                                                    fontSize = baseSize.sp,
                                                    lineHeight = (baseSize * settings.lineSpacing.coerceIn(1.25f, 1.9f)).sp,
                                                    color = glass.menuText,
                                                )
                                                Text(
                                                    text = para.original,
                                                    fontFamily = bodyFontFamily,
                                                    fontSize = (baseSize * 0.84f).sp,
                                                    lineHeight = (baseSize * 0.84f * 1.32f).sp,
                                                    color = glass.menuSecondaryText,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(glass.menuText.copy(alpha = 0.06f))
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                val totalOnPage = result?.totalExtractedParagraphs ?: paragraphs.size
                                if (totalOnPage > paragraphs.size) {
                                    GlassSurface(
                                        shape = RoundedCornerShape(14.dp),
                                        onClick = { showQuickOptions = true },
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                        ) {
                                            Text(
                                                text = "Límite activo: ${paragraphs.size} de $totalOnPage párrafos",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = glass.menuSecondaryText,
                                            )
                                            Text(
                                                text = "Editar límite",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (pageCount > 1) {
                HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        onClick = if (pageIndex > 0) ({ onNavigatePage(pageIndex - 1) }) else null,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = null,
                                tint = if (pageIndex > 0) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Anterior",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (pageIndex > 0) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                            )
                        }
                    }

                    Text(
                        text = "Pág. ${pageIndex + 1} / $pageCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.menuSecondaryText,
                    )

                    GlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        onClick = if (pageIndex + 1 < pageCount) ({ onNavigatePage(pageIndex + 1) }) else null,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = "Siguiente",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (pageIndex + 1 < pageCount) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                            )
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = if (pageIndex + 1 < pageCount) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQuickOptions) {
        QuickTranslationOptionsDialog(
            bookId = null,
            onRequestSetup = { lang ->
                showQuickOptions = false
                onRequestSetup(lang)
            },
            onDismiss = { showQuickOptions = false },
        )
    }
}

@Composable
private fun GeminiNanoStatusCard(
    nanoState: GeminiNanoState,
    onActivate: () -> Unit,
    onRecheck: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val lastNotice by GeminiNanoTranslator.lastNotice.collectAsState()

    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Gemini Nano (NPU / Android AICore)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = glass.menuText,
                )
            }

            val (statusText, statusColor) = when (nanoState) {
                is GeminiNanoState.Available -> "${nanoState.modelName} listo en la NPU del sistema" to Color(0xFF4CAF50)
                is GeminiNanoState.Downloadable -> "Compatible con este equipo (listo para activar vía AICore)" to MaterialTheme.colorScheme.primary
                is GeminiNanoState.Downloading -> {
                    val pct = if (nanoState.totalBytes > 0L) {
                        " (${((nanoState.downloadedBytes * 100) / nanoState.totalBytes).coerceIn(0, 100)}%)"
                    } else ""
                    "Descargando modelo de sistema en AICore$pct…" to MaterialTheme.colorScheme.primary
                }
                is GeminiNanoState.Checking -> "Comprobando disponibilidad de Android AICore…" to glass.menuSecondaryText
                is GeminiNanoState.Unavailable -> nanoState.reasonEs to MaterialTheme.colorScheme.error
                GeminiNanoState.Unknown -> "Sin comprobar" to glass.menuSecondaryText
            }

            Text(statusText, style = MaterialTheme.typography.bodySmall, color = statusColor)

            if (nanoState is GeminiNanoState.Downloading) {
                val frac = if (nanoState.totalBytes > 0L) {
                    (nanoState.downloadedBytes.toFloat() / nanoState.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else null
                if (frac != null) {
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (lastNotice != null) {
                Text(
                    text = lastNotice!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.menuSecondaryText,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (nanoState is GeminiNanoState.Downloadable || nanoState is GeminiNanoState.Unknown) {
                    Button(
                        onClick = onActivate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.seedPrimary,
                            contentColor = Color.White,
                        ),
                    ) {
                        Text("Activar NPU")
                    }
                }
                if (nanoState !is GeminiNanoState.Downloading && nanoState !is GeminiNanoState.Checking) {
                    OutlinedButton(onClick = onRecheck) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = glass.menuText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Comprobar", color = glass.menuText)
                    }
                }
            }
        }
    }
}

/**
 * Pestaña de configuración del traductor en Personalización (Rápido ML Kit + NPU Gemini Nano).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranslationSettingsSection() {
    val glass = LocalGlassPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val prefs by TranslationManager.prefs.collectAsState()
    val mlKitStatus by TranslationManager.modelStatus.collectAsState()
    val nanoState by GeminiNanoTranslator.state.collectAsState()
    val cachedCount by TranslationManager.cachedEntriesCount.collectAsState()
    var showSetupDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (nanoState is GeminiNanoState.Unknown) {
            GeminiNanoTranslator.checkAvailability()
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = glass.menuText.copy(alpha = 0.08f),
        labelColor = glass.menuText,
        iconColor = glass.menuText,
        selectedContainerColor = glass.seedPrimary,
        selectedLabelColor = Color.White,
        selectedLeadingIconColor = Color.White,
    )

    // 1. Selector de motor (ML Kit y NPU)
    Text("Motor de traducción local", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TranslationEngineMode.entries.forEach { mode ->
            val selected = prefs.engineMode == mode
            val icon = when (mode) {
                TranslationEngineMode.FAST_MLKIT -> Icons.Rounded.Bolt
                TranslationEngineMode.NPU_GEMINI_NANO -> Icons.Rounded.AutoAwesome
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) glass.seedPrimary.copy(alpha = 0.24f) else glass.menuText.copy(alpha = 0.06f))
                    .border(
                        width = if (selected) 1.4.dp else 0.7.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else glass.menuBorder,
                        shape = RoundedCornerShape(16.dp),
                    )
                    .clickable { TranslationManager.setEngineMode(context, mode) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else glass.menuSecondaryText,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mode.labelEs,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = glass.menuText,
                    )
                    Text(
                        text = mode.descriptionEs,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.menuSecondaryText,
                    )
                }
                if (selected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    // 2. Estado del motor seleccionado
    when (prefs.engineMode) {
        TranslationEngineMode.FAST_MLKIT -> {
            GlassSurface(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(14.dp),
                ) {
                    val (statusText, statusColor) = when (mlKitStatus) {
                        is TranslationModelStatus.Ready -> "Paquete ML Kit ${prefs.sourceLanguage.shortCode} → ES descargado" to Color(0xFF4CAF50)
                        is TranslationModelStatus.Downloading -> "Descargando paquete ML Kit…" to MaterialTheme.colorScheme.primary
                        is TranslationModelStatus.Error -> (mlKitStatus as TranslationModelStatus.Error).message to MaterialTheme.colorScheme.error
                        else -> "Paquete ML Kit ${prefs.sourceLanguage.shortCode} → ES no descargado (~30 MB)" to glass.menuSecondaryText
                    }
                    Text(statusText, style = MaterialTheme.typography.labelMedium, color = statusColor)

                    if (mlKitStatus is TranslationModelStatus.Downloading) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (mlKitStatus !is TranslationModelStatus.Ready) {
                            Button(
                                enabled = mlKitStatus !is TranslationModelStatus.Downloading,
                                onClick = { showSetupDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = glass.seedPrimary,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Descargar (~30 MB)")
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    scope.launch { TranslationManager.deleteDownloadedModel(prefs.sourceLanguage) }
                                },
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = glass.menuText, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Eliminar modelo", color = glass.menuText)
                            }
                        }
                    }
                }
            }
        }

        TranslationEngineMode.NPU_GEMINI_NANO -> {
            GeminiNanoStatusCard(
                nanoState = nanoState,
                onActivate = { scope.launch { GeminiNanoTranslator.ensureReady() } },
                onRecheck = {
                    scope.launch {
                        GeminiNanoTranslator.clearNotice()
                        GeminiNanoTranslator.checkAvailability()
                    }
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Respaldo automático a ML Kit", style = MaterialTheme.typography.bodyLarge, color = glass.menuText)
                    Text(
                        text = "Si AICore filtra un párrafo o limita uso, traduce ese párrafo con ML Kit sin interrumpir la lectura",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.menuSecondaryText,
                    )
                }
                Switch(
                    checked = prefs.fallbackToMlKit,
                    onCheckedChange = { TranslationManager.setFallbackToMlKit(context, it) },
                )
            }
        }
    }

    HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.45f))

    // 3. Idioma y modo de lectura
    Text("Idioma de origen (→ Español)", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SourceLanguage.entries.forEach { lang ->
            FilterChip(
                selected = prefs.sourceLanguage == lang,
                onClick = { TranslationManager.setSourceLanguage(context, lang) },
                label = { Text("${lang.labelEs} (${lang.shortCode})") },
                colors = chipColors,
            )
        }
    }

    Text("Modo de visualización en EPUB", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TranslationDisplayMode.entries.forEach { mode ->
            FilterChip(
                selected = prefs.displayMode == mode,
                onClick = { TranslationManager.setDisplayMode(context, mode) },
                label = { Text(mode.labelEs) },
                colors = chipColors,
            )
        }
    }
    Text(
        text = prefs.displayMode.descriptionEs,
        style = MaterialTheme.typography.bodySmall,
        color = glass.menuSecondaryText,
    )

    HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.45f))

    ParagraphLimitControl(
        currentLimit = prefs.translatedParagraphLimit,
        onLimitChange = { TranslationManager.setTranslatedParagraphLimit(context, it) },
    )

    HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.45f))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Omitir texto ya en español", style = MaterialTheme.typography.bodyLarge, color = glass.menuText)
            Text(
                text = "Detecta párrafos en español para no retraducirlos",
                style = MaterialTheme.typography.bodySmall,
                color = glass.menuSecondaryText,
            )
        }
        Switch(
            checked = prefs.skipAlreadySpanish,
            onCheckedChange = { TranslationManager.setSkipAlreadySpanish(context, it) },
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Descargar ML Kit solo por Wi-Fi", style = MaterialTheme.typography.bodyLarge, color = glass.menuText)
            Text(
                text = "Evita descargar paquetes de idioma ML Kit con datos móviles",
                style = MaterialTheme.typography.bodySmall,
                color = glass.menuSecondaryText,
            )
        }
        Switch(
            checked = prefs.wifiOnlyDownload,
            onCheckedChange = { TranslationManager.setWifiOnlyDownload(context, it) },
        )
    }

    HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.45f))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text("Caché local de traducciones", style = MaterialTheme.typography.bodyMedium, color = glass.menuText)
            Text(
                text = "$cachedCount párrafos guardados para carga instantánea",
                style = MaterialTheme.typography.labelSmall,
                color = glass.menuSecondaryText,
            )
        }
        TextButton(
            enabled = cachedCount > 0,
            onClick = { TranslationManager.clearTranslationCache(context) },
        ) {
            Text("Vaciar caché", color = MaterialTheme.colorScheme.primary)
        }
    }

    if (showSetupDialog) {
        TranslationEngineSetupDialog(
            sourceLanguage = prefs.sourceLanguage,
            onEngineReady = { showSetupDialog = false },
            onDismiss = { showSetupDialog = false },
        )
    }
}

/**
 * Control reutilizable para editar en cualquier momento el límite de párrafos traducidos
 * (predeterminado: 10, modificable con botones −/+, entrada numérica directa o accesos rápidos).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParagraphLimitControl(
    currentLimit: Int,
    onLimitChange: (Int) -> Unit,
) {
    val glass = LocalGlassPalette.current
    var textValue by remember(currentLimit) {
        mutableStateOf(if (currentLimit > 0) currentLimit.toString() else "")
    }
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = glass.menuText.copy(alpha = 0.08f),
        labelColor = glass.menuText,
        selectedContainerColor = glass.seedPrimary,
        selectedLabelColor = Color.White,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Límite de párrafos traducidos",
                    style = MaterialTheme.typography.titleSmall,
                    color = glass.menuText,
                )
                Text(
                    text = "Cuántos párrafos traducir desde tu posición actual (editable en cualquier momento)",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.menuSecondaryText,
                )
            }
            Text(
                text = if (currentLimit <= 0) "Sin límite" else "$currentLimit",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            GlassSurface(
                shape = RoundedCornerShape(12.dp),
                onClick = {
                    val base = if (currentLimit <= 0) TranslationManager.DEFAULT_PARAGRAPH_LIMIT else currentLimit
                    onLimitChange((base - 1).coerceAtLeast(1))
                },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Disminuir límite",
                        tint = glass.menuText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            OutlinedTextField(
                value = textValue,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(3)
                    textValue = digits
                    val parsed = digits.toIntOrNull()
                    if (parsed != null && parsed >= 1) {
                        onLimitChange(parsed.coerceIn(1, TranslationManager.MAX_PARAGRAPH_LIMIT))
                    } else if (digits.isEmpty() || parsed == 0) {
                        onLimitChange(0)
                    }
                },
                placeholder = {
                    Text(
                        text = "Sin límite",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.menuSecondaryText,
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = glass.menuText,
                    fontWeight = FontWeight.SemiBold,
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = glass.menuBorder,
                    focusedTextColor = glass.menuText,
                    unfocusedTextColor = glass.menuText,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            )

            GlassSurface(
                shape = RoundedCornerShape(12.dp),
                onClick = {
                    val base = if (currentLimit <= 0) TranslationManager.DEFAULT_PARAGRAPH_LIMIT else currentLimit
                    onLimitChange((base + 1).coerceAtMost(TranslationManager.MAX_PARAGRAPH_LIMIT))
                },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Aumentar límite",
                        tint = glass.menuText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(5, 10, 20, 40, 0).forEach { preset ->
                FilterChip(
                    selected = currentLimit == preset,
                    onClick = { onLimitChange(preset) },
                    label = {
                        Text(
                            text = if (preset == 0) "Sin límite" else "$preset",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = chipColors,
                )
            }
        }
    }
}
