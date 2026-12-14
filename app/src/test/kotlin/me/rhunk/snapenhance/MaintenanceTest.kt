package me.rhunk.snapenhance

import me.rhunk.snapenhance.common.config.ConfigArchive
import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.download.DownloadReservations
import me.rhunk.snapenhance.download.MediaCopy
import me.rhunk.snapenhance.maintenance.*
import me.rhunk.snapenhance.scripting.ScriptWatches
import me.rhunk.snapenhance.ui.manager.pages.features.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MaintenanceTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun simultaneousRequestsHaveOneOwnerAndCanRetry() {
        val gate = DownloadReservations()
        val start = CountDownLatch(1)
        val workers = Executors.newFixedThreadPool(8)
        try {
            val attempts = List(48) { workers.submit<Boolean> { start.await(); gate.reserve("a") } }
            start.countDown()
            assertEquals(1, attempts.count { it.get(3, TimeUnit.SECONDS) })
            assertTrue(gate.reserve("b"))
            gate.release("a")
            assertTrue(gate.reserve("a"))
        } finally { workers.shutdownNow() }
    }

    @Test fun aCollisionNeverChoosesAnOccupiedName() {
        assertEquals("moon.v1 (3).jpg", MediaCopy.availableName("moon.v1.jpg") {
            it in setOf("moon.v1.jpg", "moon.v1 (2).jpg")
        })
        assertEquals("x", MediaCopy.availableName("x") { false })
        assertThrows(IllegalStateException::class.java) { MediaCopy.availableName("full.png") { true } }
    }

    @Test fun compareDifferentProviderChunkSizesAndRejectTruncation() {
        val data = ByteArray(150000) { (it % 239).toByte() }
        val chunks = object : ByteArrayInputStream(data) {
            override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(19, len))
        }
        val copied = ByteArrayOutputStream()
        val hash = MediaCopy.digest(chunks, {}, copied)
        assertArrayEquals(data, copied.toByteArray())
        MediaCopy.verify(hash, data.inputStream()) {}
        assertThrows(IllegalStateException::class.java) {
            MediaCopy.verify(hash, data.copyOf(140000).inputStream()) {}
        }
    }

    @Test fun cancelledCopyStopsBeforePublishing() {
        var checks = 0
        val out = ByteArrayOutputStream()
        assertThrows(CancellationException::class.java) {
            MediaCopy.digest(ByteArray(200000).inputStream(), {
                if (++checks > 1) throw CancellationException()
            }, out)
        }
        assertEquals(65536, out.size())
    }

    @Test fun removedWatchCannotNotifyOnLatePollOrReactivation() {
        val watch = ScriptWatches<Any>()
        val first = Any()
        watch.put("a", first, 10)
        watch.put("a", first, 11)
        assertEquals(1, watch.snapshot().size)
        assertFalse(watch.changed("a", first, 10))
        assertTrue(watch.changed("a", first, 12))
        watch.remove("a")
        assertFalse(watch.changed("a", first, 14))
        watch.put("a", Any(), 12)
        assertFalse(watch.changed("a", first, 16))
    }

    @Test fun safeModeStaysOnUntilExplicitResume() {
        assertTrue(RecoveryPolicy.pause(false, true, false))
        assertTrue(RecoveryPolicy.pause(false, false, true))
        assertTrue(RecoveryPolicy.pause(true, false, false))
        assertFalse(RecoveryPolicy.pause(false, false, false))
    }

    @Test fun incidentHistoryIsBoundedAndDropsUnrecognizedText() {
        var all = RecoveryPolicy.parse("42|CRASH\ninvalid\n17|unexpected text")
        assertEquals(listOf(JournalEntry(42, Incident.CRASH)), all)
        repeat(75) { all = RecoveryPolicy.record(all, JournalEntry(it * 3000L, Incident.SAVE)) }
        assertEquals(32, all.size)
        assertSame(all, RecoveryPolicy.record(all, all.first()))
        assertEquals(74 * 3000L, all.first().time)
    }

    @Test fun archivesRotateOnlyDistinctSettingsAndRejectStaleRestores() {
        val archive = ConfigArchive(folder.root)
        fun save(number: Int) = archive.remember("""{"number":$number}""".toByteArray())
        save(1)
        val oldest = archive.list().single()
        save(1)
        assertEquals(listOf(oldest), archive.list())
        save(2)
        save(3)
        save(4)
        assertEquals(3, archive.list().size)
        assertEquals("""{"number":4}""", archive.bytes(archive.list().first()).decodeToString())
        assertThrows(IllegalStateException::class.java) { archive.bytes(oldest) }
    }

    @Test fun corruptedBackupDoesNotHideOlderFiles() {
        val archive = ConfigArchive(folder.root)
        archive.remember("""{"a":1}""".toByteArray())
        archive.remember("""{"a":2}""".toByteArray())
        folder.root.resolve("backup-2.json").writeText("{")
        assertEquals("""{"a":1}""", archive.bytes(archive.list().single()).decodeToString())
        archive.preserveDamaged("broken".toByteArray())
        assertEquals("broken", folder.root.listFiles()!!.single { it.extension == "bin" }.readText())
    }

    @Test fun importsRejectOversizedAndInvalidUtf8() {
        assertEquals("{}", ConfigArchive.readImport("{}".byteInputStream()))
        assertThrows(IllegalArgumentException::class.java) {
            ConfigArchive.readImport(ByteArray(ConfigArchive.LIMIT + 1).inputStream())
        }
        assertThrows(CharacterCodingException::class.java) {
            ConfigArchive.readImport(byteArrayOf(0x80.toByte()).inputStream())
        }
    }

    @Test fun restartNotesAreComputedFromActualSettings() {
        val entries = FeatureIndex(RootConfig()).entries
        assertTrue(entries.any { it.restartHint == RestartHint.NONE })
        assertTrue(entries.any { it.restartHint == RestartHint.RESTART })
        assertEquals(RestartHint.RESTART, entries.first { it.path == "scripting.module_folder" }.restartHint)
    }

    @Test fun storageIncludesNestedTemporaryFilesWithoutCountingThemTwice() {
        val root = folder.newFolder()
        root.resolve("image.png").writeBytes(ByteArray(200))
        val nested = root.resolve("files").apply { mkdirs() }
        nested.resolve("work.tmp").writeBytes(ByteArray(30))
        nested.resolve("work.pending").writeBytes(ByteArray(5))
        assertEquals(235L to 35L, StorageReport.measure(nested.resolve("..")))
    }
}
