package me.rhunk.snapenhance.ui.manager.pages.home

import android.text.format.Formatter
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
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

class MaintenanceSection : Routes.Route() {
    private var revision by mutableIntStateOf(0)
    private enum class Action { PAUSE, RESUME, RESTORE }

    override val title: @Composable () -> Unit = {
        Text("Maintenance", fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-.65).sp)
    }
    override val topBarActions: @Composable RowScope.() -> Unit = {
        IconButton(onClick = { revision++ }) { Icon(Icons.Rounded.Refresh, words("Actualiser", "Refresh")) }
    }

    private fun size(bytes: Long) = if (bytes < 1024) "$bytes " + words("o", "B")
        else Formatter.formatShortFileSize(context.androidContext, bytes)

    private fun label(code: Incident) = when (code) {
        Incident.CRASH -> words("Arrêt inattendu de Luna", "Luna stopped unexpectedly")
        Incident.STARTUP -> words("Démarrage interrompu", "Startup interrupted")
        Incident.CONFIG -> words("Réglages illisibles", "Unreadable settings")
        Incident.BACKUP -> words("Sauvegarde impossible", "Backup failed")
        Incident.SAVE -> words("Réglages non enregistrés", "Could not save settings")
        Incident.IMPORT -> words("Import refusé · Vérifie le fichier JSON", "Import failed · Check the JSON file")
        Incident.SCRIPT -> words("Erreur de script", "Script error")
        Incident.STORAGE -> words("Accès au stockage impossible", "Could not access storage")
        Incident.DOWNLOAD -> words("Téléchargement interrompu", "Download interrupted")
        Incident.MEDIA -> words("Média non enregistré", "Media not saved")
    }

    private fun date(time: Long) = backupDate(time, context.translation.loadedLocale)

    override val content: @Composable (NavBackStackEntry) -> Unit = {
        val scope = rememberCoroutineScope()
        val manager = context.maintenance
        val paused by manager.paused.collectAsState()
        val journal by manager.journal.collectAsState()
        var backups by remember { mutableStateOf<List<ConfigBackup>?>(null) }
        var failed by remember { mutableStateOf(context.config.backupFailed) }
        var needsRecovery by remember { mutableStateOf(context.config.needsRecovery) }
        var action by remember { mutableStateOf<Action?>(null) }
        var selected by remember { mutableStateOf<ConfigBackup?>(null) }
        var busy by remember { mutableStateOf(false) }
        var copiesOpen by rememberSaveable { mutableStateOf(needsRecovery) }
        var journalOpen by rememberSaveable { mutableStateOf(false) }
        var storageOpen by rememberSaveable { mutableStateOf(false) }
        val tick = selectionTick()
        val health = LunaHealth(needsRecovery, paused, failed, backups)
        val copies = backups.orEmpty()
        val sky = LocalSky.current.sky

        LaunchedEffect(revision) {
            val result = withContext(Dispatchers.IO) { runCatching { context.profiles.archive.list() } }
            backups = result.getOrDefault(emptyList())
            failed = context.config.backupFailed || result.isFailure
            needsRecovery = context.config.needsRecovery
            if (needsRecovery) copiesOpen = true
        }

        fun restore(copy: ConfigBackup?) {
            selected = copy
            action = Action.RESTORE
        }

        fun retry() {
            if (busy) return
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { context.config.retryBackup() }
                    tick()
                    context.shortToast(words("Sauvegarde vérifiée", "Backup verified"))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    manager.report(Incident.BACKUP)
                    context.shortToast(words("Échec de la sauvegarde. Vérifie l’espace libre.",
                        "Backup failed. Check free space."))
                } finally {
                    busy = false
                    revision++
                }
            }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Overview(health, !busy) {
                when (health.status) {
                    LunaStatus.RESTORE -> restore(health.latest)
                    LunaStatus.NO_BACKUP, LunaStatus.BACKUP_FAILED -> retry()
                    LunaStatus.PAUSED -> action = Action.RESUME
                    else -> Unit
                }
            }

            Surface(shape = Luna.shape, color = sky.surface, border = BorderStroke(1.dp, sky.accent.copy(.10f))) {
                Row(Modifier.fillMaxWidth().toggleable(value = paused, enabled = !busy && !needsRecovery,
                    role = Role.Switch) { action = if (it) Action.PAUSE else Action.RESUME }
                    .padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    LunaBadge(if (paused) Icons.Rounded.Pause else Icons.Rounded.Shield,
                        if (paused) Luna.gold else sky.accent)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(words("Mode récupération", "Recovery mode"), fontWeight = FontWeight.SemiBold)
                        Text(if (paused) words("Scripts en pause", "Scripts paused")
                            else words("Suspend les scripts locaux", "Pause local scripts"),
                            color = if (paused) Luna.gold else Luna.muted, fontSize = 13.sp, lineHeight = 17.sp)
                    }
                    Switch(checked = paused, enabled = !busy && !needsRecovery, onCheckedChange = null)
                }
            }
            Text(words("Historique", "History"), Modifier.padding(start = 3.dp, top = 4.dp),
                fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Surface(shape = Luna.shape, color = sky.surface) {
                Column {
                    Fold(Icons.Rounded.Restore, Luna.lilac, words("Sauvegardes", "Backups"),
                        backups?.size?.toString(), copiesOpen, { copiesOpen = !copiesOpen },
                        enabled = copies.isNotEmpty()) {
                        copies.forEach { backup ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(Luna.shape)
                                .clickable(enabled = !busy) { restore(backup) }.padding(horizontal = 5.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(date(backup.timestamp), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(size(backup.size.toLong()), color = Luna.muted, fontSize = 12.sp)
                                }
                                Text(words("Restaurer", "Restore"), color = sky.accent, fontSize = 14.sp)
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = sky.accent.copy(.12f))
                    Fold(Icons.Rounded.History, if (journal.isEmpty()) Luna.mint else Luna.gold,
                        words("Journal des erreurs", "Error log"),
                        journal.size.toString(), journalOpen, { journalOpen = !journalOpen },
                        enabled = journal.isNotEmpty()) {
                        journal.forEach { entry ->
                            Column(Modifier.padding(vertical = 6.dp)) {
                                Text(date(entry.time), color = Luna.muted, fontSize = 12.sp)
                                Text(label(entry.issue), fontSize = 14.sp, lineHeight = 19.sp)
                            }
                        }
                        if (journal.any { it.issue == Incident.SCRIPT }) {
                            TextButton(onClick = { routes.scripting.navigateReset() }) {
                                Text(words("Ouvrir les scripts", "Open scripts"))
                            }
                        }
                        if (journal.any { it.issue == Incident.DOWNLOAD || it.issue == Incident.MEDIA }) {
                            TextButton(onClick = { routes.tasks.navigateReset() }) {
                                Text(words("Voir les tâches", "View tasks"))
                            }
                        }
                    }
                }
            }
            Surface(shape = Luna.shape, color = sky.surface) {
                Fold(Icons.Rounded.Storage, Luna.sky, words("Stockage", "Storage"),
                    null,
                    storageOpen, { storageOpen = !storageOpen }) {
                    Storage(revision)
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
                Action.RESTORE -> (selected?.let { date(it.timestamp) } ?: words("Valeurs par défaut", "Defaults")) +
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
                            tick()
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
                }) { Text(if (choice == Action.RESTORE) words("Restaurer", "Restore") else words("Confirmer", "Confirm")) } },
                dismissButton = { TextButton(onClick = { action = null }) { Text(words("Annuler", "Cancel")) } })
        }
    }

    @Composable private fun Overview(health: LunaHealth, enabled: Boolean, onAction: () -> Unit) {
        val sky = LocalSky.current.sky
        val status = health.status
        val tint = when (status) {
            LunaStatus.READY -> Luna.mint
            LunaStatus.RESTORE -> Luna.rose
            LunaStatus.CHECKING -> sky.accent
            else -> Luna.gold
        }
        val title = when (status) {
            LunaStatus.READY -> words("Tout est en ordre", "All checks passed")
            LunaStatus.CHECKING -> words("Vérification…", "Checking…")
            LunaStatus.PAUSED -> words("Scripts en pause", "Scripts paused")
            LunaStatus.RESTORE -> words("Réglages illisibles", "Unreadable settings")
            LunaStatus.BACKUP_FAILED -> words("Sauvegarde en échec", "Backup failed")
            LunaStatus.NO_BACKUP -> words("Aucune sauvegarde", "No backup yet")
        }
        val detail = when (status) {
            LunaStatus.RESTORE -> words("Enregistrement suspendu. Fichier d’origine conservé.",
                "Automatic saves are paused. The original file will be kept.")
            LunaStatus.PAUSED -> words("Mode récupération actif.",
                "Recovery mode is on.")
            LunaStatus.BACKUP_FAILED -> words("Vérifie l’espace libre, puis réessaie.",
                "Check free space and retry.")
            LunaStatus.NO_BACKUP -> words("Crée une copie locale de tes réglages.", "Save a local copy of your settings.")
            else -> null
        }
        val action = when (status) {
            LunaStatus.RESTORE -> if (health.copies == null) null else if (health.latest == null)
                words("Rétablir les réglages par défaut", "Restore defaults") else words("Restaurer la dernière copie", "Restore latest backup")
            LunaStatus.PAUSED -> words("Réactiver les scripts", "Resume scripts")
            LunaStatus.BACKUP_FAILED -> words("Réessayer", "Retry")
            LunaStatus.NO_BACKUP -> words("Sauvegarder", "Back up now")
            else -> null
        }
        Box(Modifier.fillMaxWidth().clip(Luna.shape).border(1.dp, tint.copy(.18f), Luna.shape)) {
            SkyPicture(sky, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to sky.canvas.copy(.98f), .48f to sky.canvas.copy(.84f), 1f to sky.canvas.copy(.12f))))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color.Transparent, 1f to sky.canvas.copy(.58f))))
            Column(Modifier.fillMaxWidth().padding(19.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(when (status) {
                        LunaStatus.READY -> Icons.Rounded.CheckCircle
                        LunaStatus.PAUSED -> Icons.Rounded.PauseCircle
                        LunaStatus.CHECKING -> Icons.Rounded.Sync
                        else -> Icons.Rounded.ErrorOutline
                    }, null, Modifier.size(19.dp), tint = tint)
                    Text(words("ÉTAT DE LUNA", "LUNA STATUS"), color = tint,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                }
                Text(title, Modifier.padding(top = 5.dp), color = Color.White,
                    fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.65).sp)
                if (detail != null) Text(detail, Modifier.padding(top = 7.dp).fillMaxWidth(.93f),
                    fontSize = 14.sp, lineHeight = 19.sp, color = Color(0xFFE2E3F7))
                health.latest?.let {
                    Row(Modifier.padding(top = 17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, null, Modifier.size(22.dp), tint = sky.accent)
                        Column(Modifier.padding(start = 9.dp)) {
                            Text(words("Dernière sauvegarde", "Last successful backup"),
                                fontSize = 12.sp, color = Color(0xFFD4D7EF), lineHeight = 16.sp)
                            Text(date(it.timestamp), fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                                color = Color.White, lineHeight = 20.sp)
                        }
                    }
                }
                if (action != null) Button(onClick = onAction, enabled = enabled, modifier = Modifier.padding(top = 12.dp)) {
                    Text(action)
                }
            }
        }
    }

    @Composable private fun Fold(
        icon: ImageVector, tint: Color, title: String, count: String?, open: Boolean,
        toggle: () -> Unit, enabled: Boolean = true, body: @Composable ColumnScope.() -> Unit
    ) {
        val tick = selectionTick()
        val ms = if (LocalSky.current.animate) 210 else 0
        val state = if (open) words("Déplié", "Expanded") else words("Replié", "Collapsed")
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClickLabel = if (open)
                words("Replier", "Collapse") else words("Déplier", "Expand")) {
                tick()
                toggle()
            }.semantics { stateDescription = state }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                LunaBadge(icon, tint)
                Text(title, Modifier.weight(1f).padding(horizontal = 12.dp), fontWeight = FontWeight.SemiBold)
                if (count != null) Text(count, Modifier.padding(end = 10.dp), color = Luna.muted, fontSize = 14.sp)
                if (enabled) Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Luna.muted)
            }
            AnimatedVisibility(visible = open && enabled, enter = expandVertically(tween(ms)) + fadeIn(tween(ms)),
                exit = shrinkVertically(tween(ms)) + fadeOut(tween(ms / 2))) {
                Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp), content = body)
            }
        }
    }

    @Composable private fun Storage(request: Int) {
        var report by remember(request) { mutableStateOf<StorageReport?>(null) }
        var loading by remember(request) { mutableStateOf(true) }
        LaunchedEffect(request) {
            report = withContext(Dispatchers.IO) {
                runCatching { StorageReport.scan(context.androidContext) }
                    .onFailure { context.maintenance.report(Incident.STORAGE) }.getOrNull()
            }
            loading = false
        }
        val usage = report
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (usage == null) TextButton(onClick = { revision++ }) { Text(words("Réessayer", "Retry")) }
        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric(words("Données de Luna Snap", "Luna Snap data"), usage.files)
            Metric(words("Cache de Luna Snap", "Luna Snap cache"), usage.cache)
            if (usage.temp > 0) Metric(words("Dont fichiers temporaires", "Of which temporary files"), usage.temp)
            HorizontalDivider(color = Luna.muted.copy(.18f))
            Metric(words("Espace libre sur l’appareil", "Free space on device"), usage.free)
        }
    }

    @Composable private fun Metric(name: String, bytes: Long) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f).padding(end = 10.dp), fontSize = 14.sp, color = Luna.muted, lineHeight = 18.sp)
            Text(size(bytes), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
