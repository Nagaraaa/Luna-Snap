package me.rhunk.snapenhance.core.action.impl

/** A change of membership or visibility invalidates a previous confirmation. */
internal data class SelectionReview(val ids: List<String>, val labels: List<String>) {
    companion object {
        fun create(selected: List<String>, visible: List<Pair<String, String>>): SelectionReview? {
            if (selected.isEmpty() || selected.any { it.isBlank() } || selected.distinct().size != selected.size) return null
            val index = visible.toMap()
            if (index.size != visible.size || !index.keys.containsAll(selected)) return null
            return SelectionReview(selected.toList(), selected.map { index.getValue(it) })
        }
    }
}
