package me.rhunk.snapenhance.core.ui.menu.luna

// Preserve the original continuous slider, including its inclusive boundaries.
internal fun durationMillis(duration: Float): Int? = when {
    duration in -2f..-1f -> 100
    duration in -1f..0f -> 250
    duration in 0f..1f -> 500
    duration >= 11f -> null
    else -> ((duration * 1000).toInt() / 1000) * 1000
}

internal fun isSnap(mode: String) = mode == "SNAP" || mode == "SAVEABLE_SNAP"

internal fun selectedDuration(mode: String, duration: Float): Int? =
    if (mode == "SAVEABLE_SNAP") null else durationMillis(duration)

internal fun durationLabel(duration: Int?, unlimited: String): String = when {
    duration == null -> unlimited
    duration < 1000 -> "$duration ms"
    else -> "${duration / 1000} s"
}
