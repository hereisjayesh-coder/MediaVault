package com.mediavault.app.ui.screens.player

import java.util.Locale

/** Layout only: never changes fullscreen preference, requested orientation, or player identity. */
internal fun useOverlayPlayer(fullscreen: Boolean, landscape: Boolean, pip: Boolean): Boolean =
    fullscreen || landscape || pip

/** Clear caption space for compact controls, then return captions near the bottom on hide. */
internal fun subtitleBottomPaddingFraction(overlay: Boolean, controlsVisible: Boolean, pip: Boolean): Float =
    if (overlay && controlsVisible && !pip) 0.30f else 0.08f

/** Source metadata only. Preserve descriptive labels; never guess a missing language. */
internal fun readableTrackLabel(label: String?, languageCode: String?, fallback: String): String {
    val code = languageCode?.trim()?.replace('_', '-')?.takeUnless { it.isBlank() || it == "und" || it == "unknown" }
    val base = code?.substringBefore('-')?.lowercase(Locale.ROOT)
    val language = when (base) {
        "hi", "hin" -> "Hindi"
        "en", "eng" -> "English"
        "ta", "tam" -> "Tamil"
        else -> code?.let {
            val name = Locale.forLanguageTag(it).getDisplayName(Locale.ENGLISH)
            name.takeUnless { value -> value.isBlank() || value.equals(it, true) } ?: it
        }
    }
    val description = label?.trim()?.takeIf { it.isNotBlank() }
    return when {
        language == null -> description ?: "$fallback (language unknown)"
        description == null || description.equals(code, true) || description.equals(language, true) -> language
        else -> "$language · $description"
    }
}
