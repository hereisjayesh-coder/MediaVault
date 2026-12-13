package com.mediavault.core.domain.download

import com.mediavault.core.model.MediaFormat

/**
 * A source-agnostic "what quality" fingerprint used to reproduce the same pick on every other
 * playlist item independently, since each item gets its own freshly-built [FormatSelectionModel]
 * with its own format ids (an id from one item is meaningless on another). Built once from the
 * option the user chose on the first resolved item; every other item resolves against this same
 * descriptor via [resolveForPlaylist] — never a raw format id, which would only ever coincidentally
 * exist on a second item.
 */
data class QualityDescriptor(
    /** Null means the picked quality has no video at all — a direct audio-only download. */
    val tier: QualityTier?,
    /**
     * The exact set of audio languages the user chose, in no particular order — empty when no
     * separate audio track was picked (a muxed video, or a video-only source with no audio
     * anywhere). Never re-derives "whichever audio this item happens to offer": each language in
     * this set must be matched on every item, or that item fails outright — see
     * [resolveForPlaylist].
     */
    val audioLanguageCodes: List<String>,
    val nativeAudio: NativeAudioPreference? = null,
) {
    companion object {
        fun from(videoFormat: MediaFormat?, audioFormats: List<MediaFormat>): QualityDescriptor = QualityDescriptor(
            tier = videoFormat?.let { QualityTier.forHeight(it.heightPx) },
            audioLanguageCodes = audioFormats.mapNotNull { it.languageCode },
            nativeAudio = if (videoFormat == null) audioFormats.singleOrNull()?.let { NativeAudioPreference(it.languageCode, it.container, it.audioCodec, it.bitrateKbps) } else null,
        )
    }
}

/**
 * Resolves [descriptor] against this item's own format list — a video-quality-tier match (its
 * [VideoQualityGroup.bestVariant]) plus an exact match for every requested audio language. Returns
 * null — never substituting a different quality or language — the moment either isn't genuinely
 * available on this item; callers must surface that as a clear per-item failure, per this
 * feature's "if a requested language is missing for one item, fail that item clearly, never
 * silently substitute another language" requirement (which applies equally to the video tier
 * itself: a missing quality is not rounded to the nearest available one).
 */
fun List<MediaFormat>.resolveForPlaylist(descriptor: QualityDescriptor): ResolvedSelection? {
    val model = toFormatSelectionModel()
    descriptor.nativeAudio?.let { preference ->
        if (descriptor.tier != null) return null
        val audio = model.standaloneAudioTracks.filter {
            it.languageCode == preference.languageCode &&
                it.container.equals(preference.container, ignoreCase = true) &&
                it.audioCodec == preference.codec &&
                (if (preference.maxBitrateKbps == null) it.bitrateKbps == null
                 else it.bitrateKbps?.let { rate -> rate <= preference.maxBitrateKbps } == true)
        }.maxByOrNull { it.bitrateKbps ?: -1 } ?: return null
        return resolveSelection(null, listOf(audio))
    }

    val video = if (descriptor.tier != null) {
        model.videoQualityGroups.firstOrNull { it.tier == descriptor.tier }?.bestVariant ?: return null
    } else {
        null
    }

    val audios = if (descriptor.tier == null && descriptor.audioLanguageCodes.isEmpty()) {
        // A null tier persists Audio mode. When the source did not label its selected track,
        // match another unlabelled native track, never a video or an invented language.
        listOf(model.audioTracks.firstOrNull { it.languageCode == null } ?: return null)
    } else {
        descriptor.audioLanguageCodes.map { language ->
            model.audioTracks.firstOrNull { it.languageCode == language } ?: return null
        }
    }
    if (video == null && audios.size != 1) return null

    return resolveSelection(video, audios)
}

/** Same native language/codec/container, highest available reported bitrate at or below selection.
 * Missing matches fail the item, never substitute video, another language, or an unknown bitrate. */
data class NativeAudioPreference(
    val languageCode: String?,
    val container: String,
    val codec: String?,
    val maxBitrateKbps: Int?,
)
