package com.yehleh.aislesense.feature.list

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehleh.aislesense.data.db.dao.ListEntryRow
import com.yehleh.aislesense.data.price.PriceParser
import com.yehleh.aislesense.data.repo.PriceInput
import com.yehleh.aislesense.ui.components.ActionTooltip
import com.yehleh.aislesense.ui.components.StorePriceFields
import com.yehleh.aislesense.data.repo.ListItemUi
import com.yehleh.aislesense.feature.add.AddItemSheet
import com.yehleh.aislesense.feature.settings.LocalShowPrices
import com.yehleh.aislesense.feature.tutorial.TourTarget
import com.yehleh.aislesense.feature.tutorial.TutorialOfferDialog
import com.yehleh.aislesense.feature.tutorial.tourTarget
import com.yehleh.aislesense.ui.components.BestPriceLine
import com.yehleh.aislesense.ui.components.DevBadge
import com.yehleh.aislesense.ui.components.StoreBadges
import com.yehleh.aislesense.ui.components.StoreDot
import com.yehleh.aislesense.ui.components.StorePriceLine
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ListScreen(
    onScan: () -> Unit,
    onEditItem: (Long) -> Unit,
    onSettings: () -> Unit,
    onShowGuide: () -> Unit,
    seenTutorialPrompt: Boolean,
    onMarkTutorialPromptSeen: () -> Unit,
    viewModel: ListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var showTutorialOffer by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var quickEditing by remember { mutableStateOf<ListItemUi?>(null) }

    // Offer the quick guide once on a fresh install; silently skip for users who already have data.
    LaunchedEffect(state.loading, seenTutorialPrompt) {
        if (!state.loading && !seenTutorialPrompt) {
            if (state.hasExistingData) {
                onMarkTutorialPromptSeen()
            } else {
                showTutorialOffer = true
            }
        }
    }

    fun removeWithUndo(entry: ListEntryRow) {
        viewModel.remove(entry)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar("Removed ${entry.name}", actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoRemove(entry)
        }
    }

    fun clearCheckedWithUndo() {
        scope.launch {
            val cleared = viewModel.clearChecked()
            if (cleared.isEmpty()) return@launch
            snackbar.currentSnackbarData?.dismiss()
            val noun = if (cleared.size == 1) "item" else "items"
            val result = snackbar.showSnackbar("Cleared ${cleared.size} $noun", actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoClear(cleared)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("AisleSense")
                        DevBadge()
                    }
                },
                actions = {
                    if (state.hasChecked) {
                        ActionTooltip("Remove checked items from the list") {
                            TextButton(
                                onClick = ::clearCheckedWithUndo,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear checked")
                            }
                        }
                    }
                    ActionTooltip("More options") {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.tourTarget(TourTarget.MORE_MENU),
                        ) { Icon(Icons.Default.MoreVert, "More") }
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                            text = { Text("Quick guide") },
                            onClick = {
                                menuOpen = false
                                onShowGuide()
                            },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            text = { Text("Settings") },
                            onClick = {
                                menuOpen = false
                                onSettings()
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExtendedFloatingActionButton(
                    onClick = onScan,
                    icon = { Icon(Icons.Default.DocumentScanner, null) },
                    text = { Text("Scan list") },
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier
                        .tourTarget(TourTarget.SCAN_LIST)
                        .semantics(mergeDescendants = true) { contentDescription = "Scan list from photo" },
                )
                ExtendedFloatingActionButton(
                    onClick = { showAdd = true },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("Add item") },
                    modifier = Modifier
                        .tourTarget(TourTarget.ADD_ITEM)
                        .semantics(mergeDescendants = true) { contentDescription = "Add item" },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.stores.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = state.selectedStoreId == null,
                            onClick = { viewModel.selectStore(null) },
                            label = { Text("All (${state.totalOpen})") },
                        )
                    }
                    items(state.stores, key = { it.id }) { store ->
                        FilterChip(
                            selected = state.selectedStoreId == store.id,
                            onClick = { viewModel.selectStore(store.id) },
                            label = { Text("${store.name} (${state.counts[store.id] ?: 0})") },
                            leadingIcon = { StoreDot(store) },
                        )
                    }
                }
            }

            if (!state.loading && state.groups.isEmpty()) {
                EmptyList(
                    hasStores = state.stores.isNotEmpty(),
                    filtered = state.selectedStoreId != null,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 176.dp)) {
                    state.groups.forEach { group ->
                        stickyHeader(key = "section-${group.section?.id}") {
                            Text(
                                group.section?.name ?: "Unsorted",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        items(group.items, key = { it.entry.id }) { item ->
                            ListRow(
                                item = item,
                                selectedStoreId = state.selectedStoreId,
                                onToggle = { viewModel.toggle(item.entry) },
                                onEditDetails = { quickEditing = item },
                                onEditItem = { onEditItem(item.entry.itemId) },
                                onRemove = { removeWithUndo(item.entry) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTutorialOffer) {
        TutorialOfferDialog(
            onStartGuide = {
                showTutorialOffer = false
                onMarkTutorialPromptSeen()
                onShowGuide()
            },
            onDismiss = {
                showTutorialOffer = false
                onMarkTutorialPromptSeen()
            },
        )
    }

    if (showAdd) {
        AddItemSheet(onDismiss = { showAdd = false })
    }

    quickEditing?.let { item ->
        ItemDetailsDialog(
            item = item,
            showPrices = LocalShowPrices.current,
            onDismiss = { quickEditing = null },
            onEditFullItem = {
                quickEditing = null
                onEditItem(item.entry.itemId)
            },
            onSave = { note, prices ->
                viewModel.saveDetails(item, note, prices)
                quickEditing = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun ListRow(
    item: ListItemUi,
    selectedStoreId: Long?,
    onToggle: () -> Unit,
    onEditDetails: () -> Unit,
    onEditItem: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showPrices = LocalShowPrices.current
    // The swipe state is remembered across recompositions, so read the latest callback, not the first one.
    val currentOnRemove by rememberUpdatedState(onRemove)
    var rowWidth by remember { mutableFloatStateOf(0f) }
    lateinit var dismissState: SwipeToDismissBoxState
    dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.Settled) return@rememberSwipeToDismissBoxState true
            // A fast flick can request a dismiss after only a short drag; require a deliberate swipe.
            val dragged = abs(dismissState.requireOffset())
            val deliberate = rowWidth > 0f && dragged >= rowWidth * SWIPE_DELETE_FRACTION
            if (deliberate) currentOnRemove()
            deliberate
        },
        positionalThreshold = { totalDistance -> totalDistance * SWIPE_DELETE_FRACTION },
    )
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.onSizeChanged { rowWidth = it.width.toFloat() },
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            val color by animateColorAsState(
                if (dismissState.targetValue == SwipeToDismissBoxValue.Settled) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.errorContainer,
                label = "swipe",
            )
            Box(Modifier.fillMaxSize().background(color).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        val entry = item.entry
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .combinedClickable(onClick = onToggle, onLongClick = onEditItem)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = entry.checked, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                val dim = if (entry.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                Text(
                    entry.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = dim,
                    textDecoration = if (entry.checked) TextDecoration.LineThrough else null,
                )
                entry.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (entry.checked) TextDecoration.LineThrough else null,
                    )
                }
                when {
                    item.stores.isEmpty() ->
                        Text("Any store", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    selectedStoreId == null ->
                        StoreBadges(item.stores, Modifier.padding(top = 2.dp))
                    else -> {
                        val otherStores = item.stores.filter { it.id != selectedStoreId }
                        if (otherStores.isNotEmpty()) {
                            Row(
                                Modifier.padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    "Also at",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                StoreBadges(otherStores)
                            }
                        }
                    }
                }
                if (showPrices) {
                    if (selectedStoreId != null) {
                        item.prices[selectedStoreId]?.let { StorePriceLine(it, Modifier.padding(top = 2.dp)) }
                    } else {
                        BestPriceLine(item.stores, item.prices, Modifier.padding(top = 2.dp))
                    }
                }
            }
            if (!entry.quantity.isNullOrBlank()) {
                Text(
                    entry.quantity,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(end = 16.dp),
                )
            }
            ActionTooltip("Edit note, prices, or item details") {
                IconButton(onClick = onEditDetails) {
                    val hasDetails = !entry.note.isNullOrBlank() || (showPrices && item.prices.isNotEmpty())
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = if (hasDetails) "Edit details for ${entry.name}" else "Add note or price",
                        tint = if (hasDetails) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** How far (as a share of the row width) an item must be dragged before letting go deletes it. */
private const val SWIPE_DELETE_FRACTION = 0.4f

@Composable
private fun ItemDetailsDialog(
    item: ListItemUi,
    showPrices: Boolean,
    onDismiss: () -> Unit,
    onEditFullItem: () -> Unit,
    onSave: (String?, Map<Long, PriceInput>) -> Unit,
) {
    val entry = item.entry
    var note by rememberSaveable(entry.id) { mutableStateOf(entry.note.orEmpty()) }
    var prices by remember(entry.id) {
        mutableStateOf(item.prices.mapValues { (_, price) -> PriceParser.toEditable(price.cents) })
    }
    var sizes by remember(entry.id) {
        mutableStateOf(item.prices.mapValues { (_, price) -> price.size?.format().orEmpty() })
    }
    var invalidPrice by remember { mutableStateOf(false) }
    val showPriceFields = showPrices && item.stores.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${entry.name}") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    placeholder = { Text("e.g. Get the large box") },
                    supportingText = { Text("Remembered with this item for future trips.") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showPriceFields) {
                    Text("Prices", style = MaterialTheme.typography.labelLarge)
                    item.stores.forEach { store ->
                        StorePriceFields(
                            store = store,
                            price = prices[store.id].orEmpty(),
                            size = sizes[store.id].orEmpty(),
                            onPriceChange = {
                                prices = prices + (store.id to it)
                                invalidPrice = false
                            },
                            onSizeChange = {
                                sizes = sizes + (store.id to it)
                                invalidPrice = false
                            },
                            isError = invalidPrice,
                        )
                    }
                    if (invalidPrice) {
                        Text(
                            "Enter a price like 3.49 and a size like 12 oz, lb or dozen",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onEditFullItem,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Edit name, section & stores")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = if (showPriceFields) {
                    item.stores.associate { it.id to PriceParser.parseInput(prices[it.id].orEmpty(), sizes[it.id].orEmpty()) }
                } else {
                    emptyMap()
                }
                if (parsed.values.any { it == null }) {
                    invalidPrice = true
                } else {
                    onSave(note, parsed.mapValues { it.value!! })
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EmptyList(hasStores: Boolean, filtered: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (filtered) "Nothing to buy at this store" else "Your list is empty",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                filtered -> "Tap Add item, or switch to All to see your full list."
                hasStores -> "Tap Add item to type items, or Scan list to read a photo of a handwritten or printed list."
                else -> "Start by adding your stores on the Stores tab, or tap Add item to start your list right away."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
