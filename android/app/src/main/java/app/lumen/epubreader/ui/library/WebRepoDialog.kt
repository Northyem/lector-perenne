package app.lumen.epubreader.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lumen.epubreader.bridge.KeiyoushiCatalogSummary
import app.lumen.epubreader.ui.components.BookLosingPagesLoader
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette

/**
 * Translucent Material Design 3 dialog to import web image repositories, direct
 * document/image links, Keiyoushi/Mihon `index.pb` catalogs, or open installed extensions.
 */
@Composable
fun WebRepoDialog(
    isLoading: Boolean,
    discoveredDocuments: List<String>,
    savedCatalogs: List<KeiyoushiCatalogSummary>,
    installedExtensionsCount: Int = 0,
    errorText: String?,
    onImportUrl: (url: String, titleOverride: String) -> Unit,
    onImportDocumentUrl: (docUrl: String) -> Unit,
    onOpenSavedCatalog: (sourceUrl: String) -> Unit,
    onDeleteSavedCatalog: (sourceUrl: String) -> Unit,
    onOpenInstalledExtensions: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    var urlText by remember { mutableStateOf("") }
    var titleText by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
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
                    .heightIn(max = 580.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "Internet",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isLoading,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Cerrar",
                            tint = glass.menuText,
                        )
                    }
                }

                // Direct shortcut to installed extensions browser
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(glass.seedPrimary.copy(alpha = 0.22f))
                        .clickable(enabled = !isLoading) {
                            onDismiss()
                            onOpenInstalledExtensions()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Extension,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (installedExtensionsCount == 0) "Extensiones instaladas" else "Extensiones instaladas ($installedExtensionsCount)",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                        )
                        Text(
                            text = "Explorar fuentes activas en línea",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.menuSecondaryText,
                        )
                    }
                    Text(
                        text = "Abrir",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Text(
                    text = "Pega un enlace a una galería HTML, repositorio de GitHub, feed JSON/RSS/OPDS, imagen directa o un catálogo de extensiones protobuf/gzip (index.pb).",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.menuSecondaryText,
                )

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = glass.menuText,
                    unfocusedTextColor = glass.menuText,
                    cursorColor = MaterialTheme.colorScheme.primary,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = glass.menuBorder,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    unfocusedLabelColor = glass.menuSecondaryText,
                    focusedContainerColor = glass.menuText.copy(alpha = 0.05f),
                    unfocusedContainerColor = glass.menuText.copy(alpha = 0.04f),
                )

                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    label = { Text("Enlace (URL)") },
                    placeholder = { Text("https://… o enlace index.pb", color = glass.menuSecondaryText.copy(alpha = 0.7f)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    singleLine = true,
                    enabled = !isLoading,
                    colors = fieldColors,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text("Título opcional") },
                    placeholder = { Text("Se detectará automáticamente", color = glass.menuSecondaryText.copy(alpha = 0.7f)) },
                    singleLine = true,
                    enabled = !isLoading,
                    colors = fieldColors,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        BookLosingPagesLoader(size = 26.dp)
                        Text(
                            text = "Analizando enlace o catálogo…",
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.menuSecondaryText,
                        )
                    }
                }

                if (savedCatalogs.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Catálogos guardados (${savedCatalogs.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = glass.menuText,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        savedCatalogs.forEach { cat ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(glass.menuText.copy(alpha = 0.08f))
                                    .clickable(enabled = !isLoading) { onOpenSavedCatalog(cat.sourceUrl) }
                                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Extension,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = glass.menuText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${cat.extensionCount} extensiones · ${cat.sourceCount} fuentes",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.menuSecondaryText,
                                        maxLines = 1,
                                    )
                                }
                                IconButton(
                                    enabled = !isLoading,
                                    onClick = { onDeleteSavedCatalog(cat.sourceUrl) },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Eliminar catálogo guardado",
                                        tint = glass.menuSecondaryText,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (discoveredDocuments.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Documentos detectados en el enlace (${discoveredDocuments.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = glass.menuText,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        discoveredDocuments.take(8).forEach { docUrl ->
                            val label = docUrl.substringAfterLast('/').substringBefore('?').ifBlank { docUrl }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(glass.menuText.copy(alpha = 0.08f))
                                    .clickable(enabled = !isLoading) { onImportDocumentUrl(docUrl) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.menuText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss, enabled = !isLoading) {
                        Text("Cancelar", color = glass.menuText)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onImportUrl(urlText.trim(), titleText.trim()) },
                        enabled = !isLoading && urlText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4674),
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Abrir enlace")
                    }
                }
            }
        }
    }
}
