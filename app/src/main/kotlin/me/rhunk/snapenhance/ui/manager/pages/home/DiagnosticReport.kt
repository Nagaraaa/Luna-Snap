package me.rhunk.snapenhance.ui.manager.pages.home

import me.rhunk.snapenhance.common.config.*
import java.text.Normalizer

internal enum class VersionStatus { BLOCKED, WARNING, UNKNOWN, IN_RANGE, NO_RULE }
internal enum class DiagnosticFilter { VERSION, UNSTABLE, ALL }

internal data class FeatureDiagnostic(
    val path: String,
    val name: String,
    val section: String,
    val status: VersionStatus,
    val rule: VersionCheck?,
    val notices: Set<FeatureNotice>,
    val unstableGroup: String?
) {
    val sortName = normalizeSearch(name)
    private val searchable = normalizeSearch("$name $section $path")
    fun matches(term: String) = searchable.contains(term)
}

private val accents = Regex("\\p{M}+")
private fun normalizeSearch(value: String) =
    Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD).replace(accents, "")

internal class DiagnosticReport private constructor(val entries: List<FeatureDiagnostic>) {
    private val withRules = entries.filter { it.rule != null }
    private val unstable = entries.filter { FeatureNotice.UNSTABLE in it.notices }
    val blocked = withRules.count { it.status == VersionStatus.BLOCKED }
    val warnings = withRules.count { it.status == VersionStatus.WARNING }

    fun select(filter: DiagnosticFilter, query: String = ""): List<FeatureDiagnostic> {
        val scope = when (filter) {
            DiagnosticFilter.VERSION -> withRules
            DiagnosticFilter.UNSTABLE -> unstable
            DiagnosticFilter.ALL -> entries
        }
        if (query.isBlank()) return scope
        val term = normalizeSearch(query)
        return if (term.isEmpty()) scope else scope.filter { it.matches(term) }
    }

    companion object {
        // A sample for offline comparison, never a fallback for failed detection.
        const val SAMPLE_CODE = 223722L
        const val SAMPLE_NAME = "13.51.0.56"

        fun parseCode(text: String): Long? = text.trim()
            .takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }
            ?.toLongOrNull()?.takeIf { it > 0 }

        private fun status(params: ConfigParams, code: Long?): VersionStatus {
            val rule = params.versionCheck ?: return VersionStatus.NO_RULE
            return when {
                code == null -> VersionStatus.UNKNOWN
                params.unavailableFor(code) -> VersionStatus.BLOCKED
                rule.checkVersion(code) != null -> VersionStatus.WARNING
                else -> VersionStatus.IN_RANGE
            }
        }

        /** Walk registered settings, never serialize or read leaf values. */
        fun scan(root: ConfigContainer, code: Long?, translate: (String) -> String?): DiagnosticReport {
            val rows = mutableListOf<FeatureDiagnostic>()
            val version = code?.takeIf { it > 0 }
            fun visit(container: ConfigContainer, prefix: String, parents: List<String>,
                      inherited: Set<FeatureNotice>, unstableParent: String?) {
                for ((key, property) in container.properties) {
                    val params = key.params
                    if (params.flags.any { it == ConfigFlag.HIDDEN || it == ConfigFlag.SENSITIVE || it == ConfigFlag.FOLDER }) continue
                    val path = if (prefix.isEmpty()) key.name else "$prefix.${key.name}"
                    val name = translate(key.propertyName())?.takeIf { it.isNotBlank() } ?: key.name.replace('_', ' ')
                    val notices = inherited + params.notices
                    val marked = FeatureNotice.UNSTABLE in params.notices
                    if (key.dataType.type == DataProcessors.Type.CONTAINER) {
                        visit(property.get() as ConfigContainer, path, parents + name, notices,
                            if (marked) name else unstableParent)
                    } else {
                        rows += FeatureDiagnostic(path, name, parents.joinToString(" › "), status(params, version),
                            params.versionCheck, notices, if (marked) null else unstableParent)
                    }
                }
            }
            visit(root, "", emptyList(), emptySet(), null)
            return DiagnosticReport(rows.sortedWith(compareBy({ it.status }, { it.sortName }, { it.path })))
        }
    }
}
