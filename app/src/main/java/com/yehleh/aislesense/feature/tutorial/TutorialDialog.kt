package com.yehleh.aislesense.feature.tutorial

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch

private data class GuideStep(
    val icon: ImageVector,
    val title: String,
    val body: String,
    val bullets: List<String> = emptyList(),
)

private val guideSteps = listOf(
    GuideStep(
        icon = Icons.Default.Storefront,
        title = "Set up stores & aisles",
        body = "Add the stores you shop at on the Stores tab. Tap Aisles on any store to match the order you walk through it, and hide sections that store doesn't have.",
    ),
    GuideStep(
        icon = Icons.Default.DocumentScanner,
        title = "Build or scan your list",
        body = "On the List tab, tap Add item to type items quickly, or Scan list to read a photo of a handwritten or printed list. Pick a store at the top to sort your list in that store's aisle order.",
    ),
    GuideStep(
        icon = Icons.Default.Inventory2,
        title = "Items are remembered",
        body = "The Items tab keeps every item you add along with its section, stores, notes, and prices so they fill in automatically next time. Items with no store selected appear under every store.",
    ),
    GuideStep(
        icon = Icons.Default.TouchApp,
        title = "Handy shortcuts",
        body = "A few quick gestures on your shopping list:",
        bullets = listOf(
            "Tap an item to check it off.",
            "Swipe left to remove an item (with Undo).",
            "Tap the edit icon to add a note or store prices.",
            "Long-press an item — or open it on the Items tab — to change its section and stores.",
        ),
    ),
)

/** First-launch opt-in offer so new users can choose whether to view the walkthrough. */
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
                "Want a quick tour of how stores, aisle order, and remembered items work together?\n\n" +
                    "You can always open this guide later from the menu or Settings.",
            )
        },
        confirmButton = { Button(onClick = onStartGuide) { Text("Show guide") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Skip") } },
    )
}

/** Short 4-step walkthrough explaining how AisleSense works. */
@Composable
fun TutorialGuideDialog(onDismiss: () -> Unit) {
    val pagerState = rememberPagerState { guideSteps.size }
    val scope = rememberCoroutineScope()
    val isFirst = pagerState.currentPage == 0
    val isLast = pagerState.currentPage == guideSteps.lastIndex

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth(),
                ) { page ->
                    val step = guideSteps[page]
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            Icon(
                                step.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Text(
                            step.title,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            step.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = if (step.bullets.isEmpty()) TextAlign.Center else TextAlign.Start,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (step.bullets.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                step.bullets.forEach { bullet ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            "•",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            bullet,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(guideSteps.size) { index ->
                        val selected = index == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .size(if (selected) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                ),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isFirst) {
                        TextButton(onClick = onDismiss) { Text("Close") }
                    } else {
                        TextButton(onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        }) { Text("Back") }
                    }

                    Button(onClick = {
                        if (isLast) onDismiss()
                        else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }) {
                        Text(if (isLast) "Got it" else "Next")
                    }
                }
            }
        }
    }
}
