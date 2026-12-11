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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

            ZenyuTheme(themeMode = settings.themeMode) {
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
                ZenyuMinimalTabBar(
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
private fun ZenyuMinimalTabBar(
    items: List<ZenyuNavItem>,
    isSelected: (ZenyuNavItem) -> Boolean,
    onSelect: (ZenyuNavItem) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outline,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { item ->
                    val selected = isSelected(item)
                    val activeTint = MaterialTheme.colorScheme.primary
                    val inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true),
                                onClick = { onSelect(item) },
                            )
                            .padding(vertical = 6.dp)
                            .testTag(item.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(if (selected) activeTint else Color.Transparent)
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = if (selected) activeTint else inactiveTint,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) activeTint else inactiveTint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
