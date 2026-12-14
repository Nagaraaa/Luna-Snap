package me.rhunk.snapenhance.core.ui.menu.luna

import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.common.config.readSettings
import org.junit.Assert.*
import org.junit.Test

class GalleryMenuStateTest {
    private var loaded = RootConfig()
    private val menu = GalleryMenuState { loaded }

    private fun reload(mode: String?) {
        val saved = RootConfig()
        saved.messaging.galleryMediaSendOverride.set(mode)
        loaded = RootConfig().also { it.readSettings(saved.toJson(), 223722L) }
    }

    @Test fun enablingAfterStartupDoesNotNeedAnotherInstance() {
        assertNull(menu.mode())
        assertFalse(menu.needsUploadListener(false))
        val first = loaded
        reload("always_ask")
        assertNotSame(loaded, first)
        assertEquals(GalleryMenuState.ASK, menu.mode())
        assertTrue(menu.needsUploadListener(false))
        reload("always_ask")
        assertEquals(GalleryMenuState.ASK, menu.mode())
    }

    @Test fun disablingTakesEffectEvenIfTheOlderTreeStillHasTheChoice() {
        reload("always_ask")
        val previous = loaded
        reload(null)
        assertEquals("always_ask", previous.messaging.galleryMediaSendOverride.getNullable())
        assertNull(menu.mode())
        assertFalse(menu.needsUploadListener(false))
        assertTrue(menu.needsUploadListener(true))
    }

    @Test fun changingTheModeDoesNotMutateAnAlreadyReadChoice() {
        reload("always_ask")
        val inProgress = menu.mode()
        for (next in listOf("NOTE", "SNAP", "SAVEABLE_SNAP", "always_ask", null)) {
            reload(next)
            assertEquals(next, menu.mode())
            assertEquals("always_ask", inProgress)
        }
    }

    @Test fun missingOrUnregisteredChoicesCannotSelectAPreset() {
        for (mode in listOf("null", "", "unsupported", null)) {
            loaded.messaging.galleryMediaSendOverride.set(mode)
            assertNull(menu.mode())
        }
    }
}
