package me.rhunk.snapenhance

import me.rhunk.snapenhance.common.config.*
import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.ui.manager.pages.features.*
import me.rhunk.snapenhance.ui.manager.pages.home.DiagnosticFilter
import me.rhunk.snapenhance.ui.manager.pages.home.DiagnosticReport
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FeatureMenuTest {
    @get:Rule val sandbox = TemporaryFolder()
    private val config = RootConfig()
    private val index = FeatureIndex(config)
    private val file get() = File(sandbox.root, "history.json")
    private val journal by lazy { FeatureHistory(file) }

    private fun save(origin: ConfigOrigin = ConfigOrigin.EDIT) = journal.saved(config, config.toJson(), origin)

    @Test fun favoritesSurviveNewConfigObjectsAndRejectStaleOrSensitiveIds() {
        val camera = "camera.black_photos"
        val folder = "downloader.save_folder"
        val first = index.toggle(emptySet(), camera)
        assertEquals(first, index.toggle(first, folder))
        val next = FeatureIndex(RootConfig())
        assertEquals(first, next.validPins(first + folder + "obsolete"))
        assertTrue(next.toggle(first, camera).isEmpty())
        assertEquals(index.entries.size, index.byPath.size)
        assertTrue(index.entries.none { it.path.startsWith("friend_tracker.") })
    }

    @Test fun groupsWithIdenticalFieldNamesHaveIndependentPins() {
        class Section : ConfigContainer() { val enabled = boolean("enabled") }
        val both = object : ConfigContainer() {
            val first = container("first", Section())
            val second = container("second", Section())
        }
        val settings = FeatureIndex(both)
        val pins = settings.toggle(emptySet(), "second.enabled")
        assertEquals(setOf("second.enabled"), pins)
        assertNotSame(settings.byPath["first.enabled"], settings.byPath["second.enabled"])
    }

    @Test fun onOffFiltersTrackSwitchesButNotNumbersOrLockedOptions() {
        val option = index.byPath.getValue("camera.black_photos")
        assertTrue(option.matches(FeatureFilter.OFF, null))
        config.camera.blackPhotos.set(true)
        assertTrue(option.matches(FeatureFilter.ON, null))
        val reminders = index.byPath.getValue("streaks_reminder")
        assertTrue(reminders.matches(FeatureFilter.OFF, 223722))
        config.streaksReminder.globalState = true
        assertTrue(reminders.matches(FeatureFilter.ON, null))
        val number = index.byPath.getValue("streaks_reminder.interval")
        assertFalse(number.matches(FeatureFilter.ON, null))
        assertFalse(number.matches(FeatureFilter.OFF, null))
        assertEquals(4, index.entries.count { it.matches(FeatureFilter.LOCKED, 223722) })
        assertEquals(0, index.entries.count { it.matches(FeatureFilter.LOCKED, 157171) })
        val gated = index.byPath.getValue("camera.immersive_camera_preview")
        assertTrue(gated.matches(FeatureFilter.LOCKED, null))
        assertFalse(gated.matches(FeatureFilter.OFF, null))
        assertFalse(index.byPath.getValue("user_interface.hide_ui_components").matches(FeatureFilter.LOCKED, 223722))
    }

    @Test fun nestedInstabilityAndLocalizedSearchWorkTogether() {
        val search = FeatureSearch(index) {
            when {
                it.endsWith(".camera.name") -> "Caméra"
                it.endsWith(".immersive_camera_preview.name") -> "Aperçu immersif"
                else -> null
            }
        }
        val camera = index.byPath.getValue("camera.immersive_camera_preview")
        assertTrue(search.matches(camera, searchTerm(" APERCU ")))
        assertTrue(search.matches(camera, searchTerm(" CAMÉRA ")))
        assertTrue(camera.matches(FeatureFilter.UNSTABLE, null))
        assertTrue(index.byPath.getValue("downloader.ffmpeg_options.preset").matches(FeatureFilter.UNSTABLE, null))
    }

    @Test fun instabilityFilterMatchesTheDiagnosticReportWithoutCountingGroupsTwice() {
        val expected = DiagnosticReport.scan(config, 223722) { null }
            .select(DiagnosticFilter.UNSTABLE).map { it.path }.toSet()
        val actual = index.entries.filter { it.matches(FeatureFilter.UNSTABLE, 223722) }.map { it.path }.toSet()
        assertEquals(expected, actual)
    }

    @Test fun loadAndRepeatedWritesAreSilent() {
        save(ConfigOrigin.LOAD)
        save()
        assertFalse(file.exists())
        config.camera.blackPhotos.set(true)
        save()
        save()
        val entry = FeatureHistory(file).list().single()
        assertEquals("camera.black_photos", entry.path)
        assertEquals("false", entry.before)
        assertEquals("true", entry.after)
        save(ConfigOrigin.LOAD)
        save()
        assertEquals(listOf(entry), journal.list())
    }

    @Test fun profilesUndoImportsAndResetKeepTheirSourceAndOrder() {
        save(ConfigOrigin.LOAD)
        config.streaksReminder.interval.set(4)
        save(ConfigOrigin.PROFILE)
        config.streaksReminder.interval.set(1)
        save(ConfigOrigin.UNDO)
        config.userInterface.iconStyle.set("filled")
        save(ConfigOrigin.IMPORT)
        config.userInterface.iconStyle.set(null)
        save(ConfigOrigin.RESET)
        val entries = journal.list()
        assertEquals(listOf(ConfigOrigin.RESET, ConfigOrigin.IMPORT, ConfigOrigin.UNDO, ConfigOrigin.PROFILE),
            entries.map { it.origin })
        assertEquals("filled", entries.first().before)
        assertNull(entries.first().after)
        assertEquals("4", entries.last().after)
    }

    @Test fun changesToMutableListsAndGroupSwitchesAreCapturedOnce() {
        save(ConfigOrigin.LOAD)
        config.streaksReminder.globalState = false
        save()
        assertTrue(journal.list().isEmpty())
        config.streaksReminder.globalState = true
        config.camera.disableCameras.get().add("front")
        save()
        assertEquals(2, journal.list().size)
        assertEquals("1", journal.list().single { it.path == "camera.disable_cameras" }.after)
        assertFalse(file.readText().contains("front"))
    }

    @Test fun historyExcludesLocationsPathsAndFreeTextValues() {
        save(ConfigOrigin.LOAD)
        config.downloader.saveFolder.set("private://storage")
        config.scripting.moduleFolder.set("private://scripts")
        config.global.betterLocation.coordinates.set(23.9 to 4.7)
        config.userInterface.customFriendFeedLabel.set("private://text")
        save()
        assertEquals("user_interface.custom_friend_feed_label", journal.list().single().path)
        assertFalse(file.readText().contains("private://"))
        assertFalse(file.readText().contains("23.9"))
    }

    @Test fun journalIsBoundedAndKeepsNewestChanges() {
        save(ConfigOrigin.LOAD)
        for (i in 2..105) {
            config.streaksReminder.interval.set(i)
            save()
        }
        val changes = FeatureHistory(file).list()
        assertEquals(100, changes.size)
        assertEquals("105", changes.first().after)
        assertEquals("6", changes.last().after)
    }

    @Test fun damagedHistoryDoesNotPreventEditingOrOverwriteItsContents() {
        file.writeText("broken")
        save(ConfigOrigin.LOAD)
        config.camera.blackPhotos.set(true)
        save()
        assertTrue(journal.unavailable.value)
        assertEquals("broken", file.readText())
        assertTrue(config.camera.blackPhotos.get())
    }
}
