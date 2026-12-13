package com.mediavault.app.settings
import com.mediavault.app.ui.screens.settings.updateReviewText
import org.junit.Assert.*
import org.junit.Test
class UpdateReviewTest {
    @Test fun showsActualProvidedBuildWithoutInventingLatestVersion() {
        val text = updateReviewText("0.1.1-audio-test", 2)
        assertTrue(text.contains("0.1.1-audio-test (build 2)"))
        assertTrue(text.contains("Nothing is downloaded automatically"))
        assertFalse(text.contains("up to date", ignoreCase = true))
        assertTrue(updateReviewText("2.3", 91).contains("2.3 (build 91)"))
    }
}
