package com.stillcent.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyScaleRegistryTest {

    @Test
    fun `smsHeavyCurrencies contains exact 11 supported SMS-heavy markets`() {
        val expectedSmsHeavy = setOf(
            "INR", "AED", "SAR", "ZAR", "PHP", "IDR", "MYR", "THB", "VND", "TRY", "KRW"
        )
        assertEquals(expectedSmsHeavy, CurrencyScaleRegistry.smsHeavyCurrencies)
        assertTrue(CurrencyScaleRegistry.supportedCodes.containsAll(expectedSmsHeavy))

        expectedSmsHeavy.forEach { code ->
            assertTrue("Expected $code to be SMS-heavy", CurrencyScaleRegistry.isSmsHeavyCurrency(code))
            assertTrue(
                "Expected lowercase $code to be SMS-heavy",
                CurrencyScaleRegistry.isSmsHeavyCurrency(code.lowercase())
            )
        }
    }

    @Test
    fun `global push-first currencies return false for isSmsHeavyCurrency`() {
        val expectedGlobal = setOf(
            "USD", "EUR", "GBP", "CAD", "AUD", "NZD", "CHF", "SEK", "NOK", "DKK",
            "PLN", "CZK", "HUF", "RON", "JPY", "HKD", "SGD", "TWD", "ILS", "BRL",
            "MXN", "CNY"
        )
        assertEquals(22, expectedGlobal.size)
        assertEquals(
            CurrencyScaleRegistry.supportedCodes.toSet(),
            CurrencyScaleRegistry.smsHeavyCurrencies + expectedGlobal
        )

        expectedGlobal.forEach { code ->
            assertFalse("Expected $code to be global", CurrencyScaleRegistry.isSmsHeavyCurrency(code))
            assertFalse(
                "Expected lowercase $code to be global",
                CurrencyScaleRegistry.isSmsHeavyCurrency(code.lowercase())
            )
        }
    }

    @Test
    fun `isIndianCurrency matches only INR case-insensitively`() {
        assertTrue(CurrencyScaleRegistry.isIndianCurrency("INR"))
        assertTrue(CurrencyScaleRegistry.isIndianCurrency("inr"))
        assertFalse(CurrencyScaleRegistry.isIndianCurrency("AED"))
        assertFalse(CurrencyScaleRegistry.isIndianCurrency("USD"))
    }
}
