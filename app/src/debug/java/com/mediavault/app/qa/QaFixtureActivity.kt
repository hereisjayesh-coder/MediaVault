package com.mediavault.app.qa

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.mediavault.app.BuildConfig
import com.mediavault.app.MainActivity
import com.mediavault.core.database.dao.MediaItemDao
import com.mediavault.core.database.entity.MediaItemEntity
import com.mediavault.core.model.MediaType
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Debug-source-set only. Fixed generated asset, no caller-provided paths/URIs or storage reads. */
@AndroidEntryPoint
class QaFixtureActivity : ComponentActivity() {
    @Inject lateinit var mediaItems: MediaItemDao

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.DEBUG || !packageName.endsWith(".debug")) { finish(); return }
        lifecycleScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val directory = File(filesDir, "generated-qa").apply { mkdirs() }
                    val file = File(directory, "MediaVault_Multitrack_QA.mkv")
                    val expected = "c0695889d294b38d8fa1574420e375ff1346491110c251aca54a17bb542cf8ed"
                    fun verified(): Boolean = file.isFile && file.length() == 96388L &&
                        java.security.MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) } == expected
                    if (!verified()) assets.open("MediaVault_Multitrack_QA.mkv").use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    }
                    check(verified()) { "Generated fixture checksum mismatch" }
                    mediaItems.upsert(MediaItemEntity(
                        id = "generated-multitrack-qa-v1", title = "QA - Generated multilingual test (14 seconds)",
                        mediaUri = Uri.fromFile(file).toString(), mediaType = MediaType.VIDEO,
                        durationMs = 14_000L, sizeBytes = file.length(), container = "mkv",
                        isImported = false, sourceDownloadTaskId = null, lastPlaybackPositionMs = 0,
                        isFavorite = false, addedAtEpochMs = System.currentTimeMillis(),
                    ))
                }
            }
            Toast.makeText(this@QaFixtureActivity,
                if (outcome.isSuccess) "Generated QA clip is in Library" else "QA fixture unavailable: ${outcome.exceptionOrNull()?.message}",
                Toast.LENGTH_LONG).show()
            if (outcome.isSuccess) startActivity(Intent(this@QaFixtureActivity, MainActivity::class.java))
            finish()
        }
    }
}
