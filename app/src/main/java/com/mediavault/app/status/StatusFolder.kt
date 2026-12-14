package com.mediavault.app.status

internal const val STATUS_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

internal enum class StatusFolder(val relativePath: String, val label: String) {
    WHATSAPP_MODERN("Android/media/com.whatsapp/WhatsApp/Media/.Statuses", "WhatsApp · newer folder"),
    WHATSAPP_LEGACY("WhatsApp/Media/.Statuses", "WhatsApp · older folder"),
    BUSINESS_MODERN("Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses", "WhatsApp Business · newer folder"),
    BUSINESS_LEGACY("WhatsApp Business/Media/.Statuses", "WhatsApp Business · older folder");

    val initialDocumentId: String get() = "primary:$relativePath"
}

internal fun statusFolderOptions(sdkInt: Int): List<StatusFolder> =
    if (sdkInt >= 30) listOf(StatusFolder.WHATSAPP_MODERN, StatusFolder.BUSINESS_MODERN,
        StatusFolder.WHATSAPP_LEGACY, StatusFolder.BUSINESS_LEGACY)
    else listOf(StatusFolder.WHATSAPP_LEGACY, StatusFolder.BUSINESS_LEGACY,
        StatusFolder.WHATSAPP_MODERN, StatusFolder.BUSINESS_MODERN)

private val removableVolumeId = Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")

/** Exact decoded document IDs only; never read the parent Media tree. */
internal fun isStatusFolderDocument(authority: String?, documentId: String?): Boolean {
    if (authority != STATUS_STORAGE_AUTHORITY || documentId == null) return false
    val volume = documentId.substringBefore(':')
    if (volume != "primary" && !removableVolumeId.matches(volume)) return false
    val relativePath = documentId.substringAfter(':', "")
    return StatusFolder.entries.any { it.relativePath == relativePath }
}
