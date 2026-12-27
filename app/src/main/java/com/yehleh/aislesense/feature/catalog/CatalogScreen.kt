package com.yehleh.aislesense.feature.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehleh.aislesense.feature.settings.LocalShowPrices
import com.yehleh.aislesense.feature.tutorial.TourTarget
import com.yehleh.aislesense.feature.tutorial.tourTarget
import com.yehleh.aislesense.ui.components.ActionTooltip
import com.yehleh.aislesense.ui.components.BestPriceLine
import com.yehleh.aislesense.ui.components.DevBadge
import com.yehleh.aislesense.ui.components.StoreBadges

/** Every remembered item with its section and stores; tap one to change where it can be bought. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    onEditItem: (Long) -> Unit,
    onCreateItem: (String) -> Unit,
    pendingMessage: String? = null,
    onConsumePendingMessage: () -> Unit = {},
    viewModel: CatalogViewModel = hiltViewModel(),
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val showPrices = LocalShowPrices.current

    LaunchedEffect(Unit) {
        viewModel.messages.collect {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(it)
        }
    }

    LaunchedEffect(pendingMessage) {
        if (pendingMessage != null) {
            onConsumePendingMessage()
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(pendingMessage)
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
                        Text("Items & stores")
                        DevBadge()
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onCreateItem(query.trim()) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("New item") },
                modifier = Modifier
                    .tourTarget(TourTarget.NEW_CATALOG_ITEM)
                    .semantics(mergeDescendants = true) { contentDescription = "New item" },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = { Text("Search items") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { viewModel.query.value = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val list = items ?: return@Column
            if (list.isEmpty()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (query.isBlank()) {
                            "No saved items yet. Tap New item to add one here, or add items on the List tab — they're remembered here automatically."
                        } else {
                            "No items match \"$query\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (query.isNotBlank()) {
                        val trimmed = query.trim()
                        FilledTonalButton(onClick = { onCreateItem(trimmed) }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create \"$trimmed\"")
                        }
                    }
                }
                return@Column
            }
            Text(
                "Tap an item to edit its section, stores, or prices. Tap Add to put it on your list.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(2.dp))
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(list, key = { it.id }) { item ->
                    ListItem(
                        headlineContent = { Text(item.name) },
                        overlineContent = { Text(item.sectionName ?: "No section") },
                        supportingContent = {
                            Column {
                                if (item.stores.isEmpty()) {
                                    Text("Any store", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    StoreBadges(item.stores, Modifier.padding(top = 4.dp))
                                }
                                if (showPrices) {
                                    BestPriceLine(item.stores, item.prices, Modifier.padding(top = 2.dp))
                                }
                            }
                        },
                        trailingContent = {
                            ActionTooltip("Add to shopping list") {
                                TextButton(
                                    onClick = { viewModel.addToList(item) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.semantics(mergeDescendants = true) {
                                        contentDescription = "Add ${item.name} to list"
                                    },
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.PlaylistAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add")
                                }
                            }
                        },
                        modifier = Modifier.clickable { onEditItem(item.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
