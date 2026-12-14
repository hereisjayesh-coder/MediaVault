package com.mediavault.app.status

import android.content.Intent
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.UUID

data class StatusMedia(val uri: Uri, val name: String, val mime: String, val bytes: Long?)
data class StatusSaverState(val items: List<StatusMedia> = emptyList(), val selected: StatusMedia? = null,
    val busy: Boolean = false, val message: String? = null, val connected: Boolean = false)

/** Explicit picker URIs only. Folder read grant is remembered only after Connect; never background scanned. */
@HiltViewModel
class StatusSaverViewModel @Inject constructor(@ApplicationContext private val context: Context) : ViewModel() {
    private val resolver get() = context.contentResolver
    private val mutable = MutableStateFlow(StatusSaverState())
    val state = mutable.asStateFlow()
    private var work: Job? = null
    private var generation = 0L
    private val connection get() = context.getSharedPreferences("status_connection", Context.MODE_PRIVATE)
    private var restored = false
    fun showMessage(message: String) { mutable.update { it.copy(message = message) } }
    fun restoreConnection() {
        if (restored || mutable.value.busy || !canStartStatusWork(work)) return
        restored = true
        runWork {
            val stored = withContext(Dispatchers.IO) {
                val value = connection.getString("folder_uri", null)
                if (value != null && !resolver.persistedUriPermissions.any { it.uri.toString() == value && it.isReadPermission }) {
                    connection.edit().remove("folder_uri").apply()
                    throw SecurityException("Folder grant was revoked")
                }
                value
            }
            if (stored != null) { mutable.update { it.copy(connected = true) }; loadConnectedStatusFolder(Uri.parse(stored)) }
        }
    }
    private fun requireStatusFolder(tree: Uri) {
        val id = tree.takeIf {
            it.scheme == "content" && it.pathSegments.size == 2 && it.pathSegments.firstOrNull() == "tree"
        }?.let { runCatching { DocumentsContract.getTreeDocumentId(it) }.getOrNull() }
        require(isStatusFolderDocument(tree.authority, id)) {
            "Only the WhatsApp .Statuses folder can be connected. Back out if Android shows a different folder, or choose a single file instead."
        }
    }

    fun connectFolder(tree: Uri) = runWork {
        withContext(Dispatchers.IO) {
            requireStatusFolder(tree)
            val old = connection.getString("folder_uri", null)
            check(old == null || old == tree.toString()) { "Disconnect your current folder before connecting another." }
            resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                check(connection.edit().putString("folder_uri", tree.toString()).commit()) { "Could not remember this folder. Try again when storage is available." }
            } catch (error: Exception) {
                if (old == null) runCatching { resolver.releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                throw error
            }
        }
        mutable.update { it.copy(connected = true) }
        loadConnectedStatusFolder(tree)
    }
    fun refreshFolder() = runWork {
        val stored = withContext(Dispatchers.IO) { connection.getString("folder_uri", null) }
        if (stored != null) loadConnectedStatusFolder(Uri.parse(stored))
    }
    fun disconnectFolder() = runWork {
        withContext(Dispatchers.IO) {
            val stored = connection.getString("folder_uri", null)
            if (stored != null) {
                try { resolver.releasePersistableUriPermission(Uri.parse(stored), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                catch (_: SecurityException) { /* Verify whether already revoked below. */ }
                check(!resolver.persistedUriPermissions.any { it.uri.toString() == stored && it.isReadPermission }) { "Android has not released the folder yet. Try Disconnect again." }
            }
            check(connection.edit().remove("folder_uri").commit()) { "Access was released, but the local connection record could not be cleared. Try Disconnect again." }
        }
        mutable.value = StatusSaverState(message = "Disconnected. Saved copies are unchanged.")
    }
    fun clearSelected() { if (!mutable.value.busy) mutable.update { it.copy(selected = null) } }

    fun disconnect() {
        generation++
        val pending = !canStartStatusWork(work)
        mutable.value = StatusSaverState(busy = pending, connected = mutable.value.connected, message = if (pending)
            "Cancellation requested; waiting for the provider. A gallery copy already finishing may still be saved. No source is changed."
            else "Selection cleared. Saved copies are unchanged.")
        // Set busy before cancellation: an immediately completing job can run finally inline.
        work?.cancel()
    }
    fun select(item: StatusMedia) { if (!mutable.value.busy && item in mutable.value.items) mutable.update { it.copy(selected = item, message = null) } }
    private fun runWork(block: suspend () -> Unit) {
        if (mutable.value.busy || !canStartStatusWork(work)) return
        val token = ++generation
        mutable.update { it.copy(busy = true, message = null) }
        work = viewModelScope.launch {
            try { statusOperationMutex.withLock { currentCoroutineContext().ensureActive(); block() } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { if (generation == token) mutable.update { it.copy(message = when (error) {
                is SecurityException -> "Access expired or was denied. Pick the file or folder again. No source was changed."
                else -> error.message ?: "Could not read or save this selection. No source was changed."
            }) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun pickFile(uri: Uri) = runWork {
        val item = withContext(Dispatchers.IO) { readFile(uri) }
        mutable.update { it.copy(items = listOf(item), selected = item, message = "Preview the selected media, then choose Save. Only save with the creator's permission.") }
    }
    fun pickFolder(tree: Uri) = runWork { loadFolder(tree) }
    private suspend fun loadConnectedStatusFolder(tree: Uri) {
        try {
            requireStatusFolder(tree)
        } catch (_: IllegalArgumentException) {
            showMessage("This saved connection is not a WhatsApp status folder. Disconnect it, then connect WhatsApp again.")
            return
        }
        loadFolder(tree)
    }

    private suspend fun loadFolder(tree: Uri) {
        val result = withContext(Dispatchers.IO) {
            require(tree.scheme == "content" && DocumentsContract.isTreeUri(tree)) { "Choose a folder using the system picker." }
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val list = mutableListOf<StatusMedia>()
            var examined = 0
            resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { cursor ->
                while (examined < STATUS_SCAN_LIMIT && cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive(); examined++
                    val mime = cursor.getString(2)
                    val size = if (cursor.isNull(3)) null else cursor.getLong(3)
                    if (validStatusMetadata(mime, size)) list += StatusMedia(DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0)), cursor.getString(1) ?: "Selected media", mime, size)
                }
            } ?: throw IOException("The selected provider could not list this folder.")
            list.distinctBy { it.uri } to examined
        }
        mutable.update { it.copy(items = result.first, selected = null, message =
            "${result.first.size} photos and videos found.${if (result.second == STATUS_SCAN_LIMIT) " Showing the first 200 folder entries." else ""}") }
    }
    private fun readFile(uri: Uri): StatusMedia {
        require(uri.scheme == "content") { "Choose media using the system file picker." }
        val mime = resolver.getType(uri)
        var name = "Selected media"
        var size: Long? = null
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) { name = it.getString(0) ?: name; size = if (it.isNull(1)) null else it.getLong(1) }
        }
        require(validStatusMetadata(mime, size)) { "Choose a non-empty JPG, PNG, WEBP, GIF, MP4 or WEBM up to 50 MB. This file is unavailable or unsupported." }
        return StatusMedia(uri, name, requireNotNull(mime), size)
    }
    fun saveToGallery() {
        if (Build.VERSION.SDK_INT < 29) return
        val selected = mutable.value.selected ?: return
        runWork {
            withContext(Dispatchers.IO) {
                // Re-read just this selected URI; it can have changed since preview.
                val item = readFile(selected.uri)
                val coroutine = currentCoroutineContext()
                resolver.openInputStream(item.uri)?.buffered()?.use { input ->
                    input.mark(16)
                    val header = readStatusHeader(input)
                    input.reset()
                    require(statusSignatureMatches(item.mime, header)) { "The selected file content does not match its declared media type." }
                    coroutine.ensureActive()
                    val video = item.mime.startsWith("video/")
                    val collection = if (video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, statusOutputName(item.mime, UUID.randomUUID().toString()))
                        put(MediaStore.MediaColumns.MIME_TYPE, item.mime)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, if (video) "Movies/MediaVault Status" else "Pictures/MediaVault Status")
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val destination = resolver.insert(collection, values) ?: throw IOException("Could not create the gallery copy.")
                    try {
                        resolver.openOutputStream(destination, "w")?.use { output -> copyStatusBytes(input, output) { coroutine.ensureActive() } }
                            ?: throw IOException("Could not open the gallery copy.")
                        coroutine.ensureActive()
                        check(resolver.update(destination, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1) { "Could not publish the gallery copy." }
                    } catch (error: Throwable) {
                        // Roll back ONLY the exact new pending row allocated by this operation, never the source.
                        runCatching { resolver.delete(destination, null, null) }
                        throw error
                    }
                } ?: throw IOException("The selected media can no longer be opened.")
            }
            mutable.update { it.copy(message = "Saved a local copy to Gallery / MediaVault Status. The source is unchanged.") }
        }
    }
    /** API26-28: user-chosen Save As, no broad legacy storage permission. */
    fun saveToDocument(destination: Uri) {
        val selected = mutable.value.selected ?: return
        runWork {
            withContext(Dispatchers.IO) {
                require(destination.scheme == "content" && destination != selected.uri) { "Choose a new destination file." }
                val item = readFile(selected.uri)
                val coroutine = currentCoroutineContext()
                resolver.openInputStream(item.uri)?.buffered()?.use { input ->
                    input.mark(16); val header = readStatusHeader(input); input.reset()
                    require(statusSignatureMatches(item.mime, header)) { "The selected file content does not match its declared media type." }
                    resolver.openOutputStream(destination, "w")?.use { output -> copyStatusBytes(input, output) { coroutine.ensureActive() } }
                        ?: throw IOException("Could not write the selected destination.")
                } ?: throw IOException("Could not read selected media.")
            }
            mutable.update { it.copy(message = "Copy saved to your chosen location. Gallery visibility depends on that provider. Source unchanged.") }
        }
    }
}
