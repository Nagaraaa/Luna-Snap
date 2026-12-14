package me.rhunk.snapenhance.ui.manager.pages.features

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rhunk.snapenhance.common.config.ConfigOrigin
import me.rhunk.snapenhance.common.config.DataProcessors.Type
import me.rhunk.snapenhance.ui.manager.*
import java.text.SimpleDateFormat
import java.util.Date

private enum class FeatureTab { BROWSE, PINNED, HISTORY }

private fun FeaturesRootSection.filterLabel(filter: FeatureFilter) = when (filter) {
    FeatureFilter.ALL -> words("Tous les réglages", "All settings")
    FeatureFilter.ON -> words("Interrupteurs activés", "Switches on")
    FeatureFilter.OFF -> words("Interrupteurs désactivés", "Switches off")
    FeatureFilter.LOCKED -> words("Verrouillés", "Locked")
    FeatureFilter.UNSTABLE -> words("Instables", "Unstable")
}

@Composable
internal fun FeaturesRootSection.FeatureBrowser(startSearching: Boolean = false) {
    var tab by rememberSaveable { mutableStateOf(FeatureTab.BROWSE) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(FeatureFilter.ALL) }
    var filtering by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val scheme = MaterialTheme.colorScheme
    val search = remember(context.translation.loadedLocale) { FeatureSearch(index, context.translation::getOrNull) }
    val term = searchTerm(query)
    val journal = tab == FeatureTab.HISTORY
    val list = rememberLazyListState()
    val pinned = favorites
    val version = context.config.snapchatVersion
    val scope = remember(tab, term, pinned) {
        index.entries.filter { (tab != FeatureTab.PINNED || it.path in pinned) && search.matches(it, term) }
    }
    val categories = tab == FeatureTab.BROWSE && term.isEmpty() && filter == FeatureFilter.ALL
    val visible = remember(categories, scope, filter, version, editRevision) {
        if (categories) index.roots else scope.filter { it.matches(filter, version) }
    }

    LaunchedEffect(Unit) { if (startSearching) focus.requestFocus() }
    var previousSelection by rememberSaveable { mutableStateOf("$tab/$filter/$term") }
    LaunchedEffect(tab, term, filter) {
        val selection = "$tab/$filter/$term"
        if (!journal && selection != previousSelection) list.scrollToItem(0)
        previousSelection = selection
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(CircleShape).background(scheme.surface).border(1.dp, scheme.outlineVariant, CircleShape)
            .padding(4.dp)) {
            val tabWidth = maxWidth / 3
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                for (option in FeatureTab.entries) {
                    val label = when (option) {
                        FeatureTab.BROWSE -> words("Explorer", "Browse")
                        FeatureTab.PINNED -> words("Favoris", "Favorites")
                        FeatureTab.HISTORY -> words("Historique", "History")
                    }
                    val selected = option == tab
                    val tint = if (option == FeatureTab.PINNED) Luna.gold else scheme.primary
                    Row(Modifier.widthIn(min = tabWidth).clip(CircleShape).background(if (selected) tint.copy(.19f) else Color.Transparent)
                        .selectable(selected, role = Role.Tab) {
                            if (tab != option) {
                                manager.clearFocus()
                                tab = option
                                query = ""
                                filter = FeatureFilter.ALL
                            }
                        }.heightIn(min = 48.dp).padding(horizontal = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        val icon = when (option) {
                            FeatureTab.BROWSE -> Icons.Rounded.GridView
                            FeatureTab.PINNED -> Icons.Rounded.Star
                            FeatureTab.HISTORY -> Icons.Rounded.History
                        }
                        Icon(icon, null, Modifier.size(17.dp), tint = if (selected) tint else Luna.muted)
                        Text(label, Modifier.padding(start = 5.dp), color = if (selected) tint else Luna.muted,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                modifier = Modifier.weight(1f).focusRequester(focus), shape = CircleShape,
                placeholder = {
                    Text(if (journal) words("Filtrer l’historique", "Filter history")
                        else words("Rechercher une fonction", "Search features"), fontSize = 14.sp)
                },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = scheme.primary) },
                trailingIcon = if (query.isEmpty()) null else {{
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, words("Effacer la recherche", "Clear search"))
                    }
                }},
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { manager.clearFocus() }),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = scheme.outlineVariant,
                    focusedContainerColor = scheme.surface, unfocusedContainerColor = scheme.surface))
            if (!journal) FilledIconButton(onClick = { manager.clearFocus(); filtering = true },
                modifier = Modifier.size(50.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (filter == FeatureFilter.ALL) scheme.primaryContainer else scheme.primary,
                    contentColor = if (filter == FeatureFilter.ALL) scheme.primary else scheme.onPrimary)) {
                Icon(Icons.Rounded.Tune, words("Filtrer les fonctions", "Filter features"))
            }
        }
        if (journal) {
            ChangeLog(search, term)
        } else {
            if (filter != FeatureFilter.ALL) {
                InputChip(selected = true, onClick = { filter = FeatureFilter.ALL },
                    label = { Text(filterLabel(filter)) }, modifier = Modifier.padding(start = 18.dp),
                    trailingIcon = { Icon(Icons.Rounded.Close, words("Enlever le filtre", "Clear filter"), Modifier.size(16.dp)) })
            }
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 26.dp)) {
                item {
                    val title = when {
                        categories -> words("Catégories", "Categories")
                        tab == FeatureTab.PINNED -> words("Mes favoris", "My favorites")
                        else -> words("Résultats", "Results")
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 19.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        Text(visible.size.toString(), color = if (tab == FeatureTab.PINNED) Luna.gold else scheme.primary,
                            fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
                if (visible.isEmpty()) item {
                    if (tab == FeatureTab.PINNED && pinned.isEmpty()) {
                        LunaEmpty(Icons.Rounded.Star, Luna.gold, words("Aucun favori", "No favorites"),
                            words("Touche une étoile dans Explorer pour retrouver la fonction ici.",
                                "Tap a star in Browse to pin a feature here."))
                    } else LunaEmpty(Icons.Rounded.Search, scheme.primary, words("Aucun résultat", "No results"),
                        words("Essaie un autre filtre ou un autre mot.", "Try another filter or search term."))
                }
                items(visible, key = { it.path }) { item ->
                    PropertyCard(item.property, item.parents.joinToString(" › ") { context.translation[it.propertyName()] })
                }
            }
        }
    }

    if (filtering) AlertDialog(onDismissRequest = { filtering = false },
        title = { Text(words("Filtrer les fonctions", "Filter features")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (choice in FeatureFilter.entries) {
                    Row(Modifier.fillMaxWidth().selectable(filter == choice, role = Role.RadioButton) {
                        filter = choice
                        filtering = false
                    }.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = filter == choice, onClick = null)
                        val root = choice == FeatureFilter.ALL && tab == FeatureTab.BROWSE && term.isEmpty()
                        Text(if (root) words("Toutes les catégories", "All categories") else filterLabel(choice),
                            Modifier.weight(1f).padding(horizontal = 12.dp))
                        val count = if (root) index.roots.size else scope.count { it.matches(choice, version) }
                        Text(count.toString(), color = scheme.primary)
                    }
                }
            }
        }, confirmButton = {
            TextButton(onClick = { filtering = false }) { Text(words("Fermer", "Close")) }
        })
}

@Composable
private fun FeaturesRootSection.ChangeLog(search: FeatureSearch, term: String) {
    val log = context.featureHistory
    val revision by log.revision.collectAsState()
    val unavailable by log.unavailable.collectAsState()
    var entries by remember { mutableStateOf<List<FeatureChange>?>(null) }
    var readFailed by remember { mutableStateOf(false) }
    LaunchedEffect(revision) {
        try {
            entries = withContext(Dispatchers.IO) { log.list() }
            readFailed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            readFailed = true
        }
    }
    val rows = entries.orEmpty().mapNotNull { change ->
        val item = index.byPath[change.path] ?: return@mapNotNull null
        if (item.privateSetting || !search.matches(item, term)) null else change to item
    }
    val date = remember(context.translation.loadedLocale) {
        SimpleDateFormat("d MMM · HH:mm", context.translation.loadedLocale)
    }
    val sky = LocalSky.current.sky
    val state = rememberLazyListState()
    LaunchedEffect(term, revision) { state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(16.dp, 9.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (term.isEmpty()) item {
            Box(Modifier.fillMaxWidth().clip(Luna.shape).background(sky.surface)) {
                Image(painterResource(sky.art), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    listOf(Color(0xF40C1024), Color(0xBD0C1024), Color(0x430C1024)))))
                Column(Modifier.fillMaxWidth().padding(17.dp)) {
                    Text(words("Modifications récentes", "Recent changes"), fontSize = 19.sp, fontWeight = FontWeight.Bold,
                        color = Color.White)
                    Text(words("Les 100 derniers changements restent sur cet appareil.",
                        "The last 100 changes stay on this device."), modifier = Modifier.fillMaxWidth(.8f).padding(top = 4.dp),
                        fontSize = 13.sp, lineHeight = 18.sp, color = Color(0xFFDEDCF5))
                }
            }
        }
        if (readFailed || unavailable) item {
            Text(words("Historique incomplet. Vérifie le stockage disponible.", "History is incomplete. Check available storage."),
                color = Luna.gold)
        }
        if (entries == null && !readFailed) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (entries != null && rows.isEmpty()) item {
            LunaEmpty(Icons.Rounded.History, sky.accent,
                if (term.isEmpty()) words("Aucune modification", "No changes yet") else words("Aucun résultat", "No results"))
        }
        items(rows) { (change, item) ->
            val (source, tint) = when (change.origin) {
                ConfigOrigin.RESTORE -> words("Restauration", "Restore") to Luna.mint
                ConfigOrigin.PROFILE -> words("Profil", "Profile") to Luna.sky
                ConfigOrigin.UNDO -> words("Retour arrière", "Undo") to Luna.mint
                ConfigOrigin.RESET -> words("Réinitialisation", "Reset") to Luna.rose
                ConfigOrigin.IMPORT -> words("Import", "Import") to Luna.gold
                else -> words("Modification manuelle", "Manual edit") to sky.accent
            }
            Column(Modifier.fillMaxWidth().clip(Luna.shape).background(sky.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, Luna.shape).padding(15.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(source, color = tint, modifier = Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(date.format(Date(change.time)), color = Luna.muted, fontSize = 12.sp)
                }
                Text(context.translation[item.key.propertyName()], Modifier.padding(top = 6.dp),
                    fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)
                if (item.parents.isNotEmpty()) Text(item.parents.joinToString(" › ") { context.translation[it.propertyName()] },
                    fontSize = 12.sp, color = Luna.muted, lineHeight = 17.sp)
                RestartHint(item)
                val diff = if (change.before == change.after) words("Valeur modifiée", "Value changed")
                    else describeValue(item, change.before) + "   →   " + describeValue(item, change.after)
                Text(diff, Modifier.padding(top = 7.dp), color = tint, fontSize = 14.sp, lineHeight = 19.sp)
            }
        }
    }
}

private fun FeaturesRootSection.describeValue(entry: FeatureEntry, raw: String?): String {
    if (raw == null) return words("Par défaut", "Default")
    val number = raw.toDoubleOrNull()?.let { java.text.NumberFormat.getNumberInstance(context.translation.loadedLocale).format(it) }
    return when (entry.key.dataType.type) {
        Type.BOOLEAN, Type.CONTAINER -> if (raw == "true") words("Activé", "On") else words("Désactivé", "Off")
        Type.STRING_UNIQUE_SELECTION -> entry.key.propertyOption(context.translation, raw).let {
            if (it.startsWith("features.options.")) raw else it
        }
        Type.STRING_MULTIPLE_SELECTION -> words("$raw choix", "$raw selected")
        else -> when (entry.key.name) {
            "interval", "remaining_hours" -> "$number h"
            "default_video_playback_rate" -> "$number×"
            "disappearing_rate" -> "$number ms"
            else -> number ?: words("Modifié", "Changed")
        }
    }
}

@Composable
internal fun FeaturesRootSection.RestartHint(item: FeatureEntry) {
    val note = when (item.restartHint) {
        RestartHint.CACHE -> words("Cache à vider après modification", "Clear cache after editing")
        RestartHint.RESTART -> words("Redémarrage après modification", "Restart after editing")
        RestartHint.NONE -> return
    }
    Text(note, Modifier.padding(top = 4.dp), color = Luna.sky, fontSize = 12.sp, lineHeight = 16.sp)
}
