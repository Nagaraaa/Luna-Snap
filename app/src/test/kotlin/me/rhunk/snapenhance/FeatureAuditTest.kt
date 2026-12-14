package me.rhunk.snapenhance

import me.rhunk.snapenhance.common.config.*
import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.ui.manager.pages.home.*
import org.junit.Assert.*
import org.junit.Test

class FeatureAuditTest {
    private val root = RootConfig()
    private val messages = root.messaging
    private val notifications = messages.betterNotifications
    private fun inspect() = FeatureAudit.inspect(root, loadingDisabled = false)

    @Test fun defaultsAreQuietAndLeaveTheGalleryOff() {
        assertEquals(FeatureAudit(GalleryMode.OFF, emptyList()), inspect())
        messages.galleryMediaSendOverride.set(null)
        assertEquals(GalleryMode.OFF, inspect().gallery)
    }

    @Test fun everyRegisteredGalleryModeHasAnExplicitState() {
        val modes = mapOf("always_ask" to GalleryMode.ASK, "SNAP" to GalleryMode.SNAP,
            "SAVEABLE_SNAP" to GalleryMode.SAVEABLE, "NOTE" to GalleryMode.AUDIO)
        assertEquals(modes.keys, messages.galleryMediaSendOverride.defaultValues!!.toSet())
        modes.forEach { (key, mode) ->
            messages.galleryMediaSendOverride.set(key)
            assertEquals(mode, inspect().gallery)
            assertEquals(key, messages.galleryMediaSendOverride.getNullable())
        }
    }

    @Test fun menuAndAutomaticPresetsHaveDifferentLimitations() {
        val setting = messages.galleryMediaSendOverride
        setting.set("always_ask")
        assertTrue(inspect().findings.isEmpty())
        setting.set("SNAP")
        assertEquals(listOf(Finding.AUTOMATIC_DURATION), inspect().findings)
        setting.set("SAVEABLE_SNAP")
        assertEquals(listOf(Finding.SAVE_UNAVAILABLE), inspect().findings)
        setting.set("NOTE")
        assertTrue(inspect().findings.isEmpty())
    }

    @Test fun invalidModeIsNeitherOffNorAutomatic() {
        messages.galleryMediaSendOverride.set("unsupported")
        assertEquals(FeatureAudit(GalleryMode.UNKNOWN, listOf(Finding.UNKNOWN_MODE)), inspect())
    }

    @Test fun pickerDoesNotEnableTheSendMenuItself() {
        root.experimental.mediaFilePicker.set(true)
        assertEquals(listOf(Finding.VIDEO_MENU_OFF), inspect().findings)
        messages.galleryMediaSendOverride.set("always_ask")
        assertTrue(inspect().findings.isEmpty())
        assertEquals(listOf(Finding.LOADING_DISABLED), FeatureAudit.inspect(root, true).findings)
    }

    @Test fun cameraConflictRequiresBothLenses() {
        root.camera.disableCameras.set(mutableListOf("back"))
        assertTrue(inspect().findings.isEmpty())
        root.camera.disableCameras.set(mutableListOf("back", "front"))
        assertEquals(listOf(Finding.CAMERAS_OFF), inspect().findings)
        assertEquals(listOf("back", "front"), root.camera.disableCameras.get())
    }

    @Test fun deferredCameraPropertiesAreOptional() {
        root.camera.customResolution.set("720x480")
        assertTrue(inspect().findings.isEmpty())
        for (lens in listOf("front", "back")) {
            val value = PropertyValue("null")
            val key = PropertyKey<String?>({ null }, "override_${lens}_resolution", DataProcessors.STRING_UNIQUE_SELECTION)
            root.camera.properties[key] = value
            assertTrue(inspect().findings.isEmpty())
            value.set("1920x1080")
            assertEquals(listOf(Finding.OVERRIDDEN_RESOLUTION), inspect().findings)
            value.set(null)
        }
    }

    @Test fun notificationDependenciesAreIndependent() {
        notifications.downloadButton.set(true)
        notifications.mediaCaption.set(true)
        notifications.markAsReadAndSaveInChat.set(true)
        assertEquals(listOf(Finding.DOWNLOAD_WITHOUT_PREVIEW, Finding.CAPTION_WITHOUT_PREVIEW,
            Finding.SAVE_WITHOUT_READ), inspect().findings)
        notifications.mediaPreview.set(mutableListOf("SNAP"))
        assertEquals(listOf(Finding.SAVE_WITHOUT_READ), inspect().findings)
        notifications.markAsReadButton.set(true)
        assertTrue(inspect().findings.isEmpty())
    }

    @Test fun skippingDependsOnSeenButton() {
        messages.skipWhenMarkingAsSeen.set(true)
        assertEquals(listOf(Finding.SKIP_WITHOUT_BUTTON), inspect().findings)
        messages.markSnapAsSeenButton.set(true)
        assertTrue(inspect().findings.isEmpty())
    }

    @Test fun nativeOnlyRuleIsFlaggedOnlyIfConfigured() {
        val rule = root.rules.properties.entries.single { it.key.name == "unsaveable_messages" }.value
        for (mode in listOf("whitelist", "blacklist")) {
            rule.setAny(mode)
            assertEquals(listOf(Finding.UNSAVEABLE_UNAVAILABLE), inspect().findings)
        }
        rule.setAny("null")
        assertTrue(inspect().findings.isEmpty())
    }

    @Test fun nativeDependenciesAreCoveredEvenWithoutAVersionRule() {
        for (code in listOf(null, DiagnosticReport.SAMPLE_CODE)) {
            val rows = DiagnosticReport.scan(root, code) { null }.entries
            val native = rows.filter { FeatureNotice.REQUIRE_NATIVE_HOOKS in it.notices }
            assertEquals(4, native.size)
            assertTrue(native.all { LegacyCheck.forPath(it.path) != null })
            assertTrue(LegacyCheck.entries.all { check -> rows.any { it.path == check.path } })
            assertEquals(VersionStatus.NO_RULE, rows.single { it.path == LegacyCheck.GALLERY.path }.status)
        }
        assertNull(LegacyCheck.forPath("other.gallery_media_send_override"))
    }
}
