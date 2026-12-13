package com.mediavault.app.status

import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Test

class StatusMediaPolicyTest {
    @Test fun separateScreenOperationsWaitForBlockedCancelledWork() = kotlinx.coroutines.test.runTest {
        val provider = kotlinx.coroutines.CompletableDeferred<Unit>()
        val order = mutableListOf<String>()
        val first = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            statusOperationMutex.withLock { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { provider.await() } }
        }
        first.cancel()
        val next = launch { statusOperationMutex.withLock { order.add("next screen") } }
        runCurrent()
        assertTrue(order.isEmpty())
        provider.complete(Unit)
        runCurrent()
        assertEquals(listOf("next screen"), order)
        next.join()
    }

    @Test fun photoVideoTabsNeverMixOrInventTypes() {
        assertTrue(matchesStatusTab("image/jpeg", false))
        assertFalse(matchesStatusTab("image/jpeg", true))
        assertTrue(matchesStatusTab("video/mp4", true))
        assertFalse(matchesStatusTab("video/mp4", false))
        assertFalse(matchesStatusTab("text/plain", false))
        assertFalse(matchesStatusTab("image/unsupported", false))
    }

    @Test fun cancelledProviderWorkMustFinishBeforeAnotherOperation() = kotlinx.coroutines.test.runTest {
        val provider = kotlinx.coroutines.CompletableDeferred<Unit>()
        val task = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { provider.await() }
        }
        task.cancel()
        assertTrue(task.isCancelled)
        assertFalse(task.isCompleted)
        assertFalse(canStartStatusWork(task))
        provider.complete(Unit)
        runCurrent()
        assertTrue(task.isCompleted)
        assertTrue(canStartStatusWork(task))
        assertTrue(canStartStatusWork(null))
    }
    @Test fun unknownOrOversizeCannotStartPreview() {
        assertFalse(canPreviewStatus(null))
        assertFalse(canPreviewStatus(0))
        assertFalse(canPreviewStatus(STATUS_MAX_BYTES + 1))
        assertTrue(canPreviewStatus(1024))
    }
    @Test fun acceptsOnlySupportedMimeAndBoundedSize() {
        assertTrue(validStatusMetadata("image/jpeg", 1))
        assertTrue(validStatusMetadata("video/mp4", STATUS_MAX_BYTES))
        assertTrue(validStatusMetadata("video/webm", null))
        assertFalse(validStatusMetadata("text/plain", 20))
        assertFalse(validStatusMetadata("image/jpeg", 0))
        assertFalse(validStatusMetadata("image/jpeg", -1))
        assertFalse(validStatusMetadata("image/jpeg", STATUS_MAX_BYTES + 1))
        assertFalse(validStatusMetadata(null, 10))
    }
    @Test fun rejectsRenamedNonMediaAndTruncatedHeaders() {
        assertFalse(statusSignatureMatches("image/jpeg", "not a jpeg".toByteArray()))
        assertFalse(statusSignatureMatches("video/mp4", byteArrayOf()))
        assertFalse(statusSignatureMatches("video/mp4", "ftyp".toByteArray()))
    }
    @Test fun recognizesActualSupportedContainerSignatures() {
        assertTrue(statusSignatureMatches("image/jpeg", byteArrayOf(-1,-40,-1)))
        assertTrue(statusSignatureMatches("image/png", byteArrayOf(-119,80,78,71,13,10,26,10)))
        assertTrue(statusSignatureMatches("image/gif", "GIF89a".toByteArray()))
        assertTrue(statusSignatureMatches("image/webp", "RIFF0000WEBP".toByteArray()))
        assertTrue(statusSignatureMatches("video/mp4", "0000ftypisom".toByteArray()))
        assertTrue(statusSignatureMatches("video/webm", byteArrayOf(26,69,-33,-93)))
    }
    @Test fun streamedCopyPreservesExactBytes() {
        val source = ByteArray(90000) { (it % 127).toByte() }
        val output = ByteArrayOutputStream()
        assertEquals(source.size.toLong(), copyStatusBytes(ByteArrayInputStream(source), output))
        assertArrayEquals(source, output.toByteArray())
    }
    @Test fun rejectsActualOversizeEvenWhenMetadataWasUnknown() {
        val output = ByteArrayOutputStream()
        assertThrows(IOException::class.java) { copyStatusBytes(ByteArrayInputStream(ByteArray(100)), output, 50) }
        assertEquals(0, output.size())
    }
    @Test fun rejectsEmptyStream() {
        assertThrows(IOException::class.java) { copyStatusBytes(ByteArrayInputStream(byteArrayOf()), ByteArrayOutputStream()) }
    }
    @Test fun cancellationStopsBeforeWriting() {
        val output = ByteArrayOutputStream()
        assertThrows(CancellationException::class.java) {
            copyStatusBytes(ByteArrayInputStream(ByteArray(100)), output) { throw CancellationException() }
        }
        assertEquals(0, output.size())
    }
    @Test fun outputNamesCannotReuseUntrustedSourcePaths() {
        assertEquals("Status_token.jpg", statusOutputName("image/jpeg", "../token/"))
        assertEquals("Status_123.webm", statusOutputName("video/webm", "123"))
    }
    @Test fun readsBoundedHeaderWithoutConsumingTheStream() {
        val input = ByteArrayInputStream(ByteArray(40) { it.toByte() }).buffered()
        input.mark(16)
        assertEquals(16, readStatusHeader(input).size)
        input.reset()
        assertEquals(0, input.read())
    }
}
