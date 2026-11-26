package com.astrix.gallerix

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.data.VaultViewModel
import com.astrix.gallerix.ui.albums.AlbumDetailRoute
import com.astrix.gallerix.ui.albums.AlbumsScreen
import com.astrix.gallerix.ui.components.PermissionGate
import com.astrix.gallerix.ui.editor.EditorScreen
import com.astrix.gallerix.ui.recent.RecentScreen
import com.astrix.gallerix.ui.theme.GallerixTheme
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
        installSplashScreen()          // must come before super.onCreate
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { GallerixTheme { GallerixApp() } }
    }
}

@Composable
fun GallerixApp() {
    val nav = rememberNavController()
    val vm: MediaViewModel = viewModel()
    val vault: VaultViewModel = viewModel()
    // The Vault locks itself whenever the app leaves the screen
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vault.relock() }
    val context = LocalContext.current
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    // The bottom bar only shows on the four main tabs, not in the viewer
    val showBar = currentRoute == null || Tab.entries.any { it.route == currentRoute }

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
            composable(Tab.Recent.route) {
                PermissionGate {
                    RecentScreen(vm, onOpen = { item ->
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
                    onSetupLock = { nav.navigate(Tab.Vault.route) }
                )
            }
            composable(Tab.Vault.route) {
                VaultScreen(vault, vm, onOpen = { index ->
                    vault.openViewer(index)
                    nav.navigate("vaultviewer")
                })
            }
            composable("vaultviewer") { VaultViewerScreen(vault, onBack = { nav.popBackStack() }) }
            composable(Tab.Settings.route) { Placeholder("Settings") }
            composable(
                "viewer",
                popExitTransition = { androidx.compose.animation.ExitTransition.None }
            ) {
                ViewerRoute(
                    vm,
                    onBack = { nav.popBackStack() },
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
            composable("editor") { EditorScreen(vm, onClose = { nav.popBackStack() }) }
        }
    }
}

@Composable
fun Placeholder(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
    }
}