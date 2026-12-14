package me.rhunk.snapenhance.ui.manager.pages.features

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.flow.MutableStateFlow
import me.rhunk.snapenhance.common.config.*
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal data class FeatureChange(
    val path: String, val time: Long, val origin: ConfigOrigin,
    val before: String?, val after: String?
)

/** One bounded, private journal. It never contains an entire configuration or free-form input. */
internal class FeatureHistory(private val file: File) {
    companion object { const val LIMIT = 100 }
    private var previous: Map<String, JsonElement>? = null
    private var registry: ConfigContainer? = null
    private lateinit var index: FeatureIndex
    val revision = MutableStateFlow(0)
    val unavailable = MutableStateFlow(false)

    private fun snapshot(root: ConfigContainer, json: JsonObject): Map<String, JsonElement> {
        if (registry !== root) {
            index = FeatureIndex(root)
            registry = root
        }
        return buildMap {
            for (item in index.entries) {
                if (item.privateSetting) continue
                var group = json
                for (parent in item.parents) group = group.getAsJsonObject(parent.name).getAsJsonObject("properties")
                val value = group[item.key.name] ?: JsonNull.INSTANCE
                if (item.isGroup) {
                    if (item.switchState != null) {
                        val state = value.asJsonObject["state"]
                        put(item.path, JsonPrimitive(state != null && !state.isJsonNull && state.asBoolean))
                    }
                } else put(item.path, value)
            }
        }
    }

    private fun label(item: FeatureEntry, value: JsonElement): String? {
        if (value.isJsonNull) return null
        return when (item.key.dataType.type) {
            DataProcessors.Type.CONTAINER, DataProcessors.Type.BOOLEAN -> value.asBoolean.toString()
            DataProcessors.Type.INTEGER, DataProcessors.Type.FLOAT -> value.asNumber.toString()
            DataProcessors.Type.STRING_MULTIPLE_SELECTION -> value.asJsonArray.size().toString()
            DataProcessors.Type.STRING_UNIQUE_SELECTION ->
                value.asString.takeIf { it in item.property.value.defaultValues.orEmpty() }
            else -> null
        }
    }

    @Synchronized
    fun saved(root: ConfigContainer, json: JsonObject, origin: ConfigOrigin) {
        try {
            val current = snapshot(root, json)
            val old = previous
            previous = current
            if (origin == ConfigOrigin.LOAD || old == null) return
            val timestamp = System.currentTimeMillis()
            val changes = current.mapNotNull { (path, value) ->
                val prior = old[path] ?: return@mapNotNull null
                if (prior == value) return@mapNotNull null
                val item = index.byPath.getValue(path)
                FeatureChange(path, timestamp, origin, label(item, prior), label(item, value))
            }
            if (changes.isEmpty()) return
            persist((changes + list()).take(LIMIT))
            unavailable.value = false
            revision.value++
        } catch (_: Exception) {
            unavailable.value = true
        }
    }

    @Synchronized
    fun list(): List<FeatureChange> {
        if (!file.exists()) return emptyList()
        return JsonParser.parseString(file.readText()).asJsonArray.take(LIMIT).map {
            val entry = it.asJsonObject
            FeatureChange(entry["path"].asString, entry["time"].asLong,
                ConfigOrigin.valueOf(entry["origin"].asString), entry["before"]?.asString, entry["after"]?.asString)
        }
    }

    private fun persist(changes: List<FeatureChange>) {
        val array = JsonArray()
        changes.forEach { change ->
            array.add(JsonObject().apply {
                addProperty("path", change.path)
                addProperty("time", change.time)
                addProperty("origin", change.origin.name)
                change.before?.let { addProperty("before", it) }
                change.after?.let { addProperty("after", it) }
            })
        }
        val parent = requireNotNull(file.parentFile)
        check(parent.isDirectory || parent.mkdirs())
        val pending = File(parent, file.name + ".pending")
        FileOutputStream(pending).use {
            it.write(array.toString().toByteArray())
            it.fd.sync()
        }
        Files.move(pending.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
