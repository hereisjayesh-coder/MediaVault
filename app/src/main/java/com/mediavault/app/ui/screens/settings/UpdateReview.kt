package com.mediavault.app.ui.screens.settings

internal fun updateReviewText(versionName: String, versionCode: Int): String =
    "Installed: $versionName (build $versionCode)\n\nOpen GitHub Releases to compare versions. Nothing is downloaded automatically."
