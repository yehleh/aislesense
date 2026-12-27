package com.yehleh.aislesense.feature.stores

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehleh.aislesense.ui.components.ActionTooltip
import kotlinx.coroutines.launch

/** Lets the user match a store's aisle layout and hide sections that don't apply to it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionOrderScreen(onBack: () -> Unit, viewModel: SectionOrderViewModel = hiltViewModel()) {
    val storeSections by viewModel.storeSections.collectAsStateWithLifecycle()
    val visibleSections = storeSections.visible
    val hiddenSections = storeSections.hidden
    val storeName by viewModel.storeName.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var addingSection by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    // Hold local order while dragging so rows swap at 60fps and commit once on drop.
    var ordered by remember { mutableStateOf(visibleSections) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(visibleSections, draggingId) {
        if (draggingId == null) ordered = visibleSections
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (storeName.isEmpty()) "Section order" else "$storeName aisles") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    ActionTooltip("Add a new section") {
                        IconButton(onClick = { addingSection = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Add section")
                        }
                    }
                    ActionTooltip("Restore default order and show hidden sections") {
                        TextButton(onClick = { confirmReset = true }) { Text("Reset") }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Text(
                "Drag handles or use arrows to order sections the way you walk through this store. Hide sections this store doesn't have.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(ordered, key = { _, s -> s.id }) { index, section ->
                    val isDragging = draggingId == section.id
                    Surface(
                        shadowElevation = if (isDragging) 6.dp else 0.dp,
                        modifier = Modifier
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragging) dragOffsetY else 0f }
                            .then(if (isDragging) Modifier else Modifier.animateItem()),
                    ) {
                        Column {
                            ListItem(
                                colors = ListItemDefaults.colors(
                                    containerColor = if (isDragging) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                ),
                                headlineContent = { Text(section.name) },
                                leadingContent = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .pointerInput(section.id) {
                                                    detectDragGestures(
                                                        onDragStart = {
                                                            draggingId = section.id
                                                            dragOffsetY = 0f
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                        onDragEnd = {
                                                            val finalIds = ordered.map { it.id }
                                                            draggingId = null
                                                            dragOffsetY = 0f
                                                            viewModel.reorder(finalIds)
                                                        },
                                                        onDragCancel = {
                                                            draggingId = null
                                                            dragOffsetY = 0f
                                                            ordered = visibleSections
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            dragOffsetY += dragAmount.y
                                                            val currentIndex = ordered.indexOfFirst { it.id == section.id }
                                                            if (currentIndex < 0) return@detectDragGestures
                                                            val visible = listState.layoutInfo.visibleItemsInfo
                                                            val itemInfo = visible.firstOrNull { it.index == currentIndex }
                                                                ?: return@detectDragGestures
                                                            val itemCenter = itemInfo.offset + itemInfo.size / 2f + dragOffsetY

                                                            val nextInfo = if (currentIndex < ordered.lastIndex) {
                                                                visible.firstOrNull { it.index == currentIndex + 1 }
                                                            } else {
                                                                null
                                                            }
                                                            val prevInfo = if (currentIndex > 0) {
                                                                visible.firstOrNull { it.index == currentIndex - 1 }
                                                            } else {
                                                                null
                                                            }
                                                            if (nextInfo != null && itemCenter > nextInfo.offset + nextInfo.size / 2f) {
                                                                ordered = ordered.moved(currentIndex, currentIndex + 1)
                                                                dragOffsetY -= nextInfo.size
                                                            } else if (prevInfo != null && itemCenter < prevInfo.offset + prevInfo.size / 2f) {
                                                                ordered = ordered.moved(currentIndex, currentIndex - 1)
                                                                dragOffsetY += prevInfo.size
                                                            }

                                                            val viewportStart = listState.layoutInfo.viewportStartOffset
                                                            val viewportEnd = listState.layoutInfo.viewportEndOffset
                                                            val edgeZone = 140f
                                                            val draggedTop = itemInfo.offset + dragOffsetY
                                                            val draggedBottom = draggedTop + itemInfo.size
                                                            if (draggedBottom > viewportEnd - edgeZone && listState.canScrollForward) {
                                                                val delta = ((draggedBottom - (viewportEnd - edgeZone)) * 0.25f)
                                                                    .coerceIn(4f, 28f)
                                                                scope.launch { listState.scrollBy(delta) }
                                                            } else if (draggedTop < viewportStart + edgeZone && listState.canScrollBackward) {
                                                                val delta = ((draggedTop - (viewportStart + edgeZone)) * 0.25f)
                                                                    .coerceIn(-28f, -4f)
                                                                scope.launch { listState.scrollBy(delta) }
                                                            }
                                                        },
                                                    )
                                                },
                                        ) {
                                            Icon(
                                                Icons.Default.DragHandle,
                                                contentDescription = "Reorder ${section.name}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text("${index + 1}", style = MaterialTheme.typography.labelLarge)
                                    }
                                },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ActionTooltip("Move up") {
                                            IconButton(
                                                onClick = {
                                                    viewModel.move(index, -1)
                                                    val target = (index - 1).coerceAtLeast(0)
                                                    val firstVisible = listState.firstVisibleItemIndex
                                                    if (target <= firstVisible) {
                                                        scope.launch { listState.animateScrollToItem((target - 1).coerceAtLeast(0)) }
                                                    }
                                                },
                                                enabled = index > 0,
                                                modifier = Modifier.size(40.dp),
                                            ) {
                                                Icon(Icons.Default.KeyboardArrowUp, "Move ${section.name} up")
                                            }
                                        }
                                        ActionTooltip("Move down") {
                                            IconButton(
                                                onClick = {
                                                    viewModel.move(index, 1)
                                                    val target = (index + 1).coerceAtMost(ordered.lastIndex)
                                                    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
                                                    if (lastVisible != null && target >= lastVisible) {
                                                        scope.launch {
                                                            listState.animateScrollToItem((listState.firstVisibleItemIndex + 1).coerceAtMost(ordered.lastIndex))
                                                        }
                                                    }
                                                },
                                                enabled = index < ordered.lastIndex,
                                                modifier = Modifier.size(40.dp),
                                            ) {
                                                Icon(Icons.Default.KeyboardArrowDown, "Move ${section.name} down")
                                            }
                                        }
                                        ActionTooltip("Hide from this store") {
                                            IconButton(
                                                onClick = { viewModel.hide(section.id) },
                                                modifier = Modifier.size(40.dp),
                                            ) {
                                                Icon(
                                                    Icons.Default.VisibilityOff,
                                                    contentDescription = "Hide ${section.name}",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                }

                if (ordered.isEmpty() && hiddenSections.isNotEmpty()) {
                    item(key = "all-hidden-note") {
                        Text(
                            "All sections are hidden for this store.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }

                if (hiddenSections.isNotEmpty()) {
                    item(key = "hidden-header") {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)) {
                            Text(
                                "Not in this store (${hiddenSections.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "Hidden from this store's aisles. Tap + to add back.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(hiddenSections, key = { "hidden-${it.id}" }) { section ->
                        Column(Modifier.animateItem()) {
                            ListItem(
                                headlineContent = {
                                    Text(
                                        section.name,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                trailingContent = {
                                    ActionTooltip("Show in this store") {
                                        IconButton(onClick = { viewModel.show(section.id) }) {
                                            Icon(Icons.Default.Add, contentDescription = "Show ${section.name}")
                                        }
                                    }
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    if (addingSection) {
        SectionNameDialog(
            title = "Add section",
            initialName = "",
            confirmLabel = "Add",
            onDismiss = { addingSection = false },
            onSave = { name, onError ->
                viewModel.addSection(name, onSuccess = { addingSection = false }, onError = onError)
            },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(if (storeName.isEmpty()) "Reset section order?" else "Reset $storeName aisles?") },
            text = { Text("This restores the default section order and shows all hidden sections for this store.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    viewModel.reset()
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}
