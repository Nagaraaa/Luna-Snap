package me.rhunk.snapenhance.common.config

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import me.rhunk.snapenhance.bridge.ConfigStateListener
import me.rhunk.snapenhance.bridge.storage.FileHandleManager
import me.rhunk.snapenhance.common.Constants
import me.rhunk.snapenhance.common.bridge.InternalFileHandleType
import me.rhunk.snapenhance.common.bridge.InternalFileWrapper
import me.rhunk.snapenhance.common.bridge.wrapper.LocaleWrapper
import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.common.logger.AbstractLogger
import me.rhunk.snapenhance.common.util.LazyBridgeValue
import kotlin.properties.Delegates

enum class ConfigOrigin { LOAD, EDIT, PROFILE, UNDO, IMPORT, RESET, RESTORE }

class ModConfig(
    private val context: Context,
    fileHandleManager: LazyBridgeValue<FileHandleManager>,
    private val profiles: ProfileStore? = null,
    private val onSaved: ((RootConfig, JsonObject, ConfigOrigin) -> Unit)? = null
) {
    @Volatile var needsRecovery = false
        private set
    @Volatile var backupFailed = false
        private set
    private var lastSaved: JsonObject? = null
    private val fileWrapper = InternalFileWrapper(fileHandleManager, InternalFileHandleType.CONFIG, "{}")
    var locale: String = LocaleWrapper.DEFAULT_LOCALE

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    var wasPresent by Delegates.notNull<Boolean>()

    /* Used to notify the bridge client about config changes */
    var configStateListener: ConfigStateListener? = null
    @Volatile lateinit var root: RootConfig
        private set

    val snapchatVersion by lazy {
        runCatching { context.packageManager.getPackageInfo(Constants.SNAPCHAT_PACKAGE_NAME, 0).longVersionCode }.getOrNull()
    }

    fun isInitialized() = ::root.isInitialized

    private fun createRootConfig() = RootConfig().apply { lateInit(context) }

    @Synchronized
    fun load() {
        needsRecovery = false
        wasPresent = fileWrapper.exists()
        root = createRootConfig().apply {
            if (!wasPresent) {
                writeConfigObject(this, origin = ConfigOrigin.LOAD)
                return@apply
            }
            runCatching {
                val source = fileWrapper.readBytes()
                loadConfig(this, source)
                rememberBackup(source)
            }.onFailure {
                needsRecovery = true
                AbstractLogger.directDebug("Unreadable settings. Automatic writes suspended.")
                val archive = profiles?.archive
                if (archive != null) {
                    for (backup in archive.list()) {
                        if (runCatching { loadConfig(this, archive.bytes(backup)) }.isSuccess) break
                    }
                }
            }
        }
        if (profiles != null) lastSaved = ProfileSettings.capture(root)
        if (onSaved != null) notifySaved(root, root.toJson(), ConfigOrigin.LOAD)
    }

    private fun loadConfig(config: RootConfig, bytes: ByteArray): Int {
        val json = requireNotNull(gson.fromJson(bytes.decodeToString(throwOnInvalidSequence = true), JsonObject::class.java))
        val requested = json["_locale"]?.asString ?: LocaleWrapper.DEFAULT_LOCALE
        val adjusted = config.readSettings(json, snapchatVersion)
        locale = requested
        return adjusted
    }

    private fun rememberBackup(bytes: ByteArray) {
        val store = profiles ?: return
        backupFailed = runCatching { store.archive.remember(bytes) }.isFailure
    }

    /** Retry only the private backup. Do not write to the live settings file. */
    @Synchronized
    fun retryBackup() {
        check(!needsRecovery && profiles != null && fileWrapper.exists())
        val bytes = fileWrapper.readBytes()
        requireNotNull(gson.fromJson(bytes.decodeToString(throwOnInvalidSequence = true), JsonObject::class.java))
        rememberBackup(bytes)
        check(!backupFailed)
    }

    /** The caller must confirm the snapshot. Never silently replace unreadable settings. */
    @Synchronized
    fun restore(backup: ConfigBackup?) {
        val store = checkNotNull(profiles)
        check(backup != null || needsRecovery)
        val oldLocale = locale
        val candidate = createRootConfig()
        try {
            if (backup != null) loadConfig(candidate, store.archive.bytes(backup))
            if (needsRecovery) store.archive.preserveDamaged(fileWrapper.readBytes())
            writeConfigObject(candidate, origin = ConfigOrigin.RESTORE)
        } catch (e: Exception) {
            locale = oldLocale
            throw e
        }
        root.readSettings(candidate.toJson(), snapchatVersion)
        needsRecovery = false
    }

    @Synchronized
    fun exportToString(
        exportSensitiveData: Boolean = true,
        config: RootConfig = root,
    ): String {
        return gson.toJson(config.toJson(exportSensitiveData).apply {
            addProperty("_locale", locale)
        })
    }

    @Synchronized
    fun reset() {
        val defaults = createRootConfig()
        writeConfigObject(defaults, origin = ConfigOrigin.RESET)
        root.readSettings(defaults.toJson(), snapchatVersion)
    }

    @Synchronized
    fun snapshot(): JsonObject = ProfileSettings.capture(root)

    // A settings screen can still be saving in the background when Profiles opens.
    @Synchronized
    fun checkpointIfChanged() {
        if (lastSaved != null && lastSaved != snapshot()) writeConfigObject(root)
    }

    @Synchronized
    fun preview(profile: SettingsProfile): ProfilePreview =
        ProfileSettings.prepare(root, createRootConfig(), profile, snapchatVersion)

    @Synchronized
    fun applyProfile(approved: ProfilePreview) {
        val store = checkNotNull(profiles)
        val target = approved.profile
        val stored = if (target.id == "undo") store.undo() else store.list().find { it.id == target.id }
        val candidate = createRootConfig()
        ProfileSettings.confirm(root, candidate, approved, stored, snapchatVersion)
        writeConfigObject(candidate, before = approved.original,
            origin = if (target.id == "undo") ConfigOrigin.UNDO else ConfigOrigin.PROFILE)
        root.readSettings(candidate.toJson(), snapchatVersion)
    }

    @Synchronized
    fun writeConfig(dispatchConfigListener: Boolean = true) {
        writeConfigObject(root, dispatchConfigListener)
    }

    // The local activity log is optional. Its failure must not invalidate a committed edit.
    private fun notifySaved(config: RootConfig, json: JsonObject, origin: ConfigOrigin) {
        try {
            onSaved?.invoke(config, json, origin)
        } catch (_: Exception) {
            AbstractLogger.directDebug("Settings history unavailable")
        }
    }

    private fun writeConfigObject(
        config: RootConfig,
        dispatchConfigListener: Boolean = true,
        before: JsonObject? = lastSaved,
        origin: ConfigOrigin = ConfigOrigin.EDIT
    ) {
        check(!needsRecovery || origin == ConfigOrigin.RESTORE) { "Settings require recovery" }
        var shouldRestart = false
        var shouldCleanCache = false
        var configChanged = false

        fun compareDiff(originalContainer: ConfigContainer, modifiedContainer: ConfigContainer) {
            val parentContainerFlags = modifiedContainer.parentContainerKey?.params?.flags ?: emptySet()

            parentContainerFlags.takeIf { originalContainer.hasGlobalState }?.apply {
                if (modifiedContainer.globalState != originalContainer.globalState) {
                    configChanged = true
                    if (contains(ConfigFlag.REQUIRE_RESTART)) shouldRestart = true
                    if (contains(ConfigFlag.REQUIRE_CLEAN_CACHE)) shouldCleanCache = true
                }
            }

            for (property in modifiedContainer.properties) {
                val modifiedValue = property.value.getNullable()
                val originalValue = originalContainer.properties.entries.firstOrNull {
                    it.key.name == property.key.name
                }?.value?.getNullable()

                if (originalValue is ConfigContainer && modifiedValue is ConfigContainer) {
                    compareDiff(originalValue, modifiedValue)
                    continue
                }

                if (modifiedValue != originalValue) {
                    val flags = property.key.params.flags + parentContainerFlags
                    configChanged = true
                    if (flags.contains(ConfigFlag.REQUIRE_RESTART)) shouldRestart = true
                    if (flags.contains(ConfigFlag.REQUIRE_CLEAN_CACHE)) shouldCleanCache = true
                }
            }
        }

        val oldConfig = runCatching { fileWrapper.readBytes().toString(Charsets.UTF_8) }.getOrNull()
        val json = config.toJson().apply { addProperty("_locale", locale) }
        val bytes = gson.toJson(json).toByteArray(Charsets.UTF_8)
        if (profiles != null) {
            if (origin == ConfigOrigin.EDIT && oldConfig == bytes.toString(Charsets.UTF_8)) return
            val next = ProfileSettings.capture(config)
            profiles.commit(InternalFileHandleType.CONFIG.resolve(context), bytes, before, next)
            lastSaved = next
            rememberBackup(bytes)
        } else {
            fileWrapper.writeBytes(bytes)
        }

        if (onSaved != null && origin != ConfigOrigin.LOAD) notifySaved(config, json, origin)

        configStateListener?.takeIf { dispatchConfigListener && it.asBinder().pingBinder() }?.also {
            runCatching {
                compareDiff(createRootConfig().apply {
                    readSettings(gson.fromJson(oldConfig ?: return@runCatching, JsonObject::class.java), snapchatVersion)
                }, config)

                if (configChanged) {
                    it.onConfigChanged()
                    if (shouldCleanCache) it.onCleanCacheRequired()
                    else if (shouldRestart) it.onRestartRequired()
                }
            }.onFailure {
                AbstractLogger.directError("Error while calling config state listener", it, "ConfigStateListener")
            }
        }
    }

    @Synchronized
    fun loadFromString(string: String): Int {
        val json = requireNotNull(gson.fromJson(string, JsonObject::class.java))
        val version = snapchatVersion
        val candidate = createRootConfig()
        candidate.readSettings(root.toJson(), version)
        var adjusted = candidate.readSettings(json, version, importing = true)
        val oldLocale = locale
        json["_locale"]?.let { requested ->
            if (requested.isJsonPrimitive && requested.asJsonPrimitive.isString &&
                requested.asString in LocaleWrapper.fetchAvailableLocales(context)
            ) locale = requested.asString else adjusted++
        }
        try {
            writeConfigObject(candidate, before = if (profiles == null) null else snapshot(), origin = ConfigOrigin.IMPORT)
        } catch (e: Exception) {
            locale = oldLocale
            throw e
        }
        root.readSettings(candidate.toJson(), version)
        return adjusted
    }
}
