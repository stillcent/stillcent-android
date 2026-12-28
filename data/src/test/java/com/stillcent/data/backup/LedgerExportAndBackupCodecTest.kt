package com.stillcent.data.backup

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LedgerExportAndBackupCodecTest {

    @Test
    fun `exact minor unit formatter formats 0 2 and 3 decimal currencies without floating point`() {
        // 0-decimal (JPY, KRW, VND)
        assertEquals("0", ExactMinorUnitDecimalFormatter.format(0L, 0))
        assertEquals("1500", ExactMinorUnitDecimalFormatter.format(1500L, 0))
        assertEquals("-42", ExactMinorUnitDecimalFormatter.format(-42L, 0))

        // 2-decimal (INR, USD, EUR)
        assertEquals("0.00", ExactMinorUnitDecimalFormatter.format(0L, 2))
        assertEquals("0.05", ExactMinorUnitDecimalFormatter.format(5L, 2))
        assertEquals("0.50", ExactMinorUnitDecimalFormatter.format(50L, 2))
        assertEquals("1450.00", ExactMinorUnitDecimalFormatter.format(145000L, 2))
        assertEquals("-0.05", ExactMinorUnitDecimalFormatter.format(-5L, 2))

        // 3-decimal (KWD, BHD, OMR)
        assertEquals("0.000", ExactMinorUnitDecimalFormatter.format(0L, 3))
        assertEquals("0.007", ExactMinorUnitDecimalFormatter.format(7L, 3))
        assertEquals("12.345", ExactMinorUnitDecimalFormatter.format(12345L, 3))

        // Values beyond IEEE-754 Double 53-bit precision (2^53 = 9_007_199_254_740_992)
        assertEquals(
            "90071992547409.93",
            ExactMinorUnitDecimalFormatter.format(9_007_199_254_740_993L, 2)
        )
        assertEquals(
            "92233720368547758.07",
            ExactMinorUnitDecimalFormatter.format(Long.MAX_VALUE, 2)
        )
        assertEquals(
            "-92233720368547758.08",
            ExactMinorUnitDecimalFormatter.format(Long.MIN_VALUE, 2)
        )
    }

    @Test
    fun `csv exporter applies RFC 4180 escaping and exact multi-currency formatting`() {
        val rows = listOf(
            CsvLedgerRow(
                occurredAtEpochMs = 1_767_225_600_000L, // 2026-01-01T00:00:00Z
                direction = "debit",
                amountMinorUnits = 145050L,
                currencyCode = "INR",
                currencyScale = 2,
                counterparty = "Synth Roasters, \"North\" Branch",
                accountLabel = "SynthBank A/c XX4321",
                captureChannel = "sms",
                status = "posted"
            ),
            CsvLedgerRow(
                occurredAtEpochMs = 1_767_229_200_000L, // 2026-01-01T01:00:00Z
                direction = "credit",
                amountMinorUnits = 9800L,
                currencyCode = "JPY",
                currencyScale = 0,
                counterparty = "Line1\nLine2 Cafe",
                accountLabel = "Demo Wallet",
                captureChannel = "app_notification",
                status = "edited"
            ),
            CsvLedgerRow(
                occurredAtEpochMs = 1_767_232_800_000L, // 2026-01-01T02:00:00Z
                direction = "debit",
                amountMinorUnits = 12345L,
                currencyCode = "KWD",
                currencyScale = 3,
                counterparty = "Test Market",
                accountLabel = "Gulf Card XX0099",
                captureChannel = "manual",
                status = "posted"
            )
        )

        val csv = LedgerCsvExporter.export(rows)
        val expected = buildString {
            append("timestamp_utc,direction,amount,currency,counterparty,account,capture_channel,status\r\n")
            append("2026-01-01T00:00:00Z,debit,1450.50,INR,\"Synth Roasters, \"\"North\"\" Branch\",SynthBank A/c XX4321,sms,posted\r\n")
            append("2026-01-01T01:00:00Z,credit,9800,JPY,\"Line1\nLine2 Cafe\",Demo Wallet,app_notification,edited\r\n")
            append("2026-01-01T02:00:00Z,debit,12.345,KWD,Test Market,Gulf Card XX0099,manual,posted\r\n")
        }
        assertEquals(expected, csv)
    }

    @Test
    fun `json backup codec round-trips accounts aliases and multi-currency transactions`() {
        val payload = samplePayload()
        val encoded = LedgerBackupCodec.encode(payload)
        val decoded = LedgerBackupCodec.decode(encoded)

        assertEquals(payload, decoded)
        assertFalse(decoded.includesRawAlerts)
        assertFalse(encoded.contains("raw_message"))
        assertFalse(encoded.contains("rawMessage"))
    }

    @Test
    fun `json backup codec fails closed on corrupt or unsupported payloads`() {
        assertDecodeFails("", LedgerBackupException.ErrorCode.INVALID_JSON)
        assertDecodeFails("{not valid json", LedgerBackupException.ErrorCode.INVALID_JSON)

        val validJson = LedgerBackupCodec.encode(samplePayload())

        // Wrong schema
        val wrongSchema = JSONObject(validJson).put("schema", "other.schema/1").toString()
        assertDecodeFails(wrongSchema, LedgerBackupException.ErrorCode.UNSUPPORTED_SCHEMA)

        // Future schema version
        val futureVersion = JSONObject(validJson).put("schema_version", 2).toString()
        assertDecodeFails(futureVersion, LedgerBackupException.ErrorCode.UNSUPPORTED_VERSION)

        // Float amount instead of 64-bit integer minor units
        val floatAmountRoot = JSONObject(validJson)
        floatAmountRoot.getJSONArray("transactions").getJSONObject(0)
            .put("amount_minor_units", 1450.50)
        assertDecodeFails(
            floatAmountRoot.toString(),
            LedgerBackupException.ErrorCode.INVALID_TRANSACTION
        )

        // Non-positive amount
        val zeroAmountRoot = JSONObject(validJson)
        zeroAmountRoot.getJSONArray("transactions").getJSONObject(0)
            .put("amount_minor_units", 0)
        assertDecodeFails(
            zeroAmountRoot.toString(),
            LedgerBackupException.ErrorCode.INVALID_TRANSACTION
        )

        // Mismatched currency scale (INR must be 2, not 3)
        val badScaleRoot = JSONObject(validJson)
        badScaleRoot.getJSONArray("transactions").getJSONObject(0)
            .put("currency_scale", 3)
        assertDecodeFails(
            badScaleRoot.toString(),
            LedgerBackupException.ErrorCode.INVALID_TRANSACTION
        )

        // Broken account reference
        val brokenRefRoot = JSONObject(validJson)
        brokenRefRoot.getJSONArray("transactions").getJSONObject(0)
            .put("account_id", "missing-account-id")
        assertDecodeFails(
            brokenRefRoot.toString(),
            LedgerBackupException.ErrorCode.BROKEN_REFERENCE
        )

        // Duplicate account id
        val dupAccountRoot = JSONObject(validJson)
        val firstAcct = dupAccountRoot.getJSONArray("accounts").getJSONObject(0)
        dupAccountRoot.getJSONArray("accounts").put(JSONObject(firstAcct.toString()))
        assertDecodeFails(
            dupAccountRoot.toString(),
            LedgerBackupException.ErrorCode.DUPLICATE_ID
        )
    }

    private fun assertDecodeFails(
        rawJson: String,
        expectedCode: LedgerBackupException.ErrorCode
    ) {
        try {
            LedgerBackupCodec.decode(rawJson)
            fail("Expected LedgerBackupException($expectedCode) but decode succeeded")
        } catch (error: LedgerBackupException) {
            assertEquals(expectedCode, error.code)
            assertTrue(error.message.orEmpty().isNotBlank())
        }
    }

    private fun samplePayload(): LedgerBackupPayload = LedgerBackupPayload(
        exportedAtUtc = "2026-01-01T12:00:00Z",
        sourcePlatform = LedgerBackupCodec.SOURCE_PLATFORM_ANDROID,
        includesRawAlerts = false,
        accounts = listOf(
            BackupAccountRecord(
                id = "acct-synth-1",
                name = "SynthBank A/c XX4321",
                bank = "SynthBank",
                type = "auto-extracted",
                accountKind = "bank_account",
                createdAtEpochMs = 1_767_225_000_000L,
                updatedAtEpochMs = 1_767_225_000_000L
            )
        ),
        accountAliases = listOf(
            BackupAccountAliasRecord(
                id = "alias-synth-1",
                accountId = "acct-synth-1",
                normalizedAliasHash = "a1b2c3d4e5f60001",
                aliasKind = "account_suffix",
                matchingScope = "bank_and_suffix",
                confirmedByUser = true,
                createdAtEpochMs = 1_767_225_100_000L
            )
        ),
        transactions = listOf(
            BackupTransactionRecord(
                id = "tx-synth-1",
                direction = "debit",
                amountMinorUnits = 145000L,
                currency = "INR",
                currencyScale = 2,
                counterparty = "Synthetic Cafe",
                accountId = "acct-synth-1",
                occurredAtEpochMs = 1_767_225_600_000L,
                captureChannel = "sms",
                sourceConnector = "android_sms",
                sourceMessageId = "provider:synth-1",
                sourceFingerprint = "fp-synth-1",
                sourceEventId = "evt-synth-1",
                isEdited = false,
                status = "posted",
                createdAtEpochMs = 1_767_225_600_000L,
                updatedAtEpochMs = 1_767_225_600_000L
            ),
            BackupTransactionRecord(
                id = "tx-synth-2",
                direction = "credit",
                amountMinorUnits = 25000L,
                currency = "KWD",
                currencyScale = 3,
                counterparty = "Synthetic Refund",
                accountId = "acct-synth-1",
                occurredAtEpochMs = 1_767_229_200_000L,
                captureChannel = "manual",
                sourceConnector = "manual",
                sourceMessageId = "provider:tx-synth-2",
                sourceFingerprint = "fp-synth-2",
                sourceEventId = "tx-synth-2",
                isEdited = true,
                status = "edited",
                createdAtEpochMs = 1_767_229_200_000L,
                updatedAtEpochMs = 1_767_229_300_000L
            )
        )
    )
}
