package com.astrix.gallerix

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.astrix.gallerix.ui.collage.CollageScreen
import com.astrix.gallerix.ui.components.PermissionGate
import com.astrix.gallerix.ui.editor.EditorScreen
import com.astrix.gallerix.ui.editor.ImageFormat
import com.astrix.gallerix.ui.recent.RecentScreen
import com.astrix.gallerix.ui.settings.SettingsScreen
import com.astrix.gallerix.ui.theme.GallerixTheme
import com.astrix.gallerix.ui.trash.TrashScreen
import com.astrix.gallerix.ui.vault.VaultScreen
import com.astrix.gallerix.ui.vault.VaultViewerScreen
import com.astrix.gallerix.ui.viewer.ViewerRoute

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Recent("recent", "Recent", Icons.Outlined.Schedule),
    Albums("albums", "Albums", Icons.Outlined.PhotoLibrary),
    Vault("vault", "Vault", Icons.Outlined.Lock),
    Settings("settings", "Settings", Icons.Outlined.Settings)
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

    // The Vault locks itself whenever the app leaves the screen
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vault.relock() }

    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()
    val showBar = (currentRoute == null || Tab.entries.any { it.route == currentRoute }) && !selecting

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Tab.Recent.route,
            modifier = Modifier.padding(padding)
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
                        onCollage = { vm.openCollage(it); nav.navigate("collage") },
                        onSetupLock = {
                            nav.navigate(Tab.Vault.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpen = { item ->
                        val list = vm.items.value
                        vm.openViewer(list, list.indexOfFirst { it.id == item.id })
                        nav.navigate("viewer")
                    })
                }
            }
            composable(Tab.Albums.route) {
                PermissionGate {
                    AlbumsScreen(vm, onOpenAlbum = { nav.navigate("album/${it.id}") })
                }
            }
            composable(Tab.Vault.route) {
                VaultScreen(vault, vm, onOpen = { index ->
                    vault.openViewer(index)
                    nav.navigate("vaultviewer")
                })
            }
            composable(Tab.Settings.route) { SettingsScreen(settingsVm, vault) }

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
                    onSetupLock = { nav.navigate(Tab.Vault.route) },
                    onCollage = { vm.openCollage(it); nav.navigate("collage") }
                )
            }
            composable("viewer") {
                ViewerRoute(
                    vm,
                    onBack = { nav.popBackStack() },
                    loopVideo = settings.loopVideo,
                    onEdit = { item ->
                        if (item.isVideo || item.isGif) {
                            Toast.makeText(context, "Only photos can be edited", Toast.LENGTH_SHORT).show()
                        } else {
                            vm.openEditor(item)
                            nav.navigate("editor")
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
                    defaultQuality = settings.saveQuality
                )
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
            composable("vaultviewer") { VaultViewerScreen(vault, onBack = { nav.popBackStack() }) }
        }
    }
}