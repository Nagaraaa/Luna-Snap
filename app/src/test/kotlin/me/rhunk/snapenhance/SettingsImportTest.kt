package me.rhunk.snapenhance

import com.google.gson.JsonParser
import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.common.config.readSettings
import me.rhunk.snapenhance.common.config.unavailableFor
import org.junit.Assert.*
import org.junit.Test

class SettingsImportTest {
    private val config = RootConfig()
    private fun applyJson(raw: String, version: Long? = 223722) =
        config.readSettings(JsonParser.parseString(raw).asJsonObject, version, importing = true)

    @Test fun dockIsOptInAndOlderSettingsKeepTheGuard() {
        assertFalse(config.userInterface.lunaDock.get())
        assertTrue(config.global.protectFriends.get())
        assertEquals(0, applyJson("""{"user_interface":{"properties":{"luna_dock":true}}}"""))
        assertTrue(config.userInterface.lunaDock.get())
        assertTrue(config.global.protectFriends.get())
    }

    @Test fun importedSettingsCannotUnlockFriendChanges() {
        val json = """{"global":{"properties":{"protect_friends":false}}}"""
        assertEquals(1, applyJson(json))
        assertTrue(config.global.protectFriends.get())
        // An explicit choice in this installation survives a normal settings reload.
        assertEquals(0, config.readSettings(JsonParser.parseString(json).asJsonObject, 223722))
        assertFalse(config.global.protectFriends.get())
    }

    @Test fun validSettingsRoundTripWithoutLoss() {
        val defaults = config.toJson()
        val copy = RootConfig()
        assertEquals(0, copy.readSettings(defaults, 223722, importing = true))
        assertEquals(defaults, copy.toJson())
    }

    @Test fun incompatibleFieldsAreOffEvenWhenNested() {
        val count = applyJson("""{
          "camera":{"properties":{"immersive_camera_preview":true}},
          "user_interface":{"properties":{"custom_theme":"light_blue"}},
          "scripting":{"properties":{"integrated_ui":true,"old_tool_box_add_view":true}}
        }""")
        assertEquals(4, count)
        assertFalse(config.camera.immersiveCameraPreview.get())
        assertNull(config.userInterface.customTheme.getNullable())
        assertFalse(config.scripting.integratedUI.get())
        assertFalse(config.scripting.oldToolBoxAddView.get())
    }

    @Test fun unknownVersionDoesNotEnableRestrictedControls() {
        val raw = """{"camera":{"properties":{"immersive_camera_preview":true}}}"""
        assertEquals(0, applyJson(raw, 150000))
        assertTrue(config.camera.immersiveCameraPreview.get())
        assertEquals(1, applyJson(raw, null))
        assertFalse(config.camera.immersiveCameraPreview.get())
    }

    @Test fun warningDoesNotBlockAValidSelection() {
        assertFalse(config.userInterface.getPropertyPair("hide_ui_components").key.params.unavailableFor(223722))
        assertEquals(0, applyJson("""{"user_interface":{"properties":{"hide_ui_components":["hide_chat_gallery_button"]}}}"""))
        assertEquals(listOf("hide_chat_gallery_button"), config.userInterface.hideUiComponents.get())
    }

    @Test fun invalidSettingsLeaveExistingValuesIntact() {
        config.camera.customResolution.set("720x480")
        val count = applyJson("""{
          "camera":{"properties":{"custom_resolution":"bad-size","front_custom_frame_rate":"wrong","black_photos":"true"}},
          "downloader":{"properties":{"logging_options":{"properties":{"disappearing_rate":99999}}}},
          "global":{"properties":{"default_video_playback_rate":-8}},
          "streaks_reminder":{"properties":{"interval":0,"remaining_hours":12}}
        }""")
        assertEquals(6, count)
        assertEquals("720x480", config.camera.customResolution.get())
        assertFalse(config.camera.blackPhotos.get())
        assertEquals(1300, config.downloader.loggingOptions.disappearingRate.get())
        assertEquals(1, config.streaksReminder.interval.get())
        assertEquals(12, config.streaksReminder.remainingHours.get())
    }

    @Test fun importedProfilesCannotSilenceFriendPrompts() {
        assertEquals(1, applyJson("""{"global":{"properties":{
          "disable_confirmation_dialogs":["remove_friend","block_friend","hide_conversation"]
        }}}"""))
        assertEquals(listOf("hide_conversation"), config.global.disableConfirmationDialogs.get())
    }

    @Test fun partialUpdatePreservesGroupState() {
        config.streaksReminder.globalState = true
        applyJson("""{"streaks_reminder":{"properties":{"interval":3}}}""")
        assertEquals(true, config.streaksReminder.globalState)
        assertEquals(3, config.streaksReminder.interval.get())
    }
}
