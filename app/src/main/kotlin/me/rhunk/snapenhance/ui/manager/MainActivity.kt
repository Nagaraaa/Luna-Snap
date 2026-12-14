package me.rhunk.snapenhance.ui.manager

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.rhunk.snapenhance.core.ui.menu.luna.DockLink
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import me.rhunk.snapenhance.RemoteSideContext
import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.SharedContextHolder
import me.rhunk.snapenhance.common.ui.AppMaterialTheme

internal class ManagerBindings(private val root: RootConfig, private val locale: String) {
    fun matches(current: RootConfig, language: String) = root === current && locale == language
}

class MainActivity : ComponentActivity() {
    private lateinit var navController: NavHostController
    private lateinit var managerContext: RemoteSideContext
    private lateinit var bindings: ManagerBindings

    override fun onResume() {
        super.onResume()
        managerContext.activity = this
        // Setup may replace the whole settings tree, even when the language stays the same.
        if (!bindings.matches(managerContext.config.root, managerContext.translation.userLocale)) recreate()
    }

    private var requestedRoute by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        DockLink.acceptedRoute(intent.getStringExtra("route"))?.let { requestedRoute = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        managerContext = SharedContextHolder.remote(this).apply {
            activity = this@MainActivity
            if (!config.needsRecovery) checkForRequirements()
        }

        bindings = ManagerBindings(managerContext.config.root, managerContext.translation.userLocale)
        if (savedInstanceState == null) requestedRoute = DockLink.acceptedRoute(intent.getStringExtra("route"))
        val routes = Routes(managerContext)
        routes.getRoutes().forEach { it.init() }

        setContent {
            navController = rememberNavController()
            val navigation = remember {
                Navigation(managerContext, navController, routes.also {
                    it.navController = navController
                })
            }
            LunaMaterial(managerContext) {
                Scaffold(
                    modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(
                        0f to lerp(MaterialTheme.colorScheme.background,MaterialTheme.colorScheme.primary,.066f), .38f to MaterialTheme.colorScheme.background, 1f to MaterialTheme.colorScheme.background
                    )),
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    bottomBar = { navigation.BottomBar() },
                    floatingActionButton = { navigation.FloatingActionButton() }
                ) { innerPadding ->
                    // Gallery, profiles and diagnostics are children of home, not graph roots.
                    navigation.Content(innerPadding, routes.home.routeInfo.id)
                    androidx.compose.runtime.LaunchedEffect(navController, requestedRoute) {
                        val target = requestedRoute
                        requestedRoute = null
                        if (managerContext.config.needsRecovery) {
                            if (navController.currentDestination?.route != routes.maintenance.routeInfo.id) {
                                routes.maintenance.navigate()
                            }
                        } else if (target != null && target != navController.currentDestination?.route) {
                            navController.navigate(target) {
                                popUpTo(navController.graph.findStartDestination().id)
                                launchSingleTop = true
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LunaMaterial(context: RemoteSideContext, content: @Composable () -> Unit) {
    val skies = remember(context) { SkyPreferences(context.sharedPreferences) }
    CompositionLocalProvider(LocalSky provides skies) {
        val sky = skies.sky
        val duration = if (skies.animate) 310 else 0
        val accent by animateColorAsState(sky.accent, tween(duration), label="Luna accent")
        val background by animateColorAsState(sky.canvas, tween(duration), label="Nightfall")
        val surface by animateColorAsState(sky.surface, tween(duration), label="Luna surface")
        AppMaterialTheme {
            val palette = MaterialTheme.colorScheme.copy(
                background=background, surface=surface, surfaceVariant=lerp(surface,accent,.09f),
                onSurfaceVariant=Luna.muted, primary=accent, secondary=accent, onPrimary=Luna.ink,
                primaryContainer=sky.highlight, onPrimaryContainer=Color.White,
                surfaceContainer=surface, surfaceContainerLow=surface,
                surfaceContainerHigh=lerp(surface,accent,.06f), outlineVariant=lerp(surface,accent,.13f)
            )
            MaterialTheme(colorScheme=palette) {
                content()
            }
        }
    }
}
