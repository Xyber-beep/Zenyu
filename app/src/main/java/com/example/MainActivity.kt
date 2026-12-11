package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.CameraStudioScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StabilizationScreen
import com.example.ui.theme.ZenyuTheme
import com.example.viewmodel.ZenyuViewModel
import kotlinx.serialization.Serializable

@Serializable
sealed interface ZenyuRoute {
    @Serializable
    data object Camera : ZenyuRoute

    @Serializable
    data object Stabilization : ZenyuRoute

    @Serializable
    data object Gallery : ZenyuRoute

    @Serializable
    data object Settings : ZenyuRoute

    @Serializable
    data object About : ZenyuRoute
}

private data class ZenyuNavItem(
    val route: ZenyuRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val PrimaryNavItems = listOf(
    ZenyuNavItem(
        route = ZenyuRoute.Camera,
        label = "Camera",
        selectedIcon = Icons.Rounded.CameraAlt,
        unselectedIcon = Icons.Outlined.CameraAlt,
        testTag = "nav_camera",
    ),
    ZenyuNavItem(
        route = ZenyuRoute.Stabilization,
        label = "Stabilization",
        selectedIcon = Icons.Rounded.ScreenRotation,
        unselectedIcon = Icons.Outlined.ScreenRotation,
        testTag = "nav_stabilization",
    ),
    ZenyuNavItem(
        route = ZenyuRoute.Gallery,
        label = "Gallery",
        selectedIcon = Icons.Rounded.PhotoLibrary,
        unselectedIcon = Icons.Outlined.PhotoLibrary,
        testTag = "nav_gallery",
    ),
    ZenyuNavItem(
        route = ZenyuRoute.Settings,
        label = "Settings",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings",
    ),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val zenyuViewModel: ZenyuViewModel = viewModel()
            val settings by zenyuViewModel.settings.collectAsStateWithLifecycle()

            ZenyuTheme(useDynamicColor = settings.useDynamicColor) {
                ZenyuRootApp(viewModel = zenyuViewModel)
            }
        }
    }
}

@Composable
private fun ZenyuRootApp(
    viewModel: ZenyuViewModel,
) {
    var showSplash by rememberSaveable { mutableStateOf(true) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startSensors()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopSensors()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    AnimatedContent(
        targetState = showSplash,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "splash_transition",
    ) { splashVisible ->
        if (splashVisible) {
            SplashScreen(onFinished = { showSplash = false })
        } else {
            ZenyuMainScaffold(viewModel = viewModel)
        }
    }
}

@Composable
private fun ZenyuMainScaffold(
    viewModel: ZenyuViewModel,
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isAboutScreen = currentDestination?.hasRoute<ZenyuRoute.About>() == true

    fun navigateToPrimary(route: ZenyuRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!isAboutScreen) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    windowInsets = WindowInsets.navigationBars,
                ) {
                    PrimaryNavItems.forEach { item ->
                        val selected = when (item.route) {
                            ZenyuRoute.Camera -> currentDestination?.hasRoute<ZenyuRoute.Camera>() == true
                            ZenyuRoute.Stabilization -> currentDestination?.hasRoute<ZenyuRoute.Stabilization>() == true
                            ZenyuRoute.Gallery -> currentDestination?.hasRoute<ZenyuRoute.Gallery>() == true
                            ZenyuRoute.Settings -> currentDestination?.hasRoute<ZenyuRoute.Settings>() == true
                            ZenyuRoute.About -> false
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToPrimary(item.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    modifier = Modifier.size(24.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.testTag(item.testTag),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            NavHost(
                navController = navController,
                startDestination = ZenyuRoute.Camera,
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() },
            ) {
                composable<ZenyuRoute.Camera> {
                    CameraStudioScreen(
                        viewModel = viewModel,
                        onOpenGallery = { navigateToPrimary(ZenyuRoute.Gallery) },
                        onOpenStabilization = { navigateToPrimary(ZenyuRoute.Stabilization) },
                    )
                }
                composable<ZenyuRoute.Stabilization> {
                    StabilizationScreen(viewModel = viewModel)
                }
                composable<ZenyuRoute.Gallery> {
                    GalleryScreen(
                        viewModel = viewModel,
                        onOpenCamera = { navigateToPrimary(ZenyuRoute.Camera) },
                    )
                }
                composable<ZenyuRoute.Settings> {
                    SettingsScreen(
                        viewModel = viewModel,
                        onOpenAbout = { navController.navigate(ZenyuRoute.About) },
                    )
                }
                composable<ZenyuRoute.About> {
                    AboutScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}
