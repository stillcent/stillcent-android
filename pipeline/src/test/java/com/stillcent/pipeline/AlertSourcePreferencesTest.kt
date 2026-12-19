package com.stillcent.pipeline

import android.app.Application
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AlertSourcePreferencesTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `deletion epoch and erase fence reset channel flags cleanly`() {
        val prefs = context.getSharedPreferences("alert_src_${System.nanoTime()}", Context.MODE_PRIVATE)
        val alertPrefs = AlertSourcePreferences(prefs, defaultBankSmsEnabled = false)

        assertFalse(alertPrefs.bankSmsEnabled.value)
        assertTrue(alertPrefs.appNotificationsEnabled.value)

        alertPrefs.setBankSmsEnabled(true)
        assertTrue(alertPrefs.bankSmsEnabled.value)

        alertPrefs.incrementSensitiveRedactionCount()
        assertEquals(1, alertPrefs.sensitiveRedactionCount.value)

        val epoch1 = alertPrefs.bumpDeletionEpoch()
        assertEquals(1L, epoch1)

        alertPrefs.resetForLocalErase()
        assertFalse(alertPrefs.bankSmsEnabled.value)
        assertTrue(alertPrefs.appNotificationsEnabled.value)
        assertEquals(0, alertPrefs.sensitiveRedactionCount.value)
    }

    @Test
    fun `applyDefaultForCurrencyIfUnset sets currency default and respects explicit override`() {
        val prefs = context.getSharedPreferences("alert_src_curr_${System.nanoTime()}", Context.MODE_PRIVATE)
        val alertPrefs = AlertSourcePreferences(prefs, defaultBankSmsEnabled = false)

        alertPrefs.applyDefaultForCurrencyIfUnset("INR")
        assertTrue(alertPrefs.bankSmsEnabled.value)
        assertFalse(prefs.getBoolean(AlertSourcePreferences.KEY_BANK_SMS_EXPLICIT, false))

        // Still unset explicitly, so changing currency updates default
        alertPrefs.applyDefaultForCurrencyIfUnset("USD")
        assertFalse(alertPrefs.bankSmsEnabled.value)

        alertPrefs.applyDefaultForCurrencyIfUnset("AED")
        assertTrue(alertPrefs.bankSmsEnabled.value)

        // Explicit toggle locks the user's preference against future currency defaults
        alertPrefs.setBankSmsEnabled(false)
        assertFalse(alertPrefs.bankSmsEnabled.value)
        assertTrue(prefs.getBoolean(AlertSourcePreferences.KEY_BANK_SMS_EXPLICIT, false))

        alertPrefs.applyDefaultForCurrencyIfUnset("INR")
        assertFalse(alertPrefs.bankSmsEnabled.value)

        // Local erase clears explicit flag so currency defaults apply again
        alertPrefs.resetForLocalErase()
        assertFalse(prefs.getBoolean(AlertSourcePreferences.KEY_BANK_SMS_EXPLICIT, false))

        alertPrefs.applyDefaultForCurrencyIfUnset("ZAR")
        assertTrue(alertPrefs.bankSmsEnabled.value)
    }

    @Test
    fun `model download and alert notifications preserve lockscreen privacy`() {
        val notification = AlertNotificationHelper.buildModelDownloadProgressNotification(
            context = context,
            modelName = "Qwen3-0.6B-Q4_K_M",
            progressPercent = 45,
            downloadedMb = 173f,
            totalMb = 385f,
            speedMbps = 4.2f,
            etaSeconds = 50,
            cancelPendingIntent = null
        )

        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, notification.visibility)
        assertNotNull(notification.publicVersion)
        val title = notification.extras.getString(NotificationCompat.EXTRA_TITLE).orEmpty()
        val text = notification.extras.getString(NotificationCompat.EXTRA_TEXT).orEmpty()
        assertTrue(title.contains("Downloading"))
        assertTrue(text.contains("45%"))
        assertFalse(text.contains("₹"))
        assertFalse(text.contains("$"))
    }
}
