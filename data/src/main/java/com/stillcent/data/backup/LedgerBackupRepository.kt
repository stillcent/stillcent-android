package com.stillcent.data.backup

import androidx.room.withTransaction
import com.stillcent.data.db.AppDatabase
import com.stillcent.data.db.dao.AccountDao
import com.stillcent.data.db.dao.TransactionDao
import com.stillcent.data.db.dao.TransactionLinkedSourceDao
import com.stillcent.data.db.dao.TransactionRevisionDao
import com.stillcent.data.db.entity.AccountAliasEntity
import com.stillcent.data.db.entity.AccountEntity
import com.stillcent.data.db.entity.TransactionEntity
import com.stillcent.data.model.SmsSourceIdentity
import com.stillcent.data.repository.ProcessingConfigurationRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class CsvExportResult(
    val csvContent: String,
    val transactionCount: Int
)

data class JsonBackupExportResult(
    val jsonContent: String,
    val accountCount: Int,
    val aliasCount: Int,
    val transactionCount: Int
)

data class BackupRestoreResult(
    val accountsImported: Int,
    val accountsSkipped: Int,
    val aliasesImported: Int,
    val aliasesSkipped: Int,
    val transactionsImported: Int,
    val transactionsSkipped: Int
)

/**
 * Offline-only local export (CSV & versioned JSON) and atomic, duplicate-safe
 * JSON backup restore backed by SQLCipher Room.
 *
 * Invariants:
 * - Zero network calls, zero telemetry, zero financial logging.
 * - Raw alert bodies and SMS senders are excluded from exported files.
 * - Exact 64-bit integer minor-unit math for all modern rows.
 * - Restore validates strictly before opening a DB transaction and applies
 *   changes atomically inside [AppDatabase.withTransaction], failing closed
 *   without mutating existing data on any error.
 */
@Singleton
class LedgerBackupRepository @Inject constructor(
    private val appDatabase: AppDatabase,
    private val transactionDao: TransactionDao,
    private val accountDao: AccountDao,
    private val revisionDao: TransactionRevisionDao,
    private val linkedSourceDao: TransactionLinkedSourceDao,
    private val processingConfigurationRepository: ProcessingConfigurationRepository
) {

    suspend fun exportCsv(): CsvExportResult {
        val fallbackCurrency =
            processingConfigurationRepository.confirmedPrimaryCurrency() ?: DEFAULT_CURRENCY
        val rows = appDatabase.withTransaction {
            val accountsById = accountDao.getAllOnce().associateBy { it.id }
            val transactions = transactionDao.getAllOnce()
            transactions.map { tx ->
                val resolvedCurrency = resolveCurrency(tx, fallbackCurrency)
                val resolvedScale = resolveScale(tx, resolvedCurrency)
                val resolvedMinorUnits = resolveMinorUnits(tx, resolvedScale)
                val channel = resolveCaptureChannel(tx)
                val accountName = accountsById[tx.accountId]?.name.orEmpty()
                CsvLedgerRow(
                    occurredAtEpochMs = tx.date,
                    direction = tx.type.lowercase(Locale.ROOT),
                    amountMinorUnits = resolvedMinorUnits,
                    currencyCode = resolvedCurrency,
                    currencyScale = resolvedScale,
                    counterparty = tx.merchant,
                    accountLabel = accountName,
                    captureChannel = channel,
                    status = if (tx.isEdited) STATUS_EDITED else STATUS_POSTED
                )
            }
        }
        return CsvExportResult(
            csvContent = LedgerCsvExporter.export(rows),
            transactionCount = rows.size
        )
    }

    suspend fun exportJsonBackup(
        exportedAtEpochMs: Long = System.currentTimeMillis()
    ): JsonBackupExportResult {
        val fallbackCurrency =
            processingConfigurationRepository.confirmedPrimaryCurrency() ?: DEFAULT_CURRENCY
        val payload = appDatabase.withTransaction {
            val accounts = accountDao.getAllOnce()
                .sortedWith(compareBy<AccountEntity> { it.createdAt }.thenBy { it.id })
            val accountIds = accounts.map { it.id }.toSet()
            val aliases = revisionDao.getAllAccountAliasesOnce()
                .filter { it.accountId in accountIds }
                .sortedWith(compareBy<AccountAliasEntity> { it.createdAt }.thenBy { it.id })
            val transactions = transactionDao.getAllOnce()

            val backupAccounts = accounts.map { account ->
                BackupAccountRecord(
                    id = account.id,
                    name = account.name,
                    bank = account.bank,
                    type = account.type,
                    accountKind = account.accountKind,
                    createdAtEpochMs = account.createdAt,
                    updatedAtEpochMs = account.updatedAt
                )
            }
            val backupAliases = aliases.map { alias ->
                BackupAccountAliasRecord(
                    id = alias.id,
                    accountId = alias.accountId,
                    normalizedAliasHash = alias.normalizedAliasHash,
                    aliasKind = alias.aliasKind,
                    matchingScope = alias.matchingScope,
                    confirmedByUser = alias.confirmedByUser,
                    createdAtEpochMs = alias.createdAt
                )
            }
            val backupTransactions = transactions
                .filter { it.accountId in accountIds }
                .map { tx ->
                    val resolvedCurrency = resolveCurrency(tx, fallbackCurrency)
                    val resolvedScale = resolveScale(tx, resolvedCurrency)
                    val resolvedMinorUnits = resolveMinorUnits(tx, resolvedScale)
                    val channel = resolveCaptureChannel(tx)
                    BackupTransactionRecord(
                        id = tx.id,
                        direction = tx.type.lowercase(Locale.ROOT),
                        amountMinorUnits = resolvedMinorUnits,
                        currency = resolvedCurrency,
                        currencyScale = resolvedScale,
                        counterparty = tx.merchant,
                        accountId = tx.accountId,
                        occurredAtEpochMs = tx.date,
                        captureChannel = channel,
                        sourceConnector = tx.sourceConnector,
                        sourceMessageId = tx.sourceMessageId,
                        sourceFingerprint = tx.sourceFingerprint,
                        sourceEventId = tx.sourceEventId ?: tx.id,
                        isEdited = tx.isEdited,
                        status = if (tx.isEdited) STATUS_EDITED else STATUS_POSTED,
                        createdAtEpochMs = tx.createdAt,
                        updatedAtEpochMs = tx.updatedAt
                    )
                }

            LedgerBackupPayload(
                schema = LedgerBackupCodec.SCHEMA_ID,
                schemaVersion = LedgerBackupCodec.SCHEMA_VERSION,
                exportedAtUtc = Instant.ofEpochMilli(exportedAtEpochMs).toString(),
                sourcePlatform = LedgerBackupCodec.SOURCE_PLATFORM_ANDROID,
                includesRawAlerts = false,
                accounts = backupAccounts,
                accountAliases = backupAliases,
                transactions = backupTransactions
            )
        }

        return JsonBackupExportResult(
            jsonContent = LedgerBackupCodec.encode(payload),
            accountCount = payload.accounts.size,
            aliasCount = payload.accountAliases.size,
            transactionCount = payload.transactions.size
        )
    }

    /**
     * Strictly validates [rawJson] and atomically merges accounts, aliases, and
     * transactions into SQLCipher Room.
     *
     * - Fails closed on any schema, version, reference, or format error without
     *   touching existing database rows.
     * - Duplicate-safe and idempotent: re-importing the same backup skips
     *   already-present accounts, aliases, and transactions without error.
     */
    suspend fun restoreJsonBackup(rawJson: String): BackupRestoreResult {
        val payload = LedgerBackupCodec.decode(rawJson)

        return appDatabase.withTransaction {
            var accountsImported = 0
            var accountsSkipped = 0
            var aliasesImported = 0
            var aliasesSkipped = 0
            var transactionsImported = 0
            var transactionsSkipped = 0

            val existingAccountIds = accountDao.getAllOnce().map { it.id }.toHashSet()
            for (account in payload.accounts) {
                if (account.id in existingAccountIds) {
                    accountsSkipped++
                    continue
                }
                val rowId = accountDao.insertIgnore(
                    AccountEntity(
                        id = account.id,
                        name = account.name,
                        bank = account.bank,
                        type = account.type,
                        createdAt = account.createdAtEpochMs,
                        updatedAt = account.updatedAtEpochMs,
                        accountKind = account.accountKind
                    )
                )
                if (rowId != -1L) {
                    existingAccountIds.add(account.id)
                    accountsImported++
                } else {
                    accountsSkipped++
                }
            }

            val existingAliases = revisionDao.getAllAccountAliasesOnce()
            val existingAliasIds = existingAliases.map { it.id }.toHashSet()
            val existingAliasKeys = existingAliases.map { alias ->
                AliasCompositeKey(
                    accountId = alias.accountId,
                    normalizedAliasHash = alias.normalizedAliasHash,
                    matchingScope = alias.matchingScope
                )
            }.toHashSet()

            for (alias in payload.accountAliases) {
                val compositeKey = AliasCompositeKey(
                    accountId = alias.accountId,
                    normalizedAliasHash = alias.normalizedAliasHash,
                    matchingScope = alias.matchingScope
                )
                if (alias.id in existingAliasIds || compositeKey in existingAliasKeys) {
                    aliasesSkipped++
                    continue
                }
                val rowId = revisionDao.insertAccountAliasIgnore(
                    AccountAliasEntity(
                        id = alias.id,
                        accountId = alias.accountId,
                        normalizedAliasHash = alias.normalizedAliasHash,
                        aliasKind = alias.aliasKind,
                        matchingScope = alias.matchingScope,
                        confirmedByUser = alias.confirmedByUser,
                        createdAt = alias.createdAtEpochMs
                    )
                )
                if (rowId != -1L) {
                    existingAliasIds.add(alias.id)
                    existingAliasKeys.add(compositeKey)
                    aliasesImported++
                } else {
                    aliasesSkipped++
                }
            }

            for (tx in payload.transactions) {
                if (transactionDao.getById(tx.id) != null) {
                    transactionsSkipped++
                    continue
                }
                val connector = tx.sourceConnector
                    ?: connectorFromChannel(tx.captureChannel)
                val messageId = tx.sourceMessageId
                    ?: "backup:${tx.id}"
                val fingerprint = tx.sourceFingerprint
                    ?: sha256("backup|${tx.id}")
                val eventId = tx.sourceEventId ?: tx.id

                val existingBySource = transactionDao.findBySource(
                    connector = connector,
                    messageId = messageId,
                    providerMessageId = null,
                    fingerprint = fingerprint,
                    alternateFingerprint = null
                )
                if (existingBySource != null &&
                    (existingBySource.sourceEventId ?: existingBySource.id) == eventId
                ) {
                    transactionsSkipped++
                    continue
                }

                // Legacy Double column retained for Room v10 schema compatibility;
                // exactMinorUnits + currencyCode + currencyScale are authoritative.
                val compatDouble = BigDecimal.valueOf(tx.amountMinorUnits)
                    .movePointLeft(tx.currencyScale)
                    .toDouble()

                val entity = TransactionEntity(
                    id = tx.id,
                    amount = compatDouble,
                    merchant = tx.counterparty,
                    date = tx.occurredAtEpochMs,
                    type = tx.direction,
                    accountId = tx.accountId,
                    rawMessage = "",
                    sender = "",
                    isEdited = tx.isEdited,
                    createdAt = tx.createdAtEpochMs,
                    updatedAt = tx.updatedAtEpochMs,
                    sourceConnector = connector,
                    sourceProviderMessageId = null,
                    sourceMessageId = messageId,
                    sourceFingerprint = fingerprint,
                    sourceAlternateFingerprint = null,
                    sourceId = null,
                    sourceEventId = eventId,
                    exactMinorUnits = tx.amountMinorUnits,
                    currencyCode = tx.currency,
                    currencyScale = tx.currencyScale,
                    currencyProvenance = PROVENANCE_BACKUP_RESTORE,
                    timestampProvenance = PROVENANCE_BACKUP_RESTORE,
                    currentRevisionId = null,
                    projectionState = "current",
                    legacyPrecisionStatus = "exact_minor_units"
                )

                val rowId = transactionDao.insert(entity)
                if (rowId != -1L) {
                    transactionsImported++
                } else {
                    transactionsSkipped++
                }
            }

            BackupRestoreResult(
                accountsImported = accountsImported,
                accountsSkipped = accountsSkipped,
                aliasesImported = aliasesImported,
                aliasesSkipped = aliasesSkipped,
                transactionsImported = transactionsImported,
                transactionsSkipped = transactionsSkipped
            )
        }
    }

    private suspend fun resolveCaptureChannel(tx: TransactionEntity): String {
        val linked = linkedSourceDao.getForTransaction(tx.id)
        linked.firstOrNull()?.sourceChannel?.takeIf { it.isNotBlank() }?.let { return it }
        return when (tx.sourceConnector) {
            SmsSourceIdentity.ANDROID_NOTIFICATION_CONNECTOR -> "app_notification"
            SmsSourceIdentity.EMAIL_NOTIFICATION_CONNECTOR -> "email_notification"
            SmsSourceIdentity.MANUAL_CONNECTOR -> "manual"
            BACKUP_CONNECTOR -> "backup_import"
            else -> "sms"
        }
    }

    private fun connectorFromChannel(channel: String): String = when (channel.lowercase(Locale.ROOT)) {
        "app_notification" -> SmsSourceIdentity.ANDROID_NOTIFICATION_CONNECTOR
        "email_notification" -> SmsSourceIdentity.EMAIL_NOTIFICATION_CONNECTOR
        "manual" -> SmsSourceIdentity.MANUAL_CONNECTOR
        "sms" -> SmsSourceIdentity.ANDROID_SMS_CONNECTOR
        else -> BACKUP_CONNECTOR
    }

    private fun resolveCurrency(tx: TransactionEntity, fallbackCurrency: String): String =
        tx.currencyCode?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
            ?: fallbackCurrency.trim().uppercase(Locale.ROOT).ifEmpty { DEFAULT_CURRENCY }

    private fun resolveScale(tx: TransactionEntity, currency: String): Int =
        tx.currencyScale?.takeIf { it in 0..ExactMinorUnitDecimalFormatter.MAX_SUPPORTED_SCALE }
            ?: ExactMinorUnitDecimalFormatter.resolveScale(currency)

    private fun resolveMinorUnits(tx: TransactionEntity, scale: Int): Long {
        tx.exactMinorUnits?.let { return it }
        // Legacy pre-v6 fallback only when exactMinorUnits was never recorded.
        return BigDecimal.valueOf(tx.amount)
            .setScale(scale, RoundingMode.HALF_UP)
            .movePointRight(scale)
            .longValueExact()
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte) }

    private data class AliasCompositeKey(
        val accountId: String,
        val normalizedAliasHash: String,
        val matchingScope: String
    )

    companion object {
        const val DEFAULT_CURRENCY = "INR"
        const val STATUS_POSTED = "posted"
        const val STATUS_EDITED = "edited"
        const val BACKUP_CONNECTOR = "backup_import"
        const val PROVENANCE_BACKUP_RESTORE = "backup_restore"
    }
}
