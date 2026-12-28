package com.stillcent.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stillcent.data.db.AppDatabase
import com.stillcent.data.db.entity.AccountAliasEntity
import com.stillcent.data.db.entity.AccountEntity
import com.stillcent.data.db.entity.TransactionEntity
import com.stillcent.data.db.entity.TransactionLinkedSourceEntity
import com.stillcent.data.model.SmsSourceIdentity
import com.stillcent.data.repository.ProcessingConfigurationRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LedgerBackupRepositoryTest {

    private lateinit var context: Context
    private lateinit var sourceDb: AppDatabase
    private lateinit var targetDb: AppDatabase
    private lateinit var sourceRepo: LedgerBackupRepository
    private lateinit var targetRepo: LedgerBackupRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        sourceDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        targetDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val configRepo = ProcessingConfigurationRepository(context)
        configRepo.confirmPrimaryCurrency("INR")

        sourceRepo = LedgerBackupRepository(
            appDatabase = sourceDb,
            transactionDao = sourceDb.transactionDao(),
            accountDao = sourceDb.accountDao(),
            revisionDao = sourceDb.transactionRevisionDao(),
            linkedSourceDao = sourceDb.transactionLinkedSourceDao(),
            processingConfigurationRepository = configRepo
        )
        targetRepo = LedgerBackupRepository(
            appDatabase = targetDb,
            transactionDao = targetDb.transactionDao(),
            accountDao = targetDb.accountDao(),
            revisionDao = targetDb.transactionRevisionDao(),
            linkedSourceDao = targetDb.transactionLinkedSourceDao(),
            processingConfigurationRepository = configRepo
        )
    }

    @After
    fun tearDown() {
        sourceDb.close()
        targetDb.close()
    }

    @Test
    fun `csv export formats multi-currency minor units and excludes raw alerts`() = runBlocking {
        seedSyntheticLedger(sourceDb)

        val csvResult = sourceRepo.exportCsv()
        assertEquals(3, csvResult.transactionCount)
        assertFalse(csvResult.csvContent.contains("SYNTHETIC_SECRET_SMS_BODY"))
        assertTrue(csvResult.csvContent.contains("1450.50,INR"))
        assertTrue(csvResult.csvContent.contains("9800,JPY"))
        assertTrue(csvResult.csvContent.contains("12.345,KWD"))
        assertTrue(csvResult.csvContent.contains("app_notification"))
        assertTrue(csvResult.csvContent.contains("manual"))
        assertTrue(csvResult.csvContent.contains("sms"))
    }

    @Test
    fun `json backup round-trips cleanly onto fresh database and is idempotent on repeat restore`() =
        runBlocking {
            seedSyntheticLedger(sourceDb)

            val exported = sourceRepo.exportJsonBackup(exportedAtEpochMs = 1_767_240_000_000L)
            assertEquals(2, exported.accountCount)
            assertEquals(1, exported.aliasCount)
            assertEquals(3, exported.transactionCount)
            assertFalse(exported.jsonContent.contains("SYNTHETIC_SECRET_SMS_BODY"))
            assertFalse(exported.jsonContent.contains("SYNTH-SENDER"))

            val firstRestore = targetRepo.restoreJsonBackup(exported.jsonContent)
            assertEquals(2, firstRestore.accountsImported)
            assertEquals(0, firstRestore.accountsSkipped)
            assertEquals(1, firstRestore.aliasesImported)
            assertEquals(0, firstRestore.aliasesSkipped)
            assertEquals(3, firstRestore.transactionsImported)
            assertEquals(0, firstRestore.transactionsSkipped)

            val restoredAccounts = targetDb.accountDao().getAllOnce()
            val restoredAliases = targetDb.transactionRevisionDao().getAllAccountAliasesOnce()
            val restoredTransactions = targetDb.transactionDao().getAllOnce()
            assertEquals(2, restoredAccounts.size)
            assertEquals(1, restoredAliases.size)
            assertEquals(3, restoredTransactions.size)

            val kwdTx = restoredTransactions.first { it.currencyCode == "KWD" }
            assertEquals(12345L, kwdTx.exactMinorUnits)
            assertEquals(3, kwdTx.currencyScale)
            assertEquals("", kwdTx.rawMessage)
            assertEquals("", kwdTx.sender)

            // Second restore of exact same backup must be 100% duplicate-safe / idempotent
            val secondRestore = targetRepo.restoreJsonBackup(exported.jsonContent)
            assertEquals(0, secondRestore.accountsImported)
            assertEquals(2, secondRestore.accountsSkipped)
            assertEquals(0, secondRestore.aliasesImported)
            assertEquals(1, secondRestore.aliasesSkipped)
            assertEquals(0, secondRestore.transactionsImported)
            assertEquals(3, secondRestore.transactionsSkipped)
            assertEquals(3, targetDb.transactionDao().getAllOnce().size)
        }

    @Test
    fun `corrupt and unsupported backup files fail closed without mutating existing database`() =
        runBlocking {
            seedSyntheticLedger(targetDb)
            val beforeAccounts = targetDb.accountDao().getAllOnce()
            val beforeAliases = targetDb.transactionRevisionDao().getAllAccountAliasesOnce()
            val beforeTransactions = targetDb.transactionDao().getAllOnce()

            val validExport = targetRepo.exportJsonBackup(1_767_240_000_000L).jsonContent
            val futureVersionJson = JSONObject(validExport).put("schema_version", 99).toString()
            val corruptJson = "{ \"schema\": \"stillcent.ledger-backup/1\", \"accounts\": ["

            for (badPayload in listOf(corruptJson, futureVersionJson, "")) {
                try {
                    targetRepo.restoreJsonBackup(badPayload)
                    fail("Expected restore to fail closed for invalid payload")
                } catch (_: LedgerBackupException) {
                    // Expected
                }
            }

            assertEquals(beforeAccounts, targetDb.accountDao().getAllOnce())
            assertEquals(beforeAliases, targetDb.transactionRevisionDao().getAllAccountAliasesOnce())
            assertEquals(beforeTransactions, targetDb.transactionDao().getAllOnce())
        }

    private suspend fun seedSyntheticLedger(db: AppDatabase) {
        db.accountDao().insert(
            AccountEntity(
                id = "acct-1",
                name = "SynthBank A/c XX4321",
                bank = "SynthBank",
                type = "auto-extracted",
                createdAt = 1_767_220_000_000L,
                updatedAt = 1_767_220_000_000L,
                accountKind = "bank_account"
            )
        )
        db.accountDao().insert(
            AccountEntity(
                id = "acct-2",
                name = "Demo Wallet",
                bank = "DemoPay",
                type = "manual",
                createdAt = 1_767_221_000_000L,
                updatedAt = 1_767_221_000_000L,
                accountKind = "wallet"
            )
        )
        db.transactionRevisionDao().insertAccountAlias(
            AccountAliasEntity(
                id = "alias-1",
                accountId = "acct-1",
                normalizedAliasHash = "deadbeef0001",
                aliasKind = "account_suffix",
                matchingScope = "bank_and_suffix",
                confirmedByUser = true,
                createdAt = 1_767_221_500_000L
            )
        )

        val smsTx = TransactionEntity(
            id = "tx-1",
            amount = 1450.50,
            merchant = "Demo Coffee, Central",
            date = 1_767_225_600_000L,
            type = "debit",
            accountId = "acct-1",
            rawMessage = "SYNTHETIC_SECRET_SMS_BODY INR 1450.50 debited",
            sender = "SYNTH-SENDER",
            isEdited = false,
            createdAt = 1_767_225_600_000L,
            updatedAt = 1_767_225_600_000L,
            sourceConnector = SmsSourceIdentity.ANDROID_SMS_CONNECTOR,
            sourceMessageId = "provider:synth-tx-1",
            sourceFingerprint = "fp-tx-1",
            sourceEventId = "evt-tx-1",
            exactMinorUnits = 145050L,
            currencyCode = "INR",
            currencyScale = 2,
            projectionState = "current",
            legacyPrecisionStatus = "exact_minor_units"
        )
        val notifTx = TransactionEntity(
            id = "tx-2",
            amount = 9800.0,
            merchant = "Tokyo Synth Mart",
            date = 1_767_229_200_000L,
            type = "credit",
            accountId = "acct-2",
            rawMessage = "SYNTHETIC_SECRET_SMS_BODY JPY 9800 received",
            sender = "SYNTH-APP",
            isEdited = true,
            createdAt = 1_767_229_200_000L,
            updatedAt = 1_767_229_300_000L,
            sourceConnector = SmsSourceIdentity.ANDROID_NOTIFICATION_CONNECTOR,
            sourceMessageId = "provider:synth-tx-2",
            sourceFingerprint = "fp-tx-2",
            sourceEventId = "evt-tx-2",
            exactMinorUnits = 9800L,
            currencyCode = "JPY",
            currencyScale = 0,
            projectionState = "current",
            legacyPrecisionStatus = "exact_minor_units"
        )
        val manualTx = TransactionEntity(
            id = "tx-3",
            amount = 12.345,
            merchant = "Synthetic Grocer",
            date = 1_767_232_800_000L,
            type = "debit",
            accountId = "acct-1",
            rawMessage = "SYNTHETIC_SECRET_SMS_BODY manual note",
            sender = "Manual Entry",
            isEdited = true,
            createdAt = 1_767_232_800_000L,
            updatedAt = 1_767_232_800_000L,
            sourceConnector = SmsSourceIdentity.MANUAL_CONNECTOR,
            sourceMessageId = "provider:synth-tx-3",
            sourceFingerprint = "fp-tx-3",
            sourceEventId = "evt-tx-3",
            exactMinorUnits = 12345L,
            currencyCode = "KWD",
            currencyScale = 3,
            projectionState = "current",
            legacyPrecisionStatus = "exact_minor_units"
        )
        db.transactionDao().insert(smsTx)
        db.transactionDao().insert(notifTx)
        db.transactionDao().insert(manualTx)

        db.transactionLinkedSourceDao().insertIgnore(
            TransactionLinkedSourceEntity(
                id = "ls-2",
                transactionId = "tx-2",
                sourceId = "src-2",
                operationId = null,
                stableEventId = "evt-tx-2",
                sourceChannel = "app_notification",
                sourceConnector = SmsSourceIdentity.ANDROID_NOTIFICATION_CONNECTOR,
                sourceMessageId = "provider:synth-tx-2",
                sourceFingerprint = "fp-tx-2",
                sender = "SYNTH-APP",
                rawMessage = "SYNTHETIC_SECRET_SMS_BODY",
                occurredAt = 1_767_229_200_000L,
                linkedAt = 1_767_229_200_000L,
                linkReason = "primary"
            )
        )
    }
}
