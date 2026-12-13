package com.mediavault.app.ui.screens.home

import com.mediavault.core.domain.download.FormatSelectionModel
import com.mediavault.core.domain.download.QualityTier
import com.mediavault.core.domain.download.ResolvedSelection
import com.mediavault.core.domain.download.resolveSelection

/**
 * Pure: turns a [SelectedQualityState] into a real [ResolvedSelection] against [this] model, or
 * null while nothing selectable has actually been picked yet (a fresh analysis, or a tier with
 * no matching group — shouldn't normally happen since [withTierSelected] only ever sets a tier
 * that exists in the model, but never assumed here). Shared by both the single-item screen and
 * the playlist quality-setup step — see each `HomeViewModel` call site — so there is exactly one
 * place a picker selection becomes a download-ready shape.
 */
fun FormatSelectionModel.resolve(selection: SelectedQualityState): ResolvedSelection? {
    val choices = if (selection.mode == DownloadMode.AUDIO) standaloneAudioTracks else audioTracks
    val audios = selection.selectedAudioFormatIds.mapNotNull { id -> choices.firstOrNull { it.formatId == id } }
    if (selection.mode == DownloadMode.AUDIO) {
        // Never reuse a stale video tier or silently discard extra selected audio tracks.
        if (selection.selectedAudioFormatIds.size != 1 || audios.size != 1) return null
        return resolveSelection(null, audios)
    }
    val tier = selection.tier ?: return null
    val group = videoQualityGroups.firstOrNull { it.tier == tier } ?: return null
    val video = group.variants.firstOrNull { it.formatId == selection.videoVariantFormatId } ?: group.bestVariant
    return resolveSelection(video, if (video.hasAudio) emptyList() else audios)
}

/** Audio-only sources start in Audio mode, but a track still requires an explicit selection. */
fun FormatSelectionModel.initialSelection(): SelectedQualityState = SelectedQualityState(
    mode = if (videoQualityGroups.isEmpty() && audioTracks.isNotEmpty()) DownloadMode.AUDIO else DownloadMode.VIDEO,
)

/** Changing modes clears incompatible picks; re-tapping the current mode preserves them. */
fun SelectedQualityState.withModeSelected(mode: DownloadMode, model: FormatSelectionModel): SelectedQualityState {
    if (mode == this.mode) return this
    if (mode == DownloadMode.AUDIO && model.audioTracks.isEmpty()) return this
    if (mode == DownloadMode.VIDEO && model.videoQualityGroups.isEmpty()) return this
    return SelectedQualityState(mode = mode)
}

/**
 * A fresh selection for [tier]: its own best variant, and — only when that variant has no
 * embedded audio and separate audio tracks actually exist — one pre-picked audio track (the
 * first one the model reports; not sourced as any kind of "default" the extractor flagged, just
 * a deterministic, always-something-selected starting point the user is free to change) so
 * picking a quality never leaves the screen in a dead state requiring an extra, easy-to-miss tap
 * before Download enables. Always resets any previous audio-track selection — switching tiers
 * starts the audio pick fresh rather than trying to carry a choice across tiers that may not
 * offer the same tracks.
 */
fun SelectedQualityState.withTierSelected(tier: QualityTier, model: FormatSelectionModel): SelectedQualityState {
    val group = model.videoQualityGroups.firstOrNull { it.tier == tier }
        ?: return this

    val defaultAudioId = if (!group.bestVariant.hasAudio && model.audioTracks.isNotEmpty()) {
        model.audioTracks.first().formatId
    } else {
        null
    }

    return SelectedQualityState(
        tier = tier,
        videoVariantFormatId = null,
        includeMultipleAudio = false,
        selectedAudioFormatIds = setOfNotNull(defaultAudioId),
    )
}

/**
 * Bundles the format-selection screen's picker callbacks into one parameter instead of four
 * growing `HomeScreenContent`'s already-long lambda-parameter list — reused identically for the
 * single-item picker and the playlist quality-setup step's own copy of the same picker UI.
 */
data class QualityPickerActions(
    val onModeSelected: (DownloadMode) -> Unit,
    val onTierSelected: (QualityTier) -> Unit,
    val onVariantSelected: (String) -> Unit,
    val onIncludeMultipleAudioToggled: (Boolean) -> Unit,
    val onAudioTrackToggled: (String) -> Unit,
    val onSubtitleSelected: (String?) -> Unit = {},
)
