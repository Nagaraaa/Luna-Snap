package me.rhunk.snapenhance.ui.manager.pages.home

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavBackStackEntry
import me.rhunk.snapenhance.action.EnumQuickActions
import me.rhunk.snapenhance.common.BuildConfig
import me.rhunk.snapenhance.common.action.EnumAction
import me.rhunk.snapenhance.storage.getQuickTiles
import me.rhunk.snapenhance.storage.setQuickTiles
import me.rhunk.snapenhance.ui.manager.*
import me.rhunk.snapenhance.ui.manager.pages.features.FeaturesRootSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class HomeRootSection : Routes.Route() {
    private data class CardAction(val name: String, val icon: ImageVector, val run: Routes.() -> Unit)

    private fun availableCards() = buildMap {
        EnumQuickActions.entries.forEach { action ->
            put(action.key, CardAction(context.translation["actions.${action.key}.name"], action.icon, action.action))
        }
        EnumAction.entries.forEach { action ->
            put(action.key, CardAction(context.translation["actions.${action.key}.name"], action.icon) {
                context.launchActionIntent(action)
            })
        }
    }

    @Composable
    private fun HomeLink(icon: ImageVector, tint: Color, label: String, detail: String? = null, badge: String? = null, action: () -> Unit) {
        val tick = selectionTick()
        Row(Modifier.fillMaxWidth()
            .clickable(role=Role.Button) { tick(); action() }
            .padding(horizontal=14.dp, vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
            LunaBadge(icon, tint)
            Column(Modifier.weight(1f).padding(horizontal=12.dp)) {
                Text(label, fontWeight=FontWeight.SemiBold)
                if (detail != null) Text(detail, color=Luna.gold, fontSize=13.sp, lineHeight=18.sp)
            }
            if (badge != null) Text(badge, Modifier.padding(end = 7.dp), fontSize = 13.sp, color = Luna.muted)
            Icon(Icons.Rounded.ChevronRight, null, tint=Luna.muted)
        }
    }

    override val content: @Composable (NavBackStackEntry) -> Unit = {
        val scheme = MaterialTheme.colorScheme
        val locale = context.translation.loadedLocale
        val cards = remember(locale) { availableCards() }
        val selected = remember(locale) { mutableStateListOf<String>() }
        var ready by remember(locale) { mutableStateOf(false) }
        var edit by remember { mutableStateOf(false) }
        LaunchedEffect(locale) {
            val saved = withContext(Dispatchers.IO) { context.database.getQuickTiles(cards.keys, cards.mapValues { it.value.name }) }
            selected.addAll(saved)
            ready = true
        }
        val visible = selected.mapNotNull(cards::get)
        if (edit) {
            val draft = remember(locale) { selected.toMutableStateList() }
            AlertDialog(
                onDismissRequest = { edit = false },
                title = { Text(words("Mes raccourcis", "My shortcuts")) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        cards.forEach { (id, card) ->
                            val checked = id in draft
                            Row(Modifier.fillMaxWidth().heightIn(min=54.dp)
                                .toggleable(checked,role=Role.Checkbox) {
                                    if (it) draft.add(0,id) else draft.remove(id)
                                }, verticalAlignment=Alignment.CenterVertically) {
                                Icon(card.icon,null,Modifier.size(21.dp),tint=scheme.primary)
                                Text(card.name,Modifier.weight(1f).padding(horizontal=12.dp, vertical=9.dp),
                                    fontSize=14.sp,lineHeight=19.sp)
                                Checkbox(checked=checked,onCheckedChange=null)
                            }
                        }
                    }
                },
                dismissButton = { TextButton(onClick = { edit = false }) { Text(words("Annuler","Cancel")) } },
                confirmButton = {
                    Button(onClick = {
                        if (selected.toList() != draft.toList()) {
                            context.database.setQuickTiles(draft.toList())
                            selected.clear()
                            selected.addAll(draft)
                        }
                        edit = false
                    }) { Text(words("Enregistrer","Save")) }
                }
            )
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            LunaHeader(locale.language=="fr", onFiles={routes.fileImports.navigate()},
                onSettings={routes.settings.navigate()})
            Column(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=10.dp,bottom=24.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clip(CircleShape)
                    .background(scheme.surface).border(1.dp,scheme.outlineVariant,CircleShape)
                    .clickable(role=Role.Button) { routes.navController.navigate(FeaturesRootSection.QUICK_SEARCH_ROUTE) }
                    .padding(horizontal=18.dp,vertical=10.dp), verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search,null,Modifier.size(23.dp),tint=scheme.primary)
                    Text(words("Rechercher une fonction","Search features"),Modifier.padding(start=12.dp),
                        fontSize=15.sp,color=Luna.muted,letterSpacing=0.sp)
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    ExploreTile(words("Fonctions","Features"),TileArt.FEATURES,Modifier.weight(1f).fillMaxHeight()) {
                        routes.features.navigateReset()
                    }
                    ExploreTile(words("Galerie","Gallery"),TileArt.GALLERY,Modifier.weight(1f).fillMaxHeight()) {
                        routes.gallery.navigate()
                    }
                    ExploreTile(words("Thèmes","Themes"),TileArt.THEMES,Modifier.weight(1f).fillMaxHeight()) {
                        routes.theming.navigate()
                    }
                }
                val paused by context.maintenance.paused.collectAsState()
                Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(Luna.shape)
                    .background(scheme.surface).border(1.dp, scheme.outlineVariant, Luna.shape)) {
                    HomeLink(Icons.Rounded.HealthAndSafety, if (paused || context.config.needsRecovery ||
                        context.config.backupFailed) Luna.gold else Luna.mint,
                        "Maintenance", when {
                            context.config.needsRecovery -> words("Réglages à restaurer", "Restore your settings")
                            context.config.backupFailed -> words("Échec de la sauvegarde", "Backup failed")
                            paused -> words("Scripts en pause", "Scripts paused")
                            else -> null
                        }) { routes.maintenance.navigate() }
                    HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), color = scheme.outlineVariant)
                    HomeLink(Icons.Rounded.Layers, scheme.primary, words("Profils", "Profiles")) { routes.profiles.navigate() }
                    HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), color = scheme.outlineVariant)
                    HomeLink(Icons.Rounded.MonitorHeart, Luna.sky, words("Diagnostic", "Diagnostics")) { routes.diagnostic.navigate() }
                    HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), color = scheme.outlineVariant)
                    HomeLink(Icons.Rounded.SystemUpdate, Luna.rose, words("Mises à jour", "Updates"),
                        badge = "v" + BuildConfig.VERSION_NAME) { routes.updates.navigate() }
                }
                Row(Modifier.fillMaxWidth().padding(top=13.dp,bottom=3.dp).heightIn(min=48.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(words("Raccourcis","Shortcuts"),Modifier.weight(1f),
                        fontWeight=FontWeight.Bold,fontSize=20.sp,letterSpacing=(-.4).sp)
                    if (visible.isNotEmpty()) {
                        TextButton(onClick={edit=true}) {
                            Icon(Icons.Rounded.Edit,null,Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(words("Modifier","Edit"),fontSize=13.sp)
                        }
                    }
                }
                if (visible.isEmpty()) {
                    Row(Modifier.fillMaxWidth().clip(Luna.shape).background(scheme.surface)
                        .border(1.dp,scheme.outlineVariant,Luna.shape).clickable(enabled=ready,role=Role.Button) { edit=true }
                        .padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
                        LunaBadge(Icons.Rounded.Add,scheme.primary)
                        Column(Modifier.weight(1f).padding(horizontal=13.dp)) {
                            Text(words("Ajouter un raccourci","Add a shortcut"),fontSize=16.sp,
                                fontWeight=FontWeight.SemiBold,lineHeight=21.sp)
                        }
                        Icon(Icons.Rounded.ChevronRight,null,tint=Luna.muted)
                    }
                }
                visible.forEach { card ->
                    Row(Modifier.fillMaxWidth().padding(bottom=8.dp).clip(Luna.shape)
                        .background(scheme.surface).border(1.dp,scheme.outlineVariant,Luna.shape)
                        .clickable(role=Role.Button) { card.run(routes) }.padding(14.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        LunaBadge(card.icon,scheme.primary)
                        Text(card.name,Modifier.weight(1f).padding(horizontal=13.dp),fontWeight=FontWeight.SemiBold,
                            fontSize=15.sp,lineHeight=20.sp)
                        Icon(Icons.Rounded.NorthEast,null,Modifier.size(18.dp),tint=Luna.muted)
                    }
                }
                val snap = context.detectSnapchat()
                Row(Modifier.fillMaxWidth().padding(top=16.dp,bottom=12.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(words("Mon appareil","My device"),Modifier.weight(1f),fontSize=20.sp,
                        fontWeight=FontWeight.Bold,letterSpacing=(-.4).sp)
                }
                Row(Modifier.fillMaxWidth().clip(Luna.shape).background(scheme.surface)
                    .border(1.dp,scheme.outlineVariant,Luna.shape)
                    .clickable(onClickLabel=words("Journal de diagnostic", "Diagnostic log"),role=Role.Button) {
                        routes.homeLogs.navigate()
                    }.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                    LunaBadge(Icons.Rounded.Smartphone, Luna.sky)
                    Column(Modifier.weight(1f).padding(horizontal=13.dp)) {
                        Text("Android " + Build.VERSION.RELEASE,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).background(if(snap?.code == null) Luna.gold else Luna.mint,CircleShape))
                            Spacer(Modifier.width(7.dp))
                            Text(when {
                                snap == null -> words("Détection…", "Checking…")
                                snap.failed -> words("Version inconnue", "Unknown version")
                                snap.code != null -> "Snapchat " + (snap.name ?: snap.code)
                                else -> words("Snapchat non détecté", "Snapchat not detected")
                            },
                                fontSize=13.sp,lineHeight=18.sp,color=Luna.muted)
                        }
                    }
                    Icon(Icons.Rounded.Article,words("Journal","Logs"),Modifier.size(22.dp),tint=scheme.primary)
                }
            }
        }
    }
}
