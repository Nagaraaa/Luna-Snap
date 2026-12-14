package me.rhunk.snapenhance.ui.manager.pages.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavBackStackEntry
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rhunk.snapenhance.common.config.*
import me.rhunk.snapenhance.ui.manager.*
import java.text.SimpleDateFormat
import java.util.Date

class ProfilesSection : Routes.Route() {
    private data class Shelf(val items: List<SettingsProfile>, val undo: SettingsProfile?, val current: JsonObject)
    private enum class Operation { CREATE, RENAME, REPLACE, DELETE }

    override val title: @Composable () -> Unit = {
        Text(words("Profils", "Profiles"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }

    private fun date(time: Long) = SimpleDateFormat("d MMM · HH:mm", context.translation.loadedLocale).format(Date(time))

    private fun labelFor(key: PropertyKey<*>) = when (key.name) {
        "interval" -> words("Intervalle entre les rappels", "Time between reminders")
        "remaining_hours" -> words("Temps restant avant la fin des flammes", "Time left on a streak")
        "group_notifications" -> words("Regrouper les rappels", "Group reminders")
        else -> context.translation[key.propertyName()]
    }

    private fun describe(key: PropertyKey<*>, value: JsonElement): String {
        if (value.isJsonNull) return words("Par défaut", "Default")
        if (value.isJsonArray) {
            if (value.asJsonArray.size() == 0) return words("Aucun", "None")
            return value.asJsonArray.joinToString { describe(key, it) }
        }
        if (value.asJsonPrimitive.isBoolean) return if (value.asBoolean) words("Activé", "On") else words("Désactivé", "Off")
        if (value.asJsonPrimitive.isNumber) {
            val number = java.text.NumberFormat.getNumberInstance(context.translation.loadedLocale).apply {
                maximumFractionDigits = 8
            }.format(value.asDouble)
            return when (key.name) {
                "interval", "remaining_hours" -> "$number h"
                "default_video_playback_rate" -> "$number×"
                "disappearing_rate" -> "$number ms"
                else -> number
            }
        }
        if (key.dataType.type == DataProcessors.Type.STRING_UNIQUE_SELECTION ||
            key.dataType.type == DataProcessors.Type.STRING_MULTIPLE_SELECTION) {
            val label = key.propertyOption(context.translation, value.asString)
            if (!label.startsWith("features.options.")) return label
        }
        return value.asString.ifBlank { words("Par défaut", "Default") }
    }

    override val content: @Composable (NavBackStackEntry) -> Unit = {
        val scope = rememberCoroutineScope()
        val store = context.profiles
        val config = context.config
        val colors = MaterialTheme.colorScheme
        val sky = LocalSky.current.sky
        var state by remember { mutableStateOf<Shelf?>(null) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf(false) }
        var operation by remember { mutableStateOf<Operation?>(null) }
        var target by remember { mutableStateOf<SettingsProfile?>(null) }
        var preview by remember { mutableStateOf<ProfilePreview?>(null) }

        fun refresh(action: () -> Unit = {}) {
            if (busy) return
            busy = true
            error = false
            scope.launch {
                try {
                    state = withContext(Dispatchers.IO) {
                        action()
                        Shelf(store.list(), store.undo(), config.snapshot())
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error = true
                } finally {
                    busy = false
                }
            }
        }

        fun review(profile: SettingsProfile) {
            if (busy) return
            busy = true
            scope.launch {
                try {
                    preview = withContext(Dispatchers.IO) { config.preview(profile) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error = true
                } finally {
                    busy = false
                }
            }
        }

        fun edit(op: Operation, profile: SettingsProfile? = null) {
            target = profile
            operation = op
        }

        LaunchedEffect(Unit) { refresh { config.checkpointIfChanged() } }
        val shelf = state
        val match = shelf?.items?.firstOrNull { it.values == shelf.current }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 8.dp, 18.dp, 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Box(Modifier.fillMaxWidth().clip(Luna.shape).background(colors.surface)) {
                    Image(painterResource(sky.art), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                        listOf(Color(0xF40C1024), Color(0xBE0C1024), Color(0x240C1024)))))
                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                        Text(words("RÉGLAGES ACTUELS", "CURRENT SETTINGS"), color = sky.accent,
                            fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(match?.name ?: words("Personnalisés", "Custom"), fontSize = 24.sp,
                            fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { edit(Operation.CREATE) }, enabled = shelf != null && !busy && !error) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(words("Nouveau profil", "New profile"))
                        }
                    }
                }
            }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (error) item {
                Text(words("Les réglages ont changé ou le fichier est indisponible.", "Settings changed or the file is unavailable."), color = colors.error)
                TextButton(onClick = { refresh() }) { Text(words("Actualiser", "Refresh")) }
            }
            if (shelf != null && !error) {
                val previous = shelf.undo
                item {
                    Row(Modifier.fillMaxWidth().clip(Luna.shape).background(colors.surface)
                        .border(1.dp, colors.outlineVariant, Luna.shape)
                        .clickable(enabled = previous != null && !busy, role = Role.Button) { previous?.let { review(it) } }
                        .padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        LunaBadge(Icons.Rounded.History, Luna.mint)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(words("Retour arrière", "Undo changes"), fontWeight = FontWeight.SemiBold)
                            Text(previous?.let { date(it.time) } ?: words("Disponible après un changement", "Available after a change"),
                                color = Luna.muted, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        if (previous != null) Icon(Icons.Rounded.ChevronRight, null, tint = Luna.muted)
                    }
                }
                item {
                    Text(words("Mes profils", "My profiles"), Modifier.padding(top = 8.dp),
                        fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                if (shelf.items.isEmpty()) item {
                    Text(words("Enregistre tes réglages actuels pour les retrouver ici.",
                        "Save your current settings to find them here."), color = Luna.muted)
                }
                items(shelf.items, key = { it.id }) { profile ->
                    var menu by remember { mutableStateOf(false) }
                    val current = profile.values == shelf.current
                    Row(Modifier.fillMaxWidth().clip(Luna.shape).background(colors.surface)
                        .border(1.dp, if (current) sky.accent.copy(.55f) else colors.outlineVariant, Luna.shape)
                        .clickable(enabled = !busy, role = Role.Button) { review(profile) }
                        .padding(start = 15.dp, top = 12.dp, bottom = 12.dp, end = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        LunaBadge(if (current) Icons.Rounded.Check else Icons.Rounded.Layers,
                            if (current) sky.accent else Luna.lilac)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(profile.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(if (current) words("Réglages actuels", "Current settings") else date(profile.time),
                                color = if (current) sky.accent else Luna.muted, fontSize = 13.sp)
                        }
                        Box {
                            IconButton(enabled = !busy, onClick = { menu = true }) {
                                Icon(Icons.Rounded.MoreVert, words("Options de ", "Options for ") + profile.name)
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(words("Renommer", "Rename")) },
                                    onClick = { menu = false; edit(Operation.RENAME, profile) })
                                DropdownMenuItem(text = { Text(words("Mettre à jour", "Update")) }, enabled = !current,
                                    onClick = { menu = false; edit(Operation.REPLACE, profile) })
                                DropdownMenuItem(text = { Text(words("Supprimer", "Delete"), color = colors.error) },
                                    onClick = { menu = false; edit(Operation.DELETE, profile) })
                            }
                        }
                    }
                }
                item {
                    Text(words("Les profils conservent les réglages d’affichage, de caméra, de lecture, de formats et de rappels. La langue, les dossiers, les comptes et les scripts restent séparés.",
                        "Profiles save display, camera, playback, format and reminder preferences. Language, folders, accounts and scripts stay separate."),
                        Modifier.padding(top = 8.dp), color = Luna.muted, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }

        operation?.let { op ->
            val selected = target
            val naming = op == Operation.CREATE || op == Operation.RENAME
            var name by remember(op, selected) { mutableStateOf(selected?.name.orEmpty()) }
            val duplicate = shelf?.items?.any { it.id != selected?.id && it.name.equals(name.trim(), true) } == true
            val label = when (op) {
                Operation.CREATE -> words("Nouveau profil", "New profile")
                Operation.RENAME -> words("Renommer", "Rename")
                Operation.REPLACE -> words("Mettre à jour", "Update")
                Operation.DELETE -> words("Supprimer", "Delete")
            }
            AlertDialog(onDismissRequest = { operation = null }, title = { Text(label) }, text = {
                if (naming) OutlinedTextField(value = name, onValueChange = { if (it.length <= 40 && it.none { ch -> ch.isISOControl() }) name = it },
                    singleLine = true, label = { Text(words("Nom du profil", "Profile name")) },
                    isError = duplicate, supportingText = {
                        Text(if (duplicate) words("Ce nom est déjà pris.", "Name already in use.") else "${name.length}/40")
                    })
                else if (op == Operation.REPLACE) Text(words("Remplacer « ${selected?.name} » par tes réglages actuels ?",
                    "Replace “${selected?.name}” with your current settings?"))
                else Text(words("Supprimer « ${selected?.name} » ? Tes réglages actuels seront conservés.",
                    "Delete “${selected?.name}”? Your current settings will be kept."))
            }, confirmButton = {
                Button(enabled = !busy && (!naming || (name.isNotBlank() && !duplicate)), onClick = {
                    operation = null
                    val entered = name.trim()
                    refresh {
                        when (op) {
                            Operation.CREATE -> store.save(entered, config.snapshot())
                            Operation.RENAME -> store.save(entered, selected!!.values, selected)
                            Operation.REPLACE -> store.save(selected!!.name, config.snapshot(), selected)
                            Operation.DELETE -> store.remove(selected!!)
                        }
                    }
                }) { Text(if (naming) words("Enregistrer", "Save") else label) }
            }, dismissButton = {
                TextButton(onClick = { operation = null }) { Text(words("Annuler", "Cancel")) }
            })
        }

        preview?.let { plan ->
            val undo = plan.profile.id == "undo"
            AlertDialog(onDismissRequest = { preview = null },
                title = { Text(if (undo) words("Réglages précédents", "Previous settings") else plan.profile.name) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (plan.adjusted != 0) Text(words("${plan.adjusted} réglage(s) ignoré(s) ou ajusté(s)",
                            "${plan.adjusted} settings skipped or adjusted"), color = Luna.gold)
                        if (plan.changes.isEmpty()) Text(
                            if (plan.adjusted == 0) words("Ces réglages sont déjà appliqués.", "These settings are already applied.")
                            else words("Aucune modification applicable.", "No applicable changes.")
                        )
                        for (change in plan.changes) {
                            Column {
                                Text(labelFor(change.key), fontWeight = FontWeight.SemiBold)
                                Text(describe(change.key, change.before) + "  →  " + describe(change.key, change.after),
                                    color = colors.primary, fontSize = 14.sp)
                            }
                        }
                        if (plan.changes.isNotEmpty()) Text(words("Tu pourras annuler ce changement avec Retour arrière.",
                            "Use Undo changes to return to your current settings."), color = Luna.muted, fontSize = 13.sp)
                    }
                },
                confirmButton = {
                    if (plan.changes.isNotEmpty()) Button(onClick = {
                        preview = null
                        refresh { config.applyProfile(plan) }
                    }) { Text(if (undo) words("Restaurer", "Restore") else words("Appliquer", "Apply")) }
                },
                dismissButton = { TextButton(onClick = { preview = null }) {
                    Text(if (plan.changes.isEmpty()) words("Fermer", "Close") else words("Annuler", "Cancel"))
                } })
        }
    }
}
