package me.rhunk.snapenhance.ui.manager.pages.scripting

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rhunk.snapenhance.scripting.*
import me.rhunk.snapenhance.ui.manager.*
import android.content.Intent
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.*
import me.rhunk.snapenhance.common.scripting.type.ModuleInfo
import me.rhunk.snapenhance.common.scripting.ui.EnumScriptInterface
import me.rhunk.snapenhance.common.scripting.ui.InterfaceManager
import me.rhunk.snapenhance.common.scripting.ui.ScriptInterface
import me.rhunk.snapenhance.ui.util.ActivityLauncherHelper
import me.rhunk.snapenhance.ui.util.chooseFolder
import me.rhunk.snapenhance.ui.util.saveFile
import me.rhunk.snapenhance.ui.util.pullrefresh.PullRefreshIndicator
import me.rhunk.snapenhance.ui.util.pullrefresh.pullRefresh
import me.rhunk.snapenhance.ui.util.pullrefresh.rememberPullRefreshState
import java.text.SimpleDateFormat
import java.util.Date

class ScriptingRootSection : Routes.Route() {
    private lateinit var launcher: ActivityLauncherHelper
    private lateinit var editor: ScriptEditorState
    private var refresh by mutableIntStateOf(0)

    override val init: () -> Unit = {
        val activity = checkNotNull(context.activity)
        launcher = ActivityLauncherHelper(activity)
        editor = ViewModelProvider(activity)[ScriptEditorState::class.java]
    }

    private fun chooseFolder() {
        launcher.chooseFolder {
            context.config.root.scripting.moduleFolder.set(it)
            context.config.writeConfig()
            refresh++
        }
    }

    private fun export(path: String, text: String) {
        launcher.saveFile(path, "application/javascript") { uri ->
            context.coroutineScope.launch(Dispatchers.IO) {
                try {
                    val stream = checkNotNull(context.androidContext.contentResolver.openOutputStream(uri.toUri(), "wt"))
                    stream.use { it.write(text.toByteArray()) }
                    withContext(Dispatchers.Main) {
                        refresh++
                        context.shortToast(words("Copie exportée", "Copy exported"))
                    }
                } catch (_: Exception) {
                    val issue = ScriptIssue(ScriptProblem.WRITE)
                    context.scriptManager.console.report(path, true, issue)
                    context.shortToast(explain(issue))
                }
            }
        }
    }

    override val content: @Composable (NavBackStackEntry) -> Unit = {
        val manager = context.scriptManager
        val sky = LocalSky.current.sky
        val scope = rememberCoroutineScope()
        val events by manager.console.events.collectAsState()
        val paused by context.maintenance.paused.collectAsState()
        var files by remember { mutableStateOf(emptyList<ScriptFile>()) }
        var folder by remember { mutableStateOf<String?>(null) }
        var console by rememberSaveable { mutableStateOf(false) }
        var loading by remember { mutableStateOf(true) }
        var acting by remember { mutableStateOf(false) }
        var permissions by remember { mutableStateOf<ScriptFile?>(null) }
        var removal by remember { mutableStateOf<Pair<ScriptFile, Boolean>?>(null) }
        var clearConsole by remember { mutableStateOf(false) }
        val busy = loading || acting

        LaunchedEffect(refresh) {
            loading = true
            try {
                val (name, library) = withContext(Dispatchers.IO) {
                    val directory = manager.getScriptsFolder()
                    val label = directory?.takeIf { it.canRead() }?.name
                    label to (manager.drafts.list() + manager.sync())
                }
                folder = name
                files = library
                library.filter { it.draft }.forEach { file ->
                    file.issue?.let { manager.console.report(file.path, true, it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                manager.console.report("", false, ScriptIssue(ScriptProblem.READ))
            } finally { loading = false }
        }

        fun action(file: ScriptFile, reason: ScriptProblem, block: suspend () -> Unit) {
            if (busy || acting) return
            acting = true
            scope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    val issue = ScriptIssue(if (e is ScriptChangedException) ScriptProblem.CHANGED else reason)
                    context.maintenance.report(me.rhunk.snapenhance.maintenance.Incident.SCRIPT)
                    manager.console.report(file.path, file.draft, issue)
                    context.shortToast(explain(issue))
                    refresh++
                } finally { acting = false }
            }
        }

        fun suggested(name: String) = ScriptDrafts.suggest(name, files.mapTo(mutableSetOf()) { it.path })

        fun open(file: ScriptFile, issue: ScriptIssue? = file.issue) {
            action(file, ScriptProblem.CHANGED) {
                val path = if (file.draft) file.path else suggested(file.path)
                val (source, report) = withContext(Dispatchers.IO) {
                    val text = manager.source(file)
                    text to if (file.draft) file else ScriptInspector.inspect(path, text.toByteArray()).copy(draft = true)
                }
                report.issue?.let { manager.console.report(file.path, file.draft, it) }
                editor.document = EditingScript(path, source, file.digest.takeIf { file.draft }, !file.draft, issue ?: report.issue)
                    .apply { check = report }
            }
        }

        fun change(file: ScriptFile, allow: Boolean) {
            permissions = null
            action(file, if (allow) ScriptProblem.LOAD else ScriptProblem.WRITE) {
                withContext(Dispatchers.IO) { manager.changeApproval(file, allow) }
                refresh++
                if (!allow && file.info?.executionSides?.contains("core") != false) {
                    context.shortToast(words("Accès révoqué. Redémarre Snapchat pour arrêter le code déjà chargé.",
                        "Access revoked. Restart Snapchat to stop code already loaded."))
                }
            }
        }

        fun review(file: ScriptFile) {
            action(file, ScriptProblem.CHANGED) {
                val checked = withContext(Dispatchers.IO) { manager.review(file) }
                if (checked.issue != null) {
                    manager.console.report(file.path, false, checked.issue)
                    console = true
                } else permissions = checked
            }
        }

        val pull = rememberPullRefreshState(loading, { if (!busy) refresh++ })
        Box(Modifier.fillMaxSize().pullRefresh(pull)) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(CircleShape).background(sky.surface).padding(4.dp)) {
                    listOf(words("Bibliothèque", "Library"), "Console" + if (events.isEmpty()) "" else " · ${events.size}")
                        .forEachIndexed { index, label ->
                            val current = console == (index == 1)
                            val tint = if (index == 1 && events.isNotEmpty()) Luna.rose else sky.accent
                            Surface(onClick = { console = index == 1 }, shape = CircleShape,
                                color = if (current) tint.copy(.16f) else sky.surface, modifier = Modifier.weight(1f)) {
                                Row(Modifier.heightIn(min = 45.dp).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center) {
                                    Icon(if (index == 1) Icons.Rounded.Terminal else Icons.Rounded.FolderCopy,
                                        null, Modifier.size(18.dp), tint = if (current) tint else Luna.muted)
                                    Text(label, Modifier.padding(start = 7.dp), fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp, color = if (current) tint else Luna.muted)
                                }
                            }
                        }
                }
                if (paused) {
                    TextButton(onClick = { routes.maintenance.navigate() }, modifier = Modifier.fillMaxWidth()) {
                        Text(words("Scripts en pause · Maintenance", "Scripts paused · Maintenance"), color = Luna.gold)
                    }
                }
                if (console) {
                    ErrorLog(events, { clearConsole = true }) { event ->
                        val file = files.find { it.path == event.path && it.draft == event.draft }
                        if (file?.digest != null) open(file, event.issue)
                        else context.shortToast(words("Fichier indisponible. Vérifie le dossier ou ouvre ton brouillon.",
                            "File unavailable. Check your folder or open the draft."))
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 10.dp, 16.dp, 136.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Box(Modifier.fillMaxWidth().clip(Luna.shape).background(sky.surface)) {
                                Image(painterResource(sky.art), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
                                    sky.canvas.copy(.98f), sky.canvas.copy(.76f), sky.canvas.copy(.15f)))))
                                Column(Modifier.padding(18.dp)) {
                                    Text(words("Atelier JavaScript", "JavaScript studio"), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                    Text(words("Brouillons privés sur cet appareil", "Private drafts on this device"),
                                        fontSize = 13.sp, color = Luna.muted)
                                    Button(enabled = !busy, modifier = Modifier.padding(top = 12.dp), onClick = {
                                        val name = suggested("luna.js")
                                        editor.document = EditingScript(name, starter(name), null, false)
                                    }) {
                                        Icon(Icons.Rounded.Add, null, Modifier.size(19.dp))
                                        Text(words("Nouveau script", "New script"), Modifier.padding(start = 6.dp))
                                    }
                                }
                            }
                        }
                        for (draft in listOf(true, false)) {
                            val group = files.filter { it.draft == draft }
                            if (draft && group.isEmpty()) continue
                            item {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text((if (draft) words("Brouillons", "Drafts") else folder ?: words("Dossier", "Folder")) + "  ·  ${group.size}",
                                        Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!draft) TextButton(onClick = ::chooseFolder, enabled = !busy) {
                                        Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp))
                                        Text(if (folder == null) words("Choisir", "Choose") else words("Changer", "Change"),
                                            Modifier.padding(start = 6.dp))
                                    }
                                }
                            }
                            if (!draft && !loading && group.isEmpty()) item {
                                LunaEmpty(Icons.Rounded.DataObject, sky.accent,
                                    if (folder == null) words("Ajouter des scripts", "Add scripts") else words("Dossier vide", "Empty folder"),
                                    words("Choisis un dossier de fichiers .js. Tu pourras vérifier le code avant de l’autoriser.",
                                        "Choose a folder containing .js files. Review each script before allowing it."))
                            }
                            items(group, key = { "$draft/${it.path}" }) { file ->
                                ScriptCard(file, busy, { open(file) }, { review(file) }, { change(file, false) },
                                    { data -> removal = file to data })
                            }
                        }
                    }
                }
            }
            PullRefreshIndicator(loading, pull, Modifier.align(Alignment.TopCenter))
        }

        permissions?.let { file ->
            ScriptAccess(file, { permissions = null }, { permissions = null; open(file) },
                if (paused && !file.approved) null else { allow -> change(file, allow) })
        }
        removal?.let { (file, dataOnly) ->
            AlertDialog(onDismissRequest = { removal = null },
                title = { Text(if (dataOnly) words("Effacer les données ?", "Clear data?")
                    else if (file.draft) words("Supprimer le brouillon ?", "Delete draft?") else words("Supprimer le fichier ?", "Delete file?")) },
                text = { Text(file.path + "\n" + words("Cette action est irréversible.", "This cannot be undone.")) },
                confirmButton = { TextButton(onClick = {
                    removal = null
                    action(file, ScriptProblem.WRITE) {
                        withContext(Dispatchers.IO) { manager.remove(file, dataOnly) }
                        refresh++
                    }
                }) { Text(words("Confirmer", "Confirm"), color = Luna.rose) } },
                dismissButton = { TextButton(onClick = { removal = null }) { Text(words("Annuler", "Cancel")) } })
        }
        if (clearConsole) AlertDialog(onDismissRequest = { clearConsole = false },
            title = { Text(words("Vider la console ?", "Clear console?")) },
            confirmButton = { TextButton(onClick = { manager.console.clear(); clearConsole = false }) {
                Text(words("Vider", "Clear"))
            } },
            dismissButton = { TextButton(onClick = { clearConsole = false }) { Text(words("Annuler", "Cancel")) } })

        editor.document?.let { doc ->
            key(doc) { ScriptEditor(doc, { editor.document = null }, { refresh++ }, ::export) }
        }

        var scriptingWarning by remember {
            mutableStateOf(context.sharedPreferences.run {
                getBoolean("scripting_warning", true).also {
                    edit().putBoolean("scripting_warning", false).apply()
                }
            })
        }

        if (scriptingWarning) {
            var timeout by remember {
                mutableIntStateOf(10)
            }

            LaunchedEffect(Unit) {
                while (timeout > 0) {
                    delay(1000)
                    timeout--
                }
            }

            AlertDialog(onDismissRequest = {
                if (timeout == 0) {
                    scriptingWarning = false
                }
            }, title = {
                Text(text = context.translation["manager.dialogs.scripting_warning.title"])
            }, text = {
                Text(text = context.translation["manager.dialogs.scripting_warning.content"])
            }, confirmButton = {
                TextButton(
                    onClick = {
                        scriptingWarning = false
                    },
                    enabled = timeout == 0
                ) {
                    Text(text = "OK " + if (timeout > 0) "($timeout)" else "")
                }
            })
        }
    }

    @Composable
    private fun ScriptCard(
        file: ScriptFile, busy: Boolean, edit: () -> Unit, review: () -> Unit,
        revoke: () -> Unit, remove: (Boolean) -> Unit
    ) {
        var menu by remember(file) { mutableStateOf(false) }
        var settings by remember(file) { mutableStateOf(false) }
        val info = file.info
        val changed = file.decision != null && !file.approved
        val tint = when {
            file.issue != null -> Luna.rose
            changed -> Luna.gold
            file.draft -> Luna.lilac
            file.approved -> Luna.mint
            else -> Luna.sky
        }
        Surface(color = LocalSky.current.sky.surface, shape = Luna.shape) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LunaBadge(if (file.issue != null) Icons.Rounded.ReportProblem else if (file.draft) Icons.Rounded.EditNote
                        else Icons.Rounded.Code, tint)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(if (file.draft) file.path else info?.displayName ?: file.path,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(when {
                            file.issue != null -> explain(file.issue)
                            changed -> words("Version non autorisée", "Version not approved")
                            file.draft -> words("Syntaxe valide", "Valid syntax")
                            file.approved -> words("Autorisé", "Approved")
                            else -> words("Désactivé", "Disabled")
                        }, fontSize = 13.sp, lineHeight = 17.sp, color = tint)
                    }
                    Box {
                        IconButton({ menu = true }, enabled = !busy) {
                            Icon(Icons.Rounded.MoreVert, words("Actions du fichier", "File actions"))
                        }
                        DropdownMenu(menu, { menu = false }) {
                            if (file.approved) DropdownMenuItem(text = { Text(words("Réglages", "Settings")) },
                                onClick = { menu = false; settings = !settings })
                            if (file.decision != null) DropdownMenuItem(text = { Text(words("Révoquer l’accès", "Revoke access")) },
                                onClick = { menu = false; revoke() })
                            if (!file.draft && info != null && file.issue == null && file.decision == null) {
                                DropdownMenuItem(text = { Text(words("Effacer les données", "Clear data")) },
                                    onClick = { menu = false; remove(true) })
                            }
                            DropdownMenuItem(text = { Text(words("Supprimer", "Delete"), color = Luna.rose) },
                                enabled = file.digest != null, onClick = { menu = false; remove(false) })
                        }
                    }
                }
                if (!file.draft && info != null) {
                    Text("${info.author}   ·   v${info.version}", Modifier.padding(top = 8.dp), color = Luna.muted, fontSize = 13.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    listOfNotNull(info.description, info.note).forEach {
                        Text(it, fontSize = 13.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    info.notice.forEach { Text(noticeText(it), color = Luna.gold, fontSize = 13.sp) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = edit, enabled = !busy && file.digest != null) {
                        Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
                        Text(if (file.draft) words("Modifier", "Edit") else words("Ouvrir une copie", "Open copy"),
                            Modifier.padding(start = 6.dp))
                    }
                    if (file.draft) {
                        file.issue?.let { Text(location(it), color = Luna.rose, fontSize = 12.sp) }
                    } else if (file.issue == null) {
                        FilledTonalButton(onClick = review, enabled = !busy) {
                            Icon(Icons.Rounded.Shield, null, Modifier.size(16.dp))
                            Text(words("Accès", "Access"), Modifier.padding(start = 5.dp))
                        }
                    }
                }
                if (settings && file.approved && info != null) ScriptSettings(info)
            }
        }
    }

    @Composable
    private fun ErrorLog(events: List<ScriptEvent>, clear: () -> Unit, open: (ScriptEvent) -> Unit) {
        val clock = remember { SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 130.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(words("Erreurs de la session", "Session errors"), Modifier.weight(1f),
                        fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (events.isNotEmpty()) TextButton(onClick = clear) { Text(words("Vider", "Clear")) }
                }
            }
            if (events.isEmpty()) item {
                LunaEmpty(Icons.Rounded.Terminal, Luna.mint, words("Aucune erreur", "No errors"),
                    words("Les erreurs de vérification et de chargement apparaîtront ici.", "Check and load errors will appear here."))
            }
            items(events) { event ->
                Surface(shape = Luna.shape, color = LocalSky.current.sky.surface,
                    enabled = event.path.isNotBlank(), onClick = { open(event) }) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(19.dp), tint = Luna.rose)
                            Text(if (event.draft) words("Brouillon", "Draft") else "Luna Snap",
                                Modifier.weight(1f).padding(start = 8.dp), fontSize = 13.sp, color = Luna.rose)
                            Text(clock.format(Date(event.time)), color = Luna.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                        Text(explain(event.issue), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        if (event.path.isNotEmpty()) Text(event.path, fontFamily = FontFamily.Monospace, color = Luna.muted, fontSize = 14.sp)
                        if (event.issue.line > 0) Text(location(event.issue), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    @Composable
    private fun ScriptSettings(script: ModuleInfo) {
        val settingsInterface = remember {
            val module =
                context.scriptManager.runtime.getModuleByName(script.name) ?: return@remember null
            (module.getBinding(InterfaceManager::class))?.buildInterface(EnumScriptInterface.SETTINGS)
        }

        if (settingsInterface == null) {
            Text(
                text = words("Aucun réglage pour ce script", "No settings for this script"),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(8.dp)
            )
        } else {
            ScriptInterface(interfaceBuilder = settingsInterface)
        }
    }

    override val topBarActions: @Composable() (RowScope.() -> Unit) = {
        IconButton(onClick = { refresh++ }) {
            Icon(Icons.Rounded.Refresh, words("Actualiser", "Refresh"))
        }
        IconButton(onClick = {
            val folder = context.scriptManager.getScriptsFolder()
            if (folder == null) chooseFolder() else runCatching {
                context.androidContext.startActivity(Intent(Intent.ACTION_VIEW).apply {
                    data = folder.uri
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
            }.onFailure { context.shortToast(words("Dossier inaccessible", "Folder unavailable")) }
        }) { Icon(Icons.Rounded.FolderOpen, words("Ouvrir le dossier", "Open folder")) }
        IconButton(onClick = {
            context.androidContext.startActivity(Intent(Intent.ACTION_VIEW).apply {
                data = "https://github.com/Nagaraaa/Luna-Snap/blob/main/SECURITY.md".toUri()
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
        }) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.LibraryBooks,
                contentDescription = "Documentation"
            )
        }
    }
}
