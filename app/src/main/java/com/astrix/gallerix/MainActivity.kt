package com.astrix.gallerix

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.astrix.gallerix.data.MediaViewModel
import com.astrix.gallerix.ui.components.PermissionGate
import com.astrix.gallerix.ui.recent.RecentScreen
import com.astrix.gallerix.ui.theme.GallerixTheme

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Recent("recent", "Recent", Icons.Outlined.Schedule),
    Albums("albums", "Albums", Icons.Outlined.PhotoLibrary),
    Vault("vault", "Vault", Icons.Outlined.Lock),
    Settings("settings", "Settings", Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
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
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    Scaffold(
        bottomBar = {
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
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Tab.Recent.route,   // first tab = Recent
            modifier = Modifier.padding(padding)
        ) {
            composable(Tab.Recent.route) { PermissionGate { RecentScreen(vm) } }
            composable(Tab.Albums.route) { Placeholder("Albums") }
            composable(Tab.Vault.route) { Placeholder("Vault") }
            composable(Tab.Settings.route) { Placeholder("Settings") }
        }
    }
}

@Composable
fun Placeholder(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
    }
}