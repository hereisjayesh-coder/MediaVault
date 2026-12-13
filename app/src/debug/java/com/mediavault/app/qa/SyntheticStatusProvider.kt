package com.mediavault.app.qa

import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaCodec
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.provider.DocumentsContract
import com.mediavault.app.BuildConfig
import java.io.File
import java.io.FileNotFoundException
import java.nio.ByteBuffer

/** Non-exported, debug-only provider. Never enumerates storage or accepts filesystem paths. */
class SyntheticStatusProvider : ContentProvider() {
    override fun onCreate() = BuildConfig.DEBUG
    private val documentColumns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_FLAGS)
    private fun requireDebug() { check(BuildConfig.DEBUG && requireNotNull(context).packageName.endsWith(".debug")) }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        requireDebug()
        val segments = uri.pathSegments
        return if (segments.lastOrNull() == "children") queryChildDocuments(segments.getOrNull(segments.size - 2) ?: "", projection, sortOrder)
        else queryDocument(DocumentsContract.getDocumentId(uri), projection)
    }
    override fun getType(uri: Uri): String = SyntheticStatusCatalog.mime(DocumentsContract.getDocumentId(uri))
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = openDocument(DocumentsContract.getDocumentId(uri), mode, null)
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("Read-only generated fixtures")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read-only generated fixtures")
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("Read-only generated fixtures")

    private fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        requireDebug()
        val columns = projection ?: documentColumns
        return MatrixCursor(columns).apply { addSyntheticRow(this, columns, documentId) }
    }
    private fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        requireDebug()
        require(parentDocumentId == "synthetic") { "Unknown synthetic folder" }
        val columns = projection ?: documentColumns
        return MatrixCursor(columns).apply { SyntheticStatusCatalog.ids.forEach { addSyntheticRow(this, columns, it) } }
    }
    private fun addSyntheticRow(cursor: MatrixCursor, columns: Array<out String>, id: String) {
        val folder = id == "synthetic"
        val mime = if(folder) Document.MIME_TYPE_DIR else SyntheticStatusCatalog.mime(id)
        val file = if(folder) null else fixture(id)
        cursor.addRow(columns.map { when(it) {
            Document.COLUMN_DOCUMENT_ID -> id
            Document.COLUMN_DISPLAY_NAME -> if(folder) "Generated QA fixtures" else "MediaVault_QA_generated.$id"
            Document.COLUMN_MIME_TYPE -> mime
            Document.COLUMN_SIZE -> file?.length()
            Document.COLUMN_FLAGS -> 0
            else -> null
        } }.toTypedArray<Any?>())
    }
    private fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        requireDebug(); require(mode == "r") { "Synthetic fixtures are read-only" }; signal?.throwIfCanceled()
        return ParcelFileDescriptor.open(fixture(documentId), ParcelFileDescriptor.MODE_READ_ONLY)
    }
    @Synchronized private fun fixture(id: String): File {
        SyntheticStatusCatalog.mime(id) // Reject unknown IDs before any file access.
        val ctx = requireNotNull(context)
        val directory = File(ctx.cacheDir, "generated-status-qa").apply { mkdirs() }
        val output = File(directory, "generated.$id")
        val ready = File(directory, "generated.$id.ready")
        if (ready.isFile && output.isFile && output.length() in 1..1_000_000) return output
        if (id == "png") {
            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            try {
                for(y in 0 until 96) for(x in 0 until 96) bitmap.setPixel(x, y, if ((x/16+y/16)%2==0) Color.rgb(30,90,210) else Color.rgb(255,220,70))
                output.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally { bitmap.recycle() }
        } else {
            // Remux only the generated asset's H.264 video, no transcoding or external/media access.
            val source = File(directory, "generated-source.mkv")
            if (!source.isFile || source.length() != 96388L) ctx.assets.open("MediaVault_Multitrack_QA.mkv").use { input -> source.outputStream().use { input.copyTo(it) } }
            val extractor = MediaExtractor()
            var muxer: MediaMuxer? = null
            var started = false
            try {
                extractor.setDataSource(source.absolutePath)
                val track = (0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
                extractor.selectTrack(track)
                muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val destination = muxer.addTrack(extractor.getTrackFormat(track)); muxer.start(); started = true
                val buffer = ByteBuffer.allocate(256 * 1024)
                val info = MediaCodec.BufferInfo()
                var samples = 0
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if(size < 0) break
                    check(++samples <= 1000 && size <= buffer.capacity()) { "Synthetic clip exceeded QA bounds" }
                    info.set(0, size, extractor.sampleTime, if(extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(destination, buffer, info)
                    extractor.advance()
                }
                check(samples > 0); muxer.stop(); started = false
            } finally {
                if(started) runCatching { muxer?.stop() }
                muxer?.release(); extractor.release()
            }
        }
        check(output.length() in 1..1_000_000) { "Synthetic output exceeded size bounds" }
        ready.writeText("generated-v1")
        return output
    }
}

internal object SyntheticStatusCatalog {
    val ids = listOf("png", "mp4")
    fun mime(id: String): String = when(id) {
        "png" -> "image/png"
        "mp4" -> "video/mp4"
        else -> throw FileNotFoundException("Unknown generated fixture")
    }
}
