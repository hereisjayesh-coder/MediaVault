package com.mediavault.app.download

import com.mediavault.core.common.AppError
import java.io.IOException
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadErrorMapperTest {

    @Test
    fun `security exception maps to Permission`() {
        val error = SecurityException("no access").toDownloadAppError()

        assertTrue(error is AppError.Permission)
    }

    @Test
    fun `out of space IOException maps to Storage with a specific message`() {
        val error = IOException("write failed: ENOSPC (No space left on device)").toDownloadAppError()

        assertTrue(error is AppError.Storage)
        assertTrue((error as AppError.Storage).message.contains("space", ignoreCase = true))
    }

    @Test
    fun `generic IOException maps to Storage`() {
        val error = IOException("stream closed unexpectedly").toDownloadAppError()

        assertTrue(error is AppError.Storage)
    }

    @Test
    fun `unrecognized exception maps to Unknown`() {
        val error = IllegalStateException("something odd happened").toDownloadAppError()

        assertTrue(error is AppError.Unknown)
    }

    @Test fun `source rejection names selected format and offers honest recovery`() {
        val text = actionableFormatFailure("The source rejected or removed this download partway through.", "139", "m4a")
        assertTrue(text.contains("M4A / ID 139"))
        assertTrue(text.contains("Re-analyze"))
        assertTrue(text.contains("No alternative was downloaded automatically"))
    }
    @Test fun `storage or unrelated failure is not diagnosed as source format rejection`() {
        val text = "Not enough storage space"
        org.junit.Assert.assertEquals(text, actionableFormatFailure(text, "139", "m4a"))
    }
}
