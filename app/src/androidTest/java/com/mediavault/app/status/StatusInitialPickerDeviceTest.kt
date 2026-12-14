package com.mediavault.app.status

import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Build
import android.os.SystemClock
import android.provider.DocumentsContract
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

/** Opt in only on an authorized device with cached statuses. Never captures media or confirms a grant. */
class StatusInitialPickerDeviceTest {
    @Test fun opensModernStatusBreadcrumbWithoutGranting() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val params = InstrumentationRegistry.getArguments()
        org.junit.Assume.assumeTrue(params.getString("verifyExistingStatusPicker") == "true")
        val automation = instrumentation.uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        val folder = statusFolderOptions(Build.VERSION.SDK_INT).first()
        val initialUri = DocumentsContract.buildDocumentUri(STATUS_STORAGE_AUTHORITY, folder.initialDocumentId)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            try {
                scenario.onActivity { activity ->
                    val intent = ActivityResultContracts.OpenDocumentTree().createIntent(activity, initialUri)
                    activity.startActivityForResult(intent, 21)
                }
                val end = SystemClock.uptimeMillis() + 7000
                var exactBreadcrumbAndButton = false
                while (SystemClock.uptimeMillis() < end) {
                    val picker = automation.rootInActiveWindow
                    if (picker?.packageName?.toString()?.contains("documentsui") == true) {
                        val pick = picker.findAccessibilityNodeInfosByText("Use this folder")
                            .any { it.text?.toString()?.equals("Use this folder", ignoreCase = true) == true && it.isEnabled }
                        val path = picker.findAccessibilityNodeInfosByText(".Statuses")
                            .any { hasBreadcrumbParent(it) }
                        exactBreadcrumbAndButton = pick && path
                        if (exactBreadcrumbAndButton) break
                    }
                    SystemClock.sleep(200)
                }
                assertTrue("Expected an exact .Statuses picker breadcrumb and an enabled Use this folder button.", exactBreadcrumbAndButton)
            } finally {
                // Cancel instead of granting. Send Back only if the Android picker is still active.
                if (automation.rootInActiveWindow?.packageName?.toString()?.contains("documentsui") == true) {
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(
                        automation.executeShellCommand("input keyevent KEYCODE_BACK"),
                    ).use { it.readBytes() }
                }
            }
        }
    }

    private fun hasBreadcrumbParent(start: AccessibilityNodeInfo): Boolean {
        var node: AccessibilityNodeInfo? = start
        repeat(9) {
            val id = node?.viewIdResourceName.orEmpty().substringAfterLast('/')
            if (id.contains("breadcrumb", ignoreCase = true) || id == "toolbar" || id == "action_bar") {
                return true
            }
            node = node?.parent
        }
        return false
    }
}
