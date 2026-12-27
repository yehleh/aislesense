package com.yehleh.aislesense.nav

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yehleh.aislesense.feature.catalog.CatalogScreen
import com.yehleh.aislesense.feature.catalog.ItemEditorScreen
import com.yehleh.aislesense.feature.list.ListScreen
import com.yehleh.aislesense.feature.scan.ScanScreen
import com.yehleh.aislesense.feature.settings.LocalShowPrices
import com.yehleh.aislesense.feature.settings.SettingsScreen
import com.yehleh.aislesense.feature.settings.SettingsViewModel
import com.yehleh.aislesense.feature.stores.SectionOrderScreen
import com.yehleh.aislesense.feature.stores.SectionsScreen
import com.yehleh.aislesense.feature.stores.StoresScreen
import com.yehleh.aislesense.feature.tutorial.LocalTourController
import com.yehleh.aislesense.feature.tutorial.TourController
import com.yehleh.aislesense.feature.tutorial.TourOverlay
import com.yehleh.aislesense.feature.tutorial.TourTarget
import com.yehleh.aislesense.feature.tutorial.TutorialOfferDialog
import com.yehleh.aislesense.feature.tutorial.tourSteps
import com.yehleh.aislesense.feature.tutorial.tourTarget

object Routes {
    const val LIST = "list"
    const val CATALOG = "catalog"
    const val STORES = "stores"
    const val SECTIONS = "sections"
    const val SCAN = "scan"
    const val SETTINGS = "settings"
    const val ITEM_CREATE = "item-new?name={name}"
    const val ITEM_EDITOR = "item/{itemId}"
    const val SECTION_ORDER = "store/{storeId}/sections"

    fun itemCreate(initialName: String = "") = "item-new?name=${Uri.encode(initialName)}"
    fun itemEditor(itemId: Long) = "item/$itemId"
    fun sectionOrder(storeId: Long) = "store/$storeId/sections"
}

private const val KEY_ITEM_CREATED_MESSAGE = "item_created_message"

private data class TopLevel(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val tourTarget: TourTarget,
)

private val topLevel = listOf(
    TopLevel(Routes.LIST, "List", Icons.AutoMirrored.Filled.List, TourTarget.TAB_LIST),
    TopLevel(Routes.CATALOG, "Items", Icons.Default.Inventory2, TourTarget.TAB_ITEMS),
    TopLevel(Routes.STORES, "Stores", Icons.Default.Storefront, TourTarget.TAB_STORES),
)

@Composable
fun AppNavHost(
    navController: NavHostController = rememberNavController(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = topLevel.any { it.route == currentRoute }
    val showPrices by settingsViewModel.showPrices.collectAsStateWithLifecycle()
    val seenTutorialPrompt by settingsViewModel.seenTutorialPrompt.collectAsStateWithLifecycle()
    val dismissedOfferThisSession by settingsViewModel.dismissedOfferThisSession.collectAsStateWithLifecycle()
    val tourController = remember { TourController() }
    var tourStepIndex by rememberSaveable { mutableStateOf<Int?>(null) }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(tourStepIndex) {
        val index = tourStepIndex ?: return@LaunchedEffect
        val targetRoute = tourSteps[index].route
        if (navController.currentDestination?.route != targetRoute) {
            navigateTopLevel(targetRoute)
        }
    }

    CompositionLocalProvider(
        LocalShowPrices provides showPrices,
        LocalTourController provides tourController,
    ) {
        Box(Modifier.fillMaxSize()) {
            Scaffold(
                bottomBar = {
                    if (showBottomBar) {
                        NavigationBar {
                            topLevel.forEach { dest ->
                                NavigationBarItem(
                                    selected = currentRoute == dest.route,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = { Icon(dest.icon, contentDescription = null) },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.tourTarget(dest.tourTarget),
                                )
                            }
                        }
                    }
                },
            ) { padding ->
                NavHost(
                    navController = navController,
                    startDestination = Routes.LIST,
                    // Each screen draws its own top bar and handles the status bar inset itself.
                    modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
                ) {
                    composable(Routes.LIST) {
                        ListScreen(
                            onScan = { navController.navigate(Routes.SCAN) },
                            onEditItem = { navController.navigate(Routes.itemEditor(it)) },
                            onSettings = { navController.navigate(Routes.SETTINGS) },
                            onShowGuide = { tourStepIndex = 0 },
                        )
                    }
                    composable(Routes.CATALOG) { entry ->
                        val createdMessage by entry.savedStateHandle
                            .getStateFlow<String?>(KEY_ITEM_CREATED_MESSAGE, null)
                            .collectAsStateWithLifecycle()
                        CatalogScreen(
                            onEditItem = { navController.navigate(Routes.itemEditor(it)) },
                            onCreateItem = { navController.navigate(Routes.itemCreate(it)) },
                            pendingMessage = createdMessage,
                            onConsumePendingMessage = { entry.savedStateHandle[KEY_ITEM_CREATED_MESSAGE] = null },
                        )
                    }
                    composable(Routes.STORES) {
                        StoresScreen(
                            onEditSectionOrder = { navController.navigate(Routes.sectionOrder(it)) },
                            onManageSections = { navController.navigate(Routes.SECTIONS) },
                        )
                    }
                    composable(Routes.SECTIONS) {
                        SectionsScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.SCAN) {
                        ScanScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                            onShowGuide = { tourStepIndex = 0 },
                        )
                    }
                    composable(
                        Routes.ITEM_CREATE,
                        arguments = listOf(navArgument("name") { type = NavType.StringType; defaultValue = "" }),
                    ) {
                        ItemEditorScreen(
                            onBack = { message ->
                                if (message != null) {
                                    navController.previousBackStackEntry?.savedStateHandle?.set(KEY_ITEM_CREATED_MESSAGE, message)
                                }
                                navController.popBackStack()
                            },
                        )
                    }
                    composable(Routes.ITEM_EDITOR, arguments = listOf(navArgument("itemId") { type = NavType.LongType })) {
                        ItemEditorScreen(onBack = { navController.popBackStack() })
                    }
                    composable(Routes.SECTION_ORDER, arguments = listOf(navArgument("storeId") { type = NavType.LongType })) {
                        SectionOrderScreen(onBack = { navController.popBackStack() })
                    }
                }
            }

            if (!seenTutorialPrompt && !dismissedOfferThisSession && currentRoute == Routes.LIST && tourStepIndex == null) {
                TutorialOfferDialog(
                    onStartGuide = {
                        settingsViewModel.markTutorialPromptSeen()
                        tourStepIndex = 0
                    },
                    onNotNow = settingsViewModel::dismissTutorialOfferForSession,
                    onDontShowAgain = settingsViewModel::markTutorialPromptSeen,
                )
            }

            tourStepIndex?.let { index ->
                TourOverlay(
                    stepIndex = index,
                    controller = tourController,
                    onBack = { tourStepIndex = (index - 1).coerceAtLeast(0) },
                    onNext = { tourStepIndex = (index + 1).coerceAtMost(tourSteps.lastIndex) },
                    onDismiss = { tourStepIndex = null },
                )
            }
        }
    }
}
