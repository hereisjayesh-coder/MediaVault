package com.mediavault.app.ui.screens.home

import com.mediavault.core.domain.download.toFormatSelectionModel
import com.mediavault.core.model.MediaFormat
import org.junit.Assert.*
import org.junit.Test

class NativeAudioSelectionTest {
    private val low = MediaFormat("low", null, "m4a", null, "aac", null, 1000, false, true, bitrateKbps = 64)
    private val high = low.copy(formatId = "high", bitrateKbps = 128)
    private val model = listOf(low, high).toFormatSelectionModel()

    @Test fun `explicit low bitrate id resolves instead of best per language`() {
        val result = model.resolve(SelectedQualityState(mode = DownloadMode.AUDIO, selectedAudioFormatIds = setOf("low")))
        assertEquals("low", result?.primaryFormatId)
        assertNull(result?.videoFormat)
    }

    @Test fun `unknown or extra selection cannot silently resolve one remaining id`() {
        assertNull(model.resolve(SelectedQualityState(mode = DownloadMode.AUDIO, selectedAudioFormatIds = setOf("low", "missing"))))
        assertNull(model.resolve(SelectedQualityState(mode = DownloadMode.AUDIO, selectedAudioFormatIds = setOf("low", "high"))))
    }

    @Test fun `switching mode clears audio variant and retapping retains it`() {
        val video = low.copy(formatId = "video", hasVideo = true, heightPx = 720)
        val mixed = listOf(video, low, high).toFormatSelectionModel()
        val selection = SelectedQualityState(mode = DownloadMode.AUDIO, selectedAudioFormatIds = setOf("low"))
        assertEquals(selection, selection.withModeSelected(DownloadMode.AUDIO, mixed))
        assertTrue(selection.withModeSelected(DownloadMode.VIDEO, mixed).selectedAudioFormatIds.isEmpty())
    }
}
