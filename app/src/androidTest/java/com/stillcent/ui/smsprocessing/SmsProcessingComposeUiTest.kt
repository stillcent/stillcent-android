package com.stillcent.ui.smsprocessing

import androidx.test.platform.app.InstrumentationRegistry
import com.stillcent.ui.home.SyncService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsProcessingComposeUiTest {

    @Test
    fun manualStopIntent_preservesExactRenderedCandidateIncludingGap() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val candidateTarget = SmsProcessingTarget.ManualRecent(
            runId = "exact-run",
            candidateKey = "exact-candidate"
        )
        val candidateIntent = SyncService.stopIntent(context, candidateTarget)

        assertEquals(
            "exact-run",
            candidateIntent.getStringExtra(SyncService.EXTRA_RUN_ID)
        )
        assertEquals(
            "exact-candidate",
            candidateIntent.getStringExtra(
                SyncService.EXTRA_EXPECTED_CANDIDATE_KEY
            )
        )
        assertTrue(
            candidateIntent.getBooleanExtra(
                SyncService.EXTRA_REQUIRE_CANDIDATE_MATCH,
                false
            )
        )

        val gapIntent = SyncService.stopIntent(
            context,
            SmsProcessingTarget.ManualRecent("exact-run", null)
        )
        assertTrue(
            gapIntent.getBooleanExtra(
                SyncService.EXTRA_REQUIRE_CANDIDATE_MATCH,
                false
            )
        )
        assertFalse(gapIntent.hasExtra(SyncService.EXTRA_EXPECTED_CANDIDATE_KEY))
        assertFalse(
            SyncService.stopIntent(context, "exact-run").getBooleanExtra(
                SyncService.EXTRA_REQUIRE_CANDIDATE_MATCH,
                false
            )
        )
    }
}
