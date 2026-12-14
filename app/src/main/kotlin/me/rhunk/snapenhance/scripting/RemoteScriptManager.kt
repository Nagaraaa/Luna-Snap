package me.rhunk.snapenhance.scripting

import android.annotation.SuppressLint
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import me.rhunk.snapenhance.RemoteSideContext
import me.rhunk.snapenhance.maintenance.Incident
import me.rhunk.snapenhance.bridge.scripting.AutoReloadListener
import me.rhunk.snapenhance.bridge.scripting.IPCListener
import me.rhunk.snapenhance.bridge.scripting.IScripting
import me.rhunk.snapenhance.common.scripting.ScriptRuntime
import me.rhunk.snapenhance.common.scripting.bindings.BindingSide
import me.rhunk.snapenhance.common.scripting.impl.ConfigInterface
import me.rhunk.snapenhance.common.scripting.impl.ConfigTransactionType
import me.rhunk.snapenhance.common.scripting.type.ModuleInfo
import me.rhunk.snapenhance.common.scripting.type.readModuleInfo
import me.rhunk.snapenhance.common.util.ktx.toParcelFileDescriptor
import me.rhunk.snapenhance.scripting.impl.IPCListeners
import me.rhunk.snapenhance.scripting.impl.ManagerIPC
import me.rhunk.snapenhance.scripting.impl.ManagerScriptConfig
import java.io.File
import java.io.InputStream
import kotlin.system.exitProcess

internal class ScriptChangedException : IllegalStateException()

class RemoteScriptManager(
    val context: RemoteSideContext,
) : IScripting.Stub() {
    internal val console = ScriptConsole()
    internal val drafts = ScriptDrafts(context.androidContext.noBackupFilesDir.resolve("script-drafts"))

    val runtime = ScriptRuntime(context.androidContext, context.log).apply {
        scripting = this@RemoteScriptManager
        onModuleError = { name ->
            context.maintenance.report(Incident.SCRIPT)
            console.report(getModulePath(name) ?: name, false, ScriptIssue(ScriptProblem.RUNTIME))
        }
    }

    private val approvals = context.androidContext.getSharedPreferences("luna.script.trust", 0)

    private fun snapshot(path: String): ByteArray? {
        if (!path.endsWith(".js") || '/' in path || '\\' in path) return null
        return getScriptInputStream(path) { input -> input?.use(ScriptReview::snapshot) }
    }

    private fun fingerprint(path: String): String? {
        val bytes = snapshot(path) ?: return null
        val current = bytes.inputStream().bufferedReader().use { it.readModuleInfo() }
        if (cachedModuleInfo[path] != current) return null
        return ScriptReview.digest(bytes)
    }

    fun approved(path: String): Boolean = runCatching {
        val bytes = snapshot(path) ?: return false
        ScriptReview.accepts(bytes, approvals.getString(path, null))
    }.getOrDefault(false)

    private fun setApproval(path: String, expected: String?) {
        val edit = approvals.edit()
        if (expected == null) edit.remove(path)
        else {
            if (runCatching { fingerprint(path) }.getOrNull() != expected) throw ScriptChangedException()
            edit.putString(path, expected)
        }
        check(edit.commit()) { "Cannot save script decision" }
    }

    private var autoReloadListener: AutoReloadListener? = null
    private val autoReloadHandler = AutoReloadHandler(context.coroutineScope) { name ->
        val mode = context.config.root.scripting.autoReload.getNullable()
        if (mode != null && !paused && approved(name)) {
            runCatching {
                autoReloadListener?.restartApp()
                if (mode == "all") exitProcess(1)
            }.onFailure {
                context.log.warn("Failed to restart app")
                autoReloadListener = null
            }
        }
    }

    private val paused get() = context.maintenance.paused.value || context.config.needsRecovery

    @Synchronized internal fun setPaused(value: Boolean) {
        check(value || !context.config.needsRecovery)
        context.maintenance.pause(value)
        if (value) {
            autoReloadHandler.clear()
            runtime.loadedPaths().forEach { path ->
                runCatching { runtime.unload(path) }.onFailure { context.maintenance.report(Incident.SCRIPT) }
            }
        }
    }

    @Volatile private var cachedModuleInfo: Map<String, ModuleInfo> = emptyMap()
    private val ipcListeners = IPCListeners()

    @Synchronized
    internal fun sync(): List<ScriptFile> {
        val candidates = runCatching {
            getScriptsFolder()?.listFiles().orEmpty().mapNotNull { file ->
                val path = file.name ?: return@mapNotNull null
                if (!path.endsWith(".js") || '/' in path || '\\' in path) null else path to file
            }
        }.getOrElse {
            console.report("", false, ScriptIssue(ScriptProblem.READ))
            emptyList()
        }.distinctBy { it.first }.sortedBy { it.first }.map { (path, file) ->
            runCatching {
                val bytes = checkNotNull(context.androidContext.contentResolver.openInputStream(file.uri))
                    .use(ScriptReview::snapshot)
                ScriptInspector.inspect(path, bytes, syntax = false)
            }.getOrElse {
                ScriptFile(path, issue = ScriptIssue(if (it is IllegalArgumentException) ScriptProblem.LIMIT else ScriptProblem.READ))
            }.copy(decision = approvals.getString(path, null))
        }
        val library = ScriptInspector.unique(candidates)
        cachedModuleInfo = library.mapNotNull { item ->
            if (item.issue == null && item.info != null) item.path to item.info else null
        }.toMap()
        library.forEach { item -> item.issue?.let { console.report(item.path, false, it) } }
        return library
    }

    internal fun source(file: ScriptFile): String {
        val bytes = if (file.draft) drafts.read(file.path) else checkNotNull(snapshot(file.path))
        check(ScriptReview.accepts(bytes, file.digest))
        return bytes.decodeToString(throwOnInvalidSequence = true)
    }

    internal fun review(file: ScriptFile): ScriptFile {
        check(!file.draft && file.issue == null)
        val checked = ScriptInspector.inspect(file.path, checkNotNull(snapshot(file.path)))
        check(checked.digest == file.digest && checked.info == file.info)
        return checked.copy(decision = file.decision)
    }

    @Synchronized internal fun changeApproval(file: ScriptFile, allow: Boolean) {
        check(!file.draft)
        if (!allow) {
            setApproval(file.path, null)
            unloadScript(file.path)
            return
        }
        check(!paused && file.issue == null)
        val info = checkNotNull(file.info)
        setApproval(file.path, checkNotNull(file.digest))
        try {
            unloadScript(file.path)
            if (info.executionSides?.contains(BindingSide.MANAGER.key) != false) {
                loadScript(file.path)
                runtime.getModuleByName(info.name)?.callFunction("module.onSnapEnhanceLoad")
            }
        } catch (e: Throwable) {
            setApproval(file.path, null)
            unloadScript(file.path)
            throw e
        }
    }

    internal fun remove(file: ScriptFile, dataOnly: Boolean) {
        val digest = checkNotNull(file.digest)
        if (file.draft) {
            check(!dataOnly)
            drafts.remove(file.path, digest)
            return
        }
        val target = checkNotNull(getScriptsFolder()?.findFile(file.path))
        val bytes = context.androidContext.contentResolver.openInputStream(target.uri)?.use(ScriptReview::snapshot)
        check(bytes != null && ScriptReview.accepts(bytes, digest))
        if (dataOnly) {
            val info = checkNotNull(file.info)
            check(!file.approved && cachedModuleInfo[file.path] == info)
            check(getModuleDataFolder(info.name).deleteRecursively())
        } else {
            changeApproval(file, false)
            check(target.delete())
        }
    }

    fun init() {
        runtime.buildModuleObject = { module ->
            putConst("currentSide", this, BindingSide.MANAGER.key)
            module.registerBindings(
                ManagerIPC(ipcListeners),
                ManagerScriptConfig(this@RemoteScriptManager)
            )
        }

        if (paused) return
        sync()
        getEnabledScripts(listOf(BindingSide.MANAGER.key)).forEach { name ->
            runCatching {
                loadScript(name)
            }.onFailure {
                context.maintenance.report(Incident.SCRIPT)
                console.report(name, false, ScriptIssue(ScriptProblem.LOAD))
                context.log.error("Failed to load script $name", it)
            }
        }
    }

    fun getModulePath(name: String): String? {
        return cachedModuleInfo.entries.find { it.value.name == name }?.key
    }

    fun loadScript(path: String) {
        val content = checkNotNull(getScriptContent(path)) { "Script is not approved or changed" }
        runtime.load(path, content)
        if (context.config.root.scripting.autoReload.getNullable() != null) {
            autoReloadHandler.addFile(path, getScriptsFolder()?.findFile(path) ?: return)
        }
    }

    fun unloadScript(scriptPath: String) {
        autoReloadHandler.remove(scriptPath)
        runtime.unload(scriptPath)
    }

    @SuppressLint("Recycle")
    private fun <R> getScriptInputStream(name: String, callback: (InputStream?) -> R): R {
        val file = getScriptsFolder()?.findFile(name) ?: return callback(null)
        return context.androidContext.contentResolver.openInputStream(file.uri)?.let(callback) ?: callback(null)
    }

    fun getModuleDataFolder(moduleFileName: String): File {
        return context.androidContext.filesDir.resolve("modules").resolve(moduleFileName).also {
            if (!it.exists()) {
                it.mkdirs()
            }
        }
    }

    fun getScriptsFolder() = runCatching {
        DocumentFile.fromTreeUri(context.androidContext, Uri.parse(context.config.root.scripting.moduleFolder.get()))
    }.getOrNull()

    private fun getEnabledScripts(sides: List<String>): List<String> {
        if (paused) return emptyList()
        return cachedModuleInfo.entries.filter { (name, info) ->
            ScriptReview.executableFor(approved(name), info.executionSides, sides)
        }.map { it.key }
    }

    override fun getEnabledScripts(): List<String> = getEnabledScripts(listOf(BindingSide.CORE.key))

    override fun getScriptContent(moduleName: String): ParcelFileDescriptor? {
        // Only hand out the exact bytes that were checked. Never reopen the provider after validation.
        if (paused) return null
        val bytes = snapshot(moduleName) ?: return null
        if (paused || !ScriptReview.accepts(bytes, approvals.getString(moduleName, null))) return null
        return bytes.inputStream().toParcelFileDescriptor(context.coroutineScope)
    }

    override fun registerIPCListener(channel: String, eventName: String, listener: IPCListener) {
        ipcListeners.getOrPut(channel) { mutableMapOf() }.getOrPut(eventName) { mutableSetOf() }.add(listener)
    }

    override fun sendIPCMessage(channel: String, eventName: String, args: Array<out String>): Int {
        var dispatchCount = 0
        ipcListeners[channel]?.get(eventName)?.toList()?.forEach {
            runCatching {
                it.onMessage(args)
                dispatchCount++
            }.onFailure {
                context.log.error("Failed to send message for $eventName", it)
            }
        }
        return dispatchCount
    }

    override fun configTransaction(
        module: String?,
        action: String,
        key: String?,
        value: String?,
        save: Boolean
    ): String? {
        val scriptConfig = runtime.getModuleByName(module ?: return null)?.getBinding(ConfigInterface::class) ?: return null.also {
            context.log.warn("Failed to get config interface for $module")
        }
        val transactionType = ConfigTransactionType.fromKey(action)

        return runCatching {
            scriptConfig.run {
                if (transactionType == ConfigTransactionType.GET) {
                    return get(key ?: return@runCatching null, value)
                }
                when (transactionType) {
                    ConfigTransactionType.SET -> set(key ?: return@runCatching null, value, save)
                    ConfigTransactionType.SAVE -> save()
                    ConfigTransactionType.LOAD -> load()
                    ConfigTransactionType.DELETE -> deleteConfig()
                    else -> {}
                }
                null
            }
        }.onFailure {
            context.log.error("Failed to perform config transaction", it)
        }.getOrDefault("")
    }

    override fun registerAutoReloadListener(listener: AutoReloadListener?) {
        autoReloadListener = listener
    }
}
