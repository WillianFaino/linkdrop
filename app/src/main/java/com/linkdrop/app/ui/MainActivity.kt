package com.linkdrop.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.data.prefs.UserSettings
import com.linkdrop.app.ui.screens.CookiesScreen
import com.linkdrop.app.ui.screens.GalleryScreen
import com.linkdrop.app.ui.screens.HistoryScreen
import com.linkdrop.app.ui.screens.HomeScreen
import com.linkdrop.app.ui.screens.SettingsScreen
import com.linkdrop.app.ui.theme.LinkDropTheme

private enum class TopTab(val route: String, val label: String) {
    HOME("home", "Início"),
    GALLERY("gallery", "Galeria"),
    HISTORY("history", "Histórico"),
    COOKIES("cookies", "Contas"),
    SETTINGS("settings", "Ajustes")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as LinkDropApplication

        setContent {
            val settings by app.preferences.settingsFlow.collectAsState(initial = UserSettings())
            LinkDropTheme(dynamicColor = settings.useDynamicColor) {
                val notificationLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) {}

                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            TopTab.entries.forEach { tab ->
                                val icon = when (tab) {
                                    TopTab.HOME -> Icons.Default.Download
                                    TopTab.GALLERY -> Icons.Default.PhotoLibrary
                                    TopTab.HISTORY -> Icons.Default.History
                                    TopTab.COOKIES -> Icons.Default.Cookie
                                    TopTab.SETTINGS -> Icons.Default.Settings
                                }
                                NavigationBarItem(
                                    selected = currentRoute == tab.route,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(TopTab.HOME.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(icon, contentDescription = tab.label) },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = TopTab.HOME.route,
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        composable(TopTab.HOME.route) { HomeScreen(app = app) }
                        composable(TopTab.GALLERY.route) { GalleryScreen(app = app) }
                        composable(TopTab.HISTORY.route) { HistoryScreen(app = app) }
                        composable(TopTab.COOKIES.route) { CookiesScreen(app = app) }
                        composable(TopTab.SETTINGS.route) { SettingsScreen(app = app) }
                    }
                }
            }
        }
    }
}