package com.mediavault.app.qa

import android.database.sqlite.SQLiteDatabase
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Reads only one newly created, explicitly allowlisted test record, never prior or unrelated items. */
class PermittedQueueRecordDeviceTest {
    @Test fun reportFreshSintelQueueResult() {
        val args = InstrumentationRegistry.getArguments()
        val threshold = args.getString("verifySintelQueueSinceMs")?.toLongOrNull()
        assumeTrue(threshold != null && threshold > 0)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertTrue(context.packageName.endsWith(".debug"))
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = manager?.getNetworkCapabilities(manager.activeNetwork)
        val transport = when {
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "wifi"
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "cellular"
            else -> "other_or_unknown"
        }
        val database = context.getDatabasePath("mediavault.db")
        val report = if (!database.exists()) "queue_database_absent" else {
            SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    """SELECT sourceUrl, formatId, status, bytesTransferred, destinationUri, errorMessage
                       FROM download_tasks
                       WHERE sourceMediaId = ? AND createdAtEpochMs >= ?
                       ORDER BY createdAtEpochMs DESC LIMIT 1""",
                    arrayOf("eRsGyueVLvQ", threshold.toString()),
                ).use { cursor ->
                    if (!cursor.moveToFirst()) "no_new_test_record" else {
                        val exact = cursor.getString(0) == "https://www.youtube.com/watch?v=eRsGyueVLvQ"
                        val format = cursor.getString(1).takeIf { it.matches(Regex("""[0-9]+(-drc)?""")) }.orEmpty()
                        val state = cursor.getString(2)
                        val bytes = cursor.getLong(3)
                        val destination = cursor.getString(4)?.let(Uri::parse)
                        val message = cursor.getString(5).orEmpty()
                        val error = when {
                            "source rejected" in message.lowercase() -> "source_rejected"
                            "space" in message.lowercase() -> "storage"
                            "permission" in message.lowercase() -> "permission"
                            message.isBlank() -> "none"
                            else -> "other"
                        }
                        val finalSize = destination?.takeIf { it.scheme == "file" }?.path
                            ?.let(::File)?.canonicalFile?.takeIf {
                                listOfNotNull(context.getExternalFilesDir(null), context.filesDir).any { base ->
                                    it.toPath().startsWith(File(base, "media").canonicalFile.toPath())
                                }
                            }?.length() ?: 0L
                        "exact_canonical_url=$exact format=$format status=$state progress_bytes=$bytes app_private_file_bytes=$finalSize error=$error"
                    }
                }
            }
        }
        instrumentation.sendStatus(0, Bundle().apply { putString("mediavault_queue_diagnostic", "transport=$transport $report") })
    }
}
