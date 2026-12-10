package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.example.ui.theme.ZenyuBackground
import com.example.ui.theme.ZenyuDeepOlive
import com.example.ui.theme.ZenyuMint
import com.example.ui.theme.ZenyuSecondaryText
import com.example.ui.theme.ZenyuSurface
import com.example.ui.theme.ZenyuTheme
import com.example.ui.theme.ZenyuWhite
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
        label = "Stabilize",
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
            ZenyuTheme {
                ZenyuRootApp()
            }
        }
    }
}

@Composable
private fun ZenyuRootApp(
    viewModel: ZenyuViewModel = viewModel(),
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
        containerColor = ZenyuBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!isAboutScreen) {
                ZenyuClayBottomBar(
                    items = PrimaryNavItems,
                    isSelected = { item ->
                        when (item.route) {
                            ZenyuRoute.Camera -> currentDestination?.hasRoute<ZenyuRoute.Camera>() == true
                            ZenyuRoute.Stabilization -> currentDestination?.hasRoute<ZenyuRoute.Stabilization>() == true
                            ZenyuRoute.Gallery -> currentDestination?.hasRoute<ZenyuRoute.Gallery>() == true
                            ZenyuRoute.Settings -> currentDestination?.hasRoute<ZenyuRoute.Settings>() == true
                            ZenyuRoute.About -> false
                        }
                    },
                    onSelect = { item -> navigateToPrimary(item.route) },
                )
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

@Composable
private fun ZenyuClayBottomBar(
    items: List<ZenyuNavItem>,
    isSelected: (ZenyuNavItem) -> Boolean,
    onSelect: (ZenyuNavItem) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(ZenyuBackground)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(ZenyuSurface)
                .border(1.2.dp, ZenyuWhite.copy(alpha = 0.85f), RoundedCornerShape(26.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = isSelected(item)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) ZenyuMint.copy(alpha = 0.55f) else Color.Transparent)
                        .clickable { onSelect(item) }
                        .padding(vertical = 8.dp)
                        .testTag(item.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = if (selected) ZenyuDeepOlive else ZenyuSecondaryText,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (selected) ZenyuDeepOlive else ZenyuSecondaryText,
                    )
                }
            }
        }
    }
}
