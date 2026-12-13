package com.mediavault.app.ui.screens.home

import com.mediavault.core.domain.download.QualityTier
import com.mediavault.core.domain.download.toFormatSelectionModel
import com.mediavault.core.model.MediaFormat
import org.junit.Assert.*
import org.junit.Test

class HomeSelectionTest {
    private fun format(id: String, video: Boolean, audio: Boolean, language: String? = null) = MediaFormat(
        formatId = id, resolutionLabel = if (video) "1080p" else null,
        container = if (video) "mp4" else "m4a", videoCodec = if (video) "avc1" else null,
        audioCodec = if (audio) "aac" else null, fps = if (video) 30 else null,
        estimatedSizeBytes = 100L, hasVideo = video, hasAudio = audio,
        heightPx = if (video) 1080 else null, languageCode = language,
    )
    private val model = listOf(format("v", true, false), format("a", false, true, "en"), format("b", false, true, "hi")).toFormatSelectionModel()

    @Test fun `switching video to audio clears video and multi-track picks`() {
        val video = SelectedQualityState().withTierSelected(QualityTier.FULL_HD_1080P, model)
            .copy(videoVariantFormatId = "v", includeMultipleAudio = true, selectedAudioFormatIds = setOf("a", "b"))
        val audio = video.withModeSelected(DownloadMode.AUDIO, model)
        assertEquals(SelectedQualityState(mode = DownloadMode.AUDIO), audio)
        assertNull(model.resolve(audio))
        val resolved = model.resolve(audio.copy(selectedAudioFormatIds = setOf("a")))!!
        assertNull(resolved.videoFormat)
        assertEquals("a", resolved.primaryFormatId)
        assertEquals(false, resolved.requiresProcessing)
    }

    @Test fun `switching audio to video clears track and requires a video tier`() {
        val audio = SelectedQualityState(mode = DownloadMode.AUDIO, selectedAudioFormatIds = setOf("a"))
        val video = audio.withModeSelected(DownloadMode.VIDEO, model)
        assertEquals(SelectedQualityState(), video)
        assertNull(model.resolve(video))
        assertEquals("v", model.resolve(video.withTierSelected(QualityTier.FULL_HD_1080P, model))?.videoFormat?.formatId)
    }

    @Test fun `audio mode cannot accidentally resolve stale video state or multiple tracks`() {
        val audio = SelectedQualityState(mode = DownloadMode.AUDIO, tier = QualityTier.FULL_HD_1080P, selectedAudioFormatIds = setOf("a"))
        assertNull(model.resolve(audio)?.videoFormat)
        assertNull(model.resolve(audio.copy(selectedAudioFormatIds = setOf("a", "b"))))
    }

    @Test fun `source with only audio defaults to audio mode without auto queuing`() {
        val audioModel = listOf(format("a", false, true)).toFormatSelectionModel()
        val initial = audioModel.initialSelection()
        assertEquals(DownloadMode.AUDIO, initial.mode)
        assertNull(audioModel.resolve(initial))
        assertEquals(initial, initial.withModeSelected(DownloadMode.VIDEO, audioModel))
    }

    @Test fun `unavailable mode and reselecting current mode leave selection intact`() {
        val silent = listOf(format("v", true, false)).toFormatSelectionModel()
        val selected = silent.initialSelection().withTierSelected(QualityTier.FULL_HD_1080P, silent)
        assertEquals(selected, selected.withModeSelected(DownloadMode.AUDIO, silent))
        assertEquals(selected, selected.withModeSelected(DownloadMode.VIDEO, silent))
    }

    @Test fun `muxed variant ignores stale separate audio from previous video variant`() {
        val muxed = listOf(format("muxed", true, true), format("a", false, true)).toFormatSelectionModel()
        val selected = SelectedQualityState(tier = QualityTier.FULL_HD_1080P, selectedAudioFormatIds = setOf("a"))
        assertTrue(muxed.resolve(selected)!!.audioFormats.isEmpty())
        assertFalse(muxed.resolve(selected)!!.requiresProcessing)
    }
}
