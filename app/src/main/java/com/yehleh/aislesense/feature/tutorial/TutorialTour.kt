package com.yehleh.aislesense.feature.tutorial

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.yehleh.aislesense.nav.Routes

enum class TourTarget {
    TAB_LIST,
    TAB_ITEMS,
    TAB_STORES,
    ADD_STORE,
    MANAGE_SECTIONS,
    STORE_AISLES,
    ADD_ITEM,
    SCAN_LIST,
    NEW_CATALOG_ITEM,
    MORE_MENU,
}

data class TourStep(
    val route: String,
    val tabLabel: String,
    val tabTarget: TourTarget,
    val primaryTarget: TourTarget?,
    val title: String,
    val body: String,
    val bullets: List<String> = emptyList(),
)

val tourSteps: List<TourStep> = listOf(
    TourStep(
        route = Routes.STORES,
        tabLabel = "Stores tab",
        tabTarget = TourTarget.TAB_STORES,
        primaryTarget = TourTarget.ADD_STORE,
        title = "Start with your stores",
        body = "Tap Add store to add the places you shop and (optionally) the store types.",
    ),
    TourStep(
        route = Routes.STORES,
        tabLabel = "Stores tab",
        tabTarget = TourTarget.TAB_STORES,
        primaryTarget = TourTarget.MANAGE_SECTIONS,
        title = "Customize sections",
        body = "Standard sections (like Produce and Dairy) are shared across all stores by default. Tap Sections to add your own, rename them, or remove ones you don't use.",
    ),
    TourStep(
        route = Routes.STORES,
        tabLabel = "Stores tab",
        tabTarget = TourTarget.TAB_STORES,
        primaryTarget = TourTarget.STORE_AISLES,
        title = "Match each store's aisles",
        body = "Once you've added a store, tap Aisles next to it to arrange sections in the order you walk through that store, and to hide sections that store doesn't have.",
    ),
    TourStep(
        route = Routes.LIST,
        tabLabel = "List tab",
        tabTarget = TourTarget.TAB_LIST,
        primaryTarget = TourTarget.ADD_ITEM,
        title = "Add items to your list",
        body = "In your List (home) tab, tap Add item to type what you need and tag which stores carry it. Leave stores unselected if you can buy it anywhere.",
    ),
    TourStep(
        route = Routes.LIST,
        tabLabel = "List tab",
        tabTarget = TourTarget.TAB_LIST,
        primaryTarget = TourTarget.SCAN_LIST,
        title = "Or scan a written list",
        body = "Have a handwritten or printed list? Tap Scan list to snap photos and review the items before adding them.",
    ),
    TourStep(
        route = Routes.CATALOG,
        tabLabel = "Items tab",
        tabTarget = TourTarget.TAB_ITEMS,
        primaryTarget = TourTarget.NEW_CATALOG_ITEM,
        title = "Your remembered catalog",
        body = "Every item you add is saved here with its section, stores, notes, and prices so they fill in automatically next time. Tap New item if you'd like to set up items ahead of time (instead of adding them directly as you add to your active list).",
    ),
    TourStep(
        route = Routes.LIST,
        tabLabel = "List tab",
        tabTarget = TourTarget.TAB_LIST,
        primaryTarget = null,
        title = "While you're shopping",
        body = "Pick a store chip at the top of your list to sort by that store's aisles. A few handy shortcuts:",
        bullets = listOf(
            "Tap an item to check it off.",
            "Swipe left on an item to remove it.",
            "Tap the edit icon for notes, prices, or section & stores.",
        ),
    ),
    TourStep(
        route = Routes.LIST,
        tabLabel = "List tab",
        tabTarget = TourTarget.TAB_LIST,
        primaryTarget = TourTarget.MORE_MENU,
        title = "Settings & Quick guide",
        body = "Tap this menu anytime to replay this tour, change the theme, or toggle price tracking in Settings.",
    ),
)

/** Tracks root-window bounds of composables marked with [Modifier.tourTarget]. */
@Stable
class TourController {
    private val _targets = mutableStateMapOf<TourTarget, Rect>()
    val targets: Map<TourTarget, Rect> get() = _targets

    fun register(target: TourTarget, bounds: Rect) {
        if (_targets[target] != bounds) {
            _targets[target] = bounds
        }
    }

    fun unregister(target: TourTarget) {
        _targets.remove(target)
    }
}

val LocalTourController = staticCompositionLocalOf<TourController?> { null }

/** Registers a composable's on-screen bounds so [TourOverlay] can spotlight it. */
fun Modifier.tourTarget(target: TourTarget): Modifier = composed {
    val controller = LocalTourController.current ?: return@composed this
    DisposableEffect(controller, target) {
        onDispose { controller.unregister(target) }
    }
    onGloballyPositioned { coords ->
        if (coords.isAttached) {
            val rect = coords.boundsInRoot()
            if (!rect.isEmpty) {
                controller.register(target, rect)
            }
        }
    }
}

/**
 * Full-screen coach-mark overlay that dims the app, punches a spotlight around the active
 * step's UI element, and positions an instruction card clear of the highlighted target.
 */
@Composable
fun TourOverlay(
    stepIndex: Int,
    controller: TourController,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
) {
    val step = tourSteps[stepIndex]
    val isFirst = stepIndex == 0
    val isLast = stepIndex == tourSteps.lastIndex
    val density = LocalDensity.current
    val highlightPaddingPx = with(density) { 8.dp.toPx() }
    val tabInsetHPx = with(density) { 8.dp.toPx() }
    val tabInsetVPx = with(density) { 6.dp.toPx() }
    val cornerRadiusPx = with(density) { 16.dp.toPx() }
    val ringWidthPx = with(density) { 2.5.dp.toPx() }
    val ringColor = MaterialTheme.colorScheme.primary
    val tabRingColor = MaterialTheme.colorScheme.secondary
    val systemBarsPadding = WindowInsets.systemBars.asPaddingValues()

    var overlayOffset by remember { mutableStateOf(Offset.Zero) }
    var overlayHeightPx by remember { mutableIntStateOf(0) }

    val primaryRect = step.primaryTarget?.let { controller.targets[it] }?.let { r ->
        Rect(
            left = r.left - overlayOffset.x - highlightPaddingPx,
            top = r.top - overlayOffset.y - highlightPaddingPx,
            right = r.right - overlayOffset.x + highlightPaddingPx,
            bottom = r.bottom - overlayOffset.y + highlightPaddingPx,
        )
    }

    val tabRect = controller.targets[step.tabTarget]?.let { r ->
        Rect(
            left = r.left - overlayOffset.x + tabInsetHPx,
            top = r.top - overlayOffset.y + tabInsetVPx,
            right = r.right - overlayOffset.x - tabInsetHPx,
            bottom = r.bottom - overlayOffset.y - tabInsetVPx,
        )
    }

    // Hold the last known rects so switching tabs glides smoothly without flying in from (0, 0).
    var lastPrimaryRect by remember { mutableStateOf<Rect?>(null) }
    if (primaryRect != null) lastPrimaryRect = primaryRect

    var lastTabRect by remember { mutableStateOf<Rect?>(null) }
    if (tabRect != null) lastTabRect = tabRect

    val primaryAnimTarget = primaryRect ?: lastPrimaryRect
    val animatedPrimaryRect = if (primaryAnimTarget != null) {
        animateRectAsState(
            targetValue = primaryAnimTarget,
            animationSpec = tween(durationMillis = 280),
            label = "tour-primary-rect",
        ).value
    } else {
        Rect.Zero
    }
    val primaryAlpha by animateFloatAsState(
        targetValue = if (primaryRect != null) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "tour-primary-alpha",
    )

    val tabAnimTarget = tabRect ?: lastTabRect
    val animatedTabRect = if (tabAnimTarget != null) {
        animateRectAsState(
            targetValue = tabAnimTarget,
            animationSpec = tween(durationMillis = 280),
            label = "tour-tab-rect",
        ).value
    } else {
        Rect.Zero
    }
    val tabAlpha by animateFloatAsState(
        targetValue = if (tabRect != null) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "tour-tab-alpha",
    )

    BackHandler {
        if (isFirst) onDismiss() else onBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) overlayOffset = coords.positionInRoot()
            }
            .onSizeChanged { overlayHeightPx = it.height },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // Absorb taps on the dimmed backdrop so controls behind the tour aren't triggered.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.68f))
            val radius = CornerRadius(cornerRadiusPx, cornerRadiusPx)

            if (tabAlpha > 0f && !animatedTabRect.isEmpty) {
                val topLeft = Offset(animatedTabRect.left, animatedTabRect.top)
                val size = Size(animatedTabRect.width, animatedTabRect.height)
                drawRoundRect(
                    color = Color.Black.copy(alpha = tabAlpha),
                    topLeft = topLeft,
                    size = size,
                    cornerRadius = radius,
                    blendMode = BlendMode.DstOut,
                )
                drawRoundRect(
                    color = tabRingColor.copy(alpha = tabAlpha),
                    topLeft = topLeft,
                    size = size,
                    cornerRadius = radius,
                    style = Stroke(width = ringWidthPx),
                )
            }

            if (primaryAlpha > 0f && !animatedPrimaryRect.isEmpty) {
                val topLeft = Offset(animatedPrimaryRect.left, animatedPrimaryRect.top)
                val size = Size(animatedPrimaryRect.width, animatedPrimaryRect.height)
                drawRoundRect(
                    color = Color.Black.copy(alpha = primaryAlpha),
                    topLeft = topLeft,
                    size = size,
                    cornerRadius = radius,
                    blendMode = BlendMode.DstOut,
                )
                drawRoundRect(
                    color = ringColor.copy(alpha = primaryAlpha),
                    topLeft = topLeft,
                    size = size,
                    cornerRadius = radius,
                    style = Stroke(width = ringWidthPx),
                )
            }
        }

        val targetInLowerHalf = primaryRect != null &&
            overlayHeightPx > 0 &&
            primaryRect.center.y > overlayHeightPx / 2f

        val topInset = systemBarsPadding.calculateTopPadding()
        val bottomInset = systemBarsPadding.calculateBottomPadding()
        val tabClearance = if (tabRect != null && overlayHeightPx > 0) {
            with(density) { (overlayHeightPx - tabRect.top).coerceAtLeast(0f).toDp() } + 16.dp
        } else {
            bottomInset + 16.dp
        }

        val cardAlignment = when {
            primaryRect == null -> Alignment.Center
            targetInLowerHalf -> Alignment.BottomCenter
            else -> Alignment.TopCenter
        }

        val cardTopPadding = when {
            primaryRect == null || targetInLowerHalf -> topInset + 16.dp
            else -> maxOf(topInset + 16.dp, with(density) { primaryRect.bottom.toDp() } + 16.dp)
        }
        val cardBottomPadding = when {
            primaryRect == null -> maxOf(bottomInset + 16.dp, tabClearance)
            !targetInLowerHalf -> maxOf(bottomInset + 16.dp, tabClearance)
            else -> maxOf(
                tabClearance,
                with(density) { (overlayHeightPx - primaryRect.top).coerceAtLeast(0f).toDp() } + 16.dp,
            )
        }

        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(cardAlignment)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = cardTopPadding,
                    bottom = cardBottomPadding,
                )
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${step.tabLabel} · ${stepIndex + 1} of ${tourSteps.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(onClick = onDismiss) { Text("Skip") }
                }
                Text(
                    step.title,
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    step.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (step.bullets.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(tourSteps.size) { index ->
                            val selected = index == stepIndex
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isFirst) {
                            TextButton(onClick = onBack) { Text("Back") }
                        }
                        Button(onClick = { if (isLast) onDismiss() else onNext() }) {
                            Text(if (isLast) "Got it" else "Next")
                        }
                    }
                }
            }
        }
    }
}
