package com.mediavault.app.qa

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import com.mediavault.core.domain.extractor.ExtractionEvent
import com.mediavault.core.domain.extractor.ExtractionRequest
import com.mediavault.core.extractor.ytdlp.YtDlpExtractorEngine
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Explicit opt-in; use only Blender's openly licensed Sintel, one exact native format, app cache only. */
class PermittedExtractorNetworkTest {
    @Test fun downloadNativeSintel250() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("verifyPermittedNetwork") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertTrue("Run only in the separate debug app", context.packageName.endsWith(".debug"))
        val engine = YtDlpExtractorEngine(context)
        val id = "sintel-diagnostic-${UUID.randomUUID()}"
        val destination = File(context.cacheDir, "permitted-network-qa/$id.webm")
        val result = withTimeout(65000) {
            engine.download(ExtractionRequest(id, "https://www.youtube.com/watch?v=eRsGyueVLvQ", "250", destination.path))
                .first { it is ExtractionEvent.Failed || it is ExtractionEvent.Completed }
        }
        val category = when (result) {
            is ExtractionEvent.Completed -> {
                val header = File(result.outputPath).inputStream().use { it.readNBytes(4) }
                if (header.contentEquals(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()))) "completed_valid_webm" else "unexpected_file_header"
            }
            is ExtractionEvent.Failed -> {
                // Keep URLs, headers, account data and raw exception messages out of all output.
                val message = result.cause?.message.orEmpty()
                Regex("""(?i)HTTP(?: Error| status)?\s+(\d{3})""").find(message)?.groupValues?.get(1)?.let { "http_$it" }
                    ?: when {
                        "Requested format" in message -> "exact_format_unavailable"
                        "fragment" in message.lowercase() -> "fragment_unavailable"
                        "timed out" in message.lowercase() -> "network_timeout"
                        else -> "transfer_failed_other"
                    }
            }
            else -> error("Expected a terminal extraction event")
        }
        instrumentation.sendStatus(0, Bundle().apply {
            putString("mediavault_diagnostic", "yt-dlp=${engine.engineVersion} fixture=Sintel format=250 outcome=$category bytes=${destination.length()}")
        })
    }
}
