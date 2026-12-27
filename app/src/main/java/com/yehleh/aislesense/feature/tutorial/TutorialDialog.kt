package com.yehleh.aislesense.feature.tutorial

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** First-launch opt-in offer so new users can choose whether to start the interactive tour. */
@Composable
fun TutorialOfferDialog(
    onStartGuide: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
        title = { Text("Welcome to AisleSense") },
        text = {
            Text(
                "Want a quick guided tour of how stores, aisle order, and remembered items work together?\n\n" +
                    "You can always replay it later from the menu or Settings.",
            )
        },
        confirmButton = { Button(onClick = onStartGuide) { Text("Start tour") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Skip") } },
    )
}
