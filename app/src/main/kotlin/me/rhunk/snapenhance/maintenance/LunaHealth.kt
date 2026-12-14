package me.rhunk.snapenhance.maintenance

import me.rhunk.snapenhance.common.config.ConfigBackup
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Current local checks only. Historical errors never keep a resolved incident active. */
internal enum class LunaStatus { CHECKING, RESTORE, BACKUP_FAILED, NO_BACKUP, PAUSED, READY }

internal data class LunaHealth(
    val needsRecovery: Boolean,
    val paused: Boolean,
    val backupFailed: Boolean,
    val copies: List<ConfigBackup>?
) {
    val latest = copies?.maxByOrNull { it.timestamp }
    val status = when {
        needsRecovery -> LunaStatus.RESTORE
        copies == null -> LunaStatus.CHECKING
        backupFailed -> LunaStatus.BACKUP_FAILED
        latest == null -> LunaStatus.NO_BACKUP
        paused -> LunaStatus.PAUSED
        else -> LunaStatus.READY
    }
}

internal fun backupDate(
    epoch: Long, locale: Locale, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()
): String {
    val at = Instant.ofEpochMilli(epoch).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val fr = locale.language == "fr"
    val localTime = DateTimeFormatter.ofPattern(if (fr) "HH:mm" else "h:mm a", locale).format(at)
    val day = when (at.toLocalDate()) {
        today -> if (fr) "Aujourd’hui" else "Today"
        today.minusDays(1) -> if (fr) "Hier" else "Yesterday"
        else -> DateTimeFormatter.ofPattern(if (fr) "d MMM yyyy" else "MMM d, yyyy", locale).format(at)
    }
    return "$day · $localTime"
}
