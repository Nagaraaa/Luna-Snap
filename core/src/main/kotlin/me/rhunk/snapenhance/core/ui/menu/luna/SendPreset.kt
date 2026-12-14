package me.rhunk.snapenhance.core.ui.menu.luna

import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

internal data class SendPreset(val mode: String = "SNAP", val duration: Float = 10f) {
    fun encode() = "$mode|$duration"

    companion object {
        fun decode(raw: String?): SendPreset? {
            val parts = raw?.split('|') ?: return null
            if (parts.size != 2 || parts.first() !in setOf("SNAP", "SAVEABLE_SNAP", "ORIGINAL", "NOTE")) return null
            val slider = parts.last().toFloatOrNull()?.takeIf { it in -2f..11f } ?: return null
            return SendPreset(parts.first(), slider)
        }
    }
}

internal fun validId(value: String?): String? = value?.takeIf {
    it.length == 36 && it != "00000000-0000-0000-0000-000000000000" &&
        runCatching { UUID.fromString(it).toString().equals(it, ignoreCase = true) }.getOrDefault(false)
}?.lowercase()

// This object is transient. Only a scoped digest and the two menu choices are persisted.
internal class Audience(
    private val account: String?,
    conversations: List<String>,
    private val stories: Int = 0,
    private val phones: Int = 0
) {
    private val chats = conversations.toList()
    val count = chats.size + stories + phones
    val chat = validId(chats.singleOrNull())?.takeIf { stories == 0 && phones == 0 }
    val key = validId(account)?.let { owner ->
        chat?.let {
            val bytes = MessageDigest.getInstance("SHA-256").digest("luna:v1:$owner:$it".toByteArray())
            "preset." + bytes.joinToString("") { b -> (b.toInt() and 255).toString(16).padStart(2, '0') }
        }
    }

    fun matches(other: Audience?): Boolean = other != null && account == other.account &&
        chats == other.chats && stories == other.stories && phones == other.phones
}

internal class SendDecision(private val initial: Audience?) {
    private val closed = AtomicBoolean()
    fun cancel() { closed.set(true) }
    fun confirm(current: Audience?): Boolean = closed.compareAndSet(false, true) &&
        (initial?.matches(current) ?: (current == null))
}

enum class DockLink(val route: String) {
    GALLERY("gallery"), FEATURES("features"), PROFILES("profiles"), DIAGNOSTIC("diagnostic");

    companion object {
        fun acceptedRoute(raw: String?): String? = entries.firstOrNull { it.route == raw }?.route
    }
}

internal fun orderedLinks(pinned: String?) = DockLink.entries.sortedByDescending { it.route == pinned }

internal fun dockFraction(value: Float, fallback: Float) = if (value.isFinite()) value.coerceIn(0f, 1f) else fallback
