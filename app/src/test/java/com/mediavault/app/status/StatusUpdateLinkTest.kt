package com.mediavault.app.status
import com.mediavault.app.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Test
class StatusUpdateLinkTest {
    @Test fun updateLinkIsTheOfficialReleasePage() {
        assertEquals("https://github.com/hereisjayesh-coder/MediaVault/releases", AppConfig.GITHUB_RELEASES_URL)
    }
}
