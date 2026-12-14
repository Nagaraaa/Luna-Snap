package me.rhunk.snapenhance

import me.rhunk.snapenhance.common.config.ConfigBackup
import me.rhunk.snapenhance.maintenance.LunaHealth
import me.rhunk.snapenhance.maintenance.LunaStatus
import me.rhunk.snapenhance.maintenance.backupDate
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class LunaHealthTest {
    private val latest = ConfigBackup("ref-2", 240L, 100)
    private val older = ConfigBackup("ref-1", 200L, 120)
    private val normal = LunaHealth(false, false, false, listOf(older, latest))

    @Test fun loadingIsDifferentFromMissingBackup() {
        val checking = normal.copy(copies = null)
        assertEquals(LunaStatus.CHECKING, checking.status)
        assertNull(checking.latest)
        assertEquals(LunaStatus.NO_BACKUP, checking.copy(copies = emptyList()).status)
    }

    @Test fun recoveryAlwaysComesFirst() {
        val damaged = normal.copy(needsRecovery = true, backupFailed = true, paused = true)
        assertEquals(LunaStatus.RESTORE, damaged.status)
        assertEquals(latest, damaged.latest)
        assertEquals(LunaStatus.RESTORE, damaged.copy(copies = null).status)
        assertNull(damaged.copy(copies = emptyList()).latest)
    }

    @Test fun backupFailureKeepsThePreviousTimestamp() {
        val failed = normal.copy(backupFailed = true, paused = true)
        assertEquals(LunaStatus.BACKUP_FAILED, failed.status)
        assertEquals(latest.timestamp, failed.latest?.timestamp)
        assertEquals(LunaStatus.BACKUP_FAILED, failed.copy(copies = emptyList()).status)
    }

    @Test fun pauseAndResumeLeaveCopiesInPlace() {
        val paused = normal.copy(paused = true)
        assertEquals(LunaStatus.PAUSED, paused.status)
        assertEquals(LunaStatus.READY, paused.copy(paused = false).status)
        assertEquals(latest, paused.latest)
        assertEquals(latest, normal.copy(copies = normal.copies?.reversed()).latest)
    }

    @Test fun relativeDayFollowsTheLocalCalendar() {
        val now = Instant.parse("2026-12-13T23:05:00Z").toEpochMilli()
        val before = Instant.parse("2026-12-13T22:58:00Z").toEpochMilli()
        val zone = ZoneId.of("Europe/Brussels")
        assertEquals("Hier · 23:58", backupDate(before, Locale.FRANCE, now, zone))
        assertEquals("Aujourd’hui · 00:05", backupDate(now, Locale.FRANCE, now, zone))
        assertEquals("Today · 10:58 PM", backupDate(before, Locale.US, now, ZoneId.of("UTC")))
    }

    @Test fun olderBackupIncludesYearAndTime() {
        val time = Instant.parse("2025-12-31T12:09:00Z").toEpochMilli()
        assertEquals("Dec 31, 2025 · 12:09 PM", backupDate(time, Locale.US,
            Instant.parse("2026-01-03T11:00:00Z").toEpochMilli(), ZoneId.of("UTC")))
    }
}
