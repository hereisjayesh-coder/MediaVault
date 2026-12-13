package com.mediavault.app.status

import java.io.InputStream
import java.io.OutputStream
import java.io.IOException

internal const val STATUS_MAX_BYTES = 50L * 1024 * 1024
internal const val STATUS_SCAN_LIMIT = 200
internal val STATUS_MIME_TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/gif", "video/mp4", "video/webm")
internal fun validStatusMetadata(mime: String?, size: Long?): Boolean =
    mime in STATUS_MIME_TYPES && (size == null || size in 1..STATUS_MAX_BYTES)

internal fun statusSignatureMatches(mime: String, header: ByteArray): Boolean {
    fun ascii(start: Int, text: String) = header.size >= start + text.length &&
        text.indices.all { header[start + it].toInt() and 255 == text[it].code }
    return when (mime) {
        "image/jpeg" -> header.size >= 3 && header[0] == 0xff.toByte() && header[1] == 0xd8.toByte() && header[2] == 0xff.toByte()
        "image/png" -> header.size >= 8 && header.take(8) == listOf(137,80,78,71,13,10,26,10).map { it.toByte() }
        "image/gif" -> ascii(0,"GIF87a") || ascii(0,"GIF89a")
        "image/webp" -> ascii(0,"RIFF") && ascii(8,"WEBP")
        "video/mp4" -> ascii(4,"ftyp")
        "video/webm" -> header.size >= 4 && header.take(4) == listOf(0x1a,0x45,0xdf,0xa3).map { it.toByte() }
        else -> false
    }
}

/** Fixed buffer; actual byte limit is enforced even when provider size is missing or false. */
internal fun copyStatusBytes(input: InputStream, output: OutputStream, maxBytes: Long = STATUS_MAX_BYTES, checkCancelled: () -> Unit = {}): Long {
    val buffer = ByteArray(32 * 1024)
    var total = 0L
    while (true) {
        checkCancelled()
        val count = input.read(buffer)
        if (count == -1) break
        if (count == 0) throw IOException("The selected provider stopped returning media data.")
        if (total + count > maxBytes) throw IOException("This status exceeds the 50 MB save limit.")
        output.write(buffer, 0, count)
        total += count
    }
    if (total == 0L) throw IOException("The selected media is empty.")
    return total
}

internal fun statusOutputName(mime: String, token: String): String =
    "Status_${token.filter { it.isLetterOrDigit() }}." + when (mime) {
        "image/jpeg" -> "jpg"; "image/png" -> "png"; "image/gif" -> "gif"
        "image/webp" -> "webp"; "video/webm" -> "webm"; else -> "mp4"
    }

internal fun readStatusHeader(input: InputStream): ByteArray {
    val header = ByteArray(16)
    var count = 0
    while (count < header.size) {
        val read = input.read(header, count, header.size - count)
        if (read <= 0) break
        count += read
    }
    return header.copyOf(count)
}

/** A cancelled provider call may still be blocked; never admit overlapping replacement work. */
internal fun canStartStatusWork(previous: kotlinx.coroutines.Job?): Boolean = previous == null || previous.isCompleted
internal fun canPreviewStatus(size: Long?): Boolean = size != null && size in 1..STATUS_MAX_BYTES

internal fun matchesStatusTab(mime: String, videos: Boolean): Boolean = mime in STATUS_MIME_TYPES && mime.startsWith(if (videos) "video/" else "image/")

/** Also serializes provider operations across screen/ViewModel recreation. */
internal val statusOperationMutex = kotlinx.coroutines.sync.Mutex()
