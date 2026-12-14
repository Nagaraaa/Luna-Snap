package me.rhunk.snapenhance.ui.manager.pages.features

import me.rhunk.snapenhance.common.config.*
import java.text.Normalizer

internal enum class FeatureFilter { ALL, ON, OFF, LOCKED, UNSTABLE }

internal data class FeatureEntry(
    val path: String,
    val property: PropertyPair<*>,
    val parents: List<PropertyKey<*>>,
    val privateSetting: Boolean,
    val unstable: Boolean
) {
    val key get() = property.key
    val isGroup get() = key.dataType.type == DataProcessors.Type.CONTAINER
    val isRoot get() = parents.isEmpty()
    val canPin get() = !privateSetting
    val switchState: Boolean?
        get() = when (key.dataType.type) {
            DataProcessors.Type.BOOLEAN -> property.value.getNullable() as? Boolean
            DataProcessors.Type.CONTAINER -> (property.value.get() as ConfigContainer)
                .takeIf { it.hasGlobalState }?.let { it.globalState == true }
            else -> null
        }

    fun matches(filter: FeatureFilter, version: Long?): Boolean {
        if (filter == FeatureFilter.ALL) return true
        if (privateSetting) return false
        val locked = key.params.unavailableFor(version)
        return when (filter) {
            FeatureFilter.ON -> !locked && switchState == true
            FeatureFilter.OFF -> !locked && switchState == false
            FeatureFilter.LOCKED -> locked
            // The diagnostic report counts individual settings, not the groups they belong to.
            FeatureFilter.UNSTABLE -> unstable && !isGroup
            FeatureFilter.ALL -> true
        }
    }
}

/** Full paths distinguish identical field names in different groups, regardless of UI language. */
internal class FeatureIndex(root: ConfigContainer) {
    val entries = buildList {
        fun visit(group: ConfigContainer, prefix: String, parents: List<PropertyKey<*>>,
                  privateGroup: Boolean, unstableGroup: Boolean) {
            for ((key, value) in group.properties) {
                val flags = key.params.flags
                if (ConfigFlag.HIDDEN in flags) continue
                val path = if (prefix.isEmpty()) key.name else "$prefix.${key.name}"
                val restricted = privateGroup || flags.any {
                    it == ConfigFlag.SENSITIVE || it == ConfigFlag.FOLDER || it == ConfigFlag.USER_IMPORT
                } || key.dataType.type == DataProcessors.Type.MAP_COORDINATES || key.name == "better_location"
                val unstable = unstableGroup || FeatureNotice.UNSTABLE in key.params.notices
                val entry = FeatureEntry(path, PropertyPair(key, value), parents, restricted, unstable)
                add(entry)
                if (entry.isGroup) visit(value.get() as ConfigContainer, path, parents + key, restricted, unstable)
            }
        }
        visit(root, "", emptyList(), false, false)
    }
    val byPath = entries.associateBy { it.path }
    val byKey = entries.associateBy { it.key }
    val roots = entries.filter { it.isRoot }

    fun validPins(saved: Set<String>) = saved.filterTo(linkedSetOf()) { byPath[it]?.canPin == true }

    fun toggle(saved: Set<String>, path: String): Set<String> = when {
        path in saved -> saved - path
        byPath[path]?.canPin == true -> saved + path
        else -> saved
    }
}

private val accents = Regex("\\p{M}+")
internal fun searchTerm(text: String): String =
    Normalizer.normalize(text.lowercase().trim(), Normalizer.Form.NFD).replace(accents, "")

internal class FeatureSearch(index: FeatureIndex, translate: (String) -> String?) {
    private val keywords = index.entries.associate { item ->
        val text = listOfNotNull(item.path, translate(item.key.propertyName()),
            translate(item.key.propertyDescription())) + item.parents.mapNotNull { translate(it.propertyName()) }
        item.path to searchTerm(text.joinToString(" "))
    }
    fun matches(item: FeatureEntry, normalized: String) =
        normalized.isEmpty() || keywords.getValue(item.path).contains(normalized)
}

internal enum class RestartHint { NONE, RESTART, CACHE }

internal val FeatureEntry.restartHint: RestartHint
    get() {
        val flags = key.params.flags + parents.lastOrNull()?.params?.flags.orEmpty()
        return when {
            ConfigFlag.REQUIRE_CLEAN_CACHE in flags -> RestartHint.CACHE
            ConfigFlag.REQUIRE_RESTART in flags -> RestartHint.RESTART
            else -> RestartHint.NONE
        }
    }
