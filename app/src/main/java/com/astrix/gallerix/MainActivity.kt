package com.astrix.gallerix

import android.os.Bundle
import android.widget.Toast
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigation.NavBackStackEntry
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.SettingsViewModel
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.albums.AlbumDetailRoute
import com.astrix.gallerix.ui.albums.AlbumsScreen
import com.astrix.gallerix.ui.background.BackgroundRemoverScreen
import com.astrix.gallerix.ui.collage.CollageScreen
import com.astrix.gallerix.ui.components.FloatingTabBar
import com.astrix.gallerix.ui.components.LocalMediaProblemReporter
import com.astrix.gallerix.ui.components.LocalMediaReloadTick
import com.astrix.gallerix.ui.components.PermissionGate
import com.astrix.gallerix.ui.components.TabSpec
import com.astrix.gallerix.ui.editor.EditorScreen
import com.astrix.gallerix.ui.editor.ImageFormat
import com.astrix.gallerix.ui.gif.GifEditorScreen
import com.astrix.gallerix.ui.recent.RecentScreen
import com.astrix.gallerix.ui.resize.ResizeScreen
import com.astrix.gallerix.ui.settings.SettingsScreen
import com.astrix.gallerix.ui.theme.GallerixTheme
import com.astrix.gallerix.ui.theme.PillCyan
import com.astrix.gallerix.ui.theme.PillOrchid
import com.astrix.gallerix.ui.theme.PillViolet
import com.astrix.gallerix.ui.theme.gallerix
import com.astrix.gallerix.ui.tools.MediaPickerScreen
import com.astrix.gallerix.ui.tools.ToolKind
import com.astrix.gallerix.ui.tools.ToolsScreen
import com.astrix.gallerix.ui.trash.TrashScreen
import com.astrix.gallerix.ui.vault.VaultScreen
import com.astrix.gallerix.ui.vault.VaultViewerScreen
import com.astrix.gallerix.ui.video.JoinVideosScreen
import com.astrix.gallerix.ui.video.VideoEditorScreen
import com.astrix.gallerix.ui.viewer.ViewerRoute

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Recent("recent", "Recent", Icons.Outlined.GridView),
    Albums("albums", "Albums", Icons.Outlined.PhotoLibrary),
    Tools("tools", "Tools", Icons.Outlined.Build),
    Settings("settings", "Settings", Icons.Outlined.Settings)
}

/** The Vault is not a tab any more. It opens from the color bars at the bottom of Settings. */
private const val VAULT_ROUTE = "vault"

private fun tabIndexOf(route: String?) = Tab.entries.indexOfFirst { it.route == route }

/** Moving between two tabs slides sideways, in the direction of the swipe. Everything else fades. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabEnter(): EnterTransition {
    val from = tabIndexOf(initialState.destination.route)
    val to = tabIndexOf(targetState.destination.route)
    return if (from >= 0 && to >= 0 && from != to) {
        val dir = if (to > from) AnimatedContentTransitionScope.SlideDirection.Left
        else AnimatedContentTransitionScope.SlideDirection.Right
        slideIntoContainer(dir, tween(260)) + fadeIn(tween(260))
    } else {
        fadeIn(tween(220))
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabExit(): ExitTransition {
    val from = tabIndexOf(initialState.destination.route)
    val to = tabIndexOf(targetState.destination.route)
    return if (from >= 0 && to >= 0 && from != to) {
        val dir = if (to > from) AnimatedContentTransitionScope.SlideDirection.Left
        else AnimatedContentTransitionScope.SlideDirection.Right
        slideOutOfContainer(dir, tween(260)) + fadeOut(tween(260))
    } else {
        fadeOut(tween(220))
    }
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settingsVm: SettingsViewModel = viewModel()
            val settings by settingsVm.settings.collectAsStateWithLifecycle()
            val forceDark = when (settings.theme) {
                "dark" -> true
                "light" -> false
                else -> null   // follow the phone
            }
            GallerixTheme(forceDark) { GallerixApp(settingsVm) }
        }
    }
}

@Composable
fun GallerixApp(settingsVm: SettingsViewModel) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val vm: MediaViewModel = viewModel()
    val vault: VaultViewModel = viewModel()
    val settings by settingsVm.settings.collectAsStateWithLifecycle()

    // Tell the photo list how to sort and group itself
    LaunchedEffect(settings.sortBy, settings.sortDescending, settings.groupBy) {
        vm.setSort(settings.sortBy, settings.sortDescending, settings.groupBy)
    }

    // The Vault locks itself whenever the app leaves the screen
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vault.relock(); vm.onAppStopped() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppStarted() }
    val reloadTick by vm.reloadTick.collectAsStateWithLifecycle()

    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val inVault = currentRoute == VAULT_ROUTE || currentRoute == "vaultviewer"
    LaunchedEffect(inVault) { if (!inVault) vault.relock() }
    val selected by vm.selected.collectAsStateWithLifecycle()
    val albumSelection by vm.albumSelection.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty() || albumSelection.isNotEmpty()
    val showBar = (currentRoute == null || Tab.entries.any { it.route == currentRoute }) && !selecting

    // Scrolling down in Recent hides the tab bar. Any new screen shows it again.
    var barHidden by remember { mutableStateOf(false) }
    LaunchedEffect(currentRoute) { barHidden = false }

    val tabIndex = tabIndexOf(currentRoute)
    val swipeEnabled = tabIndex >= 0 && !selecting

    fun goToTab(index: Int) {
        nav.navigate(Tab.entries[index].route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val tabSpecs = listOf(
        TabSpec(Tab.Recent.label, Tab.Recent.icon, PillViolet),
        TabSpec(Tab.Albums.label, Tab.Albums.icon, PillOrchid),
        TabSpec(Tab.Tools.label, Tab.Tools.icon, PillCyan),
        TabSpec(Tab.Settings.label, Tab.Settings.icon, MaterialTheme.gallerix.ocean)
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        CompositionLocalProvider(
            LocalMediaProblemReporter provides { vm.reportUnreadable(it) },
            LocalMediaReloadTick provides reloadTick
        ) {
            Box(Modifier.fillMaxSize()) {
                NavHost(
                    navController = nav,
                    startDestination = Tab.Recent.route,
                    enterTransition = { tabEnter() },
                    exitTransition = { tabExit() },
                    popEnterTransition = { tabEnter() },
                    popExitTransition = { tabExit() },
                    modifier = Modifier
                        .fillMaxSize()
                        // Swipe sideways to move to the next or previous tab
                        .pointerInput(tabIndex, swipeEnabled) {
                            if (!swipeEnabled) return@pointerInput
                            var total = 0f
                            val threshold = 72.dp.toPx()
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onDragEnd = {
                                    if (total < -threshold && tabIndex < Tab.entries.lastIndex) goToTab(tabIndex + 1)
                                    else if (total > threshold && tabIndex > 0) goToTab(tabIndex - 1)
                                    total = 0f
                                },
                                onDragCancel = { total = 0f },
                                onHorizontalDrag = { _, dragAmount -> total += dragAmount }
                            )
                        }
                ) {
                    // ---- the four tabs ----
                    composable(Tab.Recent.route) {
                        PermissionGate {
                            RecentScreen(
                                vm,
                                vault = vault,
                                columns = settings.gridColumns,
                                onColumnsChange = { settingsVm.setGrid(it) },
                                onOpenTrash = { nav.navigate("trash") },
                                onHideBar = { barHidden = it },
                                onCollage = { vm.openCollage(it); nav.navigate("collage") },
                                onJoin = { vm.openJoin(it); nav.navigate("join") },
                                onSetupLock = { nav.navigate(VAULT_ROUTE) },
                                onOpen = { item ->
                                    val list = vm.shown.value   // the viewer follows the filter
                                    vm.openViewer(list, list.indexOfFirst { it.id == item.id })
                                    nav.navigate("viewer")
                                })
                        }
                    }
                    composable(Tab.Albums.route) {
                        PermissionGate {
                            AlbumsScreen(
                                vm,
                                settings = settings,
                                onSetPinned = { paths, pin -> settingsVm.setPinned(paths, pin) },
                                vault = vault,
                                onSetupLock = { nav.navigate(VAULT_ROUTE) },
                                grouped = settings.groupAlbums,
                                onOpenAlbum = { nav.navigate("album/${it.id}") }
                            )
                        }
                    }
                    composable(Tab.Tools.route) {
                        ToolsScreen(onOpenTool = { tool -> nav.navigate("picker/${tool.name}") })
                    }
                    composable(Tab.Settings.route) {
                        val repairing by vm.repairing.collectAsStateWithLifecycle()
                        SettingsScreen(
                            settingsVm,
                            onOpenVault = { nav.navigate(VAULT_ROUTE) },
                            repairing = repairing,
                            onRepairLibrary = {
                                vm.repairLibrary { message ->
                                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                }
                            }
                        )
                    }

                    // ---- the Vault (hidden: opens from the color bars in Settings) ----
                    composable(VAULT_ROUTE) {
                        VaultScreen(
                            vault, vm,
                            columns = settings.gridColumns,
                            onBack = { nav.popBackStack() },
                            onOpen = { index ->
                                vault.openViewer(index)
                                nav.navigate("vaultviewer")
                            },
                            onColumnsChange = { settingsVm.setGrid(it) }
                        )
                    }

                    // ---- Tools: gallery picker, then the tool itself ----
                    composable(
                        route = "picker/{tool}",
                        arguments = listOf(navArgument("tool") { type = NavType.StringType })
                    ) { entry ->
                        val tool = runCatching { ToolKind.valueOf(entry.arguments?.getString("tool") ?: "") }.getOrNull()
                        if (tool == null) {
                            LaunchedEffect(Unit) { nav.popBackStack() }
                        } else {
                            PermissionGate {
                                MediaPickerScreen(
                                    vm = vm,
                                    tool = tool,
                                    columns = settings.gridColumns,
                                    onBack = { nav.popBackStack() },
                                    onColumnsChange = { settingsVm.setGrid(it) },
                                    onConfirm = { chosen ->
                                        val destination = when (tool) {
                                            ToolKind.COLLAGE -> { vm.openCollage(chosen); "collage" }
                                            ToolKind.JOIN -> { vm.openJoin(chosen); "join" }
                                            ToolKind.BACKGROUND -> { vm.openEditor(chosen.first()); "background" }
                                            ToolKind.RESIZE -> { vm.openEditor(chosen.first()); "resize" }
                                        }
                                        // Back from the tool returns to the Tools tab, not to the picker
                                        nav.navigate(destination) {
                                            popUpTo("picker/{tool}") { inclusive = true }
                                        }
                                    }
                                )
                            }
                        }
                    }
                    composable("gifeditor") {
                        GifEditorScreen(vm, onClose = { nav.popBackStack() })
                    }
                    composable("resize") {
                        ResizeScreen(
                            vm,
                            onClose = { nav.popBackStack() },
                            defaultFormat = runCatching { ImageFormat.valueOf(settings.saveFormat) }
                                .getOrDefault(ImageFormat.JPEG),
                            defaultQuality = settings.saveQuality
                        )
                    }
                    composable("background") {
                        BackgroundRemoverScreen(
                            vm,
                            onClose = { nav.popBackStack() },
                            defaultFormat = runCatching { ImageFormat.valueOf(settings.saveFormat) }
                                .getOrDefault(ImageFormat.JPEG),
                            defaultQuality = settings.saveQuality
                        )
                    }

                    // ---- other screens ----
                    composable(
                        route = "album/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.LongType })
                    ) { entry ->
                        val id = entry.arguments?.getLong("id") ?: 0L
                        AlbumDetailRoute(
                            vm = vm,
                            vault = vault,
                            albumId = id,
                            onBack = { nav.popBackStack() },
                            onOpen = { list, index ->
                                vm.openViewer(list, index)
                                nav.navigate("viewer")
                            },
                            onSetupLock = { nav.navigate(VAULT_ROUTE) },
                            onCollage = { vm.openCollage(it); nav.navigate("collage") },
                            onJoin = { vm.openJoin(it); nav.navigate("join") },
                            onOpenFolder = { nav.navigate("album/${it.id}") },
                            columns = settings.gridColumns,
                            settings = settings,
                            onSetPinned = { paths, pin -> settingsVm.setPinned(paths, pin) },
                            onColumnsChange = { settingsVm.setGrid(it) }
                        )
                    }
                    composable("viewer") {
                        ViewerRoute(
                            vm,
                            onBack = { nav.popBackStack() },
                            loopVideo = settings.loopVideo,
                            muteVideo = settings.muteVideo,
                            onEdit = { item ->
                                when {
                                    item.isGif -> {
                                        vm.openEditor(item)
                                        nav.navigate("gifeditor")
                                    }
                                    item.isVideo -> {
                                        vm.openEditor(item)
                                        nav.navigate("videoeditor")
                                    }
                                    else -> {
                                        vm.openEditor(item)
                                        nav.navigate("editor")
                                    }
                                }
                            }
                        )
                    }
                    composable("editor") {
                        EditorScreen(
                            vm,
                            onClose = { nav.popBackStack() },
                            defaultFormat = runCatching { ImageFormat.valueOf(settings.saveFormat) }
                                .getOrDefault(ImageFormat.JPEG),
                            defaultQuality = settings.saveQuality,
                            preserveExif = settings.preserveExif
                        )
                    }
                    composable("join") {
                        JoinVideosScreen(vm, onClose = { nav.popBackStack() })
                    }
                    composable("videoeditor") {
                        VideoEditorScreen(vm, onClose = { nav.popBackStack() })
                    }
                    composable("collage") {
                        CollageScreen(
                            vm,
                            onClose = { nav.popBackStack() },
                            defaultFormat = runCatching { ImageFormat.valueOf(settings.saveFormat) }
                                .getOrDefault(ImageFormat.JPEG),
                            defaultQuality = settings.saveQuality
                        )
                    }
                    composable("trash") { TrashScreen(vm, onBack = { nav.popBackStack() }) }
                    composable("vaultviewer") {
                        VaultViewerScreen(vault, onBack = { nav.popBackStack() }, muteVideo = settings.muteVideo)
                    }
                }

                // The floating glass tab bar: only on the four main screens, and it slides away
                // while Recent scrolls down
                AnimatedVisibility(
                    visible = showBar && !barHidden,
                    enter = slideInVertically(tween(220)) { it } + fadeIn(tween(220)),
                    exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(220)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    FloatingTabBar(
                        tabs = tabSpecs,
                        selectedIndex = tabIndex.coerceAtLeast(0),
                        onSelect = { index -> goToTab(index) },
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    )
                }
            }
        }
    }
}