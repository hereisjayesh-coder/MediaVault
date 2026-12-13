package com.mediavault.app.status

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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

@Composable
fun StatusSaverCard(viewModel: StatusSaverViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var preview by remember { mutableStateOf(false) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) viewModel.pickFolder(uri) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.pickFile(uri) }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let(viewModel::saveToDocument)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("WhatsApp Status Saver", style = MaterialTheme.typography.titleMedium)
            Text("Save media you have permission to keep. Pick a status folder or a file shared with you. No ads, messages, hidden scanning or remembered folder access.", style = MaterialTheme.typography.bodySmall)
            Text("Android may hide or block .Statuses. If it is unavailable, use Pick file instead. Only the selected folder's first 200 immediate entries are checked; copy limit 50 MB.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { folderPicker.launch(null) }, enabled = !state.busy) { Text("Pick folder") }
                OutlinedButton(onClick = { filePicker.launch(STATUS_MIME_TYPES.toTypedArray()) }, enabled = !state.busy) { Text("Pick file") }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (state.items.isNotEmpty()) {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 180.dp)) {
                    items(state.items, key = { it.uri.toString() }) { item ->
                        TextButton(onClick = { viewModel.select(item) }, enabled = !state.busy) {
                            Text((if (state.selected == item) "Selected: " else "") + item.name, maxLines = 2)
                        }
                    }
                }
            }
            state.selected?.let { item ->
                Text("${item.mime} · ${item.bytes?.let { "${it / 1024} KB" } ?: "size checked while saving"}", style = MaterialTheme.typography.bodySmall)
                if (!canPreviewStatus(item.bytes)) Text("Preview unavailable because the provider did not report a safe size. Save still checks the actual byte limit.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { preview = true }, enabled = !state.busy && canPreviewStatus(item.bytes)) { Text("Preview") }
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= 29) viewModel.saveToGallery()
                        else savePicker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE); type = item.mime
                            putExtra(Intent.EXTRA_TITLE, statusOutputName(item.mime, "copy"))
                        })
                    }, enabled = !state.busy) { Text(if (Build.VERSION.SDK_INT >= 29) "Save to Gallery" else "Save as") }
                }
            }
            if (state.items.isNotEmpty() || state.busy) TextButton(onClick = { preview = false; viewModel.disconnect() }) { Text(if (state.busy) "Cancel / clear selection" else "Clear selection") }
        }
    }
    if (preview) state.selected?.let { item -> StatusPreview(item, onDismiss = { preview = false }) }
}

@Composable
private fun StatusPreview(item: StatusMedia, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.name, maxLines = 2)
                if (item.mime.startsWith("image/")) {
                    AsyncImage(model = ImageRequest.Builder(LocalContext.current).data(item.uri).size(720, 720).build(), contentDescription = "Selected status preview", modifier = Modifier.fillMaxWidth().height(280.dp))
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
                    AndroidView(factory = { video }, modifier = Modifier.fillMaxWidth().height(240.dp))
                    if (error) Text("This device could not preview the selected video.")
                }
                TextButton(onClick = onDismiss) { Text("Close preview") }
            }
        }
    }
}
