package app.lumen.epubreader.ui.library

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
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
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.lumen.epubreader.bridge.BookCategory
import app.lumen.epubreader.bridge.LibraryBook
import app.lumen.epubreader.ui.components.GlassSurface
import app.lumen.epubreader.ui.theme.LocalGlassPalette
import app.lumen.epubreader.ui.theme.LumenMotion
import app.lumen.epubreader.ui.theme.parseHexColor

val CATEGORY_COLOR_SWATCHES = listOf(
    "#0B4674", // Océano
    "#1E6F9F", // Azul profundo
    "#0288D1", // Celeste
    "#00838F", // Cian oscuro
    "#00695C", // Verde azulado
    "#2D6A4F", // Bosque
    "#43A047", // Esmeralda
    "#9E9D24", // Oliva
    "#F9A825", // Ámbar dorado
    "#EF6C00", // Naranja
    "#D84315", // Terracota
    "#C62828", // Carmesí
    "#AD1457", // Frambuesa
    "#8E24AA", // Amatista
    "#6B4E71", // Ciruela
    "#3F51B5", // Índigo
    "#546E7A", // Pizarra
    "#6D4C41", // Café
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
    var showCustomHex by remember { mutableStateOf(false) }
    var customHexInput by remember { mutableStateOf("#0B4674") }
    var editingCategory by remember { mutableStateOf<BookCategory?>(null) }

    val validCustomHex = remember(customHexInput) {
        val clean = customHexInput.trim().removePrefix("#").uppercase()
        if (clean.matches(Regex("^[0-9A-F]{6}$"))) "#$clean" else null
    }
    val isCustomSelected = CATEGORY_COLOR_SWATCHES.none { it.equals(selectedColor, ignoreCase = true) }
    val fieldShape = RoundedCornerShape(glass.menuCornerRadius.coerceIn(16.dp, 22.dp))
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = glass.menuText,
        unfocusedTextColor = glass.menuText,
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = glass.menuBorder,
        focusedContainerColor = glass.menuText.copy(alpha = 0.05f),
        unfocusedContainerColor = glass.menuText.copy(alpha = 0.04f),
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = glass.menuSecondaryText,
    )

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
                .heightIn(max = 620.dp)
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

            GlassSurface(
                shape = RoundedCornerShape(glass.menuCornerRadius.coerceAtLeast(20.dp)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(14.dp),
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
                        placeholder = { Text("Ej. Ficción, Historia, Por leer…", color = glass.menuSecondaryText) },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        CATEGORY_COLOR_SWATCHES.forEach { hex ->
                            val isSelected = selectedColor.equals(hex, ignoreCase = true)
                            val swatch = parseHexColor(hex)
                            val isLight = swatch.red * 0.299f + swatch.green * 0.587f + swatch.blue * 0.114f > 0.62f
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(29.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.28f),
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        selectedColor = hex
                                        customHexInput = hex
                                    },
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = if (isLight) Color.Black else Color.White,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }

                        // Custom hex color toggle swatch
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(29.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isCustomSelected) parseHexColor(selectedColor)
                                    else glass.menuText.copy(alpha = 0.10f)
                                )
                                .border(
                                    width = if (showCustomHex || isCustomSelected) 2.dp else 1.dp,
                                    color = if (showCustomHex || isCustomSelected) MaterialTheme.colorScheme.primary else glass.menuBorder,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    customHexInput = selectedColor
                                    showCustomHex = !showCustomHex
                                },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = "Color personalizado (Hex)",
                                tint = if (isCustomSelected) Color.White else glass.menuText,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showCustomHex,
                        enter = LumenMotion.collapsibleEnter,
                        exit = LumenMotion.collapsibleExit,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(validCustomHex?.let { parseHexColor(it) } ?: parseHexColor(selectedColor))
                                    .border(1.2.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                            )
                            OutlinedTextField(
                                value = customHexInput,
                                onValueChange = { raw ->
                                    val next = raw.take(7).uppercase()
                                    customHexInput = next
                                    val clean = next.trim().removePrefix("#")
                                    if (clean.matches(Regex("^[0-9A-F]{6}$"))) {
                                        selectedColor = "#$clean"
                                    }
                                },
                                placeholder = { Text("#RRGGBB", color = glass.menuSecondaryText) },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    validCustomHex?.let { selectedColor = it }
                                }),
                                modifier = Modifier.weight(1f),
                            )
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
                                    showCustomHex = false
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
                                showCustomHex = false
                            },
                            shape = RoundedCornerShape(16.dp),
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
                    placeholder = { Text("Crear nueva clasificación…", color = glass.menuSecondaryText) },
                    singleLine = true,
                    shape = RoundedCornerShape(glass.menuCornerRadius.coerceIn(16.dp, 22.dp)),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = glass.menuText,
                        unfocusedTextColor = glass.menuText,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = glass.menuBorder,
                        focusedContainerColor = glass.menuText.copy(alpha = 0.05f),
                        unfocusedContainerColor = glass.menuText.copy(alpha = 0.04f),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = quickName.trim().isNotEmpty(),
                    onClick = {
                        onCreateCategory(quickName.trim(), CATEGORY_COLOR_SWATCHES.first())
                        quickName = ""
                    },
                    shape = RoundedCornerShape(16.dp),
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
