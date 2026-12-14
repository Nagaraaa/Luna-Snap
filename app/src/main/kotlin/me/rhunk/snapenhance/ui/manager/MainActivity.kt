package me.rhunk.snapenhance.ui.manager

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.remember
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
import me.rhunk.snapenhance.SharedContextHolder
import me.rhunk.snapenhance.common.ui.AppMaterialTheme

class MainActivity : ComponentActivity() {
    private lateinit var navController: NavHostController
    private lateinit var managerContext: RemoteSideContext
    private lateinit var displayedLocale: String

    override fun onResume() {
        super.onResume()
        managerContext.activity = this
        // Setup shares the context. Rebuild routes that cached translated labels in the old locale.
        if (displayedLocale != managerContext.translation.userLocale) recreate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::navController.isInitialized.not()) return
        intent.getStringExtra("route")?.let { route ->
            navController.popBackStack()
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id){
                    inclusive = true
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        managerContext = SharedContextHolder.remote(this).apply {
            activity = this@MainActivity
            if (!config.needsRecovery) checkForRequirements()
        }

        displayedLocale = managerContext.translation.userLocale
        val routes = Routes(managerContext)
        routes.getRoutes().forEach { it.init() }

        setContent {
            navController = rememberNavController()
            val navigation = remember {
                Navigation(managerContext, navController, routes.also {
                    it.navController = navController
                })
            }
            val startDestination = remember {
                if (managerContext.config.needsRecovery) routes.home.routeInfo.id
                else intent.getStringExtra("route") ?: routes.home.routeInfo.id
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
                    navigation.Content(innerPadding, startDestination)
                    androidx.compose.runtime.LaunchedEffect(navController) {
                        if (managerContext.config.needsRecovery && navController.currentDestination?.route != routes.maintenance.routeInfo.id) {
                            routes.maintenance.navigate()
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
