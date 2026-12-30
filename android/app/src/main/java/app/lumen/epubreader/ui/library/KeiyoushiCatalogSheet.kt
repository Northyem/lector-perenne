package app.lumen.epubreader.ui.library

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import app.lumen.epubreader.ui.theme.LumenMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumen.epubreader.bridge.ContentWarning
import app.lumen.epubreader.bridge.KeiyoushiCatalog
import app.lumen.epubreader.bridge.KeiyoushiExtension
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import app.lumen.epubreader.extensions.InstalledExtensionRecord
import app.lumen.epubreader.ui.components.BookLosingPagesLoader
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette

/**
 * Translucent catalog browser for Keiyoushi / Mihon protobuf (`index.pb`) extension repositories.
 * Supports verifying APK SHA-256 signatures against `Index.signingKey`, installing compatible
 * `extensionLib` 1.6 extensions directly inside the app (read-only DEX for Android 14+),
 * updating by `versionCode`, and streaming titles/chapters directly from the web without downloading.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KeiyoushiCatalogSheet(
    catalog: KeiyoushiCatalog,
    installedExtensions: List<InstalledExtensionRecord>,
    installingPackage: String?,
    isRefreshing: Boolean,
    offlineNotice: String?,
    onRefresh: () -> Unit,
    onInstallExtension: (KeiyoushiExtension, String) -> Unit,
    onOpenInstalledExtension: (String) -> Unit,
    onUninstallExtension: (String) -> Unit,
    onOpenAsWebGallery: (homeUrl: String, title: String) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val installedByPkg = remember(installedExtensions) {
        installedExtensions.associateBy { it.packageName }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedLang by remember { mutableStateOf("all") }
    var selectedWarning by remember { mutableStateOf<ContentWarning?>(null) }
    var expandedPkg by remember { mutableStateOf<String?>(null) }
    var pendingInstall by remember { mutableStateOf<Pair<KeiyoushiExtension, Boolean>?>(null) }
    var showWarningMenu by remember { mutableStateOf(false) }

    val availableLanguages = remember(catalog.extensions) {
        val counts = mutableMapOf<String, Int>()
        catalog.extensions.forEach { ext ->
            ext.sources.map { it.language.lowercase().trim() }.filter { it.isNotEmpty() }.distinct()
                .forEach { lang -> counts[lang] = (counts[lang] ?: 0) + 1 }
        }
        counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.key == "es" || it.key.startsWith("es-") }
                    .thenByDescending { it.value }
                    .thenBy { it.key }
            )
            .map { it.key to it.value }
    }

    val totalSources = remember(catalog.extensions) {
        catalog.extensions.sumOf { it.sources.size }
    }

    val filteredExtensions = remember(catalog.extensions, searchQuery, selectedLang, selectedWarning) {
        val q = searchQuery.trim().lowercase()
        catalog.extensions.filter { ext ->
            val langOk = selectedLang == "all" || ext.sources.any {
                it.language.equals(selectedLang, ignoreCase = true)
            }
            val warningOk = selectedWarning == null || ext.contentWarning == selectedWarning
            val queryOk = q.isEmpty() ||
                ext.name.lowercase().contains(q) ||
                ext.packageName.lowercase().contains(q) ||
                ext.sources.any {
                    it.name.lowercase().contains(q) ||
                        it.homeUrl.lowercase().contains(q) ||
                        it.id.contains(q)
                }
            langOk && warningOk && queryOk
        }
    }

    val chipBg = glass.menuText.copy(alpha = 0.08f)
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = chipBg,
        labelColor = glass.menuText,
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .padding(start = 18.dp, end = 18.dp, bottom = 22.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = catalog.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (catalog.badgeLabel.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0B4674))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = catalog.badgeLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                    Text(
                        text = "${catalog.extensions.size} extensiones · $totalSources fuentes",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.menuSecondaryText,
                    )
                }
                if (isRefreshing) {
                    BookLosingPagesLoader(size = 28.dp, modifier = Modifier.padding(end = 2.dp))
                } else {
                    IconButton(onClick = onRefresh, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar catálogo", tint = glass.menuText)
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = glass.menuText)
                }
            }

            // Signing key + info notice
            if (catalog.signingKey.isNotBlank() || catalog.contact.website.isNotBlank()) {
                GlassSurface(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (catalog.signingKey.isNotBlank()) {
                                "Firma: ${catalog.signingKey.take(20)}…"
                            } else {
                                catalog.contact.website
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = glass.menuSecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (catalog.signingKey.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    copyToClipboard(context, "Firma Keiyoushi", catalog.signingKey)
                                    onNotify("Huella de firma copiada")
                                },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar firma", modifier = Modifier.size(14.dp))
                            }
                        }
                        if (catalog.contact.website.isNotBlank()) {
                            IconButton(
                                onClick = { openExternalUrl(context, catalog.contact.website, onNotify) },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Abrir sitio", modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }

            // Honest scope note matching spec
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x330B4674))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp).padding(top = 1.dp),
                )
                Text(
                    text = offlineNotice
                        ?: "Pulsa Instalar en cualquier extensión compatible (extensionLib 1.6). Se verifica la firma SHA-256 del APK contra signingKey y sus capítulos se leen directamente desde la web sin descargarlos.",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.menuSecondaryText,
                )
            }

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar extensión, paquete o fuente…", color = glass.menuSecondaryText) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda", tint = glass.menuText)
                        }
                    }
                },
                singleLine = true,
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
                modifier = Modifier.fillMaxWidth(),
            )

            // Dynamic language filter row
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                FilterChip(
                    selected = selectedLang == "all",
                    onClick = { selectedLang = "all" },
                    label = { Text("Todos (${catalog.extensions.size})") },
                    colors = chipColors,
                )
                availableLanguages.take(18).forEach { (lang, count) ->
                    FilterChip(
                        selected = selectedLang == lang,
                        onClick = { selectedLang = if (selectedLang == lang) "all" else lang },
                        label = { Text("${lang.uppercase()} ($count)") },
                        colors = chipColors,
                    )
                }
            }

            // Collapsible ContentWarning rating dropdown
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box {
                    GlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        onClick = { showWarningMenu = !showWarningMenu },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = selectedWarning?.label ?: "Todas las clasificaciones",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = glass.menuText,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = if (showWarningMenu) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Desplegar clasificación",
                                tint = glass.menuSecondaryText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showWarningMenu,
                        onDismissRequest = { showWarningMenu = false },
                        containerColor = glass.menuSurfaceStrong,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Todas las clasificaciones",
                                    color = glass.menuText,
                                    fontWeight = if (selectedWarning == null) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            trailingIcon = if (selectedWarning == null) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                selectedWarning = null
                                showWarningMenu = false
                            },
                        )
                        listOf(ContentWarning.SAFE, ContentWarning.MIXED, ContentWarning.NSFW).forEach { cw ->
                            val isSel = selectedWarning == cw
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        cw.label,
                                        color = glass.menuText,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                trailingIcon = if (isSel) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    selectedWarning = cw
                                    showWarningMenu = false
                                },
                            )
                        }
                    }
                }

                Text(
                    text = "${filteredExtensions.size} / ${catalog.extensions.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.menuSecondaryText,
                )
            }

            HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.5f))

            if (filteredExtensions.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                ) {
                    Text(
                        text = "No hay extensiones que coincidan con el filtro actual.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.menuSecondaryText,
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                ) {
                    items(filteredExtensions, key = { it.packageName.ifBlank { "${it.name}_${it.versionCode}" } }) { ext ->
                        val isExpanded = expandedPkg == ext.packageName
                        val installedRec = installedByPkg[ext.packageName]
                        val isInstalling = installingPackage == ext.packageName
                        ExtensionCard(
                            ext = ext,
                            installedRecord = installedRec,
                            isInstalling = isInstalling,
                            expanded = isExpanded,
                            onToggleExpand = {
                                expandedPkg = if (isExpanded) null else ext.packageName
                            },
                            onInstall = {
                                val isUpdate = installedRec != null && ext.versionCode > installedRec.versionCode
                                pendingInstall = ext to isUpdate
                            },
                            onOpenInstalled = { onOpenInstalledExtension(ext.packageName) },
                            onUninstall = { onUninstallExtension(ext.packageName) },
                            onOpenAsGallery = { url, title -> onOpenAsWebGallery(url, title) },
                            onCopy = { label, text ->
                                copyToClipboard(context, label, text)
                                onNotify("$label copiado")
                            },
                            onOpenExternal = { url -> openExternalUrl(context, url, onNotify) },
                        )
                    }
                }
            }
        }
    }

    pendingInstall?.let { (ext, isUpdate) ->
        AlertDialog(
            onDismissRequest = { pendingInstall = null },
            containerColor = glass.menuSurfaceStrong,
            titleContentColor = glass.menuText,
            textContentColor = glass.menuText,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = {
                Text(
                    text = if (isUpdate) "¿Actualizar extensión?" else "¿Instalar extensión?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = ext.name.ifBlank { ext.packageName },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = glass.menuText,
                    )
                    Text(
                        text = ext.packageName,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = glass.menuSecondaryText,
                    )
                    Text(
                        text = buildString {
                            append("Versión ${ext.versionName.ifBlank { "?" }} (código ${ext.versionCode})")
                            if (ext.extensionLib.isNotBlank()) append(" · lib ${ext.extensionLib}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.menuSecondaryText,
                    )
                    Text(
                        text = if (catalog.signingKey.isNotBlank()) {
                            "Firma esperada (SHA-256): ${catalog.signingKey.take(20)}…"
                        } else {
                            "Este catálogo no especifica huella de firma SHA-256."
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = glass.menuSecondaryText,
                    )
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x330B4674))
                            .padding(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Se instala dentro de Lector Perenne para leer directamente en línea (no abre el instalador APK del sistema).",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.menuText,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x339A5B25))
                            .padding(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFFFB74D),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Advertencia: las extensiones de terceros tienen acceso a la app y a la red, y podrían contener código malicioso. Instala solo fuentes de confianza.",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.menuText,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingInstall = null }) {
                    Text("Cancelar", color = glass.menuSecondaryText)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingInstall = null
                        onInstallExtension(ext, catalog.signingKey)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0B4674),
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (isUpdate) "Actualizar en la app" else "Instalar en la app")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtensionCard(
    ext: KeiyoushiExtension,
    installedRecord: InstalledExtensionRecord?,
    isInstalling: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onInstall: () -> Unit,
    onOpenInstalled: () -> Unit,
    onUninstall: () -> Unit,
    onOpenAsGallery: (String, String) -> Unit,
    onCopy: (String, String) -> Unit,
    onOpenExternal: (String) -> Unit,
) {
    val glass = LocalGlassPalette.current
    val hasUpdate = installedRecord != null && ext.versionCode > installedRecord.versionCode
    val langs = remember(ext.sources) {
        ext.sources.map { it.language.uppercase() }.filter { it.isNotBlank() }.distinct()
    }
    val cwColor = when (ext.contentWarning) {
        ContentWarning.SAFE -> Color(0xFF2D6A4F)
        ContentWarning.MIXED -> Color(0xFF9A5B25)
        ContentWarning.NSFW -> Color(0xFF8C2F39)
        ContentWarning.UNSPECIFIED -> Color(0xFF4A5759)
    }

    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = ext.name.ifBlank { ext.packageName },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (ext.contentWarning != ContentWarning.UNSPECIFIED) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cwColor.copy(alpha = 0.85f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = ext.contentWarning.label,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append("v${ext.versionName.ifBlank { "?" }}")
                            append(" (código ${ext.versionCode})")
                            if (ext.extensionLib.isNotBlank()) append(" · lib ${ext.extensionLib}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.menuSecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Inline install / update / open button right on the card
                if (isInstalling) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp).size(20.dp),
                    )
                } else if (installedRecord != null && !hasUpdate) {
                    Button(
                        onClick = onOpenInstalled,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF2D6A4F),
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(32.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Abrir", fontSize = 11.sp)
                    }
                } else if (ext.resources.apkUrl.isNotBlank()) {
                    Button(
                        onClick = onInstall,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4674),
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(32.dp),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(if (hasUpdate) "Actualizar" else "Instalar", fontSize = 11.sp)
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Contraer" else "Expandir",
                    tint = glass.menuSecondaryText,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            if (langs.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    langs.take(6).forEach { lang ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .border(0.7.dp, glass.menuBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(text = lang, fontSize = 9.sp, color = glass.menuSecondaryText)
                        }
                    }
                    if (langs.size > 6) {
                        Text("+${langs.size - 6}", fontSize = 9.sp, color = glass.menuSecondaryText)
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = LumenMotion.collapsibleEnter,
                exit = LumenMotion.collapsibleExit,
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    Text(
                        text = ext.packageName,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = glass.menuSecondaryText,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (installedRecord != null) {
                            TextButton(onClick = onOpenInstalled) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Explorar en línea", fontSize = 11.sp)
                            }
                            TextButton(onClick = onUninstall) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Desinstalar", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (ext.resources.apkUrl.isNotBlank()) {
                            TextButton(onClick = { onCopy("URL APK", ext.resources.apkUrl) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copiar APK", fontSize = 11.sp)
                            }
                            TextButton(onClick = { onOpenExternal(ext.resources.apkUrl) }) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("APK externo", fontSize = 11.sp)
                            }
                        }
                        if (ext.resources.jarUrl.isNotBlank()) {
                            TextButton(onClick = { onCopy("URL JAR", ext.resources.jarUrl) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copiar JAR", fontSize = 11.sp)
                            }
                        }
                    }

                    if (ext.sources.isNotEmpty()) {
                        HorizontalDivider(color = glass.menuBorder.copy(alpha = 0.45f))
                        Text(
                            text = "Fuentes (${ext.sources.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                        )
                        ext.sources.forEach { src ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(glass.menuText.copy(alpha = 0.06f))
                                    .padding(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "${src.name.ifBlank { ext.name }} (${src.language.uppercase()})",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = glass.menuText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "ID ${src.id}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        color = glass.menuSecondaryText,
                                        modifier = Modifier.clickable { onCopy("Source ID", src.id) },
                                    )
                                }
                                if (src.homeUrl.isNotBlank()) {
                                    Text(
                                        text = src.homeUrl,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = { onOpenAsGallery(src.homeUrl, src.name.ifBlank { ext.name }) }
                                        ) {
                                            Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Abrir como galería", fontSize = 10.sp)
                                        }
                                        TextButton(onClick = { onOpenExternal(src.homeUrl) }) {
                                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Navegador", fontSize = 10.sp)
                                        }
                                    }
                                }
                                src.message?.takeIf { it.isNotBlank() }?.let { msg ->
                                    Text(text = msg, fontSize = 10.sp, color = glass.menuSecondaryText)
                                }
                                if (src.mirrorUrls.isNotEmpty()) {
                                    Text(
                                        text = "Espejos: ${src.mirrorUrls.joinToString(", ")}",
                                        fontSize = 9.sp,
                                        color = glass.menuSecondaryText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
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

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun openExternalUrl(context: Context, url: String, onNotify: (String) -> Unit) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }.onFailure {
        onNotify("No se pudo abrir el enlace externo")
    }
}
