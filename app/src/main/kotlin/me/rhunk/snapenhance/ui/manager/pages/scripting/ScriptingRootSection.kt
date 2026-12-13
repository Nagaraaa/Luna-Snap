package me.rhunk.snapenhance.ui.manager.pages.scripting

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.*
import me.rhunk.snapenhance.common.scripting.type.ModuleInfo
import me.rhunk.snapenhance.common.scripting.ui.EnumScriptInterface
import me.rhunk.snapenhance.common.scripting.ui.InterfaceManager
import me.rhunk.snapenhance.common.scripting.ui.ScriptInterface
import me.rhunk.snapenhance.common.ui.AsyncUpdateDispatcher
import me.rhunk.snapenhance.common.ui.rememberAsyncMutableState
import me.rhunk.snapenhance.common.ui.rememberAsyncUpdateDispatcher
import me.rhunk.snapenhance.ui.manager.Routes
import me.rhunk.snapenhance.ui.util.ActivityLauncherHelper
import me.rhunk.snapenhance.ui.util.Dialog
import me.rhunk.snapenhance.ui.util.chooseFolder
import me.rhunk.snapenhance.ui.util.pullrefresh.PullRefreshIndicator
import me.rhunk.snapenhance.ui.util.pullrefresh.pullRefresh
import me.rhunk.snapenhance.ui.util.pullrefresh.rememberPullRefreshState

class ScriptingRootSection : Routes.Route() {
    private lateinit var activityLauncherHelper: ActivityLauncherHelper
    private val reloadDispatcher = AsyncUpdateDispatcher(updateOnFirstComposition = false)

    override val init: () -> Unit = {
        activityLauncherHelper = ActivityLauncherHelper(context.activity!!)
    }

    @Composable
    private fun ModuleActions(
        script: ModuleInfo,
        dismiss: () -> Unit
    ) {
        Dialog(
            onDismissRequest = dismiss,
        ) {
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(2.dp),
            ) {
                val actions = remember {
                    mutableMapOf<Pair<String, ImageVector>, suspend () -> Unit>().apply {
                        put("Edit Module" to Icons.Rounded.Edit) {
                            runCatching {
                                val modulePath = context.scriptManager.getModulePath(script.name)!!
                                context.androidContext.startActivity(
                                    Intent(Intent.ACTION_VIEW).apply {
                                        data = context.scriptManager.getScriptsFolder()!!
                                            .findFile(modulePath)!!.uri
                                        flags =
                                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                    }
                                )
                                dismiss()
                            }.onFailure {
                                context.log.error("Failed to open module file", it)
                                context.shortToast("Failed to open module file. Check logs for more details")
                            }
                        }
                        put("Clear Module Data" to Icons.Rounded.Save) {
                            runCatching {
                                context.scriptManager.getModuleDataFolder(script.name)
                                    .deleteRecursively()
                                context.shortToast("Module data cleared!")
                                dismiss()
                            }.onFailure {
                                context.log.error("Failed to clear module data", it)
                                context.shortToast("Failed to clear module data. Check logs for more details")
                            }
                        }
                        put("Delete Module" to Icons.Rounded.DeleteOutline) {
                            context.scriptManager.apply {
                                runCatching {
                                    val modulePath = getModulePath(script.name)!!
                                    setApproval(modulePath, null)
                                    unloadScript(modulePath)
                                    getScriptsFolder()?.findFile(modulePath)?.delete()
                                    reloadDispatcher.dispatch()
                                    context.shortToast("Deleted script ${script.name}!")
                                    dismiss()
                                }.onFailure {
                                    context.log.error("Failed to delete module", it)
                                    context.shortToast("Failed to delete module. Check logs for more details")
                                }
                            }
                        }
                    }.toMap()
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        Text(
                            text = "Actions",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                    items(actions.size) { index ->
                        val action = actions.entries.elementAt(index)
                        ListItem(
                            modifier = Modifier
                                .clickable {
                                    context.coroutineScope.launch {
                                        action.value()
                                        dismiss()
                                    }
                                }
                                .fillMaxWidth(),
                            leadingContent = {
                                Icon(
                                    imageVector = action.key.second,
                                    contentDescription = action.key.first
                                )
                            },
                            headlineContent = {
                                Text(text = action.key.first)
                            },
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun ModuleItem(script: ModuleInfo) {
        val manager = context.scriptManager
        var enabled by remember(script) { mutableStateOf(false) }
        var pending by remember(script) { mutableStateOf<Pair<String, String>?>(null) }
        var busy by remember(script) { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(script) {
            enabled = withContext(Dispatchers.IO) {
                manager.getModulePath(script.name)?.let(manager::approved) == true
            }
        }

        fun update(path: String, hash: String?) {
            busy = true
            scope.launch {
                enabled = withContext(Dispatchers.IO) {
                    runCatching {
                        manager.setApproval(path, hash)
                        manager.unloadScript(path)
                        if (hash != null && script.executionSides?.contains("manager") != false) {
                            manager.loadScript(path)
                            manager.runtime.getModuleByName(script.name)?.callFunction("module.onSnapEnhanceLoad")
                        }
                        hash != null
                    }.getOrElse {
                        manager.setApproval(path, null)
                        context.shortToast("Activation refusée. Vérifie le fichier.")
                        false
                    }
                }
                busy = false
            }
        }

        pending?.let { (path, hash) ->
            AlertDialog(
                onDismissRequest = { pending = null },
                title = { Text("Autoriser ce script local ?") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(path + " · " + script.version, fontWeight = FontWeight.Bold)
                        Text("Ce code peut accéder à tes données et au réseau. Les permissions déclarées ne le limitent pas.")
                        Text("Accès déclarés · " + script.grantedPermissions.joinToString().ifBlank { "aucun" })
                        Text("SHA-256", modifier = Modifier.padding(top = 12.dp))
                        Text(hash, fontSize = 12.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { pending = null; update(path, hash) }) { Text("Autoriser") } },
                dismissButton = { TextButton(onClick = { pending = null }) { Text("Annuler") } }
            )
        }

        var openSettings by remember(script) { mutableStateOf(false) }
        var openActions by remember(script) { mutableStateOf(false) }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            elevation = CardDefaults.cardElevation()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (!enabled) return@clickable
                        openSettings = !openSettings
                    }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (enabled) {
                    Icon(
                        imageVector = if (openSettings) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(32.dp),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(text = script.displayName ?: script.name, fontSize = 20.sp)
                    if (!script.description.isNullOrEmpty()) {
                        Text(text = script.description.let { "$it" }, fontSize = 13.sp)
                    }
                    Text(text = script.author.let { "By: $it" }, fontSize = 13.sp)
                    Text(text = script.version.let { "Version: $it" }, fontSize = 13.sp)
                    if (!script.note.isNullOrEmpty()) {
                        Text(text = script.note.let { "Note: $it" }, fontSize = 13.sp)
                    }
                    if (script.notice.isNotEmpty()) {
                        for (notice in script.notice) {
                            when (notice) {
                                "unstable" -> Text(text = "\u26A0 Unstable", fontSize = 12.sp, color = Color(0xFFFFFB87))
                                "ban_risk" -> Text(text = "\u26A0 This script may cause bans", fontSize = 12.sp, color = Color(0xFFFF8585))
                                "internal_behavior" -> Text(text = "\u26A0 This script may break Snapchat's internal behavior", fontSize = 12.sp, color = Color(0xFFFFFB87))
                                else -> {
                                    context.log.error("notice: $notice is not supported")
                                }
                            }
                        }
                    }
                }
                IconButton(onClick = {
                    openActions = !openActions
                }) {
                    Icon(imageVector = Icons.Rounded.Build, contentDescription = "Actions")
                }
                Switch(
                    checked = enabled,
                    enabled = !busy,
                    onCheckedChange = { desired ->
                        openSettings = false
                        val path = manager.getModulePath(script.name) ?: return@Switch
                        if (!desired) update(path, null)
                        else scope.launch {
                            busy = true
                            val digest = withContext(Dispatchers.IO) { runCatching { manager.fingerprint(path) }.getOrNull() }
                            busy = false
                            if (digest != null) pending = path to digest
                            else context.shortToast("Script illisible")
                        }
                    }
                )
            }

            if (openSettings) {
                ScriptSettings(script)
            }
        }

        if (openActions) {
            ModuleActions(
                script = script,
            ) { openActions = false }
        }
    }

    override val floatingActionButton: @Composable () -> Unit = {
        Column {
            ExtendedFloatingActionButton(
                onClick = {
                    context.scriptManager.getScriptsFolder()?.let {
                        context.androidContext.startActivity(
                            Intent(Intent.ACTION_VIEW).apply {
                                data = it.uri
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                        )
                    }
                },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Folder"
                    )
                },
                text = {
                    Text(text = "Dossier de scripts")
                },
            )
        }
    }


    @Composable
    fun ScriptSettings(script: ModuleInfo) {
        val settingsInterface = remember {
            val module =
                context.scriptManager.runtime.getModuleByName(script.name) ?: return@remember null
            (module.getBinding(InterfaceManager::class))?.buildInterface(EnumScriptInterface.SETTINGS)
        }

        if (settingsInterface == null) {
            Text(
                text = "This module does not have any settings",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(8.dp)
            )
        } else {
            ScriptInterface(interfaceBuilder = settingsInterface)
        }
    }

    override val content: @Composable (NavBackStackEntry) -> Unit = {
        val scriptingFolder by rememberAsyncMutableState(
            defaultValue = null,
            updateDispatcher = reloadDispatcher
        ) {
            context.scriptManager.getScriptsFolder()
        }
        val scriptModules by rememberAsyncMutableState(
            defaultValue = emptyList(),
            updateDispatcher = reloadDispatcher
        ) {
            context.scriptManager.sync()
            context.scriptManager.getSyncedModules()
        }

        val coroutineScope = rememberCoroutineScope()

        var refreshing by remember {
            mutableStateOf(false)
        }

        LaunchedEffect(Unit) {
            refreshing = true
            withContext(Dispatchers.IO) {
                reloadDispatcher.dispatch()
                refreshing = false
            }
        }

        val pullRefreshState = rememberPullRefreshState(refreshing, onRefresh = {
            refreshing = true
            coroutineScope.launch(Dispatchers.IO) {
                reloadDispatcher.dispatch()
                refreshing = false
            }
        })

        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .pullRefresh(pullRefreshState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    if (scriptingFolder == null && !refreshing) {
                        Text(
                            text = "Choisis un dossier local. Aucun script ne sera exécuté sans ton accord.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = {
                            activityLauncherHelper.chooseFolder {
                                context.config.root.scripting.moduleFolder.set(it)
                                context.config.writeConfig()
                                coroutineScope.launch {
                                    reloadDispatcher.dispatch()
                                }
                            }
                        }) {
                            Text(text = "Choisir un dossier")
                        }
                    } else if (scriptModules.isEmpty()) {
                        Text(
                            text = "Aucun script local disponible",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                items(scriptModules.size, key = { scriptModules[it].name }) { index ->
                    ModuleItem(scriptModules[index])
                }
                item {
                    Spacer(modifier = Modifier.height(200.dp))
                }
            }

            PullRefreshIndicator(
                refreshing = refreshing,
                state = pullRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )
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

    override val topBarActions: @Composable() (RowScope.() -> Unit) = {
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
