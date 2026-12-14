package me.rhunk.snapenhance.common.config

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import me.rhunk.snapenhance.common.config.DataProcessors.Type

// An advisory version check may display a warning but must not disable the control.
fun ConfigParams.unavailableFor(version: Long?): Boolean =
    versionCheck?.let { it.isDisabled && (version == null || it.checkVersion(version) != null) } == true

private val protectedPrompts = setOf("remove_friend", "block_friend")

/** Import into the existing property objects so UI bindings remain valid. Returns adjusted field count. */
fun ConfigContainer.readSettings(json: JsonObject, version: Long?, importing: Boolean = false): Int {
    var adjusted = 0
    for ((key, property) in properties) {
        val raw = json[key.name] ?: continue
        val type = key.dataType.type
        if (key.params.unavailableFor(version)) {
            // All hard version gates in Luna are opt-in switches or single choices.
            if (!raw.isJsonNull && raw != JsonPrimitive(false)) adjusted++
            when (type) {
                Type.BOOLEAN -> property.setAny(false)
                Type.STRING_UNIQUE_SELECTION -> property.setAny(null)
                else -> Unit
            }
            continue
        }
        try {
            if (type == Type.CONTAINER) {
                val group = property.get() as ConfigContainer
                val values = raw.asJsonObject
                val nested = values.getAsJsonObject("properties")
                values["state"]?.let { state ->
                    if (!state.isJsonNull) require(state.isJsonPrimitive && state.asJsonPrimitive.isBoolean)
                    group.globalState = if (state.isJsonNull) null else state.asBoolean
                }
                if (nested != null) adjusted += group.readSettings(nested, version, importing)
                continue
            }
            val decoded = key.decode(raw, property.defaultValues.orEmpty())
            if (importing && key.name == "protect_friends" && decoded == false) {
                // A portable profile must not unlock local friend actions.
                adjusted++
                continue
            }
            if (importing && key.name == "disable_confirmation_dialogs" && decoded is List<*>) {
                val safe = decoded.filterIsInstance<String>().filterNot { it in protectedPrompts }.toMutableList()
                if (safe.size != decoded.size) adjusted++
                property.setAny(safe)
            } else {
                property.setAny(decoded)
            }
        } catch (_: RuntimeException) {
            // An invalid field leaves its previous value intact. Never log the supplied value.
            adjusted++
        }
    }
    return adjusted
}

private fun PropertyKey<*>.decode(raw: JsonElement, options: List<*>): Any? {
    if (raw.isJsonNull) {
        require(dataType.type == Type.STRING || dataType.type == Type.STRING_UNIQUE_SELECTION || dataType.type == Type.INT_COLOR)
        return null
    }
    val primitive = raw.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
    when (dataType.type) {
        Type.STRING -> require(primitive?.isString == true)
        Type.BOOLEAN -> require(primitive?.isBoolean == true)
        Type.INTEGER, Type.INT_COLOR -> require(primitive?.isNumber == true && raw.asString.toIntOrNull() != null)
        Type.FLOAT -> require(primitive?.isNumber == true && raw.asFloat.isFinite())
        Type.STRING_UNIQUE_SELECTION -> {
            require(primitive?.isString == true)
            if (raw.asString == "null") return null
            // The host process has no camera enumeration. Still validate the resolution format.
            if (options.isEmpty() && name in setOf("override_front_resolution", "override_back_resolution")) {
                require(raw.asString.matches(Regex("[1-9][0-9]{0,4}x[1-9][0-9]{0,4}")))
            } else require(raw.asString in options)
        }
        Type.STRING_MULTIPLE_SELECTION -> {
            val choices = raw.asJsonArray.map {
                require(it.isJsonPrimitive && it.asJsonPrimitive.isString)
                it.asString
            }
            // Older path presets include append_type even though it has no UI checkbox.
            require(choices.all { it in options || (name == "path_format" && it == "append_type") })
            return choices.distinct().toMutableList()
        }
        Type.MAP_COORDINATES -> {
            val point = raw.asJsonObject
            require(point["lat"].asJsonPrimitive.isNumber && point["lat"].asDouble in -90.0..90.0)
            require(point["lng"].asJsonPrimitive.isNumber && point["lng"].asDouble in -180.0..180.0)
        }
        Type.CONTAINER -> error("Expected a single setting")
    }
    val value = dataType.deserializeAny(raw)
    if (value != null && value != "") require(params.inputCheck?.invoke(value.toString()) != false)
    return value
}
