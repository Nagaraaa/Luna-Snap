package me.rhunk.snapenhance

import com.google.gson.Gson
import com.google.gson.JsonObject
import me.rhunk.snapenhance.common.config.*
import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.ui.manager.ManagerBindings
import me.rhunk.snapenhance.ui.manager.pages.features.FeatureHistory
import me.rhunk.snapenhance.ui.manager.pages.features.FeatureIndex
import me.rhunk.snapenhance.ui.manager.pages.home.FeatureAudit
import me.rhunk.snapenhance.ui.manager.pages.home.GalleryMode
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GalleryBindingsTest {
    @get:Rule val sandbox = TemporaryFolder()
    private val path = "messaging.gallery_media_send_override"

    @Test fun firstSetupChangesTheTreeEvenWhenLanguageStaysFrench() {
        val first = RootConfig()
        val manager = ManagerBindings(first, "fr_FR")
        val stale = FeatureIndex(first).byPath.getValue(path)
        val loaded = RootConfig()
        assertFalse(manager.matches(loaded, "fr_FR"))
        assertTrue(manager.matches(first, "fr_FR"))
        assertFalse(manager.matches(first, "en_US"))
        val active = FeatureIndex(loaded).byPath.getValue(path)
        assertNotSame(stale.property.value, active.property.value)
        active.property.value.setAny("always_ask")
        assertNull(stale.property.value.getNullable())
        assertEquals("always_ask", loaded.messaging.galleryMediaSendOverride.getNullable())
    }

    @Test fun searchChoiceSurvivesPersistenceAndHistoryOnTheTestVersion() {
        val current = RootConfig()
        val history = FeatureHistory(sandbox.root.resolve("changes.json"))
        history.saved(current, current.toJson(), ConfigOrigin.LOAD)
        val choice = FeatureIndex(current).byPath.getValue(path)
        assertFalse(ConfigFlag.REQUIRE_RESTART in choice.key.params.flags)
        assertTrue(FeatureNotice.REQUIRE_NATIVE_HOOKS in choice.key.params.notices)
        choice.property.value.setAny("always_ask")
        history.saved(current, current.toJson(), ConfigOrigin.EDIT)
        val persisted = Gson().toJson(current.toJson())
        val next = RootConfig()
        next.readSettings(Gson().fromJson(persisted, JsonObject::class.java), 223722L)
        assertEquals(GalleryMode.ASK, FeatureAudit.inspect(next, false).gallery)
        assertEquals("always_ask", history.list().single { it.path == path }.after)
        assertTrue(ManagerBindings(current, "fr_FR").matches(current, "fr_FR"))
        choice.property.value.setAny(null)
        val reset = RootConfig()
        reset.readSettings(Gson().fromJson(Gson().toJson(current.toJson()), JsonObject::class.java), 223722L)
        assertNull(reset.messaging.galleryMediaSendOverride.getNullable())
    }
}
