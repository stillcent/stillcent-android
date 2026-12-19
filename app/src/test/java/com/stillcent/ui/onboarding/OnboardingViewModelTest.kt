package com.stillcent.ui.onboarding

import com.stillcent.data.repository.ProcessingConfigurationRepository
import com.stillcent.notifications.NotificationListenerHealth
import com.stillcent.pipeline.AlertSourcePreferences
import com.stillcent.setup.FakeSharedPreferences
import com.stillcent.setup.SetupImportStatus
import com.stillcent.setup.SetupImportStore
import com.stillcent.sms.SmsRepository
import com.stillcent.ui.home.DailySyncPromptScheduler
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.assertFailsWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingViewModelTest {

    @Test
    fun `required SMS grant unlocks shell before model preparation`() {
        val repository = mockk<SmsRepository>()
        every { repository.hasPermissions() } returns false
        val fake = FakeSharedPreferences()
        val store = SetupImportStore(fake.preferences, hasSmsPermissions = true)
        val configuration = mockk<ProcessingConfigurationRepository>()
        every { configuration.confirmedPrimaryCurrency() } returns null
        every { configuration.confirmPrimaryCurrency("INR") } returns Unit
        val scheduler = mockk<DailySyncPromptScheduler>(relaxed = true)
        val viewModel = OnboardingViewModel(repository, store, configuration, scheduler)

        viewModel.setStep(OnboardingStep.PRIMARY_CURRENCY)
        viewModel.confirmPrimaryCurrency()
        viewModel.onPermissionResult(granted = true)

        assertEquals(OnboardingStep.COMPLETED, viewModel.state.value.step)
        assertEquals(SetupImportStatus.NOT_STARTED, store.state.value.status)
        assertEquals(true, fake.values[SetupImportStore.KEY_ONBOARDING_COMPLETED])
        verify(exactly = 1) { scheduler.reconcileSchedule(forceReplace = false) }
    }

    @Test
    fun `selectPrimaryCurrency normalizes supported codes and rejects unknown ones`() {
        val repository = mockk<SmsRepository>()
        every { repository.hasPermissions() } returns false
        val store = SetupImportStore(FakeSharedPreferences().preferences, hasSmsPermissions = false)
        val configuration = mockk<ProcessingConfigurationRepository>(relaxed = true)
        every { configuration.confirmedPrimaryCurrency() } returns null
        val viewModel = OnboardingViewModel(
            repository,
            store,
            configuration,
            mockk(relaxed = true)
        )

        viewModel.selectPrimaryCurrency("usd")
        assertEquals("USD", viewModel.state.value.selectedPrimaryCurrency)

        assertFailsWith<IllegalArgumentException> {
            viewModel.selectPrimaryCurrency("ZZZ")
        }

        viewModel.confirmPrimaryCurrency()
        verify(exactly = 1) { configuration.confirmPrimaryCurrency("USD") }
        assertEquals(OnboardingStep.PERMISSIONS, viewModel.state.value.step)
        assertTrue(viewModel.state.value.primaryCurrencyConfirmed)
    }

    @Test
    fun `permission denial increments deniedCount and later checkPermissions unlocks shell`() {
        var granted = false
        val repository = mockk<SmsRepository>()
        every { repository.hasPermissions() } answers { granted }
        val store = SetupImportStore(FakeSharedPreferences().preferences, hasSmsPermissions = false)
        val configuration = mockk<ProcessingConfigurationRepository>(relaxed = true)
        every { configuration.confirmedPrimaryCurrency() } returns "INR"
        val scheduler = mockk<DailySyncPromptScheduler>(relaxed = true)
        val viewModel = OnboardingViewModel(repository, store, configuration, scheduler)

        viewModel.setStep(OnboardingStep.PERMISSIONS)
        viewModel.onPermissionResult(granted = false)
        assertEquals(1, viewModel.state.value.deniedCount)
        assertEquals(OnboardingStep.PERMISSIONS, viewModel.state.value.step)

        granted = true
        viewModel.checkPermissions()
        assertEquals(OnboardingStep.COMPLETED, viewModel.state.value.step)
        assertTrue(viewModel.state.value.hasPermissions)
        verify(exactly = 1) { scheduler.reconcileSchedule(forceReplace = false) }
    }

    @Test
    fun `pending local erase recovery blocks shell completion`() {
        val repository = mockk<SmsRepository>()
        every { repository.hasPermissions() } returns true
        val fake = FakeSharedPreferences()
        val store = SetupImportStore(fake.preferences, hasSmsPermissions = true)
        store.beginLocalFinancialErase(nextRunGeneration = 1L)
        val configuration = mockk<ProcessingConfigurationRepository>()
        every { configuration.confirmedPrimaryCurrency() } returns "INR"
        val scheduler = mockk<DailySyncPromptScheduler>(relaxed = true)
        val viewModel = OnboardingViewModel(repository, store, configuration, scheduler)

        viewModel.setStep(OnboardingStep.PERMISSIONS)

        assertEquals(OnboardingStep.PERMISSIONS, viewModel.state.value.step)
        assertFalse(fake.values[SetupImportStore.KEY_ONBOARDING_COMPLETED] as Boolean)
        assertTrue(store.isLocalFinancialErasePending())
        verify(exactly = 0) { scheduler.reconcileSchedule(any()) }
    }

    @Test
    fun `confirmPrimaryCurrency applies currency-driven bankSmsEnabled default and preserves explicit override`() {
        val repository = mockk<SmsRepository>()
        every { repository.hasPermissions() } returns false
        val fakeSetup = FakeSharedPreferences()
        val store = SetupImportStore(fakeSetup.preferences, hasSmsPermissions = false)
        val configuration = mockk<ProcessingConfigurationRepository>(relaxed = true)
        every { configuration.confirmedPrimaryCurrency() } returns null
        val scheduler = mockk<DailySyncPromptScheduler>(relaxed = true)
        val alertPrefs = AlertSourcePreferences.createForTesting(
            preferences = FakeSharedPreferences().preferences,
            defaultBankSmsEnabled = true
        )
        val notifHealth = mockk<NotificationListenerHealth>()
        every { notifHealth.isPermissionGranted() } returns false

        val viewModel = OnboardingViewModel(
            smsRepository = repository,
            setupImportStore = store,
            processingConfiguration = configuration,
            dailySyncPromptScheduler = scheduler,
            alertSourcePreferences = alertPrefs,
            notificationListenerHealth = notifHealth
        )

        // Confirming USD turns Bank SMS OFF automatically
        viewModel.selectPrimaryCurrency("USD")
        viewModel.confirmPrimaryCurrency()
        assertEquals(OnboardingStep.PERMISSIONS, viewModel.state.value.step)
        assertFalse(viewModel.state.value.bankSmsEnabled)
        assertFalse(viewModel.state.value.isSmsHeavyCurrency)
        assertFalse(viewModel.state.value.isIndianCurrency)
        assertFalse(alertPrefs.bankSmsEnabled.value)

        // Confirming AED (SMS-heavy, non-Indian) turns Bank SMS ON automatically while unset explicitly
        viewModel.selectPrimaryCurrency("AED")
        viewModel.confirmPrimaryCurrency()
        assertTrue(viewModel.state.value.bankSmsEnabled)
        assertTrue(viewModel.state.value.isSmsHeavyCurrency)
        assertFalse(viewModel.state.value.isIndianCurrency)
        assertTrue(alertPrefs.bankSmsEnabled.value)

        // Explicit toggle OFF is preserved even if currency is later confirmed as INR
        viewModel.setBankSmsEnabled(false)
        assertFalse(viewModel.state.value.bankSmsEnabled)
        viewModel.selectPrimaryCurrency("INR")
        viewModel.confirmPrimaryCurrency()
        assertTrue(viewModel.state.value.isSmsHeavyCurrency)
        assertTrue(viewModel.state.value.isIndianCurrency)
        assertFalse(viewModel.state.value.bankSmsEnabled)
        assertFalse(alertPrefs.bankSmsEnabled.value)

        // Global / Bank-SMS-off user can continue immediately without SMS permission
        viewModel.continueFromPermissions()
        assertEquals(OnboardingStep.COMPLETED, viewModel.state.value.step)
    }

    @Test
    fun `background work notice reflects notification permission availability`() {
        assertEquals(
            "You can switch apps and track progress in notifications.",
            backgroundWorkNoticeText(hasNotificationPermission = true)
        )
        assertEquals(
            "You can switch apps and return to StillCent to check progress.",
            backgroundWorkNoticeText(hasNotificationPermission = false)
        )
    }
}
