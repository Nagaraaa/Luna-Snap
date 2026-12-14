package me.rhunk.snapenhance.gallery

import kotlin.math.min
import kotlin.math.roundToInt

internal data class Window(val left: Int, val top: Int, val width: Int, val height: Int)

internal data class Framing(val x: Float = .5f, val y: Float = .5f, val zoom: Float = 1f)

internal data class GalleryItem(
    val uri: String, val mime: String, val width: Int, val height: Int,
    val durationMs: Long = 0, val animated: Boolean = false,
    val vertical: Boolean = false, val framing: Framing = Framing()
) {
    init { require(width > 0 && height > 0) }
    val video get() = mime == "video/mp4"
    private val units get() = min(width / 9, height / 16)
    private val step get() = if (video) 2 else 1
    val canFrame get() = !animated && units >= step

    // Same integer rectangle for the preview, Android image decoder and video encoder.
    val window: Window get() {
        if (!vertical || !canFrame) return Window(0, 0, width, height)
        val k = ((units / framing.zoom.coerceIn(1f, 4f)).roundToInt() / step).coerceAtLeast(1) * step
        fun origin(focus: Float, full: Int, span: Int): Int {
            val value = (focus * full - span * .5f).roundToInt().coerceIn(0, full - span)
            return value / step * step
        }
        return Window(origin(framing.x, width, k * 9), origin(framing.y, height, k * 16), k * 9, k * 16)
    }
    val cropped get() = vertical && window.let { it.width != width || it.height != height }

    /** Pan and pivot are fractions of the visible frame. Clamp focus on each move to avoid edge drift. */
    fun move(dx: Float, dy: Float, scale: Float, pivotX: Float = .5f, pivotY: Float = .5f): GalleryItem {
        if (!vertical || !canFrame) return this
        val before = window
        val next = framing.copy(zoom = (framing.zoom * scale).coerceIn(1f, 4f))
        val after = copy(framing = next).window
        fun focus(origin: Int, old: Int, size: Int, full: Int, drag: Float, pivot: Float): Float {
            val start = origin + (old - size) * pivot - drag * old
            return (start.coerceIn(0f, (full - size).toFloat()) + size * .5f) / full
        }
        return copy(framing = next.copy(
            x = focus(before.left, before.width, after.width, width, dx, pivotX),
            y = focus(before.top, before.height, after.height, height, dy, pivotY)
        ))
    }
}

internal data class GallerySelection(val items: List<GalleryItem> = emptyList(), val index: Int = 0) {
    val current get() = items.getOrNull(index)

    fun add(incoming: List<GalleryItem>): GallerySelection {
        if (incoming.isEmpty()) return this
        val all = (items + incoming).distinctBy { it.uri }
        val selected = if (all.size > items.size) items.size else all.indexOfFirst { it.uri == incoming.first().uri }
        return GallerySelection(all, selected)
    }

    fun select(position: Int) = if (position in items.indices) copy(index = position) else this

    fun edit(item: GalleryItem): GallerySelection {
        if (current?.uri != item.uri) return this
        return copy(items = items.toMutableList().apply { set(index, item) })
    }

    fun remove(): GallerySelection {
        if (current == null) return this
        val rest = items.toMutableList().apply { removeAt(index) }
        return GallerySelection(rest, index.coerceAtMost(rest.lastIndex).coerceAtLeast(0))
    }
}

internal fun shareType(types: List<String>): String {
    require(types.isNotEmpty())
    return when {
        types.all { it == types.first() } -> types.first()
        types.all { it.startsWith("image/") } -> "image/*"
        else -> "*/*"
    }
}
