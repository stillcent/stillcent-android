package com.stillcent.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.stillcent.debug.DebugMockNotificationReceiver
import com.stillcent.notifications.NotificationPayloadExtractor
import com.stillcent.pipeline.AlertNotificationScheduler
import com.stillcent.pipeline.SmsProcessingMode
import com.stillcent.ui.theme.AppearanceMode
import com.stillcent.ui.theme.StillCentTheme
import dagger.hilt.android.EntryPointAccessors
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PendingSyncAndOptInSmsFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun pendingSyncStrip_rendersSingularPlural_andTriggersSyncNow() {
        var waitingCount by mutableIntStateOf(1)
        var syncClicks by mutableIntStateOf(0)

        composeRule.setContent {
            StillCentTheme(appearanceMode = AppearanceMode.DARK) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    HomePendingSyncStrip(
                        waitingCount = waitingCount,
                        onSyncNow = { syncClicks += 1 }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("home-pending-sync-strip").assertIsDisplayed()
        composeRule.onNodeWithText("1 new alert ready").assertIsDisplayed()
        composeRule.onNodeWithText("Tap to update your ledger").assertIsDisplayed()
        composeRule.onNodeWithTag("home-pending-sync-now-button").assertIsDisplayed().performClick()
        assertEquals(1, syncClicks)

        composeRule.runOnIdle { waitingCount = 2 }
        composeRule.onNodeWithText("2 new alerts ready").assertIsDisplayed()
    }

    @Test
    fun getStartedCard_showsOptInPastSmsButtonOnlyWhenEnabled() {
        var showImport by mutableStateOf(true)
        var importClicks by mutableIntStateOf(0)
        val emptyHeatmap = CashFlowHeatmapMath.buildState(
            transactions = emptyList(),
            primaryCurrency = "INR",
            selectedCurrency = null,
            mode = HeatmapMode.OUT,
            selectedDayIso = null,
            today = LocalDate.of(2026, 12, 20)
        )

        composeRule.setContent {
            StillCentTheme(appearanceMode = AppearanceMode.DARK) {
                HomeActivitySection(
                    heatmapState = emptyHeatmap,
                    totalTransactionCount = 0,
                    showImportPastSms = showImport,
                    onJumpToTimeline = {},
                    onTransactionClick = {},
                    onAddManualClick = {},
                    onImportPastSms = { importClicks += 1 },
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithTag("home-get-started-card").assertIsDisplayed()
        composeRule.onNodeWithTag("home-import-past-sms-button").assertIsDisplayed().performClick()
        assertEquals(1, importClicks)

        composeRule.runOnIdle { showImport = false }
        composeRule.onNodeWithTag("home-import-past-sms-button").assertDoesNotExist()
    }

    @Test
    fun mockGPayNotification_inManualMode_queuesForPendingSyncStrip_andPromotesOnInstant() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val entryPoint = EntryPointAccessors.fromApplication(
            appContext,
            DebugMockNotificationReceiver.DebugNotificationEntryPoint::class.java
        )

        runBlocking {
            val prefs = entryPoint.alertSourcePreferences()
            val autoPrefs = entryPoint.automaticProcessingPreferences()
            val monitoredRepo = entryPoint.monitoredAppsRepository()
            val bridge = entryPoint.notificationIngestionBridge()
            val ingestionRepo = entryPoint.smsIngestionRepository()

            prefs.setAppNotificationsEnabled(true)
            autoPrefs.setMode(SmsProcessingMode.MANUAL) { 0 }
            monitoredRepo.setAppEnabled("com.google.android.apps.nbu.paisa.user", true)

            val beforeCount = ingestionRepo.observePendingManualCandidateCount().first()
            val outcome = bridge.ingestRawPayload(
                raw = NotificationPayloadExtractor.RawPayload(
                    packageName = "com.google.android.apps.nbu.paisa.user",
                    notificationKey = "apksim:gpay:${UUID.randomUUID()}",
                    postTime = System.currentTimeMillis(),
                    flags = 0,
                    category = null,
                    title = "MANISH SATISH ARADWAD paid you ₹10.00",
                    bigText = null,
                    text = "Tap to view.",
                    subText = null
                )
            )

            assertTrue(
                "Expected DeferredUntilSync in Manual mode, got $outcome",
                outcome is AlertNotificationScheduler.ScheduleOutcome.DeferredUntilSync
            )

            val afterManualCount = ingestionRepo.observePendingManualCandidateCount().first()
            assertEquals(beforeCount + 1, afterManualCount)

            val promoted = ingestionRepo.promotePendingManualToAutomatic()
            assertTrue(promoted.isNotEmpty())
            assertEquals(0, ingestionRepo.observePendingManualCandidateCount().first())

            // Clean up promoted test candidates so device state stays clean.
            ingestionRepo.discardPendingAutomatic()
        }
    }
}
