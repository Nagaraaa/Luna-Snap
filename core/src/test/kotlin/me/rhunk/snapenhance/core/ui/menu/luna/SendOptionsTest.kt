package me.rhunk.snapenhance.core.ui.menu.luna

import org.junit.Assert.*
import org.junit.Test

class SendOptionsTest {
    @Test fun exactSliderBoundariesMatchTheExistingMenu() {
        assertEquals(100, durationMillis(-2f))
        assertEquals(100, durationMillis(-1f))
        assertEquals(250, durationMillis(-.99f))
        assertEquals(250, durationMillis(0f))
        assertEquals(500, durationMillis(.01f))
        assertEquals(500, durationMillis(1f))
        assertEquals(1000, durationMillis(1.01f))
        assertEquals(10_000, durationMillis(10.99f))
        assertNull(durationMillis(11f))
    }

    @Test fun wholeSecondsAreTruncatedNotRounded() {
        for (i in 1..10) {
            assertEquals(i * 1000, durationMillis(i + .9f))
        }
    }

    @Test fun onlySnapModesShowDurationAndSaveControls() {
        assertTrue(isSnap("SNAP"))
        assertTrue(isSnap("SAVEABLE_SNAP"))
        assertFalse(isSnap("ORIGINAL"))
        assertFalse(isSnap("NOTE"))
        assertFalse(isSnap(""))
    }

    @Test fun saveableModeOmitsTheDurationAndPreservesTheSliderValue() {
        val value = 5.2f
        assertEquals(5000, selectedDuration("SNAP", value))
        assertNull(selectedDuration("SAVEABLE_SNAP", value))
        assertEquals(5000, selectedDuration("SNAP", value))
    }

    @Test fun nonSaveableModesKeepThePreviousCallbackArguments() {
        for (mode in listOf("ORIGINAL", "NOTE", "SNAP")) {
            assertEquals(10000, selectedDuration(mode, 10f))
            assertNull(selectedDuration(mode, 11f))
        }
    }

    @Test fun timeIsReadableAtBothEndsOfTheSlider() {
        assertEquals("100 ms", durationLabel(100, "Illimité"))
        assertEquals("250 ms", durationLabel(250, "Illimité"))
        assertEquals("500 ms", durationLabel(500, "Illimité"))
        assertEquals("10 s", durationLabel(10000, "Illimité"))
        assertEquals("Illimité", durationLabel(null, "Illimité"))
    }
}
