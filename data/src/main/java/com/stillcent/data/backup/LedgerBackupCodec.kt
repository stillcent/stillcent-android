package com.stillcent.data.backup

import com.stillcent.data.repository.CurrencyScaleRegistry
import java.time.Instant
import java.util.Locale
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Safe, non-sensitive exception thrown when a local backup payload is corrupt,
 * malformed, or uses an unsupported schema version. Messages intentionally
 * never echo financial values, counterparties, or account names.
 */
class LedgerBackupException(
    val code: ErrorCode,
    message: String,
    cause: Throwable? = null
) : IllegalArgumentException(message, cause) {
    enum class ErrorCode {
        INVALID_JSON,
        UNSUPPORTED_SCHEMA,
        UNSUPPORTED_VERSION,
        INVALID_STRUCTURE,
        INVALID_ACCOUNT,
        INVALID_ALIAS,
        INVALID_TRANSACTION,
        DUPLICATE_ID,
        BROKEN_REFERENCE
    }
}

data class BackupAccountRecord(
    val id: String,
    val name: String,
    val bank: String,
    val type: String,
    val accountKind: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

data class BackupAccountAliasRecord(
    val id: String,
    val accountId: String,
    val normalizedAliasHash: String,
    val aliasKind: String,
    val matchingScope: String,
    val confirmedByUser: Boolean,
    val createdAtEpochMs: Long
)

data class BackupTransactionRecord(
    val id: String,
    val direction: String,
    val amountMinorUnits: Long,
    val currency: String,
    val currencyScale: Int,
    val counterparty: String,
    val accountId: String,
    val occurredAtEpochMs: Long,
    val captureChannel: String,
    val sourceConnector: String?,
    val sourceMessageId: String?,
    val sourceFingerprint: String?,
    val sourceEventId: String?,
    val isEdited: Boolean,
    val status: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

data class LedgerBackupPayload(
    val schema: String = LedgerBackupCodec.SCHEMA_ID,
    val schemaVersion: Int = LedgerBackupCodec.SCHEMA_VERSION,
    val exportedAtUtc: String,
    val sourcePlatform: String = LedgerBackupCodec.SOURCE_PLATFORM_ANDROID,
    val includesRawAlerts: Boolean = false,
    val accounts: List<BackupAccountRecord>,
    val accountAliases: List<BackupAccountAliasRecord>,
    val transactions: List<BackupTransactionRecord>
)

/**
 * Deterministic, strictly validated codec for StillCent's versioned local JSON
 * backup format (`stillcent.ledger-backup/1`).
 *
 * Raw alert bodies and SMS senders are excluded by design (`includes_raw_alerts = false`).
 */
object LedgerBackupCodec {
    const val SCHEMA_ID = "stillcent.ledger-backup/1"
    const val SCHEMA_VERSION = 1
    const val SOURCE_PLATFORM_ANDROID = "android"

    private val CURRENCY_CODE_REGEX = Regex("^[A-Z]{3}$")
    private val VALID_DIRECTIONS = setOf("debit", "credit")
    private val VALID_STATUSES = setOf("posted", "edited")

    fun encode(payload: LedgerBackupPayload): String {
        val root = JSONObject()
            .put("schema", payload.schema)
            .put("schema_version", payload.schemaVersion)
            .put("exported_at_utc", payload.exportedAtUtc)
            .put("source_platform", payload.sourcePlatform)
            .put("includes_raw_alerts", payload.includesRawAlerts)

        val accountsArray = JSONArray()
        for (account in payload.accounts) {
            accountsArray.put(
                JSONObject()
                    .put("id", account.id)
                    .put("name", account.name)
                    .put("bank", account.bank)
                    .put("type", account.type)
                    .put("account_kind", account.accountKind)
                    .put("created_at_epoch_ms", account.createdAtEpochMs)
                    .put("updated_at_epoch_ms", account.updatedAtEpochMs)
            )
        }
        root.put("accounts", accountsArray)

        val aliasesArray = JSONArray()
        for (alias in payload.accountAliases) {
            aliasesArray.put(
                JSONObject()
                    .put("id", alias.id)
                    .put("account_id", alias.accountId)
                    .put("normalized_alias_hash", alias.normalizedAliasHash)
                    .put("alias_kind", alias.aliasKind)
                    .put("matching_scope", alias.matchingScope)
                    .put("confirmed_by_user", alias.confirmedByUser)
                    .put("created_at_epoch_ms", alias.createdAtEpochMs)
            )
        }
        root.put("account_aliases", aliasesArray)

        val txArray = JSONArray()
        for (tx in payload.transactions) {
            val txObj = JSONObject()
                .put("id", tx.id)
                .put("direction", tx.direction)
                .put("amount_minor_units", tx.amountMinorUnits)
                .put("currency", tx.currency)
                .put("currency_scale", tx.currencyScale)
                .put("counterparty", tx.counterparty)
                .put("account_id", tx.accountId)
                .put("occurred_at_epoch_ms", tx.occurredAtEpochMs)
                .put("capture_channel", tx.captureChannel)
                .put("is_edited", tx.isEdited)
                .put("status", tx.status)
                .put("created_at_epoch_ms", tx.createdAtEpochMs)
                .put("updated_at_epoch_ms", tx.updatedAtEpochMs)
            tx.sourceConnector?.let { txObj.put("source_connector", it) }
            tx.sourceMessageId?.let { txObj.put("source_message_id", it) }
            tx.sourceFingerprint?.let { txObj.put("source_fingerprint", it) }
            tx.sourceEventId?.let { txObj.put("source_event_id", it) }
            txArray.put(txObj)
        }
        root.put("transactions", txArray)

        return root.toString(2)
    }

    fun decode(rawJson: String): LedgerBackupPayload {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            throw LedgerBackupException(
                LedgerBackupException.ErrorCode.INVALID_JSON,
                "Backup file is empty."
            )
        }
        val root = try {
            JSONObject(trimmed)
        } catch (error: JSONException) {
            throw LedgerBackupException(
                LedgerBackupException.ErrorCode.INVALID_JSON,
                "Backup file is not valid JSON.",
                error
            )
        }

        val schema = requireNonBlankString(
            root,
            "schema",
            LedgerBackupException.ErrorCode.UNSUPPORTED_SCHEMA,
            "Backup file is missing a valid schema identifier."
        )
        if (schema != SCHEMA_ID) {
            throw LedgerBackupException(
                LedgerBackupException.ErrorCode.UNSUPPORTED_SCHEMA,
                "Unsupported backup schema."
            )
        }

        val schemaVersion = requireStrictInt(
            root,
            "schema_version",
            LedgerBackupException.ErrorCode.UNSUPPORTED_VERSION,
            "Backup file is missing a valid schema version."
        )
        if (schemaVersion != SCHEMA_VERSION) {
            throw LedgerBackupException(
                LedgerBackupException.ErrorCode.UNSUPPORTED_VERSION,
                "Unsupported backup schema version ($schemaVersion)."
            )
        }

        val exportedAtUtc = requireNonBlankString(
            root,
            "exported_at_utc",
            LedgerBackupException.ErrorCode.INVALID_STRUCTURE,
            "Backup file is missing export timestamp."
        )
        runCatching { Instant.parse(exportedAtUtc) }.getOrElse { error ->
            throw LedgerBackupException(
                LedgerBackupException.ErrorCode.INVALID_STRUCTURE,
                "Backup file has an invalid export timestamp.",
                error
            )
        }

        val sourcePlatform = optionalNonBlankString(
            root,
            "source_platform",
            LedgerBackupException.ErrorCode.INVALID_STRUCTURE,
            "Backup file has an invalid source platform."
        ) ?: "unknown"

        val includesRawAlerts = if (root.has("includes_raw_alerts")) {
            requireStrictBoolean(
                root,
                "includes_raw_alerts",
                LedgerBackupException.ErrorCode.INVALID_STRUCTURE,
                "Backup file has an invalid raw-alerts flag."
            )
        } else {
            false
        }

        val accountsArray = requireJsonArray(root, "accounts")
        val aliasesArray = requireJsonArray(root, "account_aliases")
        val transactionsArray = requireJsonArray(root, "transactions")

        val accountIds = HashSet<String>(accountsArray.length())
        val accounts = ArrayList<BackupAccountRecord>(accountsArray.length())
        for (index in 0 until accountsArray.length()) {
            val item = requireArrayObject(
                accountsArray,
                index,
                LedgerBackupException.ErrorCode.INVALID_ACCOUNT,
                "Backup contains a malformed account entry at index $index."
            )
            val id = requireNonBlankString(
                item,
                "id",
                LedgerBackupException.ErrorCode.INVALID_ACCOUNT,
                "Backup account at index $index is missing an id."
            )
            if (!accountIds.add(id)) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.DUPLICATE_ID,
                    "Backup contains duplicate account ids."
                )
            }
            val name = requireNonBlankString(
                item,
                "name",
                LedgerBackupException.ErrorCode.INVALID_ACCOUNT,
                "Backup account at index $index is missing a name."
            )
            val bank = requireNonBlankString(
                item,
                "bank",
                LedgerBackupException.ErrorCode.INVALID_ACCOUNT,
                "Backup account at index $index is missing a bank."
            )
            val type = requireNonBlankString(
                item,
                "type",
                LedgerBackupException.ErrorCode.INVALID_ACCOUNT,
                "Backup account at index $index is missing a type."
            )
            val accountKind = optionalNonBlankString(
                item,
                "account_kind",
                LedgerBackupException.ErrorCode.INVALID_ACCOUNT,
                "Backup account at index $index has an invalid account_kind."
            ) ?: "bank_account"
            val createdAt = requireNonNegativeLong(
                item,
                "created_at_epoch_ms",
                LedgerBackupException.ErrorCode.INVALID_ACCOUNT,
                "Backup account at index $index has an invalid created timestamp."
            )
            val updatedAt = requireNonNegativeLong(
                item,
                "updated_at_epoch_ms",
                LedgerBackupException.ErrorCode.INVALID_ACCOUNT,
                "Backup account at index $index has an invalid updated timestamp."
            )
            accounts.add(
                BackupAccountRecord(
                    id = id,
                    name = name,
                    bank = bank,
                    type = type,
                    accountKind = accountKind,
                    createdAtEpochMs = createdAt,
                    updatedAtEpochMs = updatedAt
                )
            )
        }

        val aliasIds = HashSet<String>(aliasesArray.length())
        val aliases = ArrayList<BackupAccountAliasRecord>(aliasesArray.length())
        for (index in 0 until aliasesArray.length()) {
            val item = requireArrayObject(
                aliasesArray,
                index,
                LedgerBackupException.ErrorCode.INVALID_ALIAS,
                "Backup contains a malformed account alias entry at index $index."
            )
            val id = requireNonBlankString(
                item,
                "id",
                LedgerBackupException.ErrorCode.INVALID_ALIAS,
                "Backup account alias at index $index is missing an id."
            )
            if (!aliasIds.add(id)) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.DUPLICATE_ID,
                    "Backup contains duplicate account alias ids."
                )
            }
            val accountId = requireNonBlankString(
                item,
                "account_id",
                LedgerBackupException.ErrorCode.INVALID_ALIAS,
                "Backup account alias at index $index is missing an account_id."
            )
            if (accountId !in accountIds) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.BROKEN_REFERENCE,
                    "Backup account alias at index $index references an unknown account."
                )
            }
            val aliasHash = requireNonBlankString(
                item,
                "normalized_alias_hash",
                LedgerBackupException.ErrorCode.INVALID_ALIAS,
                "Backup account alias at index $index is missing normalized_alias_hash."
            )
            val aliasKind = requireNonBlankString(
                item,
                "alias_kind",
                LedgerBackupException.ErrorCode.INVALID_ALIAS,
                "Backup account alias at index $index is missing alias_kind."
            )
            val matchingScope = requireNonBlankString(
                item,
                "matching_scope",
                LedgerBackupException.ErrorCode.INVALID_ALIAS,
                "Backup account alias at index $index is missing matching_scope."
            )
            val confirmedByUser = requireStrictBoolean(
                item,
                "confirmed_by_user",
                LedgerBackupException.ErrorCode.INVALID_ALIAS,
                "Backup account alias at index $index has an invalid confirmed_by_user flag."
            )
            val createdAt = requireNonNegativeLong(
                item,
                "created_at_epoch_ms",
                LedgerBackupException.ErrorCode.INVALID_ALIAS,
                "Backup account alias at index $index has an invalid created timestamp."
            )
            aliases.add(
                BackupAccountAliasRecord(
                    id = id,
                    accountId = accountId,
                    normalizedAliasHash = aliasHash,
                    aliasKind = aliasKind,
                    matchingScope = matchingScope,
                    confirmedByUser = confirmedByUser,
                    createdAtEpochMs = createdAt
                )
            )
        }

        val txIds = HashSet<String>(transactionsArray.length())
        val transactions = ArrayList<BackupTransactionRecord>(transactionsArray.length())
        for (index in 0 until transactionsArray.length()) {
            val item = requireArrayObject(
                transactionsArray,
                index,
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup contains a malformed transaction entry at index $index."
            )
            val id = requireNonBlankString(
                item,
                "id",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index is missing an id."
            )
            if (!txIds.add(id)) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.DUPLICATE_ID,
                    "Backup contains duplicate transaction ids."
                )
            }
            val direction = requireNonBlankString(
                item,
                "direction",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index is missing a direction."
            ).lowercase(Locale.ROOT)
            if (direction !in VALID_DIRECTIONS) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                    "Backup transaction at index $index has an invalid direction."
                )
            }
            val amountMinorUnits = requireStrictLong(
                item,
                "amount_minor_units",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid integer amount."
            )
            if (amountMinorUnits <= 0L) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                    "Backup transaction at index $index must have a positive amount."
                )
            }
            val currency = requireNonBlankString(
                item,
                "currency",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index is missing a currency code."
            ).uppercase(Locale.ROOT)
            if (!CURRENCY_CODE_REGEX.matches(currency)) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                    "Backup transaction at index $index has an invalid ISO-4217 currency code."
                )
            }
            val currencyScale = requireStrictInt(
                item,
                "currency_scale",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid currency scale."
            )
            if (currencyScale !in 0..ExactMinorUnitDecimalFormatter.MAX_SUPPORTED_SCALE) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                    "Backup transaction at index $index has an out-of-range currency scale."
                )
            }
            val registryScale = CurrencyScaleRegistry.scale(currency)
            if (registryScale != null && registryScale != currencyScale) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                    "Backup transaction at index $index has a mismatched currency scale."
                )
            }
            val counterparty = requireNonBlankString(
                item,
                "counterparty",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index is missing a counterparty."
            )
            val accountId = requireNonBlankString(
                item,
                "account_id",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index is missing an account_id."
            )
            if (accountId !in accountIds) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.BROKEN_REFERENCE,
                    "Backup transaction at index $index references an unknown account."
                )
            }
            val occurredAt = requireNonNegativeLong(
                item,
                "occurred_at_epoch_ms",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid occurred timestamp."
            )
            val captureChannel = requireNonBlankString(
                item,
                "capture_channel",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index is missing a capture_channel."
            ).lowercase(Locale.ROOT)
            val sourceConnector = optionalNonBlankString(
                item,
                "source_connector",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid source_connector."
            )
            val sourceMessageId = optionalNonBlankString(
                item,
                "source_message_id",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid source_message_id."
            )
            val sourceFingerprint = optionalNonBlankString(
                item,
                "source_fingerprint",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid source_fingerprint."
            )
            val sourceEventId = optionalNonBlankString(
                item,
                "source_event_id",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid source_event_id."
            )
            val isEdited = requireStrictBoolean(
                item,
                "is_edited",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid is_edited flag."
            )
            val status = requireNonBlankString(
                item,
                "status",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index is missing a status."
            ).lowercase(Locale.ROOT)
            if (status !in VALID_STATUSES) {
                throw LedgerBackupException(
                    LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                    "Backup transaction at index $index has an invalid status."
                )
            }
            val createdAt = requireNonNegativeLong(
                item,
                "created_at_epoch_ms",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid created timestamp."
            )
            val updatedAt = requireNonNegativeLong(
                item,
                "updated_at_epoch_ms",
                LedgerBackupException.ErrorCode.INVALID_TRANSACTION,
                "Backup transaction at index $index has an invalid updated timestamp."
            )
            transactions.add(
                BackupTransactionRecord(
                    id = id,
                    direction = direction,
                    amountMinorUnits = amountMinorUnits,
                    currency = currency,
                    currencyScale = currencyScale,
                    counterparty = counterparty,
                    accountId = accountId,
                    occurredAtEpochMs = occurredAt,
                    captureChannel = captureChannel,
                    sourceConnector = sourceConnector,
                    sourceMessageId = sourceMessageId,
                    sourceFingerprint = sourceFingerprint,
                    sourceEventId = sourceEventId,
                    isEdited = isEdited,
                    status = status,
                    createdAtEpochMs = createdAt,
                    updatedAtEpochMs = updatedAt
                )
            )
        }

        return LedgerBackupPayload(
            schema = schema,
            schemaVersion = schemaVersion,
            exportedAtUtc = exportedAtUtc,
            sourcePlatform = sourcePlatform,
            includesRawAlerts = includesRawAlerts,
            accounts = accounts,
            accountAliases = aliases,
            transactions = transactions
        )
    }

    private fun requireJsonArray(obj: JSONObject, key: String): JSONArray {
        if (!obj.has(key) || obj.isNull(key)) {
            throw LedgerBackupException(
                LedgerBackupException.ErrorCode.INVALID_STRUCTURE,
                "Backup file is missing required '$key' array."
            )
        }
        val raw = obj.get(key)
        if (raw !is JSONArray) {
            throw LedgerBackupException(
                LedgerBackupException.ErrorCode.INVALID_STRUCTURE,
                "Backup field '$key' must be an array."
            )
        }
        return raw
    }

    private fun requireArrayObject(
        array: JSONArray,
        index: Int,
        code: LedgerBackupException.ErrorCode,
        message: String
    ): JSONObject {
        val raw = array.get(index)
        if (raw !is JSONObject) {
            throw LedgerBackupException(code, message)
        }
        return raw
    }

    private fun requireNonBlankString(
        obj: JSONObject,
        key: String,
        code: LedgerBackupException.ErrorCode,
        message: String
    ): String {
        if (!obj.has(key) || obj.isNull(key)) {
            throw LedgerBackupException(code, message)
        }
        val raw = obj.get(key)
        if (raw !is String || raw.isBlank()) {
            throw LedgerBackupException(code, message)
        }
        return raw.trim()
    }

    private fun optionalNonBlankString(
        obj: JSONObject,
        key: String,
        code: LedgerBackupException.ErrorCode,
        message: String
    ): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val raw = obj.get(key)
        if (raw !is String || raw.isBlank()) {
            throw LedgerBackupException(code, message)
        }
        return raw.trim()
    }

    private fun requireStrictBoolean(
        obj: JSONObject,
        key: String,
        code: LedgerBackupException.ErrorCode,
        message: String
    ): Boolean {
        if (!obj.has(key) || obj.isNull(key)) {
            throw LedgerBackupException(code, message)
        }
        val raw = obj.get(key)
        if (raw !is Boolean) {
            throw LedgerBackupException(code, message)
        }
        return raw
    }

    private fun requireStrictInt(
        obj: JSONObject,
        key: String,
        code: LedgerBackupException.ErrorCode,
        message: String
    ): Int {
        val value = requireStrictLong(obj, key, code, message)
        if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) {
            throw LedgerBackupException(code, message)
        }
        return value.toInt()
    }

    private fun requireNonNegativeLong(
        obj: JSONObject,
        key: String,
        code: LedgerBackupException.ErrorCode,
        message: String
    ): Long {
        val value = requireStrictLong(obj, key, code, message)
        if (value < 0L) {
            throw LedgerBackupException(code, message)
        }
        return value
    }

    private fun requireStrictLong(
        obj: JSONObject,
        key: String,
        code: LedgerBackupException.ErrorCode,
        message: String
    ): Long {
        if (!obj.has(key) || obj.isNull(key)) {
            throw LedgerBackupException(code, message)
        }
        return when (val raw = obj.get(key)) {
            is Int -> raw.toLong()
            is Long -> raw
            else -> throw LedgerBackupException(code, message)
        }
    }
}
