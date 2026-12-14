package me.rhunk.snapenhance.ui.manager.pages.home

import android.text.format.Formatter
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rhunk.snapenhance.common.config.ConfigBackup
import me.rhunk.snapenhance.maintenance.*
import me.rhunk.snapenhance.ui.manager.*
import java.text.SimpleDateFormat
import java.util.Date

class MaintenanceSection : Routes.Route() {
    private var revision by mutableIntStateOf(0)
    private enum class Action { PAUSE, RESUME, RESTORE }

    override val title: @Composable () -> Unit = { Text("Maintenance", fontWeight = FontWeight.Bold) }
    override val topBarActions: @Composable RowScope.() -> Unit = {
        IconButton(onClick = { revision++ }) { Icon(Icons.Rounded.Refresh, words("Actualiser", "Refresh")) }
    }

    private fun size(bytes: Long) = if (bytes < 1024) "$bytes " + words("o", "B")
        else Formatter.formatShortFileSize(context.androidContext, bytes)
    private fun label(code: Incident) = when (code) {
        Incident.CRASH -> words("Luna s’est arrêtée. Scripts suspendus.", "Luna crashed. Scripts paused.")
        Incident.STARTUP -> words("Démarrage interrompu. Scripts suspendus.", "Startup interrupted. Scripts paused.")
        Incident.CONFIG -> words("Réglages illisibles. Choisis une sauvegarde.", "Unreadable settings. Choose a backup.")
        Incident.BACKUP -> words("Copie de secours indisponible.", "Backup unavailable.")
        Incident.SAVE -> words("Écriture des réglages impossible.", "Could not save settings.")
        Incident.IMPORT -> words("Import refusé. Vérifie le fichier JSON.", "Import failed. Check the JSON file.")
        Incident.SCRIPT -> words("Erreur de script. Consulte la console.", "Script error. See the console.")
        Incident.STORAGE -> words("Vérifie l’espace libre et l’accès au dossier.", "Check free space and folder access.")
        Incident.DOWNLOAD -> words("Téléchargement interrompu.", "Download interrupted.")
        Incident.MEDIA -> words("Média non enregistré. Vérifie le dossier.", "Media not saved. Check the folder.")
    }

    override val content: @Composable (NavBackStackEntry) -> Unit = {
        val sky = LocalSky.current.sky
        val scope = rememberCoroutineScope()
        val manager = context.maintenance
        val paused by manager.paused.collectAsState()
        val journal by manager.journal.collectAsState()
        var report by remember { mutableStateOf<StorageReport?>(null) }
        var backups by remember { mutableStateOf(emptyList<ConfigBackup>()) }
        var selected by remember { mutableStateOf<ConfigBackup?>(null) }
        var action by remember { mutableStateOf<Action?>(null) }
        var busy by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(true) }
        var needsRecovery by remember { mutableStateOf(context.config.needsRecovery) }
        val date = remember { SimpleDateFormat("d MMM · HH:mm:ss", context.translation.loadedLocale) }
        LaunchedEffect(revision) {
            loading = true
            backups = withContext(Dispatchers.IO) { context.profiles.archive.list() }
            report = withContext(Dispatchers.IO) {
                runCatching { StorageReport.scan(context.androidContext) }
                    .onFailure { manager.report(Incident.STORAGE) }.getOrNull()
            }
            needsRecovery = context.config.needsRecovery
            loading = false
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 128.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Box(Modifier.fillMaxWidth().clip(Luna.shape).background(sky.surface)) {
                    Image(painterResource(sky.art), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
                        sky.canvas.copy(.98f), sky.canvas.copy(.75f), sky.canvas.copy(.12f)))))
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(words("Espace disponible", "Free storage"), color = Luna.muted, fontSize = 14.sp)
                        Text(report?.let { size(it.free) } ?: if (loading) "…" else "—",
                            fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Metric(words("Données", "Data"), report?.files)
                            Metric("Cache", report?.cache)
                            Metric(words("Dont temporaires", "Temporary cache"), report?.temp)
                        }
                    }
                }
            }
            if (needsRecovery) item {
                Text(words("Réglages illisibles. Les écritures automatiques sont suspendues. Restaure une copie pour continuer.",
                    "Settings unreadable. Automatic saves are paused. Restore a backup to continue."),
                    color = Luna.gold, fontSize = 14.sp, lineHeight = 19.sp)
            }
            item {
                Surface(shape = Luna.shape, color = sky.surface) {
                    Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        LunaBadge(Icons.Rounded.Shield, if (paused) Luna.gold else sky.accent)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(words("Mode récupération", "Recovery mode"), fontWeight = FontWeight.SemiBold)
                            Text(if (paused) words("Scripts en pause", "Scripts paused")
                                else words("Suspend les scripts locaux", "Pause local scripts"),
                                color = if (paused) Luna.gold else Luna.muted, fontSize = 13.sp, lineHeight = 17.sp)
                        }
                        Switch(checked = paused, enabled = !busy && !needsRecovery,
                            onCheckedChange = { action = if (it) Action.PAUSE else Action.RESUME })
                    }
                }
            }
            item {
                Heading(words("Sauvegardes", "Backups"), backups.size)
                Text(words("Trois dernières configurations sur cet appareil.", "Last three configurations on this device."),
                    color = Luna.muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
            items(backups, key = { it.id }) { backup ->
                Surface(shape = Luna.shape, color = sky.surface, enabled = !busy,
                    onClick = { selected = backup; action = Action.RESTORE }) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        LunaBadge(Icons.Rounded.Restore, Luna.lilac)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(date.format(Date(backup.timestamp)), fontWeight = FontWeight.SemiBold)
                            Text(size(backup.size.toLong()), color = Luna.muted, fontSize = 13.sp)
                        }
                        Icon(Icons.Rounded.ChevronRight, words("Restaurer", "Restore"), tint = Luna.muted)
                    }
                }
            }
            if (needsRecovery && !loading && backups.isEmpty()) item {
                OutlinedButton(enabled = !busy, onClick = { selected = null; action = Action.RESTORE }) {
                    Text(words("Revenir aux valeurs par défaut", "Restore defaults"))
                }
            }
            item { Heading(words("Journal des erreurs", "Error log"), journal.size) }
            if (journal.isEmpty()) item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Luna.mint, modifier = Modifier.size(19.dp))
                    Text(words("Aucune erreur enregistrée", "No errors recorded"),
                        Modifier.padding(start = 9.dp), color = Luna.muted, fontSize = 14.sp)
                }
            }
            items(journal) { entry ->
                Column(Modifier.fillMaxWidth().clip(Luna.shape).background(sky.surface).padding(14.dp)) {
                    Text(date.format(Date(entry.time)), color = Luna.gold, fontSize = 12.sp)
                    Text(label(entry.issue), fontSize = 14.sp, lineHeight = 19.sp)
                }
            }
        }

        action?.let { choice ->
            val title = when (choice) {
                Action.PAUSE -> words("Suspendre les scripts ?", "Pause scripts?")
                Action.RESUME -> words("Réactiver les scripts ?", "Resume scripts?")
                Action.RESTORE -> words("Restaurer les réglages ?", "Restore settings?")
            }
            val detail = when (choice) {
                Action.PAUSE -> words("Les autorisations sont conservées. Redémarre Snapchat pour arrêter les scripts déjà chargés.",
                    "Approvals are kept. Restart Snapchat to stop scripts already loaded.")
                Action.RESUME -> words("Les scripts déjà autorisés pourront se lancer au prochain démarrage.",
                    "Approved scripts can run again on next startup.")
                Action.RESTORE -> (selected?.let { date.format(Date(it.timestamp)) } ?: words("Valeurs par défaut", "Defaults")) +
                    "\n" + words("Ces réglages remplaceront la configuration actuelle, y compris les dossiers. Les scripts seront suspendus.",
                        "This replaces current settings, including folders. Scripts will be paused.")
            }
            AlertDialog(onDismissRequest = { action = null },
                title = { Text(title) }, text = { Text(detail) },
                confirmButton = { TextButton(onClick = {
                    val backup = selected
                    action = null
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                context.scriptManager.setPaused(choice != Action.RESUME)
                                if (choice == Action.RESTORE) context.config.restore(backup)
                            }
                            if (choice == Action.RESTORE) context.shortToast(words("Réglages restaurés. Relance Luna Snap.",
                                "Settings restored. Relaunch Luna Snap."))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            manager.report(Incident.STORAGE)
                            context.shortToast(words("Opération impossible", "Could not complete the operation"))
                        } finally {
                            busy = false
                            revision++
                        }
                    }
                }) { Text(words("Confirmer", "Confirm")) } },
                dismissButton = { TextButton(onClick = { action = null }) { Text(words("Annuler", "Cancel")) } })
        }
    }

    @Composable private fun RowScope.Metric(name: String, bytes: Long?) {
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 12.sp, lineHeight = 15.sp, color = Color.White)
            Text(bytes?.let(::size) ?: "—", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }

    @Composable private fun Heading(title: String, total: Int) {
        Text("$title  ·  $total", fontSize = 18.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 5.dp))
    }
}
