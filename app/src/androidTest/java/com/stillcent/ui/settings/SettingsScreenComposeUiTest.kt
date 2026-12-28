package com.stillcent.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stillcent.hardware.DeviceCapabilities
import com.stillcent.hardware.SlmTier
import com.stillcent.inference.SlmRuntimePhase
import com.stillcent.pipeline.SmsProcessingMode
import com.stillcent.ui.onboarding.CalmIntroduction
import com.stillcent.ui.onboarding.PrimaryCurrencyStep
import com.stillcent.ui.onboarding.SmsPermissionStep
import com.stillcent.ui.theme.AppearanceMode
import com.stillcent.ui.theme.StillCentTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenComposeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun diagnosticsScreen_displaysSlmPermissionsHardwareAndLlamaSections() {
        val strictChanges = mutableListOf<Boolean>()
        val device = DeviceCapabilities.DeviceInfo(
            ramGb = 8.0f,
            ramTier = DeviceCapabilities.RamTier.OK,
            gpu = null,
            cpu = DeviceCapabilities.CpuInfo(
                cores = 8,
                features = setOf("i8mm", "fp16"),
                hasI8mm = true,
                hasDotProd = true,
                hasFp16 = true,
                socModel = "Tensor"
            ),
            storage = DeviceCapabilities.StorageInfo(
                totalBytes = 128_000_000_000L,
                availableBytes = 42_100_000_000L,
                usedBytes = 85_900_000_000L
            ),
            isHighPerformanceDevice = true
        )
        var backClicked = false
        composeRule.setContent {
            StillCentTheme {
                var strictChecked by remember { mutableStateOf(false) }
                DiagnosticsScreenContent(
                    state = SettingsUiState(
                        deviceInfo = device,
                        selectedSlm = SlmTier.DEFAULT_ONBOARDING_SLM,
                        modelLoaded = true,
                        runtimePhase = SlmRuntimePhase.READY,
                        readSmsPermissionGranted = true,
                        receiveSmsPermissionGranted = true,
                        notificationPermissionRequired = true,
                        notificationRuntimePermissionGranted = false,
                        notificationPermissionGranted = false,
                        strictSpanCoordinates = strictChecked
                    ),
                    onNavigateBack = { backClicked = true },
                    onStrictSpanCoordinatesChange = { next ->
                        strictChanges.add(next)
                        strictChecked = next
                    }
                )
            }
        }

        composeRule.onNodeWithTag("diagnostics-title").assertTextContains("Diagnostics & Processing")
        composeRule.onNodeWithText("SLM PROCESSING").assertIsDisplayed()
        composeRule.onNodeWithText("Strict span coordinate check")
            .assertIsDisplayed()
            .assertIsOff()
            .performClick()
        composeRule.onNodeWithText("Strict span coordinate check")
            .assertIsOn()
            .performClick()
        composeRule.onNodeWithText("Strict span coordinate check").assertIsOff()
        composeRule.onNodeWithText("PERMISSIONS & LISTENER HEALTH").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Read messages").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Receive new alerts").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("DEVICE HARDWARE").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("LLAMA ENGINE").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("diagnostics-back-button").performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(true, false), strictChanges)
            assertTrue(backClicked)
        }
    }

    @Test
    fun slmProcessingCard_displaysStrictSpanCoordinatesErrorWhenPresent() {
        val errorMessage =
            "Strict span coordinate preference could not be saved; setting was not changed."
        composeRule.setContent {
            StillCentTheme {
                SlmProcessingCard(
                    gbnfGrammarEnabled = true,
                    gbnfGrammarError = null,
                    onGbnfGrammarChange = {},
                    strictSpanCoordinates = true,
                    strictSpanCoordinatesError = errorMessage,
                    onStrictSpanCoordinatesChange = {}
                )
            }
        }

        composeRule.onNodeWithText("Strict span coordinate check")
            .assertIsDisplayed()
            .assertIsOn()
        composeRule.onNodeWithText(errorMessage).assertIsDisplayed()
    }

    @Test
    fun settingsSixGroups_liveAppearance_currencyConfirm_permissions_eraseBoundary_and_diagnosticsWork() {
        var appearance by mutableStateOf(AppearanceMode.AUTO)
        var smsMode by mutableStateOf(SmsProcessingMode.MANUAL)
        var selectedCurrency by mutableStateOf("USD")
        var confirmedCurrency by mutableStateOf("INR")
        var diagnosticsOpened = false
        var flowBusy by mutableStateOf(true)
        var confirmClicked = false

        val device = DeviceCapabilities.DeviceInfo(
            ramGb = 8.0f,
            ramTier = DeviceCapabilities.RamTier.OK,
            gpu = null,
            cpu = DeviceCapabilities.CpuInfo(
                cores = 8,
                features = setOf("i8mm", "fp16"),
                hasI8mm = true,
                hasDotProd = true,
                hasFp16 = true,
                socModel = "Tensor"
            ),
            storage = DeviceCapabilities.StorageInfo(
                totalBytes = 128_000_000_000L,
                availableBytes = 42_100_000_000L,
                usedBytes = 85_900_000_000L
            ),
            isHighPerformanceDevice = true
        )

        composeRule.setContent {
            val uiState = SettingsUiState(
                deviceInfo = device,
                selectedSlm = SlmTier.DEFAULT_ONBOARDING_SLM,
                modelLoaded = true,
                runtimePhase = SlmRuntimePhase.READY,
                primaryCurrency = selectedCurrency,
                confirmedPrimaryCurrency = confirmedCurrency,
                appearanceMode = appearance,
                smsProcessingMode = smsMode,
                readSmsPermissionGranted = true,
                receiveSmsPermissionGranted = true,
                notificationPermissionRequired = true,
                notificationRuntimePermissionGranted = false,
                notificationPermissionGranted = false,
                initialSetupModelPrepared = true,
                flowBusy = flowBusy
            )
            StillCentTheme(appearanceMode = appearance) {
                SettingsScreenContent(
                    state = uiState,
                    versionName = "0.1.0",
                    onOpenDiagnostics = { diagnosticsOpened = true },
                    onPrimaryCurrencySelected = { selectedCurrency = it },
                    onConfirmPrimaryCurrency = {
                        confirmClicked = true
                        confirmedCurrency = selectedCurrency
                    },
                    onAppearanceModeSelected = { appearance = it },
                    onSmsProcessingModeSelected = { smsMode = it }
                )
            }
        }

        // Plain Settings title + consumer section headers
        composeRule.onNodeWithTag("settings-title").assertTextContains("Settings")
        composeRule.onNodeWithText("GENERAL").assertIsDisplayed()

        // Inline currency confirm button shown when changed -> disappears once confirmed
        composeRule.onNodeWithTag("settings-confirm-currency-button")
            .assertIsEnabled()
            .performClick()
        assertTrue(confirmClicked)
        composeRule.onNodeWithTag("settings-confirm-currency-button").assertDoesNotExist()

        // Live Auto / Light / Dark switcher
        composeRule.onNodeWithTag("settings-appearance-dark").performClick()
        assertEquals(AppearanceMode.DARK, appearance)
        composeRule.onNodeWithTag("settings-appearance-light").performClick()
        assertEquals(AppearanceMode.LIGHT, appearance)

        // Alert Capture & Sync group shows 3-mode control, daily time chip on Daily, and only actionable permissions
        composeRule.onNodeWithText("ALERT CAPTURE & SYNC").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-sms-mode-control").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-daily-time-chip").assertDoesNotExist()
        composeRule.onNodeWithTag("settings-sms-mode-daily_prompt").performScrollTo().performClick()
        assertEquals(SmsProcessingMode.DAILY_PROMPT, smsMode)
        composeRule.onNodeWithTag("settings-daily-time-chip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-sms-mode-manual").performScrollTo().performClick()
        assertEquals(SmsProcessingMode.MANUAL, smsMode)
        composeRule.onNodeWithText("Read messages").assertDoesNotExist()
        composeRule.onNodeWithText("Receive new alerts").assertDoesNotExist()
        composeRule.onNodeWithText("Background progress notifications").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-allow-notifications-button").performScrollTo().assertIsDisplayed()

        // On-Device AI group
        composeRule.onNodeWithText("ON-DEVICE AI").performScrollTo().assertIsDisplayed()

        // Privacy & Data export/backup and erase buttons disabled while active work runs, then enabled when idle
        composeRule.onNodeWithText("PRIVACY & DATA").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-export-csv-button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("settings-export-json-button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("settings-restore-json-button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("settings-erase-button").performScrollTo().assertIsNotEnabled()
        composeRule.runOnUiThread { flowBusy = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings-export-csv-button").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("settings-export-json-button").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("settings-restore-json-button").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("settings-erase-button").performScrollTo().assertIsEnabled()

        // Advanced navigates to dedicated Diagnostics & Processing screen
        composeRule.onNodeWithText("ADVANCED").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-diagnostics-toggle").performScrollTo().performClick()
        assertTrue(diagnosticsOpened)

        // Quiet centered version footer
        composeRule.onNodeWithTag("settings-version-footer")
            .performScrollTo()
            .assertTextContains("StillCent · v0.1.0")
    }

    @Test
    fun onboardingDirectionBStepsRenderInLightAndDark() {
        var step by mutableStateOf(0)
        var appearance by mutableStateOf(AppearanceMode.LIGHT)

        composeRule.setContent {
            StillCentTheme(appearanceMode = appearance) {
                when (step) {
                    0 -> CalmIntroduction(onContinue = { step = 1 })
                    1 -> PrimaryCurrencyStep(
                        selectedCurrency = "INR",
                        onCurrencySelected = {},
                        onConfirm = { step = 2 }
                    )
                    else -> SmsPermissionStep(
                        deniedCount = 0,
                        permanentlyDenied = false,
                        onRequestPermission = {},
                        onOpenSettings = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("onboarding-welcome").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding-continue-button").performClick()

        composeRule.onNodeWithTag("onboarding-currency-step").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm INR").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding-confirm-currency-button").performClick()

        composeRule.runOnUiThread { appearance = AppearanceMode.DARK }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding-permissions-step").assertIsDisplayed()
        composeRule.onNodeWithText("Allow SMS access").assertIsDisplayed()
    }
}
