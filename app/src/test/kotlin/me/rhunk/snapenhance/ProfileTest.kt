package me.rhunk.snapenhance

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import me.rhunk.snapenhance.common.config.*
import me.rhunk.snapenhance.common.config.impl.RootConfig
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class ProfileTest {
    @get:Rule val sandbox = TemporaryFolder()
    private val store get() = ProfileStore(File(sandbox.root, "profiles"))
    private val file get() = File(sandbox.root, "config.json")
    private val current = RootConfig()
    private fun capture() = ProfileSettings.capture(current)
    private fun target(values: JsonObject) = SettingsProfile("test", "Photo", 1, values)

    @Test fun profilesExcludePrivateDataAndPermissions() {
        current.downloader.saveFolder.set("private://storage")
        current.scripting.moduleFolder.set("private://scripts")
        current.global.disableConfirmationDialogs.set(mutableListOf("hide_conversation"))
        current.camera.blackPhotos.set(true)
        val data = capture()
        assertTrue(data["camera.black_photos"].asBoolean)
        assertFalse(data.toString().contains("private://"))
        assertTrue(data.keySet().none {
            it.startsWith("scripting.") || it.contains("location") || it.contains("confirmation") ||
                it.contains("account") || it.contains("friend_tracker") || it.contains("folder")
        })
    }

    @Test fun savedProfileSurvivesReloadIncludingNullAndFractionalSpeed() {
        current.global.defaultVideoPlaybackRate.set(1.3f)
        val data = capture()
        val item = store.save("  Été  ", data)
        data.addProperty("camera.black_photos", true)
        val loaded = store.list().single()
        assertEquals("Été", loaded.name)
        assertEquals(item, loaded)
        assertEquals(capture(), loaded.values)
        assertTrue(loaded.values["user_interface.icon_style"].isJsonNull)
        assertTrue(ProfileSettings.prepare(current, RootConfig(), loaded, null).changes.isEmpty())
    }

    @Test fun namesAreUniqueAndAreNeverPaths() {
        val first = store.save("Photo", capture())
        listOf("", "   ", "photo ", "A".repeat(41), "a\nb").forEach { name ->
            assertThrows(IllegalArgumentException::class.java) { store.save(name, capture()) }
        }
        val next = store.save("../nuit", capture())
        assertFalse(File(sandbox.root, "nuit").exists())
        assertEquals(listOf(next, first), store.list())
    }

    @Test fun editsRejectStaleCopiesAndPreserveUnrelatedProfiles() {
        val other = store.save("Repos", capture())
        val first = store.save("Jour", capture())
        current.camera.blackPhotos.set(true)
        val renamed = store.save("Soir", first.values, first)
        assertEquals(first.id, renamed.id)
        assertEquals(first.values, renamed.values)
        val edited = store.save(renamed.name, capture(), renamed)
        assertEquals(capture(), edited.values)
        assertThrows(IllegalStateException::class.java) { store.remove(renamed) }
        assertThrows(IllegalStateException::class.java) { store.save("Nuit", capture(), first) }
        store.remove(edited)
        assertEquals(listOf(other), store.list())
    }

    @Test fun previewIsIndependentAndApplyPreservesUnrelatedChanges() {
        current.streaksReminder.globalState = true
        current.streaksReminder.interval.set(3)
        current.streaksReminder.groupNotifications.set(false)
        val saved = store.save("Rappels", capture())
        current.streaksReminder.globalState = false
        current.streaksReminder.interval.set(1)
        current.streaksReminder.groupNotifications.set(true)
        current.userInterface.iconStyle.set("filled")
        val original = current.toJson()
        val plan = ProfileSettings.prepare(current, RootConfig(), saved, 223722)
        assertEquals(original, current.toJson())
        assertEquals(0, plan.adjusted)
        assertEquals(setOf("streaks_reminder", "interval", "group_notifications", "icon_style"),
            plan.changes.map { it.key.name }.toSet())
        current.downloader.saveFolder.set("private://new")
        val result = RootConfig()
        ProfileSettings.confirm(current, result, plan, store.list().single(), 223722)
        assertEquals("private://new", result.downloader.saveFolder.get())
        assertEquals(saved.values, ProfileSettings.capture(result))
    }

    @Test fun profileCannotChangeProtectedOrUnsupportedSettings() {
        val data = JsonParser.parseString("""{
            "camera.immersive_camera_preview":true, "global.disable_confirmation_dialogs":["block_friend"],
            "streaks_reminder.interval":0, "camera.black_photos":"true", "new.option":9,
            "scripting.module_folder":"private://ignore", "camera.hevc_recording":true
        }""").asJsonObject
        val candidate = RootConfig()
        val plan = ProfileSettings.prepare(current, candidate, target(data), 223722)
        assertEquals(6, plan.adjusted)
        assertEquals("hevc_recording", plan.changes.single().key.name)
        assertEquals("modules", candidate.scripting.moduleFolder.get())
        assertFalse(candidate.camera.immersiveCameraPreview.get())
        assertTrue(candidate.global.disableConfirmationDialogs.get().isEmpty())
    }

    @Test fun confirmationRejectsStalePreviewOrChangedProfile() {
        val saved = store.save("Original", capture())
        current.camera.blackPhotos.set(true)
        val plan = ProfileSettings.prepare(current, RootConfig(), saved, null)
        assertThrows(IllegalStateException::class.java) {
            ProfileSettings.confirm(current, RootConfig(), plan, saved.copy(name = "Later"), null)
        }
        current.streaksReminder.interval.set(4)
        assertThrows(IllegalStateException::class.java) {
            ProfileSettings.confirm(current, RootConfig(), plan, saved, null)
        }
        assertTrue(current.camera.blackPhotos.get())
        assertEquals(4, current.streaksReminder.interval.get())
    }

    @Test fun undoOnlyRotatesOnChangesAndCanReverseARestore() {
        val initial = capture()
        val bytes = "config".toByteArray()
        store.commit(file, bytes, null, initial)
        assertNull(store.undo())
        current.camera.blackPhotos.set(true)
        val second = capture()
        store.commit(file, bytes, initial, second)
        val undo = requireNotNull(store.undo())
        assertEquals(initial, undo.values)
        store.commit(file, "other".toByteArray(), second, second.deepCopy())
        assertEquals("other", file.readText())
        assertEquals(undo, store.undo())
        store.commit(file, bytes, second, initial)
        assertEquals(second, store.undo()?.values)
    }

    @Test fun failedConfigWriteDoesNotReplaceUndo() {
        val directory = sandbox.newFolder("occupied")
        File(directory, "child").writeText("unchanged")
        val initial = capture()
        current.camera.blackPhotos.set(true)
        val second = capture()
        fun failCommit() {
            assertThrows(IOException::class.java) {
                store.commit(directory, byteArrayOf(1), second, initial)
            }
        }
        failCommit()
        assertNull(store.undo())
        store.commit(file, byteArrayOf(2), initial, second)
        val undo = requireNotNull(store.undo())
        failCommit()
        assertEquals(undo, store.undo())
        assertEquals("unchanged", File(directory, "child").readText())
        assertArrayEquals(byteArrayOf(2), file.readBytes())
    }
}
