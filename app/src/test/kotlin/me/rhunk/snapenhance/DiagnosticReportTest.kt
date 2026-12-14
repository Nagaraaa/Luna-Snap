package me.rhunk.snapenhance

import me.rhunk.snapenhance.common.config.*
import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.ui.manager.pages.home.DiagnosticFilter
import me.rhunk.snapenhance.ui.manager.pages.home.DiagnosticReport
import me.rhunk.snapenhance.ui.manager.pages.home.VersionStatus
import org.junit.Assert.*
import org.junit.Test

class DiagnosticReportTest {
    private val config = RootConfig()
    private fun report(code: Long?) = DiagnosticReport.scan(config, code) { null }
    private fun checked(code: Long?) = report(code).select(DiagnosticFilter.VERSION)

    @Test fun referenceBuildMatchesTheExistingControls() {
        val result = report(223722L)
        assertEquals(4, result.blocked)
        assertEquals(1, result.warnings)
        assertEquals(setOf("camera.immersive_camera_preview", "scripting.integrated_ui",
            "scripting.old_tool_box_add_view", "user_interface.custom_theme"),
            result.entries.filter { it.status == VersionStatus.BLOCKED }.map { it.path }.toSet())
        assertEquals("user_interface.hide_ui_components",
            result.entries.single { it.status == VersionStatus.WARNING }.path)
    }

    @Test fun unknownBuildIsNeverReportedAsCompatibleOrAsAConfirmedBlock() {
        for (code in listOf(null, 0L, -1L)) {
            val unknown = checked(code)
            assertEquals(5, unknown.size)
            assertTrue(unknown.all { it.status == VersionStatus.UNKNOWN })
            assertEquals(4, unknown.count { it.rule?.isDisabled == true })
        }
    }

    @Test fun upperThresholdIsExclusiveJustLikeSettingsAndImports() {
        assertTrue(checked(157171L).all { it.status == VersionStatus.IN_RANGE })
        assertEquals(4, report(157172L).blocked)
        assertEquals(1, report(157172L).warnings)
        for (code in listOf(157171L, 157172L, 157173L, 223722L)) {
            for (row in checked(code)) {
                val parts = row.path.split('.')
                val parent = parts.dropLast(1).fold<String, ConfigContainer>(config) { group, key ->
                    group.getPropertyPair(key).value.get() as ConfigContainer
                }
                val params = parent.getPropertyPair(parts.last()).key.params
                assertEquals(params.unavailableFor(code), row.status == VersionStatus.BLOCKED)
            }
        }
    }

    @Test fun lowerThresholdIsAlsoExclusive() {
        val sample = object : ConfigContainer() {
            val flag = boolean("test") { versionCheck = VersionCheck(minVersion = "1" to 10L, isDisabled = true) }
        }
        fun status(code: Long) = DiagnosticReport.scan(sample, code) { null }.entries.single().status
        assertEquals(VersionStatus.BLOCKED, status(10))
        assertEquals(VersionStatus.IN_RANGE, status(11))
    }

    @Test fun noRuleDoesNotMeanSupported() {
        val result = report(223722L)
        assertEquals(VersionStatus.NO_RULE, result.entries.single { it.path == "camera.black_photos" }.status)
        assertTrue(result.entries.size > result.select(DiagnosticFilter.VERSION).size)
        assertEquals(result.entries.size, result.entries.distinctBy { it.path }.size)
    }

    @Test fun unstableGroupIsInheritedAndDoesNotMaskVersionGate() {
        val list = report(223722L).select(DiagnosticFilter.UNSTABLE)
        assertEquals("ffmpeg options", list.single { it.path == "downloader.ffmpeg_options.preset" }.unstableGroup)
        val camera = list.single { it.path == "camera.immersive_camera_preview" }
        assertEquals(VersionStatus.BLOCKED, camera.status)
        assertNull(camera.unstableGroup)
        assertTrue(list.none { it.path == "camera.black_photos" })
    }

    @Test fun searchesLocalizedLabelsAndCategoriesIgnoringAccents() {
        val result = DiagnosticReport.scan(config, 223722L) {
            when {
                it.endsWith(".camera.name") -> "Caméra"
                it.endsWith(".immersive_camera_preview.name") -> "Aperçu immersif"
                else -> null
            }
        }
        val camera = result.select(DiagnosticFilter.VERSION, "   CAMERA  ").single()
        assertEquals("Caméra", camera.section)
        assertEquals(camera, result.select(DiagnosticFilter.VERSION, "apercu").single())
        assertTrue(result.select(DiagnosticFilter.VERSION, "black_photos").isEmpty())
    }

    @Test fun noPrivateDataOrSuppressedGroupsAreCollected() {
        config.downloader.saveFolder.set("private://storage")
        config.userInterface.customFriendFeedLabel.set("private://text")
        val rows = report(223722L).entries
        assertFalse(rows.toString().contains("private://"))
        assertTrue(rows.none { it.path == "downloader.save_folder" || it.path == "scripting.module_folder" ||
            it.path.startsWith("friend_tracker.") || it.path.startsWith("experimental.spoof.") })
    }

    @Test fun simulationNeverChangesPreferencesOrAppliesSafetyGates() {
        config.camera.immersiveCameraPreview.set(true)
        val before = config.toJson()
        for (code in listOf(null, 223722L, 157171L, Long.MAX_VALUE)) report(code)
        assertEquals(before, config.toJson())
    }

    @Test fun numericInputRequiresAPositiveVersionCode() {
        listOf("", " ", "-4", "0", "13.51.0.56", "+1", "1e2", "9223372036854775808").forEach {
            assertNull(DiagnosticReport.parseCode(it))
        }
        assertEquals(223722L, DiagnosticReport.parseCode(" 223722 "))
        assertEquals(Long.MAX_VALUE, DiagnosticReport.parseCode(Long.MAX_VALUE.toString()))
    }
}
