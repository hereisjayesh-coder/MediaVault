package com.mediavault.app.ui.screens.player

import org.junit.Assert.*
import org.junit.Test

class PlayerPresentationTest {
    @Test fun `ordinary landscape uses full canvas without fullscreen preference`() {
        assertTrue(useOverlayPlayer(false, true, false))
        assertFalse(useOverlayPlayer(false, false, false))
        assertTrue(useOverlayPlayer(true, false, false))
        assertTrue(useOverlayPlayer(false, false, true))
    }
    @Test fun `captions clear controls but return down when hidden or pip`() {
        assertEquals(0.30f, subtitleBottomPaddingFraction(true, true, false))
        assertEquals(0.08f, subtitleBottomPaddingFraction(true, false, false))
        assertEquals(0.08f, subtitleBottomPaddingFraction(true, true, true))
    }
    @Test fun `real Hindi English Tamil language codes are readable`() {
        assertEquals("Hindi", readableTrackLabel(null, "hin", "Track 1"))
        assertEquals("English", readableTrackLabel("en", "en", "Track 1"))
        assertEquals("Tamil", readableTrackLabel(null, "ta-IN", "Track 1"))
    }
    @Test fun `descriptive labels remain and unknown language is not fabricated`() {
        assertEquals("English · Commentary", readableTrackLabel("Commentary", "eng", "Track 2"))
        assertEquals("Track 1 (language unknown)", readableTrackLabel("", "und", "Track 1"))
        assertEquals("Original", readableTrackLabel("Original", null, "Track 1"))
    }
}
