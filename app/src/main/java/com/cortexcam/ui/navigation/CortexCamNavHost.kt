package com.cortexcam.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cortexcam.ui.detail.PhotoDetailScreen
import com.cortexcam.ui.gallery.GalleryScreen
import com.cortexcam.ui.settings.SettingsScreen

@Composable
fun CortexCamNavHost(navController: NavHostController = rememberNavController()) {
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route

    Scaffold(
        bottomBar = {
            if (currentRoute != Screen.PhotoDetail.route) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Screen.Gallery.route,
                        onClick = {
                            navController.navigate(Screen.Gallery.route) {
                                popUpTo(Screen.Gallery.route) { inclusive = true }
                            }
                        },
                        icon = { Icon(Icons.Default.Photo, "Gallery") },
                        label = { Text("Gallery") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Screen.Settings.route,
                        onClick = {
                            navController.navigate(Screen.Settings.route) {
                                popUpTo(Screen.Gallery.route)
                            }
                        },
                        icon = { Icon(Icons.Default.Settings, "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Gallery.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Gallery.route) {
                GalleryScreen(
                    onPhotoClick = { photoId ->
                        navController.navigate(Screen.PhotoDetail.createRoute(photoId))
                    }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen()
            }
            composable(
                route = Screen.PhotoDetail.route,
                arguments = listOf(navArgument("photoId") { type = NavType.LongType })
            ) { backStackEntry ->
                val photoId = backStackEntry.arguments?.getLong("photoId") ?: return@composable
                PhotoDetailScreen(
                    photoId = photoId,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
