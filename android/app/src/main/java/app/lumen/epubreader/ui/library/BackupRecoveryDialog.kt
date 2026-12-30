package app.lumen.epubreader.ui.library

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import app.lumen.epubreader.ui.theme.LumenMotion

/**
 * Translucent Material Design 3 dialog to save or restore a minimal Home library
 * reading-progress backup (titles, percentages, and exact reading positions only).
 */
@Composable
fun BackupRecoveryDialog(
    localBooksCount: Int,
    onlineHomeCount: Int,
    pendingRestoreCount: Int,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val totalHome = localBooksCount + onlineHomeCount
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(1f, animationSpec = LumenMotion.fluidSpec(360))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassSurface(
            shape = RoundedCornerShape(glass.menuCornerRadius),
            strong = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .graphicsLayer {
                    val v = entrance.value
                    alpha = v.coerceIn(0f, 1f)
                    val s = 0.92f + 0.08f * v
                    scaleX = s
                    scaleY = s
                },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(20.dp),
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
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "Recuperación",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = glass.menuText,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Cerrar",
                            tint = glass.menuText,
                        )
                    }
                }

                Text(
                    text = "Crea copias de respaldo y recupera tus datos de lectura con facilidad.",
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.menuSecondaryText,
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(glass.menuText.copy(alpha = 0.06f))
                        .border(0.7.dp, glass.menuBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "$totalHome ${if (totalHome == 1) "obra" else "obras"} en tu inicio",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = glass.menuText,
                    )
                    Text(
                        text = "$localBooksCount locales · $onlineHomeCount en línea",
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.menuSecondaryText,
                    )
                    if (pendingRestoreCount > 0) {
                        Text(
                            text = "$pendingRestoreCount ${if (pendingRestoreCount == 1) "progreso local pendiente" else "progresos locales pendientes"} de aplicar al importar el archivo.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        enabled = totalHome > 0,
                        onClick = {
                            onDismiss()
                            onExportBackup()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.seedPrimary,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Guardar", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onImportBackup()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Rounded.Restore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Restaurar", color = glass.menuText, maxLines = 1)
                    }
                }
            }
        }
    }
}
