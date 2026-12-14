package com.mediavault.app.status

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.DocumentsContract
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val thumbnailSlots = Semaphore(2)

@Composable
fun StatusSaverScreen(viewModel: StatusSaverViewModel = hiltViewModel(), showPickers: Boolean = true, onBack: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var preview by remember { mutableStateOf(false) }
    var videoTab by rememberSaveable { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel, showPickers) { if(showPickers) viewModel.restoreConnection() }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) viewModel.connectFolder(uri) }
    val statusFolders = remember { statusFolderOptions(Build.VERSION.SDK_INT) }
    val openStatusFolder: (StatusFolder) -> Unit = { folder ->
        try {
            folderPicker.launch(DocumentsContract.buildDocumentUri(STATUS_STORAGE_AUTHORITY, folder.initialDocumentId))
        } catch (_: android.content.ActivityNotFoundException) {
            viewModel.showMessage("This phone has no Android folder picker. Try Choose a file instead.")
            more = true
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { viewModel.pickFile(uri); videoTab = false } }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let(viewModel::saveToDocument)
    }
    LaunchedEffect(state.items) {
        if (state.items.size == 1) videoTab = state.items.first().mime.startsWith("video/")
    }
    val save: () -> Unit = {
        state.selected?.let { item ->
            preview = false
            if (Build.VERSION.SDK_INT >= 29) viewModel.saveToGallery()
            else savePicker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = item.mime
                putExtra(Intent.EXTRA_TITLE, statusOutputName(item.mime, "copy"))
            })
        }
    }
    val share: () -> Unit = {
        state.selected?.let { item ->
            preview = false
            try {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = item.mime
                    putExtra(Intent.EXTRA_STREAM, item.uri)
                    clipData = ClipData.newRawUri("Selected status", item.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, "Share selected status"))
            } catch (_: Exception) { viewModel.showMessage("Could not open sharing. Choose the file again, or save a copy first.") }
        }
    }
    val visible = state.items.filter { matchesStatusTab(it.mime, videoTab) }
    StatusGalleryGrid {
        item(key = "controls", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Text("WhatsApp Status", style = MaterialTheme.typography.titleLarge)
                }
                if (showPickers) {
                    if (!state.connected) {
                        Button(onClick = { openStatusFolder(statusFolders.first()) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Connect WhatsApp") }
                        Text("Tap Use this folder when Android opens .Statuses. You only need to connect once.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        StatusActionRow {
                            OutlinedButton(onClick = viewModel::refreshFolder, enabled = !state.busy) { Text("Refresh") }
                            TextButton(onClick = viewModel::disconnectFolder, enabled = !state.busy) { Text("Disconnect") }
                        }
                    }
                    TextButton(onClick = { more = !more }) { Text(if(more) "Hide help" else "Need help connecting?") }
                    if (more) {
                        Text("If Android shows a different folder, cancel. View a status in WhatsApp first, then try again. On some phones Android hides this folder.", style = MaterialTheme.typography.bodySmall)
                        if (!state.connected) {
                            statusFolders.drop(1).forEach { folder ->
                                TextButton(onClick = { openStatusFolder(folder) }, enabled = !state.busy) { Text(folder.label) }
                            }
                        }
                        Text("Can't open .Statuses? Ask the sender to share the photo or video, then pick just that file.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { filePicker.launch(STATUS_MIME_TYPES.toTypedArray()) }, enabled = !state.busy) { Text("Choose a file instead") }
                    }
                }
                if (state.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); TextButton(onClick = viewModel::disconnect) { Text("Cancel") } }
                state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                TabRow(selectedTabIndex = if(videoTab) 1 else 0) {
                    Tab(selected = !videoTab, onClick = { videoTab = false; viewModel.clearSelected() }, enabled = !state.busy, text = { Text("Photos") })
                    Tab(selected = videoTab, onClick = { videoTab = true; viewModel.clearSelected() }, enabled = !state.busy, text = { Text("Videos") })
                }
            }
        }
        if (visible.isEmpty()) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    Text(if(state.busy) "Loading..." else if(!showPickers) "No generated items loaded." else if(state.connected || state.items.isNotEmpty()) "No ${if(videoTab) "videos" else "photos"} here. Try Refresh or choose a file." else "Connect to see your photos and videos.")
                }
            }
        } else {
            items(visible, key = { it.uri.toString() }) { item ->
                Card(onClick = { viewModel.select(item); preview = canPreviewStatus(item.bytes); if(!preview) viewModel.showMessage("Preview is unavailable because the file size is unknown. You can still save or share the selected file.") }, enabled = !state.busy) {
                    StatusThumbnail(item)
                    Text(item.name, modifier = Modifier.padding(6.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
        if (state.selected != null && !preview) {
            item(key = "actions", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text("Selected: ${state.selected!!.name}", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    StatusActionRow {
                        FilledTonalButton(onClick = save, enabled = !state.busy, modifier = Modifier.heightIn(min = 56.dp)) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp)); Text("Save") }
                        FilledTonalButton(onClick = share, enabled = !state.busy, modifier = Modifier.heightIn(min = 56.dp)) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text("Share") }
                    }
                }
            }
        }
        item(key = "privacy", span = { GridItemSpan(maxLineSpan) }) {
            Text("Offline for files on your phone. No ads. Save only with permission.", style = MaterialTheme.typography.labelSmall)
        }
    }
    if (preview) state.selected?.let { StatusPreview(it, { preview = false }, save, share, state.busy) }
}

@Composable
internal fun StatusGalleryGrid(modifier: Modifier = Modifier, content: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(100.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatusActionRow(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun StatusThumbnail(item: StatusMedia) {
    val context = LocalContext.current
    Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
        Icon(if(item.mime.startsWith("video/")) Icons.Default.PlayCircle else Icons.Default.Photo, contentDescription = "Preview ${item.name}", modifier = Modifier.size(40.dp))
        if (canPreviewStatus(item.bytes)) {
            if(item.mime.startsWith("image/")) AsyncImage(model = ImageRequest.Builder(context).data(item.uri).size(240,240).build(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else if(Build.VERSION.SDK_INT >= 27) {
                val bitmap by produceState<Bitmap?>(null, item.uri) {
                    value = withContext(Dispatchers.IO) { thumbnailSlots.withPermit {
                        var retriever: MediaMetadataRetriever? = null
                        try { retriever = MediaMetadataRetriever(); retriever.setDataSource(context, item.uri); retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 240, 180) }
                        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (_: Exception) { null }
                        finally { runCatching { retriever?.release() } }
                    } }
                }
                bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Icon(Icons.Default.PlayCircle, "Video", modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp))
            }
        }
    }
}

@Composable
private fun StatusPreview(item: StatusMedia, onDismiss: () -> Unit, onSave: () -> Unit, onShare: () -> Unit, busy: Boolean) {
    val previewHeight = (LocalConfiguration.current.screenHeightDp * 0.55f).coerceIn(72f, 280f).dp
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.85f).dp).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.name, maxLines = 2)
                if (item.mime.startsWith("image/")) {
                    AsyncImage(model = ImageRequest.Builder(LocalContext.current).data(item.uri).size(720, 720).build(), contentDescription = "Selected status preview", modifier = Modifier.fillMaxWidth().height(previewHeight))
                } else {
                    val context = LocalContext.current
                    val lifecycle = LocalLifecycleOwner.current.lifecycle
                    var error by remember { mutableStateOf(false) }
                    val video = remember(item.uri) { VideoView(context).apply {
                        setVideoURI(item.uri)
                        setMediaController(MediaController(context).also { it.setAnchorView(this) })
                        setOnPreparedListener { seekTo(1) } // Preview is paused until user starts it.
                        setOnErrorListener { _, _, _ -> error = true; true }
                    } }
                    DisposableEffect(video, lifecycle) {
                        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) video.pause() }
                        lifecycle.addObserver(observer)
                        onDispose { lifecycle.removeObserver(observer); video.stopPlayback() }
                    }
                    AndroidView(factory = { video }, modifier = Modifier.fillMaxWidth().height(previewHeight))
                    if (error) Text("This device could not preview the selected video.")
                }
                StatusActionRow {
                    FilledTonalButton(onClick = onSave, enabled = !busy, modifier = Modifier.heightIn(min = 56.dp)) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp)); Text("Save") }
                    FilledTonalButton(onClick = onShare, enabled = !busy, modifier = Modifier.heightIn(min = 56.dp)) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text("Share") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    }
}
