package com.stillcent.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.stillcent.data.repository.SmsIngestionRepository
import com.stillcent.notifications.MonitoredAppsRepository
import com.stillcent.notifications.NotificationIngestionBridge
import com.stillcent.notifications.NotificationPayloadExtractor
import com.stillcent.pipeline.AlertSourcePreferences
import com.stillcent.pipeline.AutomaticProcessingPreferences
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Debug-only broadcast receiver that injects a synthetic payment notification
 * directly into [NotificationIngestionBridge] for local testing on emulators,
 * physical devices, and apksim without requiring external payment apps.
 *
 * Example:
 * ```
 * adb shell am broadcast -a com.stillcent.debug.MOCK_NOTIFICATION \
 *   -n com.stillcent/.debug.DebugMockNotificationReceiver \
 *   --es package com.google.android.apps.nbu.paisa.user \
 *   --es title "MANISH SATISH ARADWAD paid you ₹10.00" \
 *   --es text "Tap to view."
 * ```
 */
class DebugMockNotificationReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface DebugNotificationEntryPoint {
        fun monitoredAppsRepository(): MonitoredAppsRepository
        fun notificationIngestionBridge(): NotificationIngestionBridge
        fun smsIngestionRepository(): SmsIngestionRepository
        fun alertSourcePreferences(): AlertSourcePreferences
        fun automaticProcessingPreferences(): AutomaticProcessingPreferences
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MOCK_NOTIFICATION) return
        val pkg = intent.getStringExtra(EXTRA_PACKAGE)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_GPAY_PACKAGE
        val title = intent.getStringExtra(EXTRA_TITLE)
            ?: "MANISH SATISH ARADWAD paid you ₹10.00"
        val text = intent.getStringExtra(EXTRA_TEXT)
            ?: "Tap to view."
        val key = intent.getStringExtra(EXTRA_KEY)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "debug:$pkg:${UUID.randomUUID()}"
        val now = System.currentTimeMillis()

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    DebugNotificationEntryPoint::class.java
                )
                val monitoredRepo = entryPoint.monitoredAppsRepository()
                if (monitoredRepo.getEntry(pkg)?.enabled != true) {
                    monitoredRepo.setAppEnabled(pkg, true)
                }
                val raw = NotificationPayloadExtractor.RawPayload(
                    packageName = pkg,
                    notificationKey = key,
                    postTime = now,
                    flags = 0,
                    category = null,
                    title = title,
                    bigText = null,
                    text = text,
                    subText = null
                )
                val outcome = entryPoint.notificationIngestionBridge().ingestRawPayload(
                    raw = raw,
                    forceManualSyncOnly = false
                )
                Log.i(TAG, "Injected mock notification ($pkg): outcome=$outcome")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inject mock notification", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MOCK_NOTIFICATION = "com.stillcent.debug.MOCK_NOTIFICATION"
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val EXTRA_KEY = "key"
        private const val DEFAULT_GPAY_PACKAGE = "com.google.android.apps.nbu.paisa.user"
        private const val TAG = "DebugMockNotif"
    }
}
