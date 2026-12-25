package com.yehleh.aislesense.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.yehleh.aislesense.data.db.entities.Section
import com.yehleh.aislesense.data.db.entities.Store
import kotlinx.coroutines.delay

/** Multi-select chips for the stores an item can be bought at. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoreChips(
    stores: List<Store>,
    selected: Set<Long>,
    onToggle: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (stores.isEmpty()) {
        Text(
            "No stores yet. Add them on the Stores tab.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        stores.forEach { store ->
            val isSelected = store.id in selected
            FilterChip(
                selected = isSelected,
                onClick = { onToggle(store.id) },
                label = { Text(store.name) },
                leadingIcon = if (isSelected) {
                    { Icon(Icons.Default.Check, contentDescription = null) }
                } else {
                    { StoreDot(store) }
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = store.badgeColor(),
                    selectedLabelColor = store.onBadgeColor(),
                    selectedLeadingIconColor = store.onBadgeColor(),
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    selectedBorderColor = store.badgeColor(),
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionDropdown(
    sections: List<Section>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    var pendingExpand by remember { mutableStateOf(false) }
    val menuScrollState = rememberScrollState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val label = sections.firstOrNull { it.id == selectedId }?.name ?: "No section"

    // Wait for the soft keyboard to hide before expanding so the bottom sheet doesn't jump under the popup.
    LaunchedEffect(pendingExpand, imeVisible) {
        if (!pendingExpand) return@LaunchedEffect
        if (imeVisible) delay(300)
        expanded = true
        pendingExpand = false
    }

    // Always open at the top when no section is picked so consecutive entries don't inherit a stale scroll offset.
    LaunchedEffect(expanded) {
        if (expanded) menuScrollState.scrollTo(0)
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { wantExpand ->
            if (wantExpand) {
                if (imeVisible) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    pendingExpand = true
                } else {
                    expanded = true
                }
            } else {
                pendingExpand = false
                expanded = false
            }
        },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            label = { Text("Section") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            scrollState = menuScrollState,
            modifier = Modifier
                .heightIn(max = 360.dp)
                .drawWithContent {
                    drawContent()
                    val maxScroll = menuScrollState.maxValue
                    if (maxScroll > 0) {
                        val contentHeight = size.height
                        val viewportHeight = (contentHeight - maxScroll).coerceAtLeast(1f)
                        val thumbHeight = (viewportHeight * (viewportHeight / contentHeight))
                            .coerceAtLeast(24.dp.toPx())
                            .coerceAtMost(viewportHeight)
                        val progress = menuScrollState.value.toFloat() / maxScroll.toFloat()
                        val thumbTop = menuScrollState.value + progress * (viewportHeight - thumbHeight)
                        val thumbWidth = 3.dp.toPx()
                        drawRoundRect(
                            color = thumbColor,
                            topLeft = Offset(size.width - thumbWidth - 4.dp.toPx(), thumbTop),
                            size = Size(thumbWidth, thumbHeight),
                            cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f),
                        )
                    }
                },
        ) {
            sections.forEach { section ->
                DropdownMenuItem(
                    text = { Text(section.name) },
                    onClick = {
                        onSelect(section.id)
                        expanded = false
                    },
                )
            }
        }
    }
}
