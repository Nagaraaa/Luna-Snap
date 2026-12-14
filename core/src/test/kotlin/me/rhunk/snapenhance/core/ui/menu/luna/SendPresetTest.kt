package me.rhunk.snapenhance.core.ui.menu.luna

import me.rhunk.snapenhance.core.action.impl.AccountGuard
import org.junit.Assert.*
import org.junit.Test

class SendPresetTest {
    private val a = "10000000-0000-0000-0000-000000000001"
    private val b = "20000000-0000-0000-0000-000000000002"
    private val c = "30000000-0000-0000-0000-000000000003"
    private val direct = Audience(a, listOf(b))

    @Test fun rememberedChoicesKeepTheOriginalSliderPrecision() {
        for (mode in listOf("ORIGINAL", "SNAP", "NOTE", "SAVEABLE_SNAP")) {
            for (value in listOf(-2f, -1f, -.9f, 0f, .5f, 1f, 1.01f, 3f, 5f, 10.9f, 11f)) {
                val preset = SendPreset(mode, value)
                val restored = SendPreset.decode(preset.encode())!!
                assertEquals(preset, restored)
                assertEquals(selectedDuration(mode, value), selectedDuration(restored.mode, restored.duration))
            }
        }
    }

    @Test fun malformedChoicesHaveNoEffect() {
        for (value in listOf(null, "SNAP", "SNAP|NaN", "SNAP|Infinity", "SNAP|12", "NOTE|-3",
            "INVALID|1", "SNAP|1|3", "SNAP|", "always_ask|5", "")) assertNull(SendPreset.decode(value))
    }

    @Test fun emptyOrAmbiguousDestinationsNeverUseSavedChoices() {
        listOf(Audience(null, listOf(b)), Audience(a, emptyList()), Audience(a, listOf(b,c)),
            Audience(a, listOf(b,b)), Audience(a, listOf(b), stories = 1),
            Audience(a, listOf(b), phones = 1), Audience("unknown", listOf(c)),
            Audience(a, listOf("00000000-0000-0000-0000-000000000000"))).forEach { assertNull(it.key) }
    }

    @Test fun scopesDoNotLeakAcrossAccountsOrChats() {
        assertNotNull(direct.key)
        assertFalse(direct.key!!.contains(a))
        assertFalse(direct.key!!.contains(b))
        assertEquals(direct.key, Audience(a,listOf(b)).key)
        assertNotEquals(direct.key, Audience(c,listOf(b)).key)
        assertNotEquals(direct.key, Audience(a,listOf(c)).key)
    }

    @Test fun cancelAndDoubleTapsCannotDispatch() {
        val cancelled = SendDecision(direct)
        cancelled.cancel()
        assertFalse(cancelled.confirm(direct))
        val send = SendDecision(direct)
        assertTrue(send.confirm(Audience(a, listOf(b))))
        assertFalse(send.confirm(direct))
    }

    @Test fun aChangedScopeInvalidatesTheDialog() {
        for (other in listOf(null, Audience(null,listOf(b)), Audience(a,listOf(c)),
            Audience(c,listOf(b)), Audience(a,listOf(b),1), Audience(a,listOf(b),phones=1))) {
            val decision = SendDecision(direct)
            assertFalse(decision.confirm(other))
            assertFalse(decision.confirm(direct))
        }
    }

    @Test fun selectedChatsAreFrozenAtOpen() {
        val list = mutableListOf(b,c)
        val audience = Audience(a, list)
        list.removeAt(1)
        assertNull(audience.key)
        assertFalse(audience.matches(Audience(a, list)))
    }

    @Test fun missingPresetContextPreservesManualConfirmation() {
        val multi = Audience(a, listOf(b,c))
        assertTrue(SendDecision(multi).confirm(Audience(a,listOf(b,c))))
        assertTrue(SendDecision(Audience(null,listOf(b))).confirm(Audience(null,listOf(b))))
    }

    @Test fun friendChangesRequireTheSameActiveAccountAndAnUnlockedGuard() {
        assertFalse(AccountGuard(null).allows(null))
        assertFalse(AccountGuard(null).allows(a))
        assertFalse(AccountGuard(a).allows(null))
        assertFalse(AccountGuard(a).allows(b))
        assertFalse(AccountGuard(a).allows(a, locked = true))
        assertTrue(AccountGuard(a).allows(a))
    }

    @Test fun pinsCannotInjectRoutesOrLoseAnItem() {
        val all = listOf("gallery", "features", "profiles", "diagnostic")
        assertEquals(all, orderedLinks("https://example.org").map { it.route })
        for (link in all) {
            val pinned = orderedLinks(link).map { it.route }
            assertEquals(link,pinned.first())
            assertEquals(all.sorted(),pinned.sorted())
        }
    }

    @Test fun managerAcceptsOnlyTheFourExplicitShortcuts() {
        for (link in DockLink.entries) assertEquals(link.route, DockLink.acceptedRoute(link.route))
        for (invalid in listOf(null, "", "gallery?arg=1", "maintenance", "main_home", "../profiles", " tasks ")) {
            assertNull(DockLink.acceptedRoute(invalid))
        }
    }

    @Test fun positionRemainsOnScreen() {
        assertEquals(0f, dockFraction(-.4f, .5f))
        assertEquals(1f, dockFraction(10f, .5f))
        assertEquals(.5f, dockFraction(Float.NaN, .5f))
        assertEquals(.8f, dockFraction(.8f, .5f))
    }
}
