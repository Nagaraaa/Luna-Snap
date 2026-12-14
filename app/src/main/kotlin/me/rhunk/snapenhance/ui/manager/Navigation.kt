package me.rhunk.snapenhance.ui.manager

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navigation
import me.rhunk.snapenhance.RemoteSideContext

// Keep the app bar and its page in one transition. The home panorama has its own header.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Routes.Route.LunaPage(
    nested: Boolean = false,
    content: @Composable () -> Unit
) {
    if (this == routes.home) {
        content()
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            windowInsets=WindowInsets(0,0,0,0),
            colors=TopAppBarDefaults.topAppBarColors(
                containerColor=Color.Transparent,
                actionIconContentColor=MaterialTheme.colorScheme.primary,
                navigationIconContentColor=MaterialTheme.colorScheme.primary
            ),
            title={
                title?.invoke() ?: routeInfo.translatedKey?.value?.let { label ->
                    Text(label, fontSize=24.sp, letterSpacing=(-.65).sp, fontWeight=FontWeight.Bold,
                        maxLines=1, overflow=TextOverflow.Ellipsis)
                }
            },
            navigationIcon={
                if (nested || !routeInfo.primary) {
                    IconButton(onClick={routes.navController.popBackStack()}) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, words("Retour","Back"))
                    }
                }
            },
            actions=topBarActions
        )
        Box(Modifier.fillMaxWidth().weight(1f)) { content() }
    }
}

class Navigation(
    private val context: RemoteSideContext,
    private val navController: NavHostController,
    val routes: Routes = Routes(context).also {
        it.navController = navController
    }
){
    @Composable
    fun BottomBar() {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = remember(navBackStackEntry) { routes.getCurrentRoute(navBackStackEntry) }
        val primaryRoutes = remember { routes.getRoutes().filter { it.routeInfo.showInNavBar } }

        val scheme = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(28.dp)
        val tick = selectionTick()
        val ms = if (LocalSky.current.animate) 190 else 0
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start=12.dp,end=12.dp,top=7.dp,bottom=9.dp)
                .clip(shape).background(scheme.surface).border(1.dp,scheme.outlineVariant,shape)
                .padding(horizontal=5.dp,vertical=5.dp).selectableGroup(),
            verticalAlignment=Alignment.CenterVertically
        ) {
            primaryRoutes.forEach { route ->
                val selected = currentRoute == route || currentRoute?.parentRoute == route
                val scale by animateFloatAsState(if(selected) 1.08f else 1f, tween(ms),label="Tab size")
                val active by animateColorAsState(if(selected) scheme.primary else Luna.muted, tween(ms),label="Tint")
                val fill by animateColorAsState(if(selected) scheme.primary.copy(.13f) else Color.Transparent,
                    tween(ms),label="Tab highlight")
                val name = if (route == routes.features) route.words("Fonctions","Features")
                    else context.translation["manager.routes.${route.routeInfo.key.substringBefore("/")}"]
                val icon = when (route) {
                    routes.features -> Icons.Outlined.Widgets
                    routes.social -> Icons.Outlined.People
                    routes.scripting -> Icons.Outlined.Code
                    else -> route.routeInfo.icon
                }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                    .background(fill).selectable(selected, role=Role.Tab) {
                        if (currentRoute != route || route.routeInfo.childIds.contains(routes.currentDestination)) tick()
                        // Return directly to the landscape even if a nested home screen was saved.
                        if (route == routes.home) {
                            if (currentRoute != routes.home && !navController.popBackStack("main_home", false)) {
                                navController.navigate(routes.home.routeInfo.id) {
                                    popUpTo(navController.graph.id) { inclusive=false }
                                    launchSingleTop=true
                                }
                            }
                        } else if (selected && (currentRoute != route ||
                                route.routeInfo.childIds.contains(routes.currentDestination))) {
                            if (!navController.popBackStack("main_" + route.routeInfo.id, inclusive=false)) {
                                navController.navigate(route.routeInfo.id) {
                                    popUpTo(route.routeInfo.id) { inclusive=true }
                                }
                            }
                        } else if (!selected) route.navigateReset()
                    }.padding(vertical=9.dp),
                    horizontalAlignment=Alignment.CenterHorizontally
                ) {
                    val mark = Modifier.size(23.dp).graphicsLayer { scaleX=scale; scaleY=scale }
                    if (route == routes.home) LunaMark(mark,active,active) else Icon(icon,null,mark,tint=active)
                    Spacer(Modifier.height(5.dp))
                    Text(name, color=active,textAlign=TextAlign.Center,maxLines=1,
                        overflow=TextOverflow.Ellipsis,fontSize=11.sp,lineHeight=14.sp,
                        letterSpacing=0.sp,fontWeight=if(selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }

    @Composable
    fun FloatingActionButton() {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        remember(navBackStackEntry) { routes.getCurrentRoute(navBackStackEntry) }?.floatingActionButton?.invoke()
    }

    @Composable
    fun Content(paddingValues: PaddingValues, startDestination: String) {
        val motion = LocalSky.current.animate
        NavHost(
            navController = navController,
            startDestination = startDestination,
            Modifier.padding(paddingValues),
            enterTransition = {
                if (!motion) EnterTransition.None
                else if (targetState.destination.route?.startsWith("main_") == true)
                    fadeIn(tween(170)) + slideInVertically(tween(205)) { it / 55 }
                else fadeIn(tween(180)) + slideInHorizontally(tween(220)) { it / 12 }
            },
            exitTransition = { if (motion) fadeOut(tween(95)) else ExitTransition.None },
            popEnterTransition = {
                if (motion) fadeIn(tween(160)) + slideInHorizontally(tween(200)) { -it / 16 }
                else EnterTransition.None
            },
            popExitTransition = {
                if (motion) fadeOut(tween(120)) + slideOutHorizontally(tween(175)) { it / 12 }
                else ExitTransition.None
            }
        ) {
            routes.getRoutes().filter { it.parentRoute == null }.forEach { route ->
                val children = routes.getRoutes().filter { it.parentRoute == route }
                if (children.isEmpty()) {
                    composable(route.routeInfo.id) {
                        route.LunaPage { route.content.invoke(it) }
                    }
                    route.customComposables.invoke(this)
                } else {
                    navigation("main_" + route.routeInfo.id, route.routeInfo.id) {
                        composable("main_" + route.routeInfo.id) {
                            route.LunaPage { route.content.invoke(it) }
                        }
                        children.forEach { child ->
                            composable(child.routeInfo.id) {
                                child.LunaPage { child.content.invoke(it) }
                            }
                        }
                        route.customComposables.invoke(this)
                    }
                }
            }
        }
    }
}
