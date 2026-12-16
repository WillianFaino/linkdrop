package com.linkdrop.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.data.prefs.UserSettings
import com.linkdrop.app.stickers.StickerSourceType
import com.linkdrop.app.ui.screens.CookiesScreen
import com.linkdrop.app.ui.screens.GalleryScreen
import com.linkdrop.app.ui.screens.HistoryScreen
import com.linkdrop.app.ui.screens.HomeScreen
import com.linkdrop.app.ui.screens.SettingsScreen
import com.linkdrop.app.ui.screens.StickerEditorScreen
import com.linkdrop.app.ui.screens.StickersScreen
import com.linkdrop.app.ui.theme.LinkDropTheme

private enum class TopTab(val route: String, val label: String) {
    HOME("home", "Início"),
    GALLERY("gallery", "Galeria"),
    STICKERS("stickers", "Figurinhas"),
    HISTORY("history", "Histórico"),
    SETTINGS("settings", "Ajustes")
}

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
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
                val showBottomBar = TopTab.entries.any { it.route == currentRoute }

                fun openStickerEditor(uriString: String, sourceType: StickerSourceType, packId: String? = null) {
                    val encodedUri = Uri.encode(uriString)
                    val encodedPack = Uri.encode(packId.orEmpty())
                    navController.navigate("sticker_editor?uri=$encodedUri&sourceType=${sourceType.name}&packId=$encodedPack")
                }

                Scaffold(
                    bottomBar = {
                        if (showBottomBar) {
                            NavigationBar {
                                TopTab.entries.forEach { tab ->
                                    val icon = when (tab) {
                                        TopTab.HOME -> Icons.Default.Download
                                        TopTab.GALLERY -> Icons.Default.PhotoLibrary
                                        TopTab.STICKERS -> Icons.Default.AutoAwesome
                                        TopTab.HISTORY -> Icons.Default.History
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
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = TopTab.HOME.route,
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        composable(TopTab.HOME.route) { HomeScreen(app = app) }
                        composable(TopTab.GALLERY.route) {
                            GalleryScreen(
                                app = app,
                                onCreateSticker = { uri, sourceType -> openStickerEditor(uri, sourceType) }
                            )
                        }
                        composable(TopTab.STICKERS.route) {
                            StickersScreen(
                                app = app,
                                onOpenStickerEditor = { uri, sourceType, packId ->
                                    openStickerEditor(uri, sourceType, packId)
                                }
                            )
                        }
                        composable(TopTab.HISTORY.route) { HistoryScreen(app = app) }
                        composable(TopTab.SETTINGS.route) {
                            SettingsScreen(
                                app = app,
                                onOpenCookies = { navController.navigate("cookies") }
                            )
                        }
                        composable("cookies") {
                            Column {
                                TopAppBar(
                                    title = { Text("Contas e Cookies") },
                                    navigationIcon = {
                                        IconButton(onClick = { navController.popBackStack() }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                                        }
                                    }
                                )
                                CookiesScreen(app = app)
                            }
                        }
                        composable(
                            route = "sticker_editor?uri={uri}&sourceType={sourceType}&packId={packId}",
                            arguments = listOf(
                                navArgument("uri") { type = NavType.StringType; defaultValue = "" },
                                navArgument("sourceType") {
                                    type = NavType.StringType
                                    defaultValue = StickerSourceType.IMAGE.name
                                },
                                navArgument("packId") { type = NavType.StringType; defaultValue = "" }
                            )
                        ) { entry ->
                            val rawUri = Uri.decode(entry.arguments?.getString("uri").orEmpty())
                            val sourceType = StickerSourceType.fromRouteArg(entry.arguments?.getString("sourceType"))
                            val rawPack = Uri.decode(entry.arguments?.getString("packId").orEmpty()).ifBlank { null }
                            StickerEditorScreen(
                                app = app,
                                sourceUriString = rawUri,
                                sourceType = sourceType,
                                preselectedPackId = rawPack,
                                onBack = { navController.popBackStack() },
                                onSavedToPack = {
                                    navController.popBackStack()
                                    navController.navigate(TopTab.STICKERS.route) {
                                        popUpTo(TopTab.HOME.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}