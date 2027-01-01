package com.stillcent.data.backup

import com.stillcent.data.repository.CurrencyScaleRegistry
import java.util.Currency
import java.util.Locale

/**
 * Formats 64-bit integer minor units into exact decimal strings using pure
 * integer/string arithmetic. Zero floating-point (`Double` / `Float`) math is
 * ever used.
 */
object ExactMinorUnitDecimalFormatter {
    const val MAX_SUPPORTED_SCALE = 9

    /**
     * Resolves the decimal scale (fraction digits) for an ISO-4217 currency code.
     * Prefers [CurrencyScaleRegistry], then falls back to [java.util.Currency],
     * and finally defaults to 2 if unknown.
     */
    fun resolveScale(currencyCode: String): Int {
        val normalized = currencyCode.trim().uppercase(Locale.ROOT)
        CurrencyScaleRegistry.scale(normalized)?.let { return it }
        return runCatching {
            Currency.getInstance(normalized).defaultFractionDigits.coerceIn(0, MAX_SUPPORTED_SCALE)
        }.getOrDefault(2)
    }

    /**
     * Formats [minorUnits] at the given [scale] (0..9) as an exact decimal string.
     *
     * Examples:
     * - `format(1500L, 0)` -> `"1500"` (e.g., JPY, KRW, VND)
     * - `format(145000L, 2)` -> `"1450.00"` (e.g., INR, USD, EUR)
     * - `format(5L, 2)` -> `"0.05"`
     * - `format(12345L, 3)` -> `"12.345"` (e.g., KWD, BHD, OMR)
     * - `format(-50L, 2)` -> `"-0.50"`
     */
    fun format(minorUnits: Long, scale: Int): String {
        require(scale in 0..MAX_SUPPORTED_SCALE) {
            "Currency scale must be in 0..$MAX_SUPPORTED_SCALE"
        }
        val raw = minorUnits.toString()
        if (scale == 0) return raw

        val negative = raw.startsWith("-")
        val digits = if (negative) raw.substring(1) else raw
        val sign = if (negative) "-" else ""

        return if (digits.length <= scale) {
            val leadingZeros = "0".repeat(scale - digits.length)
            "${sign}0.$leadingZeros$digits"
        } else {
            val splitIndex = digits.length - scale
            "$sign${digits.substring(0, splitIndex)}.${digits.substring(splitIndex)}"
        }
    }
}
