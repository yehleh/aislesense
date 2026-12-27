package com.yehleh.aislesense.feature.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehleh.aislesense.feature.settings.LocalShowPrices
import com.yehleh.aislesense.ui.components.ActionTooltip
import com.yehleh.aislesense.ui.components.SectionDropdown
import com.yehleh.aislesense.ui.components.StoreChips
import com.yehleh.aislesense.ui.components.StorePriceFields

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemEditorScreen(
    onBack: (message: String?) -> Unit,
    viewModel: ItemEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val stores by viewModel.stores.collectAsStateWithLifecycle()
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val showPrices = LocalShowPrices.current
    val nameFocus = remember { FocusRequester() }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(state.done) { if (state.done) onBack(state.doneMessage) }
    LaunchedEffect(state.loaded, state.isNew) {
        if (state.loaded && state.isNew && state.name.isBlank()) {
            nameFocus.requestFocus()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "New item" else "Edit item") },
                navigationIcon = {
                    IconButton(onClick = { onBack(null) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    if (!state.isNew) {
                        ActionTooltip("Delete item") {
                            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete item") }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding()
                .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::onNameChange,
                label = { Text("Name") },
                singleLine = true,
                isError = state.error != null,
                supportingText = state.error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
            )
            SectionDropdown(sections, state.sectionId, viewModel::onSectionChange, Modifier.fillMaxWidth())
            Text("Available at", style = MaterialTheme.typography.labelLarge)
            StoreChips(stores, state.storeIds, viewModel::toggleStore)
            Text(
                "These stores are filled in automatically whenever you add this item. Leave unselected if it's available at any store.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showPrices && state.storeIds.isNotEmpty()) {
                Text("Prices", style = MaterialTheme.typography.labelLarge)
                stores.filter { it.id in state.storeIds }.forEach { store ->
                    StorePriceFields(
                        store = store,
                        price = state.prices[store.id].orEmpty(),
                        size = state.sizes[store.id].orEmpty(),
                        onPriceChange = { viewModel.onPriceChange(store.id, it) },
                        onSizeChange = { viewModel.onSizeChange(store.id, it) },
                        isError = state.priceError != null,
                    )
                }
                state.priceError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::onNoteChange,
                label = { Text("Note") },
                placeholder = { Text("e.g. Get the large box") },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.isNew) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Checkbox) { viewModel.onAddToListChange(!state.addToList) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = state.addToList, onCheckedChange = null)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("Also add to shopping list", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Puts this item on your current list after saving.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.isNew && state.addToList) "Save & add to list" else "Save")
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${state.name}?") },
            text = { Text("The app will forget this item and its stores. It's also removed from your list if it's on it.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
