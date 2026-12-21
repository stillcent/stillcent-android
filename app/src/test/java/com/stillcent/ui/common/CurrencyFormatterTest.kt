package com.stillcent.ui.common

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CurrencyFormatterTest {
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun displayLabelFor_formatsSymbolCodeAndLocalizedName() {
        assertEquals("₹ INR — Indian Rupee", CurrencyFormatter.displayLabelFor("INR"))
        assertEquals("$ USD — US Dollar", CurrencyFormatter.displayLabelFor("usd"))
        assertEquals("€ EUR — Euro", CurrencyFormatter.displayLabelFor(" EUR "))
    }

    @Test
    fun displayLabelFor_fallsBackCleanlyForUnknownCode() {
        val label = CurrencyFormatter.displayLabelFor("ZZZ")
        assertTrue(label.startsWith("ZZZ"))
    }
}
