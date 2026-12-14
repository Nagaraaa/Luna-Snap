package me.rhunk.snapenhance.common.config

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.util.UUID

data class SettingsProfile(
    val id: String,
    val name: String,
    val time: Long,
    val values: JsonObject
)

data class SettingChange(val key: PropertyKey<*>, val before: JsonElement, val after: JsonElement)
data class ProfilePreview(
    val profile: SettingsProfile,
    val original: JsonObject,
    val changes: List<SettingChange>,
    val adjusted: Int
)

/**
 * Store only preferences controlled on this screen. New settings are opt-in.
 * Field paths, never translated labels, are stable across app languages.
 */
object ProfileSettings {
    private val fields = mapOf(
        "camera" to setOf("disable_cameras", "immersive_camera_preview", "black_photos",
            "front_custom_frame_rate", "back_custom_frame_rate", "hevc_recording",
            "force_camera_source_encoding", "override_front_resolution", "override_back_resolution", "custom_resolution"),
        "streaks_reminder" to setOf("interval", "remaining_hours", "group_notifications"),
        "user_interface" to setOf("auto_close_friend_feed_menu", "custom_theme", "icon_style", "snap_preview",
            "prevent_message_list_auto_scroll", "streak_expiration_info", "hide_quick_add_suggestions",
            "hide_story_suggestions", "hide_ui_components", "opera_media_quick_info", "old_bitmoji_selfie",
            "disable_spotlight", "vertical_story_viewer"),
        "user_interface.bootstrap_override" to setOf("app_appearance", "home_tab", "simple_snapchat"),
        "global" to setOf("default_video_playback_rate", "video_playback_rate_slider", "default_volume_controls"),
        "messaging" to setOf("loop_media_playback", "notification_blacklist"),
        "downloader" to setOf("allow_duplicate", "merge_overlays", "force_image_format", "force_voice_note_format"),
        "downloader.logging_options" to setOf("logging", "disappearing_rate"),
        "downloader.ffmpeg_options" to setOf("threads", "preset", "constant_rate_factor", "video_bitrate", "audio_bitrate")
    )

    private fun keys(config: ConfigContainer): Map<String, PropertyKey<*>> = buildMap {
        fun visit(group: ConfigContainer, prefix: String) {
            for ((key, property) in group.properties) {
                if (ConfigFlag.SENSITIVE in key.params.flags || ConfigFlag.FOLDER in key.params.flags ||
                    FeatureNotice.REQUIRE_NATIVE_HOOKS in key.params.notices || FeatureNotice.BAN_RISK in key.params.notices
                ) continue
                val path = if (prefix.isEmpty()) key.name else "$prefix.${key.name}"
                val child = property.getNullable() as? ConfigContainer
                if (child != null) {
                    if (path == "streaks_reminder") put(path, key)
                    visit(child, path)
                } else if (fields[prefix]?.contains(key.name) == true) {
                    put(path, key)
                }
            }
        }
        visit(config, "")
    }

    private fun group(config: ConfigContainer, path: String): ConfigContainer {
        val parent = path.substringBeforeLast('.', "")
        if (parent.isEmpty()) return config
        return parent.split('.').fold(config) { current, name ->
            current.getPropertyPair(name).value.get() as ConfigContainer
        }
    }

    fun capture(config: ConfigContainer): JsonObject = JsonObject().apply {
        for ((path, key) in keys(config)) {
            val value = group(config, path).getPropertyPair(key.name).value.getNullable()
            when (value) {
                is ConfigContainer -> addProperty(path, value.globalState == true)
                // Use the decimal written to JSON so reloaded playback rates compare exactly.
                is Float -> addProperty(path, value.toString().toDouble())
                else -> add(path, value?.let { key.dataType.serializeAny(it, false) })
            }
        }
    }

    /** Apply through Luna's typed importer. Unknown fields never reach the live configuration. */
    fun prepare(current: ConfigContainer, candidate: ConfigContainer, target: SettingsProfile, version: Long?): ProfilePreview {
        val original = capture(current)
        val allowed = keys(candidate)
        val source = current.toJson()
        candidate.readSettings(source, version)
        // Do not silently normalize unrelated preferences during a profile change.
        check(source == candidate.toJson())
        var adjusted = 0
        for ((path, value) in target.values.entrySet()) {
            val key = allowed[path]
            if (key == null) {
                adjusted++
                continue
            }
            if (value == original[path]) continue
            val parent = group(candidate, path)
            val item = JsonObject()
            if (key.dataType.type == DataProcessors.Type.CONTAINER) {
                item.add(key.name, JsonObject().apply { add("state", value) })
            } else item.add(key.name, value)
            adjusted += parent.readSettings(item, version, importing = true)
        }
        val result = capture(candidate)
        val changes = allowed.mapNotNull { (path, key) ->
            val before = original[path] ?: return@mapNotNull null
            val after = result[path] ?: return@mapNotNull null
            if (before == after) null else SettingChange(key, before, after)
        }
        return ProfilePreview(target, original, changes, adjusted)
    }

    /** Rebuild the proposed configuration at confirmation time, preserving unrelated edits. */
    fun confirm(current: ConfigContainer, candidate: ConfigContainer, approved: ProfilePreview,
                stored: SettingsProfile?, version: Long?) {
        check(stored == approved.profile && approved.changes.isNotEmpty())
        val actual = prepare(current, candidate, approved.profile, version)
        check(actual.original == approved.original && actual.adjusted == approved.adjusted)
        check(actual.changes.map { it.key.propertyName() to it.after } ==
            approved.changes.map { it.key.propertyName() to it.after })
    }
}

/** App-private files only. No profile name is ever used as a path. */
class ProfileStore(private val directory: File) {
    val archive = ConfigArchive(directory.resolve("recovery"))
    private val named = File(directory, "profiles-v1.json")
    private val previous = File(directory, "undo-v1.json")

    private fun decode(json: JsonObject): SettingsProfile = SettingsProfile(
        json["id"].asString, json["name"].asString, json["time"].asLong, json.getAsJsonObject("values")
    )

    private fun encode(profile: SettingsProfile) = JsonObject().apply {
        addProperty("id", profile.id)
        addProperty("name", profile.name)
        addProperty("time", profile.time)
        add("values", profile.values)
    }

    @Synchronized fun list(): List<SettingsProfile> {
        if (!named.exists()) return emptyList()
        return JsonParser.parseString(named.readText()).asJsonArray.map { decode(it.asJsonObject) }
    }

    @Synchronized fun undo(): SettingsProfile? {
        if (!previous.exists()) return null
        val slot = JsonParser.parseString(previous.readText())
        return if (slot.isJsonNull) null else decode(slot.asJsonObject)
    }

    @Synchronized fun save(name: String, values: JsonObject, replacing: SettingsProfile? = null): SettingsProfile {
        val clean = name.trim()
        require(clean.length in 1..40 && clean.none { it.isISOControl() })
        val all = list()
        require(all.none { it.id != replacing?.id && it.name.equals(clean, ignoreCase = true) })
        if (replacing != null) check(replacing in all)
        val item = SettingsProfile(replacing?.id ?: UUID.randomUUID().toString(), clean,
            System.currentTimeMillis(), values.deepCopy())
        saveList(listOf(item) + all.filterNot { it.id == item.id })
        return item
    }

    @Synchronized fun remove(profile: SettingsProfile) {
        val all = list()
        check(profile in all)
        saveList(all - profile)
    }

    private fun saveList(profiles: List<SettingsProfile>) {
        val array = com.google.gson.JsonArray()
        profiles.forEach { array.add(encode(it)) }
        atomicWrite(named, array.toString().toByteArray())
    }

    /** A failed write must leave the live configuration and the prior undo slot intact. */
    @Synchronized fun commit(
        config: File,
        bytes: ByteArray,
        before: JsonObject?,
        after: JsonObject
    ) {
        if (before == null || before == after) {
            atomicWrite(config, bytes)
            return
        }
        val oldSlot = if (previous.exists()) previous.readBytes() else "null".toByteArray()
        val slot = SettingsProfile("undo", "", System.currentTimeMillis(), before)
        atomicWrite(previous, encode(slot).toString().toByteArray())
        try {
            atomicWrite(config, bytes)
        } catch (failure: Exception) {
            runCatching { atomicWrite(previous, oldSlot) }.onFailure { failure.addSuppressed(it) }
            throw failure
        }
    }
}
