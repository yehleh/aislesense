package com.yehleh.aislesense.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** No-op in release builds so Play Store users never see a dev indicator. */
@Composable
fun DevBadge(modifier: Modifier = Modifier) = Unit
