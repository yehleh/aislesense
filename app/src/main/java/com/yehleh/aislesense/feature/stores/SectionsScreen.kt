package com.yehleh.aislesense.feature.stores

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehleh.aislesense.data.db.Seed
import com.yehleh.aislesense.data.repo.SectionWithCount
import kotlinx.coroutines.launch

/** Lets the user add, rename, or delete the global sections shared across all stores. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionsScreen(onBack: () -> Unit, viewModel: SectionsViewModel = hiltViewModel()) {
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    val hasMissingDefaults by viewModel.hasMissingDefaults.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SectionWithCount?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sections") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (hasMissingDefaults) {
                        TextButton(
                            onClick = {
                                viewModel.restoreDefaults { count ->
                                    scope.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        val noun = if (count == 1) "section" else "sections"
                                        snackbar.showSnackbar("Restored $count default $noun")
                                    }
                                }
                            },
                        ) { Text("Restore defaults") }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Add section") },
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Add section" },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Text(
                "Sections apply across all stores. Tap one to rename or delete it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(sections, key = { it.section.id }) { entry ->
                    val countText = itemCountLabel(entry.itemCount)
                    val supporting = when {
                        entry.isProtected && countText != null -> "Default catch-all · $countText"
                        entry.isProtected -> "Default catch-all"
                        else -> countText
                    }
                    ListItem(
                        headlineContent = { Text(entry.section.name) },
                        supportingContent = supporting?.let { { Text(it) } },
                        modifier = if (entry.isProtected) Modifier else Modifier.clickable { editing = entry },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (adding) {
        SectionNameDialog(
            title = "Add section",
            initialName = "",
            confirmLabel = "Add",
            onDismiss = { adding = false },
            onSave = { name, onError ->
                viewModel.add(name, onSuccess = { adding = false }, onError = onError)
            },
        )
    }

    editing?.let { entry ->
        val section = entry.section
        SectionNameDialog(
            title = "Edit section",
            initialName = section.name,
            confirmLabel = "Save",
            onDismiss = { editing = null },
            onSave = { name, onError ->
                viewModel.rename(section.id, name, onSuccess = { editing = null }, onError = onError)
            },
            deleteConfirmationText = when (entry.itemCount) {
                0 -> "This removes ${section.name} from all stores."
                1 -> "1 catalog item in this section will be moved to ${Seed.OTHER}."
                else -> "${entry.itemCount} catalog items in this section will be moved to ${Seed.OTHER}."
            },
            onDelete = {
                viewModel.delete(section.id)
                editing = null
            },
        )
    }
}

private fun itemCountLabel(count: Int): String? = when (count) {
    0 -> null
    1 -> "1 item"
    else -> "$count items"
}

@Composable
internal fun SectionNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSave: (name: String, onError: (String) -> Unit) -> Unit,
    deleteConfirmationText: String? = null,
    onDelete: (() -> Unit)? = null,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete $initialName?") },
            text = { Text(deleteConfirmationText.orEmpty()) },
            confirmButton = { TextButton(onClick = onDelete) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                label = { Text("Name") },
                placeholder = { Text("e.g. Pet, Pharmacy, Bulk") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
            )
            LaunchedEffect(Unit) { nameFocus.requestFocus() }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name) { error = it } },
                enabled = name.isNotBlank(),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
