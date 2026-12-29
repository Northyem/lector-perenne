package app.lumen.epubreader.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import app.lumen.epubreader.bridge.BookCategory
import app.lumen.epubreader.bridge.LibraryBook
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import app.lumen.epubreader.ui.theme.parseHexColor

val CATEGORY_COLOR_SWATCHES = listOf(
    "#0B4674",
    "#1E6F9F",
    "#2D6A4F",
    "#6B4E71",
    "#9A5B25",
    "#8C2F39",
    "#4A5759",
    "#3F51B5",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryManagerSheet(
    categories: List<BookCategory>,
    books: List<LibraryBook>,
    extraCategoryLists: List<List<String>> = emptyList(),
    onCreateCategory: (name: String, colorHex: String) -> Unit,
    onRenameCategory: (id: String, name: String, colorHex: String) -> Unit,
    onMoveCategory: (id: String, delta: Int) -> Unit,
    onDeleteCategory: (id: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nameInput by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(CATEGORY_COLOR_SWATCHES.first()) }
    var editingCategory by remember { mutableStateOf<BookCategory?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glass.menuSurfaceStrong,
        contentColor = glass.menuText,
        scrimColor = Color(0x6604101B),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .padding(start = 20.dp, end = 20.dp, bottom = 26.dp),
        ) {
            Text(
                text = "Clasificaciones personalizadas",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "Crea estanterías o etiquetas para organizar tu biblioteca a tu manera.",
                style = MaterialTheme.typography.bodySmall,
                color = glass.menuSecondaryText,
            )

            GlassSurface(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = {
                            Text(
                                if (editingCategory == null) "Nueva clasificación"
                                else "Editar “${editingCategory?.name}”"
                            )
                        },
                        placeholder = { Text("Ej. Ficción, Historia, Por leer…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CATEGORY_COLOR_SWATCHES.forEach { hex ->
                            val isSelected = selectedColor.equals(hex, ignoreCase = true)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(hex))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape,
                                    )
                                    .clickable { selectedColor = hex },
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        if (editingCategory != null) {
                            TextButton(
                                onClick = {
                                    editingCategory = null
                                    nameInput = ""
                                    selectedColor = CATEGORY_COLOR_SWATCHES.first()
                                }
                            ) {
                                Text("Cancelar")
                            }
                        }
                        Button(
                            enabled = nameInput.trim().isNotEmpty(),
                            onClick = {
                                val trimmed = nameInput.trim()
                                val currentEdit = editingCategory
                                if (currentEdit != null) {
                                    onRenameCategory(currentEdit.id, trimmed, selectedColor)
                                } else {
                                    onCreateCategory(trimmed, selectedColor)
                                }
                                editingCategory = null
                                nameInput = ""
                                selectedColor = CATEGORY_COLOR_SWATCHES.first()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0B4674),
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                if (editingCategory == null) Icons.Rounded.Add else Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (editingCategory == null) "Crear" else "Guardar")
                        }
                    }
                }
            }

            if (categories.isEmpty()) {
                Text(
                    text = "Aún no has creado clasificaciones. Empieza añadiendo una arriba.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.menuSecondaryText,
                    modifier = Modifier.padding(vertical = 14.dp),
                )
            } else {
                HorizontalDivider(color = glass.glassBorder)
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 260.dp),
                ) {
                    itemsIndexed(categories, key = { _, cat -> cat.id }) { index, cat ->
                        val count = books.count { it.categoryIds.contains(cat.id) } +
                            extraCategoryLists.count { it.contains(cat.id) }
                        val canMoveUp = index > 0
                        val canMoveDown = index < categories.lastIndex
                        GlassSurface(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(cat.colorHex)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "$count ${if (count == 1) "elemento" else "elementos"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.menuSecondaryText,
                                    )
                                }
                                IconButton(
                                    enabled = canMoveUp,
                                    onClick = { onMoveCategory(cat.id, -1) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Subir clasificación",
                                        tint = if (canMoveUp) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                IconButton(
                                    enabled = canMoveDown,
                                    onClick = { onMoveCategory(cat.id, 1) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Bajar clasificación",
                                        tint = if (canMoveDown) glass.menuText else glass.menuSecondaryText.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingCategory = cat
                                        nameInput = cat.name
                                        selectedColor = cat.colorHex
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Editar clasificación",
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteCategory(cat.id) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Eliminar clasificación",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(17.dp),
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

@Composable
fun AssignCategoriesSheet(
    book: LibraryBook,
    categories: List<BookCategory>,
    onCreateCategory: (name: String, colorHex: String) -> Unit,
    onSaveCategories: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    AssignItemCategoriesSheet(
        itemKey = book.id,
        itemTitle = book.title,
        initialCategoryIds = book.categoryIds,
        categories = categories,
        onCreateCategory = onCreateCategory,
        onSaveCategories = onSaveCategories,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignItemCategoriesSheet(
    itemKey: String,
    itemTitle: String,
    initialCategoryIds: List<String>,
    categories: List<BookCategory>,
    onCreateCategory: (name: String, colorHex: String) -> Unit,
    onSaveCategories: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedIds = remember(itemKey, initialCategoryIds) {
        mutableStateListOf<String>().apply { addAll(initialCategoryIds) }
    }
    var quickName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glass.menuSurfaceStrong,
        contentColor = glass.menuText,
        scrimColor = Color(0x6604101B),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(start = 20.dp, end = 20.dp, bottom = 26.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Label,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Añadir a categorías", style = MaterialTheme.typography.titleLarge)
                    Text(
                        itemTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.menuSecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = quickName,
                    onValueChange = { quickName = it },
                    placeholder = { Text("Crear nueva clasificación…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = quickName.trim().isNotEmpty(),
                    onClick = {
                        onCreateCategory(quickName.trim(), CATEGORY_COLOR_SWATCHES.first())
                        quickName = ""
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0B4674),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Crear clasificación")
                }
            }

            if (categories.isEmpty()) {
                Text(
                    text = "Aún no tienes clasificaciones creadas. Añade una arriba para organizar este libro.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.menuSecondaryText,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.heightIn(max = 260.dp),
                ) {
                    items(categories, key = { it.id }) { cat ->
                        val checked = selectedIds.contains(cat.id)
                        GlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            onClick = {
                                if (checked) selectedIds.remove(cat.id) else selectedIds.add(cat.id)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isNow ->
                                        if (isNow && !selectedIds.contains(cat.id)) selectedIds.add(cat.id)
                                        if (!isNow) selectedIds.remove(cat.id)
                                    },
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(cat.colorHex)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    cat.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSaveCategories(selectedIds.toList()) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0B4674),
                        contentColor = Color.White,
                    ),
                ) {
                    Text("Guardar")
                }
            }
        }
    }
}
