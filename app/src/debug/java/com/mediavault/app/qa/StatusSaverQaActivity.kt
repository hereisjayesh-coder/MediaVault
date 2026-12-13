package com.mediavault.app.qa

import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mediavault.app.BuildConfig
import com.mediavault.app.status.StatusSaverScreen
import com.mediavault.app.status.StatusSaverViewModel
import com.mediavault.app.ui.theme.MediaVaultTheme
import dagger.hilt.android.AndroidEntryPoint

/** DUMP-protected explicit entry; accepts only an enum, never caller paths or URIs. */
@AndroidEntryPoint
class StatusSaverQaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.DEBUG || !packageName.endsWith(".debug")) { finish(); return }
        val mode = intent.getStringExtra("fixture").takeIf { it in listOf("png", "mp4", "folder") } ?: "folder"
        val authority = "$packageName.syntheticstatusqa"
        val folder = DocumentsContract.buildTreeDocumentUri(authority, "synthetic")
        setContent {
            MediaVaultTheme {
                val model: StatusSaverViewModel = hiltViewModel()
                LaunchedEffect(Unit) {
                    if(mode == "folder") model.pickFolder(folder)
                    else model.pickFile(DocumentsContract.buildDocumentUri(authority, mode))
                }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Synthetic Status Saver QA", style = MaterialTheme.typography.titleLarge)
                        Text("Only app-generated checkerboard PNG and silent video. No personal storage is browsed. Save creates one new uniquely named gallery copy; nothing is deleted.")
                        Box(Modifier.weight(1f)) { StatusSaverScreen(viewModel = model, showPickers = false, onBack = { finish() }) }
                        TextButton(onClick = { model.pickFolder(folder) }) { Text("Reload generated folder") }
                    }
                }
            }
        }
    }
}
