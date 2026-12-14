package com.mediavault.app.qa

import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
        val compact = intent.getStringExtra("layout") == "compact"
        val authority = "$packageName.syntheticstatusqa"
        val folder = DocumentsContract.buildTreeDocumentUri(authority, "synthetic")
        enableEdgeToEdge()
        setContent {
            MediaVaultTheme {
                val model: StatusSaverViewModel = hiltViewModel()
                LaunchedEffect(Unit) {
                    if(mode == "folder") model.pickFolder(folder)
                    else model.pickFile(DocumentsContract.buildDocumentUri(authority, mode))
                }
                Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Box(contentAlignment = Alignment.TopCenter) {
                        // Exercise the real layout inside compact constraints without modifying device settings.
                        Box(if (compact) Modifier.sizeIn(maxWidth = 290.dp, maxHeight = 190.dp) else Modifier.fillMaxSize()) {
                            val density = LocalDensity.current
                            CompositionLocalProvider(
                                LocalDensity provides if (compact) Density(density.density, 2f) else density,
                            ) {
                                StatusSaverScreen(viewModel = model, showPickers = false, onBack = { finish() })
                            }
                        }
                    }
                }
            }
        }
    }
}
