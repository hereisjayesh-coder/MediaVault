package com.mediavault.app.qa
import org.junit.Assert.*
import org.junit.Test
import java.io.FileNotFoundException
class SyntheticStatusCatalogTest {
    @Test fun fixedGeneratedTypesOnly() {
        assertEquals(listOf("png", "mp4"), SyntheticStatusCatalog.ids)
        assertEquals("image/png", SyntheticStatusCatalog.mime("png"))
        assertEquals("video/mp4", SyntheticStatusCatalog.mime("mp4"))
    }
    @Test fun rejectsPathsAndCallerUris() {
        listOf("../secret", "content://media/external", "/sdcard/DCIM", "", "synthetic").forEach {
            assertThrows(FileNotFoundException::class.java) { SyntheticStatusCatalog.mime(it) }
        }
    }
}
