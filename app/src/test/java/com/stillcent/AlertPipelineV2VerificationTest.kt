package com.stillcent

import android.content.Context
import com.stillcent.data.model.Transaction
import com.stillcent.data.model.TransactionType
import com.stillcent.data.repository.CurrencyScaleRegistry
import com.stillcent.pipeline.AlertSourcePreferences
import com.stillcent.setup.FakeSharedPreferences
import com.stillcent.ui.home.CashFlowHeatmapMath
import com.stillcent.ui.review.GroundedEditorDraft
import com.stillcent.ui.review.GroundedEditorEngine
import com.stillcent.ui.review.GroundedEditorMode
import com.stillcent.ui.review.GroundedField
import com.stillcent.ui.smsprocessing.formatAlertProvenanceLabel
import com.stillcent.ui.transactions.formatReceiptChannelLabel
import com.stillcent.ui.transactions.parseManualAmountMinorUnits
import io.mockk.every
import io.mockk.mockk
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPipelineV2VerificationTest {

    @Test
    fun `global mode defaults bankSmsEnabled by locale currency without legacy override`() {
        val originalLocale = Locale.getDefault()
        try {
            val prefsStore = FakeSharedPreferences()
            val ctx = mockk<Context>()
            every { ctx.getSharedPreferences(any(), any()) } returns prefsStore.preferences

            Locale.setDefault(Locale.US)
            assertFalse(AlertSourcePreferences(ctx).bankSmsEnabled.value)

            val inLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()
            Locale.setDefault(inLocale)
            assertTrue(AlertSourcePreferences(ctx).bankSmsEnabled.value)

            val aeLocale = Locale.Builder().setLanguage("ar").setRegion("AE").build()
            Locale.setDefault(aeLocale)
            assertTrue(AlertSourcePreferences(ctx).bankSmsEnabled.value)

            // Onboarding completed without explicit toggle does not force SMS ON for USD
            Locale.setDefault(Locale.US)
            prefsStore.values[AlertSourcePreferences.KEY_ONBOARDING_COMPLETED] = true
            assertFalse(AlertSourcePreferences(ctx).bankSmsEnabled.value)
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `alert source preferences apply currency defaults and preserve explicit override`() {
        val fake = FakeSharedPreferences()
        val prefs = AlertSourcePreferences.createForTesting(
            preferences = fake.preferences,
            defaultBankSmsEnabled = false
        )
        assertFalse(prefs.bankSmsEnabled.value)
        assertTrue(prefs.appNotificationsEnabled.value)

        CurrencyScaleRegistry.smsHeavyCurrencies.forEach { code ->
            prefs.applyDefaultForCurrencyIfUnset(code)
            assertTrue("Expected $code to default bankSmsEnabled ON", prefs.bankSmsEnabled.value)
        }

        listOf("USD", "EUR", "GBP", "CAD", "AUD", "JPY", "SGD").forEach { code ->
            prefs.applyDefaultForCurrencyIfUnset(code)
            assertFalse("Expected $code to default bankSmsEnabled OFF", prefs.bankSmsEnabled.value)
        }

        // Explicit toggle ON persists even when currency changes to a global currency
        prefs.setBankSmsEnabled(true)
        assertTrue(prefs.bankSmsEnabled.value)
        prefs.applyDefaultForCurrencyIfUnset("USD")
        assertTrue(prefs.bankSmsEnabled.value)

        // Reset clears both preference and explicit override flag
        prefs.resetForLocalErase()
        assertFalse(prefs.bankSmsEnabled.value)
        assertTrue(prefs.appNotificationsEnabled.value)
        prefs.applyDefaultForCurrencyIfUnset("AED")
        assertTrue(prefs.bankSmsEnabled.value)
    }

    @Test
    fun `manual entry minor unit parsing validates 0-decimal and 2-decimal currencies`() {
        assertEquals(4250L, parseManualAmountMinorUnits("42.50", "USD"))
        assertEquals(1500L, parseManualAmountMinorUnits("1500", "JPY"))
        assertEquals(1234L, parseManualAmountMinorUnits("12,34", "EUR"))
        assertNull(parseManualAmountMinorUnits("0", "USD"))
        assertNull(parseManualAmountMinorUnits("-10.00", "USD"))
        assertNull(parseManualAmountMinorUnits("12.345", "USD"))
        assertNull(parseManualAmountMinorUnits("10.5", "JPY"))
    }

    @Test
    fun `counterparty copy and bracketed app token unwrapping work end to end`() {
        assertEquals("Counterparty", GroundedField.MERCHANT.label)

        val raw = "[Acme Pay]\nPaid Acme Coffee\nSent $12.50 from Checking"
        val tokens = GroundedEditorEngine.tokenize(raw)
        val seeded = GroundedEditorDraft(
            mode = GroundedEditorMode.REVIEW,
            sourceText = raw,
            sender = "com.demo.pay",
            receivedAtLabel = "Now",
            currencyCode = "USD",
            tokens = tokens
        )
        val appIndices = seeded.tokens.mapIndexedNotNull { idx, tok ->
            if (tok.text.startsWith("[") || tok.text.endsWith("]")) idx else null
        }
        assertTrue("Expected bracketed app token in $raw", appIndices.isNotEmpty())
        val withApp = seeded.copy(accountTokenIndices = appIndices)
        assertEquals("app:acme pay", withApp.resolvedAccountReference())
    }

    @Test
    fun `provenance labels distinguish notification, email, manual, and sms channels`() {
        assertEquals(
            "App Notification · Demo Pay",
            formatAlertProvenanceLabel("android_notification", "Demo Pay", "com.demo.pay")
        )
        assertEquals(
            "Email Alert · Demo Mail",
            formatAlertProvenanceLabel("email_notification", "Demo Mail", "alerts@example.com")
        )
        assertEquals(
            "Manual Entry",
            formatAlertProvenanceLabel("manual", null, "")
        )
        assertEquals(
            "DEMO-BANK",
            formatAlertProvenanceLabel("sms", null, "DEMO-BANK")
        )
        assertEquals(
            "App Notification · Demo Pay",
            formatReceiptChannelLabel("android_notification", "Demo Pay", "com.demo.pay")
        )
    }

    @Test
    fun `multi-currency heatmap exposes all distinct transaction currencies sorted around primary`() {
        val currencies = CashFlowHeatmapMath.availableCurrencies(
            primaryCurrency = "USD",
            transactions = listOf(
                Transaction(
                    id = "tx-1",
                    amount = 20.0,
                    merchant = "Acme Cafe",
                    date = 1_700_000_000_000L,
                    type = TransactionType.DEBIT,
                    accountId = "acct-1",
                    accountLabel = "Checking",
                    rawMessage = "Spent $20",
                    sender = "DEMO-BANK",
                    exactMinorUnits = 2000L,
                    currencyCode = "USD",
                    currencyScale = 2
                ),
                Transaction(
                    id = "tx-2",
                    amount = 1500.0,
                    merchant = "Tokyo Transit",
                    date = 1_700_000_100_000L,
                    type = TransactionType.DEBIT,
                    accountId = "acct-2",
                    accountLabel = "Travel Card",
                    rawMessage = "Charged JPY 1500",
                    sender = "DEMO-BANK",
                    exactMinorUnits = 1500L,
                    currencyCode = "JPY",
                    currencyScale = 0
                )
            )
        )
        assertEquals(listOf("USD", "JPY"), currencies)
    }
}
