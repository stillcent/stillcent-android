package com.stillcent.pipeline

import android.content.Context
import android.content.SharedPreferences
import com.stillcent.data.repository.CurrencyScaleRegistry
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Currency
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Durable preferences for multi-channel alert sources (App Notifications & optional
 * Bank SMS), Android 15/16 sensitive-redaction diagnostics, and the process-wide
 * local financial erase fence checked by live background receivers/services.
 */
@Singleton
class AlertSourcePreferences internal constructor(
    private val preferences: SharedPreferences,
    private val defaultBankSmsEnabled: Boolean
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
        defaultBankSmsEnabled = computeDefaultBankSmsEnabled()
    )

    private val _bankSmsEnabled = MutableStateFlow(loadBankSmsEnabled())
    val bankSmsEnabled: StateFlow<Boolean> = _bankSmsEnabled.asStateFlow()

    private val _appNotificationsEnabled = MutableStateFlow(loadAppNotificationsEnabled())
    val appNotificationsEnabled: StateFlow<Boolean> = _appNotificationsEnabled.asStateFlow()

    private val _sensitiveRedactionCount = MutableStateFlow(
        preferences.getInt(KEY_SENSITIVE_REDACTION_COUNT, 0)
    )
    val sensitiveRedactionCount: StateFlow<Int> = _sensitiveRedactionCount.asStateFlow()

    private val _deletionEpoch = MutableStateFlow(
        preferences.getLong(KEY_DELETION_EPOCH, 0L)
    )
    val deletionEpoch: StateFlow<Long> = _deletionEpoch.asStateFlow()

    fun setBankSmsEnabled(enabled: Boolean) {
        check(
            preferences.edit()
                .putBoolean(KEY_BANK_SMS_ENABLED, enabled)
                .putBoolean(KEY_BANK_SMS_EXPLICIT, true)
                .commit()
        ) { "Could not persist Bank SMS preference." }
        _bankSmsEnabled.value = enabled
    }

    fun applyDefaultForCurrencyIfUnset(currencyCode: String) {
        if (preferences.getBoolean(KEY_BANK_SMS_EXPLICIT, false)) return
        val defaultEnabled = CurrencyScaleRegistry.isSmsHeavyCurrency(currencyCode)
        check(
            preferences.edit()
                .putBoolean(KEY_BANK_SMS_ENABLED, defaultEnabled)
                .commit()
        ) { "Could not persist default Bank SMS preference." }
        _bankSmsEnabled.value = defaultEnabled
    }

    fun setAppNotificationsEnabled(enabled: Boolean) {
        check(
            preferences.edit()
                .putBoolean(KEY_APP_NOTIFICATIONS_ENABLED, enabled)
                .commit()
        ) { "Could not persist App Notifications preference." }
        _appNotificationsEnabled.value = enabled
    }

    fun incrementSensitiveRedactionCount() {
        val next = preferences.getInt(KEY_SENSITIVE_REDACTION_COUNT, 0) + 1
        preferences.edit().putInt(KEY_SENSITIVE_REDACTION_COUNT, next).apply()
        _sensitiveRedactionCount.value = next
    }

    fun resetSensitiveRedactionCount() {
        preferences.edit().putInt(KEY_SENSITIVE_REDACTION_COUNT, 0).apply()
        _sensitiveRedactionCount.value = 0
    }

    fun isOnboardingCompleted(): Boolean =
        preferences.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    /**
     * Checks the durable erase-in-progress marker and current deletion epoch.
     * Any live [android.service.notification.NotificationListenerService] or
     * [android.content.BroadcastReceiver] must check this fence before admitting
     * new alerts so a concurrent wipe cannot recreate accounts or orphan rows.
     */
    fun isEraseInProgress(): Boolean =
        preferences.getBoolean(KEY_LOCAL_FINANCIAL_ERASE_PENDING, false)

    fun currentDeletionEpoch(): Long =
        preferences.getLong(KEY_DELETION_EPOCH, 0L)

    fun bumpDeletionEpoch(): Long {
        val next = currentDeletionEpoch() + 1L
        check(
            preferences.edit()
                .putLong(KEY_DELETION_EPOCH, next)
                .commit()
        ) { "Could not increment deletion epoch." }
        _deletionEpoch.value = next
        return next
    }

    fun hasRunInitialActiveNotificationHarvest(): Boolean =
        preferences.getBoolean(KEY_INITIAL_NOTIFICATION_HARVEST_DONE, false)

    fun markInitialActiveNotificationHarvestDone() {
        preferences.edit().putBoolean(KEY_INITIAL_NOTIFICATION_HARVEST_DONE, true).apply()
    }

    fun liveSmsSyncStartMillis(): Long =
        preferences.getLong(KEY_LIVE_SMS_SYNC_START_MILLIS, 0L)

    fun recordLiveSmsSyncStartIfUnset(timestampMillis: Long) {
        if (timestampMillis <= 0L || liveSmsSyncStartMillis() > 0L) return
        preferences.edit().putLong(KEY_LIVE_SMS_SYNC_START_MILLIS, timestampMillis).commit()
    }

    fun resetForLocalErase() {
        preferences.edit()
            .remove(KEY_BANK_SMS_ENABLED)
            .remove(KEY_BANK_SMS_EXPLICIT)
            .remove(KEY_APP_NOTIFICATIONS_ENABLED)
            .remove(KEY_SENSITIVE_REDACTION_COUNT)
            .remove(KEY_INITIAL_NOTIFICATION_HARVEST_DONE)
            .remove(KEY_LIVE_SMS_SYNC_START_MILLIS)
            .commit()
        _bankSmsEnabled.value = defaultBankSmsEnabled
        _appNotificationsEnabled.value = true
        _sensitiveRedactionCount.value = 0
    }

    private fun loadBankSmsEnabled(): Boolean =
        if (preferences.contains(KEY_BANK_SMS_ENABLED)) {
            preferences.getBoolean(KEY_BANK_SMS_ENABLED, defaultBankSmsEnabled)
        } else {
            defaultBankSmsEnabled
        }

    private fun loadAppNotificationsEnabled(): Boolean =
        preferences.getBoolean(KEY_APP_NOTIFICATIONS_ENABLED, true)

    companion object {
        const val PREFERENCES_NAME = ".app_settings"
        const val KEY_BANK_SMS_ENABLED = "bank_sms_enabled"
        const val KEY_BANK_SMS_EXPLICIT = "bank_sms_explicitly_set"
        const val KEY_APP_NOTIFICATIONS_ENABLED = "app_notifications_enabled"
        const val KEY_SENSITIVE_REDACTION_COUNT = "sensitive_notification_redaction_count"
        const val KEY_DELETION_EPOCH = "local_financial_deletion_epoch"
        const val KEY_LOCAL_FINANCIAL_ERASE_PENDING = "local_financial_erase_pending"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val KEY_INITIAL_NOTIFICATION_HARVEST_DONE = "initial_notification_harvest_done"
        const val KEY_LIVE_SMS_SYNC_START_MILLIS = "live_sms_sync_start_millis"

        internal fun computeDefaultBankSmsEnabled(locale: Locale = Locale.getDefault()): Boolean {
            val currencyCode = runCatching { Currency.getInstance(locale).currencyCode }.getOrNull()
                ?: return false
            return CurrencyScaleRegistry.isSmsHeavyCurrency(currencyCode)
        }

        fun createForTesting(
            preferences: SharedPreferences,
            defaultBankSmsEnabled: Boolean
        ): AlertSourcePreferences = AlertSourcePreferences(preferences, defaultBankSmsEnabled)
    }
}
