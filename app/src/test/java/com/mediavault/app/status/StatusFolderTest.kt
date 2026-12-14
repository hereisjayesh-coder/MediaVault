package com.mediavault.app.status

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusFolderTest {
    @Test fun `new Android defaults to the modern personal path`() {
        val options = statusFolderOptions(30)
        assertEquals("primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses", options.first().initialDocumentId)
        assertEquals("primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses", options[1].initialDocumentId)
        assertEquals(StatusFolder.entries.toSet(), options.toSet())
    }

    @Test fun `older Android defaults to the legacy path but offers modern fallbacks`() {
        val options = statusFolderOptions(29)
        assertEquals("primary:WhatsApp/Media/.Statuses", options.first().initialDocumentId)
        assertEquals("primary:WhatsApp Business/Media/.Statuses", options[1].initialDocumentId)
        assertEquals(StatusFolder.entries.toSet(), options.toSet())
    }

    @Test fun `exact status folders on primary or named removable storage are accepted`() {
        for (folder in StatusFolder.entries) {
            assertTrue(isStatusFolderDocument(STATUS_STORAGE_AUTHORITY, folder.initialDocumentId))
            assertTrue(isStatusFolderDocument(STATUS_STORAGE_AUTHORITY, "ABCD-1234:" + folder.relativePath))
        }
    }

    @Test fun `parent directories custom providers and arbitrary status folders are rejected`() {
        val candidate = StatusFolder.WHATSAPP_MODERN.initialDocumentId
        assertFalse(isStatusFolderDocument("other.provider", candidate))
        assertFalse(isStatusFolderDocument(null, candidate))
        assertFalse(isStatusFolderDocument(STATUS_STORAGE_AUTHORITY, null))
        assertFalse(isStatusFolderDocument(STATUS_STORAGE_AUTHORITY, candidate.substringBeforeLast('/')))
        assertFalse(isStatusFolderDocument(STATUS_STORAGE_AUTHORITY, "$candidate/child"))
        assertFalse(isStatusFolderDocument(STATUS_STORAGE_AUTHORITY, "primary:Download/.Statuses"))
        assertFalse(isStatusFolderDocument(STATUS_STORAGE_AUTHORITY, "primary:WhatsApp/Media/../Media/.Statuses"))
        assertFalse(isStatusFolderDocument(STATUS_STORAGE_AUTHORITY, "other:WhatsApp/Media/.Statuses"))
        assertFalse(isStatusFolderDocument(STATUS_STORAGE_AUTHORITY, "primary:"))
    }
}
