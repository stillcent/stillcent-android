package com.stillcent.data.backup

import java.time.Instant
import java.util.Locale

/**
 * Row model for human-readable, spreadsheet-ready CSV export of posted ledger
 * transactions. Raw alert bodies are intentionally excluded.
 */
data class CsvLedgerRow(
    val occurredAtEpochMs: Long,
    val direction: String,
    val amountMinorUnits: Long,
    val currencyCode: String,
    val currencyScale: Int,
    val counterparty: String,
    val accountLabel: String,
    val captureChannel: String,
    val status: String
)

/**
 * RFC 4180 compliant CSV exporter for StillCent posted transactions.
 *
 * Uses CRLF (`\r\n`) line endings, quotes any field containing comma, double
 * quote, CR, or LF (doubling internal quotes), and formats exact minor units
 * via [ExactMinorUnitDecimalFormatter] with zero floating-point math.
 */
object LedgerCsvExporter {
    const val CRLF = "\r\n"

    val HEADER_COLUMNS: List<String> = listOf(
        "timestamp_utc",
        "direction",
        "amount",
        "currency",
        "counterparty",
        "account",
        "capture_channel",
        "status"
    )

    fun export(rows: List<CsvLedgerRow>): String {
        val builder = StringBuilder()
        builder.append(HEADER_COLUMNS.joinToString(",") { escapeField(it) })
        builder.append(CRLF)
        for (row in rows) {
            val normalizedDirection = row.direction.trim().lowercase(Locale.ROOT)
            val normalizedCurrency = row.currencyCode.trim().uppercase(Locale.ROOT)
            val fields = listOf(
                Instant.ofEpochMilli(row.occurredAtEpochMs).toString(),
                normalizedDirection,
                ExactMinorUnitDecimalFormatter.format(row.amountMinorUnits, row.currencyScale),
                normalizedCurrency,
                row.counterparty,
                row.accountLabel,
                row.captureChannel.trim().lowercase(Locale.ROOT),
                row.status.trim().lowercase(Locale.ROOT)
            )
            builder.append(fields.joinToString(",") { escapeField(it) })
            builder.append(CRLF)
        }
        return builder.toString()
    }

    internal fun escapeField(value: String): String {
        val needsQuoting = value.any { ch ->
            ch == ',' || ch == '"' || ch == '\r' || ch == '\n'
        }
        if (!needsQuoting) return value
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
