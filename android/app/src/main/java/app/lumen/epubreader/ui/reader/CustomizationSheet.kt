package app.lumen.epubreader.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import app.lumen.epubreader.ui.theme.LumenMotion
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignJustify
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumen.epubreader.bridge.BackdropMode
import app.lumen.epubreader.bridge.MenuTextMode
import app.lumen.epubreader.bridge.PageTurnMode
import app.lumen.epubreader.bridge.ReaderFontFamily
import app.lumen.epubreader.bridge.ReaderSettings
import app.lumen.epubreader.bridge.TextAlignMode
import app.lumen.epubreader.translation.TranslationSettingsSection
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import app.lumen.epubreader.ui.theme.parseHexColor
import kotlin.math.roundToInt

private val MENU_TINT_SWATCHES = listOf(
    "" to "Auto",
    "#0B4674" to "Océano",
    "#0D1520" to "Medianoche",
    "#1E2B38" to "Pizarra",
    "#122620" to "Bosque",
    "#2B2118" to "Sepia oscuro",
    "#FFFFFF" to "Blanco",
    "#F5ECDC" to "Marfil",
)

private val MENU_TEXT_SWATCHES = listOf(
    "" to "Auto",
    "#FFFFFF" to "Blanco puro",
    "#D7E8F8" to "Hielo",
    "#F5E9D3" to "Crema",
    "#0E1D2B" to "Tinta oscura",
    "#0B4674" to "Azul #0B4674",
)

private val PRIMARY_COLOR_SWATCHES = listOf(
    "#0B4674" to "Océano",
    "#1B5E20" to "Bosque",
    "#6A1B9A" to "Uva",
    "#B71C1C" to "Carmesí",
    "#00695C" to "Verde azulado",
    "#E65100" to "Ámbar",
    "#283593" to "Índigo",
    "#455A64" to "Pizarra",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomizationSheet(
    settings: ReaderSettings,
    onUpdateSettings: ((ReaderSettings) -> ReaderSettings) -> Unit,
    activePageTurnMode: PageTurnMode = settings.pageTurnMode,
    onUpdatePageTurnMode: (PageTurnMode) -> Unit = { m -> onUpdateSettings { it.copy(pageTurnMode = m) } },
    onApplyPreset: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Diseño", "Páginas", "Menús", "Traducción")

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
                .heightIn(max = 580.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Personalización de lectura",
                    style = MaterialTheme.typography.titleLarge,
                    color = glass.menuText,
                )
                TextButton(
                    onClick = { onUpdateSettings { ReaderSettings() } }
                ) {
                    Icon(
                        Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Restablecer", color = MaterialTheme.colorScheme.primary)
                }
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
                edgePadding = 12.dp,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selectedTab == idx) MaterialTheme.colorScheme.primary else glass.menuSecondaryText,
                            )
                        },
                    )
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { LumenMotion.tabTransition(forward = targetState > initialState) },
                label = "customization_tab",
            ) { tab ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (tab) {
                        0 -> {
                            Text("Texto", style = MaterialTheme.typography.titleMedium, color = glass.menuText)
                            TypographyTab(settings, onUpdateSettings)
                            HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.45f))
                            Text("Márgenes y espaciado", style = MaterialTheme.typography.titleMedium, color = glass.menuText)
                            LayoutTab(settings, onUpdateSettings)
                        }
                        1 -> TurningTab(settings, activePageTurnMode, onUpdatePageTurnMode, onUpdateSettings)
                        2 -> MenusTab(settings, onUpdateSettings, onApplyPreset)
                        else -> TranslationSettingsSection()
                    }
                }
            }
        }
    }
}

@Composable
private fun LayoutTab(
    settings: ReaderSettings,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
) {
    SettingSlider(
        label = "Interlineado",
        valueText = String.format("%.2f×", settings.lineSpacing),
        value = settings.lineSpacing,
        range = 1.0f..2.6f,
        onValueChange = { v -> onUpdate { it.copy(lineSpacing = v) } },
    )
    SettingSlider(
        label = "Márgenes horizontales",
        valueText = "${settings.marginHorizontalDp.roundToInt()} dp",
        value = settings.marginHorizontalDp,
        range = 0f..56f,
        onValueChange = { v -> onUpdate { it.copy(marginHorizontalDp = v) } },
    )
    SettingSlider(
        label = "Espaciado entre párrafos",
        valueText = "${settings.paragraphSpacingDp.roundToInt()} dp",
        value = settings.paragraphSpacingDp,
        range = 0f..36f,
        onValueChange = { v -> onUpdate { it.copy(paragraphSpacingDp = v) } },
    )
    SettingSlider(
        label = "Márgenes verticales",
        valueText = "${settings.marginVerticalDp.roundToInt()} dp",
        value = settings.marginVerticalDp,
        range = 0f..64f,
        onValueChange = { v -> onUpdate { it.copy(marginVerticalDp = v) } },
    )
    SettingSlider(
        label = "Sangría de primera línea",
        valueText = "${settings.paragraphIndentDp.roundToInt()} dp",
        value = settings.paragraphIndentDp,
        range = 0f..36f,
        onValueChange = { v -> onUpdate { it.copy(paragraphIndentDp = v) } },
    )
    SettingSlider(
        label = "Ancho máximo de columna",
        valueText = "${settings.maxContentWidthDp.roundToInt()} dp",
        value = settings.maxContentWidthDp,
        range = 420f..1100f,
        onValueChange = { v -> onUpdate { it.copy(maxContentWidthDp = v) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypographyTab(
    settings: ReaderSettings,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
) {
    val glass = LocalGlassPalette.current
    val previewFamily = when (settings.fontFamily) {
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
        ReaderFontFamily.MONOSPACE -> FontFamily.Monospace
        ReaderFontFamily.HUMANIST -> FontFamily.SansSerif
    }
    val previewAlign = when (settings.textAlign) {
        TextAlignMode.JUSTIFY -> TextAlign.Justify
        TextAlignMode.START -> TextAlign.Start
        TextAlignMode.CENTER -> TextAlign.Center
    }

    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        useMenuStyle = false,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Unos márgenes amplios y un interlineado equilibrado permiten que cada frase respire con calma.",
            fontFamily = previewFamily,
            fontSize = settings.fontSizeSp.sp,
            lineHeight = (settings.fontSizeSp * settings.lineSpacing).sp,
            fontWeight = FontWeight(settings.fontWeight.coerceIn(300, 700)),
            letterSpacing = (settings.letterSpacingEm * settings.fontSizeSp).sp,
            textAlign = previewAlign,
            color = glass.readerText,
            modifier = Modifier
                .background(glass.readerBackground)
                .padding(14.dp),
        )
    }

    val chipColors = themedChipColors()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Tamaño de fuente", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { onUpdate { it.copy(fontSizeSp = (it.fontSizeSp - 1f).coerceAtLeast(12f)) } },
                modifier = Modifier.height(34.dp),
            ) {
                Text("A−", color = glass.menuText)
            }
            Text(
                "${settings.fontSizeSp.roundToInt()} sp",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            OutlinedButton(
                onClick = { onUpdate { it.copy(fontSizeSp = (it.fontSizeSp + 1f).coerceAtMost(36f)) } },
                modifier = Modifier.height(34.dp),
            ) {
                Text("A+", color = glass.menuText)
            }
        }
    }

    Text("Tipografía", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReaderFontFamily.entries.forEach { ff ->
            FilterChip(
                selected = settings.fontFamily == ff,
                onClick = { onUpdate { it.copy(fontFamily = ff) } },
                label = { Text(ff.label) },
                colors = chipColors,
            )
        }
    }

    Text("Alineación", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple(TextAlignMode.JUSTIFY, "Justificado", Icons.Rounded.FormatAlignJustify),
            Triple(TextAlignMode.START, "Izquierda", Icons.AutoMirrored.Rounded.FormatAlignLeft),
            Triple(TextAlignMode.CENTER, "Centro", Icons.Rounded.FormatAlignCenter),
        ).forEach { (mode, label, icon) ->
            FilterChip(
                selected = settings.textAlign == mode,
                onClick = { onUpdate { it.copy(textAlign = mode) } },
                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(label) },
                colors = chipColors,
            )
        }
    }

    SettingSlider(
        label = "Grosor de fuente",
        valueText = "${settings.fontWeight}",
        value = settings.fontWeight.toFloat(),
        range = 300f..700f,
        steps = 3,
        onValueChange = { v -> onUpdate { it.copy(fontWeight = (v / 100f).roundToInt() * 100) } },
    )

    SettingSlider(
        label = "Espaciado entre letras",
        valueText = String.format("%.2f em", settings.letterSpacingEm),
        value = settings.letterSpacingEm,
        range = -0.04f..0.25f,
        onValueChange = { v -> onUpdate { it.copy(letterSpacingEm = v) } },
    )
}

@Composable
private fun TurningTab(
    settings: ReaderSettings,
    activePageTurnMode: PageTurnMode,
    onUpdatePageTurnMode: (PageTurnMode) -> Unit,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
) {
    val glass = LocalGlassPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Método de paso de página", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
        Text(
            "Se guarda por separado para cada archivo o título.",
            style = MaterialTheme.typography.labelSmall,
            color = glass.menuSecondaryText,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TurnMethodCard(
                title = "Scroll\nvertical",
                icon = Icons.Rounded.ViewStream,
                selected = activePageTurnMode == PageTurnMode.VERTICAL_SCROLL,
                onClick = { onUpdatePageTurnMode(PageTurnMode.VERTICAL_SCROLL) },
                modifier = Modifier.weight(1f),
            )
            TurnMethodCard(
                title = "Vertical\npaginado",
                icon = Icons.Rounded.SwapVert,
                selected = activePageTurnMode == PageTurnMode.VERTICAL_PAGED,
                onClick = { onUpdatePageTurnMode(PageTurnMode.VERTICAL_PAGED) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TurnMethodCard(
                title = "Horizontal\nizq. → der.",
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                selected = activePageTurnMode == PageTurnMode.HORIZONTAL_PAGED,
                onClick = { onUpdatePageTurnMode(PageTurnMode.HORIZONTAL_PAGED) },
                modifier = Modifier.weight(1f),
            )
            TurnMethodCard(
                title = "Horizontal\nder. → izq.",
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                selected = activePageTurnMode == PageTurnMode.HORIZONTAL_RTL,
                onClick = { onUpdatePageTurnMode(PageTurnMode.HORIZONTAL_RTL) },
                modifier = Modifier.weight(1f),
            )
        }
    }

    SettingSwitch(
        title = "Zonas táctiles para pasar página",
        subtitle = "Toca los bordes para avanzar/retroceder y el centro para mostrar controles",
        checked = settings.tapZonesEnabled,
        onCheckedChange = { c -> onUpdate { it.copy(tapZonesEnabled = c) } },
    )
    SettingSwitch(
        title = "Invertir zonas táctiles",
        subtitle = "Intercambia zonas para lectura con la mano izquierda",
        checked = settings.invertTapZones,
        onCheckedChange = { c -> onUpdate { it.copy(invertTapZones = c) } },
    )
    SettingSwitch(
        title = "Botones de volumen para pasar página",
        subtitle = "Usa subir y bajar volumen mientras lees",
        checked = settings.volumeKeysTurnPages,
        onCheckedChange = { c -> onUpdate { it.copy(volumeKeysTurnPages = c) } },
    )
    SettingSwitch(
        title = "Mantener pantalla encendida al leer",
        subtitle = "Evita que la pantalla se apague mientras lees o escuchas",
        checked = settings.keepScreenOn,
        onCheckedChange = { c -> onUpdate { it.copy(keepScreenOn = c) } },
    )
    SettingSwitch(
        title = "Mostrar indicador de progreso",
        subtitle = "Pie sutil con página y porcentaje cuando se ocultan los controles",
        checked = settings.showProgressHud,
        onCheckedChange = { c -> onUpdate { it.copy(showProgressHud = c) } },
    )
    SettingSwitch(
        title = "Mostrar encabezado del capítulo",
        subtitle = "Muestra el título del capítulo sobre el texto",
        checked = settings.showChapterHeader,
        onCheckedChange = { c -> onUpdate { it.copy(showChapterHeader = c) } },
    )

    val customBright = settings.screenBrightnessOverride >= 0.05f
    SettingSwitch(
        title = "Ajustar brillo manualmente",
        subtitle = if (customBright) "${(settings.screenBrightnessOverride * 100).roundToInt()}%" else "Usando el brillo del sistema",
        checked = customBright,
        onCheckedChange = { enable ->
            onUpdate { it.copy(screenBrightnessOverride = if (enable) 0.45f else -1f) }
        },
    )
    if (customBright) {
        SettingSlider(
            label = "Nivel de brillo",
            valueText = "${(settings.screenBrightnessOverride * 100).roundToInt()}%",
            value = settings.screenBrightnessOverride,
            range = 0.05f..1.0f,
            onValueChange = { v -> onUpdate { it.copy(screenBrightnessOverride = v) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GlassThemeTab(
    settings: ReaderSettings,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onApplyPreset: (String) -> Unit,
) {
    val glass = LocalGlassPalette.current
    val chipColors = themedChipColors()
    var hexInput by remember(settings.primaryColorHex) { mutableStateOf(settings.primaryColorHex) }
    val normalizedCandidate = remember(hexInput) {
        val clean = hexInput.trim().removePrefix("#").uppercase()
        if (clean.matches(Regex("^[0-9A-F]{6}$"))) "#$clean" else null
    }
    val previewColor = normalizedCandidate?.let { parseHexColor(it) } ?: parseHexColor(settings.primaryColorHex)

    fun applyHexIfValid() {
        val valid = normalizedCandidate ?: return
        onUpdate { it.copy(primaryColorHex = valid) }
    }

    Text("Estilos de fondo", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            Triple("wallpaper_glass", BackdropMode.WALLPAPER_TRANSPARENT, "Fondo transparente"),
            Triple("frosted_ocean", BackdropMode.FROSTED_DARK, "Oscuro esmerilado"),
            Triple("daylight_glass", BackdropMode.FROSTED_LIGHT, "Claro esmerilado"),
            Triple("sepia_glass", BackdropMode.SEPIA_GLASS, "Sepia cristal"),
            Triple("oled_focus", BackdropMode.OLED_DARK, "OLED enfocado"),
            Triple("crisp_paper", BackdropMode.CRISP_PAPER, "Papel nítido"),
        ).forEach { (presetKey, mode, label) ->
            FilterChip(
                selected = settings.backdropMode == mode,
                onClick = { onApplyPreset(presetKey) },
                label = { Text(label) },
                colors = chipColors,
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(previewColor)
                    .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape),
            )
            Column {
                Text("Elige tu color", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
                Text(
                    "Código hex activo: ${settings.primaryColorHex}",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.menuSecondaryText,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    hexInput = raw.take(7).uppercase()
                },
                placeholder = { Text("#0B4674", color = glass.menuSecondaryText) },
                singleLine = true,
                isError = hexInput.isNotBlank() && normalizedCandidate == null,
                supportingText = if (hexInput.isNotBlank() && normalizedCandidate == null) {
                    { Text("Usa formato #RRGGBB (ej. #0B4674)", color = MaterialTheme.colorScheme.error) }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { applyHexIfValid() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = glass.menuText,
                    unfocusedTextColor = glass.menuText,
                    cursorColor = MaterialTheme.colorScheme.primary,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = glass.menuBorder,
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { applyHexIfValid() },
                enabled = normalizedCandidate != null && !normalizedCandidate.equals(settings.primaryColorHex, ignoreCase = true),
                colors = ButtonDefaults.buttonColors(
                    containerColor = glass.seedPrimary,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.height(50.dp),
            ) {
                Text("Aplicar")
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PRIMARY_COLOR_SWATCHES.forEach { (hex, label) ->
                SwatchChip(
                    label = label,
                    swatchColor = parseHexColor(hex),
                    selected = settings.primaryColorHex.equals(hex, ignoreCase = true),
                    onClick = {
                        hexInput = hex
                        onUpdate { it.copy(primaryColorHex = hex) }
                    },
                )
            }
        }
    }

    SettingSlider(
        label = "Opacidad del cristal de la interfaz",
        valueText = "${(settings.uiTransparency * 100).roundToInt()}%",
        value = settings.uiTransparency,
        range = 0.25f..0.98f,
        onValueChange = { v -> onUpdate { it.copy(uiTransparency = v) } },
    )

    SettingSlider(
        label = "Opacidad del fondo de lectura",
        valueText = "${(settings.readerBgOpacity * 100).roundToInt()}%",
        value = settings.readerBgOpacity,
        range = 0.10f..1.0f,
        onValueChange = { v -> onUpdate { it.copy(readerBgOpacity = v) } },
    )
    Text(
        text = "Consejo: Elige “Fondo transparente” y baja la opacidad del fondo para dejar ver tu fondo de pantalla detrás del texto.",
        style = MaterialTheme.typography.bodySmall,
        color = glass.menuSecondaryText,
    )

    SettingSlider(
        label = "Opacidad del resaltado de lectura en voz alta",
        valueText = "${(settings.playbackHighlightAlpha * 100).roundToInt()}%",
        value = settings.playbackHighlightAlpha,
        range = 0.10f..0.65f,
        onValueChange = { v -> onUpdate { it.copy(playbackHighlightAlpha = v) } },
    )

    SettingSwitch(
        title = "Desenfoque de ventana (Android 12+)",
        subtitle = "Aplica desenfoque detrás del fondo transparente",
        checked = settings.enableBlur,
        onCheckedChange = { c -> onUpdate { it.copy(enableBlur = c) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MenusTab(
    settings: ReaderSettings,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onApplyPreset: (String) -> Unit,
) {
    val glass = LocalGlassPalette.current
    val chipColors = themedChipColors()

    // Live preview of the reading toolbar using the active menu customization tokens
    GlassSurface(
        shape = RoundedCornerShape(glass.menuCornerRadius),
        strong = true,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(
                horizontal = if (settings.menuCompactMode) 10.dp else 14.dp,
                vertical = if (settings.menuCompactMode) 6.dp else 10.dp,
            ),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = glass.menuText, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Vista previa del menú", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
                Text("Capítulo 1 · ~4 min", style = MaterialTheme.typography.labelSmall, color = glass.menuSecondaryText)
            }
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = glass.menuText, modifier = Modifier.size(18.dp))
        }
    }

    Text("Cristal y color", style = MaterialTheme.typography.titleMedium, color = glass.menuText)
    GlassThemeTab(settings, onUpdate, onApplyPreset)

    HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.45f))
    Text("Apariencia de menús", style = MaterialTheme.typography.titleMedium, color = glass.menuText)

    Text("Color del texto en menús", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MenuTextMode.entries.forEach { mode ->
            FilterChip(
                selected = settings.menuTextMode == mode && settings.menuTextColorHex.isEmpty(),
                onClick = { onUpdate { it.copy(menuTextMode = mode, menuTextColorHex = "") } },
                label = { Text(mode.label) },
                colors = chipColors,
            )
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MENU_TEXT_SWATCHES.forEach { (hex, label) ->
            val selected = settings.menuTextColorHex.equals(hex, ignoreCase = true)
            SwatchChip(
                label = label,
                swatchColor = if (hex.isEmpty()) glass.menuText else parseHexColor(hex),
                selected = selected,
                onClick = { onUpdate { it.copy(menuTextColorHex = hex) } },
            )
        }
    }

    Text("Color de fondo de los menús", style = MaterialTheme.typography.titleSmall, color = glass.menuText)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MENU_TINT_SWATCHES.forEach { (hex, label) ->
            val selected = settings.menuBgTintHex.equals(hex, ignoreCase = true)
            SwatchChip(
                label = label,
                swatchColor = if (hex.isEmpty()) glass.glassSurfaceStrong else parseHexColor(hex),
                selected = selected,
                onClick = { onUpdate { it.copy(menuBgTintHex = hex) } },
            )
        }
    }

    SettingSlider(
        label = "Opacidad de los menús de lectura",
        valueText = "${(settings.menuBgOpacity * 100).roundToInt()}%",
        value = settings.menuBgOpacity,
        range = 0.30f..1.0f,
        onValueChange = { v -> onUpdate { it.copy(menuBgOpacity = v) } },
    )

    SettingSlider(
        label = "Intensidad del borde cristal",
        valueText = "${(settings.menuBorderOpacity * 100).roundToInt()}%",
        value = settings.menuBorderOpacity,
        range = 0.0f..0.80f,
        onValueChange = { v -> onUpdate { it.copy(menuBorderOpacity = v) } },
    )

    SettingSlider(
        label = "Redondez de esquinas",
        valueText = "${settings.menuCornerRadiusDp.roundToInt()} dp",
        value = settings.menuCornerRadiusDp,
        range = 8f..32f,
        onValueChange = { v -> onUpdate { it.copy(menuCornerRadiusDp = v) } },
    )

    SettingSwitch(
        title = "Menús compactos",
        subtitle = "Reduce la altura de las barras superior e inferior al leer",
        checked = settings.menuCompactMode,
        onCheckedChange = { c -> onUpdate { it.copy(menuCompactMode = c) } },
    )
}

@Composable
private fun SwatchChip(
    label: String,
    swatchColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) glass.seedPrimary else glass.menuText.copy(alpha = 0.08f)
            )
            .border(
                width = if (selected) 1.5.dp else 0.7.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else glass.menuBorder,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(swatchColor)
                .border(0.8.dp, Color.Gray.copy(alpha = 0.55f), CircleShape),
        ) {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (swatchColor.red * 0.299 + swatchColor.green * 0.587 + swatchColor.blue * 0.114 > 0.55f) Color.Black else Color.White,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Color.White else glass.menuText,
        )
    }
}

@Composable
private fun themedChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = LocalGlassPalette.current.menuText.copy(alpha = 0.08f),
    labelColor = LocalGlassPalette.current.menuText,
    iconColor = LocalGlassPalette.current.menuText,
    selectedContainerColor = LocalGlassPalette.current.seedPrimary,
    selectedLabelColor = Color.White,
    selectedLeadingIconColor = Color.White,
)

@Composable
private fun TurnMethodCard(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlassPalette.current
    val bg = if (selected) glass.seedPrimary else glass.menuText.copy(alpha = 0.08f)
    val fg = if (selected) Color.White else glass.menuText
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(
                width = if (selected) 1.5.dp else 0.8.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else glass.menuBorder,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SettingSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    val glass = LocalGlassPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = glass.menuText)
            Text(
                valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = glass.seedPrimary,
                inactiveTrackColor = glass.menuText.copy(alpha = 0.22f),
            ),
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val glass = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = glass.menuText)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = glass.menuSecondaryText,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
