package com.mediavault.core.domain.download

import com.mediavault.core.model.MediaFormat
import org.junit.Assert.*
import org.junit.Test

class NativeAudioOptionsTest {
    private fun audio(id: String, rate: Int? = 128, lang: String? = "en", container: String = "m4a", codec: String? = "aac") =
        MediaFormat(id, null, container, null, codec, null, 1000L, false, true,
            languageCode = lang, bitrateKbps = rate)

    @Test fun `standalone preserves bitrate container and same-language alternatives`() {
        val formats = listOf(audio("low", 64), audio("aac"), audio("opus", 131, container = "webm", codec = "opus"))
        val model = formats.toFormatSelectionModel()
        assertEquals(3, model.standaloneAudioTracks.size)
        assertEquals(listOf("aac", "low", "opus"), model.standaloneAudioTracks.map { it.formatId })
        assertEquals(1, model.audioTracks.size) // Video pairing behavior preserved.
    }

    @Test fun `only identical complete metadata is deduplicated`() {
        val a = audio("a")
        assertEquals(2, listOf(a, a, a.copy(formatId = "b")).toFormatSelectionModel().standaloneAudioTracks.size)
    }

    @Test fun `unknown language options are retained`() {
        assertEquals(2, listOf(audio("a", 64, null), audio("b", 128, null)).toFormatSelectionModel().standaloneAudioTracks.size)
    }

    @Test fun `playlist preserves native container codec and language across different ids`() {
        val preference = QualityDescriptor.from(null, listOf(audio("original")))
        val result = listOf(audio("new", 128), audio("other", 131, container = "webm", codec = "opus")).resolveForPlaylist(preference)
        assertEquals("new", result?.primaryFormatId)
        assertNull(result?.videoFormat)
    }

    @Test fun `playlist uses highest same-codec bitrate not exceeding selection`() {
        val preference = QualityDescriptor.from(null, listOf(audio("original")))
        assertEquals("lower", listOf(audio("higher", 160), audio("lower", 96), audio("lowest", 64)).resolveForPlaylist(preference)?.primaryFormatId)
    }

    @Test fun `unavailable native match fails rather than changing language or container`() {
        val preference = QualityDescriptor.from(null, listOf(audio("original")))
        assertNull(listOf(audio("fr", lang = "fr"), audio("opus", container = "webm", codec = "opus"), audio("high", 160)).resolveForPlaylist(preference))
    }

    @Test fun `unknown bitrate and language never guessed on playlist`() {
        val preference = QualityDescriptor.from(null, listOf(audio("original", null, null)))
        assertNull(listOf(audio("known", 128, null)).resolveForPlaylist(preference))
        assertEquals("unknown", listOf(audio("unknown", null, null)).resolveForPlaylist(preference)?.primaryFormatId)
    }
}
