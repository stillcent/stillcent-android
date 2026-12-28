package com.stillcent.ui.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log
import com.stillcent.SelectedModelResidency
import com.stillcent.SlmAppFlowCoordinator
import com.stillcent.data.backup.BackupRestoreResult
import com.stillcent.data.backup.CsvExportResult
import com.stillcent.data.backup.JsonBackupExportResult
import com.stillcent.data.backup.LedgerBackupException
import com.stillcent.data.backup.LedgerBackupRepository
import com.stillcent.data.repository.ProcessingConfigurationRepository
import com.stillcent.data.repository.TransactionRepository
import com.stillcent.hardware.DeviceCapabilities
import com.stillcent.inference.ModelDownloader
import com.stillcent.inference.SlmRuntime
import com.stillcent.inference.SlmRuntimeState
import com.stillcent.pipeline.AutomaticProcessingPreferences
import com.stillcent.pipeline.DailySyncSchedule
import com.stillcent.pipeline.SlmProcessingPreferences
import com.stillcent.pipeline.SmsProcessingMode
import com.stillcent.pipeline.SmsWorkController
import com.stillcent.setup.SetupImportState
import com.stillcent.setup.SetupImportStore
import com.stillcent.sms.SmsWorkScheduler
import com.stillcent.ui.home.DailySyncPromptScheduler
import com.stillcent.ui.home.HomeSyncManager
import com.stillcent.ui.home.HomeSyncState
import com.stillcent.ui.onboarding.OnboardingRunGenerationStore
import com.stillcent.ui.onboarding.OnboardingSyncManager
import com.stillcent.ui.theme.AppearanceMode
import com.stillcent.ui.theme.AppearancePreferences
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsBackupViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic(Log::class)
        every { Log.i(any<String>(), any<String>()) } returns 0
        every { Log.w(any<String>(), any<String>(), any<Throwable>()) } returns 0
        every { Log.e(any<String>(), any<String>(), any<Throwable>()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkStatic(Log::class)
        Dispatchers.resetMain()
    }

    @Test
    fun `export and restore are disabled while active sync is running`() = runTest(dispatcher) {
        val homeSyncFlow = MutableStateFlow(HomeSyncState(status = HomeSyncState.Status.IDLE))
        val backupRepo = mockk<LedgerBackupRepository>()
        val docIo = FakeLocalDocumentIo()
        val viewModel = createViewModel(
            homeSyncFlow = homeSyncFlow,
            backupRepository = backupRepo,
            documentIo = docIo
        )
        runCurrent()
        assertTrue(viewModel.state.value.canExportOrRestoreBackup)

        homeSyncFlow.value = HomeSyncState(status = HomeSyncState.Status.SYNCING)
        runCurrent()
        assertFalse(viewModel.state.value.canExportOrRestoreBackup)

        val uri = mockk<Uri>()
        viewModel.exportLedgerCsv(uri)
        runCurrent()
        assertNotNull(viewModel.state.value.backupErrorMessage)
        assertNull(docIo.lastWritten)
        coVerify(exactly = 0) { backupRepo.exportCsv() }

        viewModel.restoreLedgerJsonBackup(uri)
        runCurrent()
        assertNotNull(viewModel.state.value.backupErrorMessage)
        coVerify(exactly = 0) { backupRepo.restoreJsonBackup(any()) }
    }

    @Test
    fun `csv export writes utf8 payload and updates status message`() = runTest(dispatcher) {
        val backupRepo = mockk<LedgerBackupRepository>()
        coEvery { backupRepo.exportCsv() } returns CsvExportResult(
            csvContent = "timestamp_utc,direction,amount,currency,counterparty,account,capture_channel,status\r\n",
            transactionCount = 2
        )
        val docIo = FakeLocalDocumentIo()
        val viewModel = createViewModel(
            backupRepository = backupRepo,
            documentIo = docIo
        )
        runCurrent()

        val uri = mockk<Uri>()
        viewModel.exportLedgerCsv(uri)
        runCurrent()

        assertTrue(docIo.lastWritten?.startsWith("timestamp_utc,") == true)
        assertEquals("Exported 2 transactions to CSV.", viewModel.state.value.backupStatusMessage)
        assertNull(viewModel.state.value.backupErrorMessage)
        assertFalse(viewModel.state.value.backupOperationRunning)
    }

    @Test
    fun `json backup export and restore surface counts and fail-closed errors cleanly`() =
        runTest(dispatcher) {
            val backupRepo = mockk<LedgerBackupRepository>()
            coEvery { backupRepo.exportJsonBackup(any()) } returns JsonBackupExportResult(
                jsonContent = """{"schema":"stillcent.ledger-backup/1","schema_version":1}""",
                accountCount = 1,
                aliasCount = 1,
                transactionCount = 3
            )
            coEvery { backupRepo.restoreJsonBackup("valid-json") } returns BackupRestoreResult(
                accountsImported = 1,
                accountsSkipped = 0,
                aliasesImported = 1,
                aliasesSkipped = 0,
                transactionsImported = 3,
                transactionsSkipped = 1
            )
            coEvery { backupRepo.restoreJsonBackup("corrupt-json") } throws LedgerBackupException(
                LedgerBackupException.ErrorCode.UNSUPPORTED_VERSION,
                "Unsupported backup schema version (99)."
            )

            val docIo = FakeLocalDocumentIo()
            val viewModel = createViewModel(
                backupRepository = backupRepo,
                documentIo = docIo
            )
            runCurrent()

            val uri = mockk<Uri>()
            viewModel.exportLedgerJsonBackup(uri)
            runCurrent()
            assertTrue(viewModel.state.value.backupStatusMessage.orEmpty().contains("Raw alerts excluded"))
            assertNull(viewModel.state.value.backupErrorMessage)

            docIo.nextRead = "valid-json"
            viewModel.restoreLedgerJsonBackup(uri)
            runCurrent()
            assertTrue(viewModel.state.value.backupStatusMessage.orEmpty().contains("Restored 3 transactions"))
            assertTrue(viewModel.state.value.backupStatusMessage.orEmpty().contains("1 duplicate"))
            assertNull(viewModel.state.value.backupErrorMessage)

            docIo.nextRead = "corrupt-json"
            viewModel.restoreLedgerJsonBackup(uri)
            runCurrent()
            assertNull(viewModel.state.value.backupStatusMessage)
            assertEquals(
                "Unsupported backup schema version (99).",
                viewModel.state.value.backupErrorMessage
            )
        }

    private fun createViewModel(
        homeSyncFlow: MutableStateFlow<HomeSyncState> = MutableStateFlow(HomeSyncState()),
        backupRepository: LedgerBackupRepository,
        documentIo: LocalDocumentIo
    ): SettingsViewModel {
        val context = mockk<Context>(relaxed = true)
        val prefs = mockk<SharedPreferences>(relaxed = true)
        every { context.getSharedPreferences(any(), any()) } returns prefs
        every { context.applicationInfo } returns ApplicationInfo()
        val deviceCapabilities = mockk<DeviceCapabilities>()
        every { deviceCapabilities.assessDevice() } returns DeviceCapabilities.DeviceInfo(
            ramGb = 8f,
            ramTier = DeviceCapabilities.RamTier.OK,
            gpu = null,
            cpu = DeviceCapabilities.CpuInfo(8, emptySet(), true, true, true, "TestSoC"),
            storage = DeviceCapabilities.StorageInfo(128_000_000_000L, 64_000_000_000L, 64_000_000_000L),
            isHighPerformanceDevice = true
        )
        val slmRuntime = mockk<SlmRuntime>()
        every { slmRuntime.state } returns MutableStateFlow(SlmRuntimeState())
        val modelStorage = mockk<com.stillcent.inference.SlmModelStorage>()
        val tempDir = File(System.getProperty("java.io.tmpdir"), "stillcent-test-models")
        every { modelStorage.modelDirectory } returns tempDir
        every { modelStorage.modelFile(any()) } answers { File(tempDir, firstArg()) }
        val modelDownloader = mockk<ModelDownloader>()
        every { modelDownloader.state } returns MutableStateFlow(ModelDownloader.DownloadState())
        val transactionRepository = mockk<TransactionRepository>(relaxed = true)
        val autoPrefs = mockk<AutomaticProcessingPreferences>()
        every { autoPrefs.enabled } returns MutableStateFlow(false)
        every { autoPrefs.mode } returns MutableStateFlow(SmsProcessingMode.MANUAL)
        every { autoPrefs.dailySchedule } returns MutableStateFlow(DailySyncSchedule(20, 0))
        val slmPrefs = mockk<SlmProcessingPreferences>()
        every { slmPrefs.gbnfGrammarEnabled } returns MutableStateFlow(false)
        every { slmPrefs.strictSpanCoordinates } returns MutableStateFlow(false)
        val smsWorkController = mockk<SmsWorkController>(relaxed = true)
        val residency = mockk<SelectedModelResidency>(relaxed = true)
        val flowCoordinator = SlmAppFlowCoordinator()
        val homeSyncManager = mockk<HomeSyncManager>(relaxed = true)
        every { homeSyncManager.syncState } returns homeSyncFlow
        every { homeSyncManager.manualOperationReservation } returns MutableStateFlow(null)
        val onboardingSyncManager = mockk<OnboardingSyncManager>(relaxed = true)
        every { onboardingSyncManager.syncState } returns MutableStateFlow(
            OnboardingSyncManager.OnboardingSyncState()
        )
        val runGenStore = mockk<OnboardingRunGenerationStore>(relaxed = true)
        val setupStore = mockk<SetupImportStore>(relaxed = true)
        every { setupStore.state } returns MutableStateFlow(SetupImportState(modelPrepared = true))
        val permReader = mockk<SettingsPermissionHealthReader>()
        every { permReader.read() } returns SettingsPermissionHealthSnapshot(
            readSmsPermissionGranted = true,
            receiveSmsPermissionGranted = true,
            notificationPermissionRequired = false,
            notificationRuntimePermissionGranted = true,
            appNotificationsEnabled = true,
            progressNotificationChannelEnabled = true,
            dailyPromptChannelEnabled = true
        )
        val configRepo = mockk<ProcessingConfigurationRepository>()
        every { configRepo.confirmedPrimaryCurrency() } returns "INR"
        val scheduler = mockk<SmsWorkScheduler>(relaxed = true)
        val dailyScheduler = mockk<DailySyncPromptScheduler>(relaxed = true)
        val appearancePrefs = mockk<AppearancePreferences>()
        every { appearancePrefs.appearanceMode } returns MutableStateFlow(AppearanceMode.AUTO)

        return SettingsViewModel(
            context = context,
            deviceCapabilities = deviceCapabilities,
            slmRuntime = slmRuntime,
            modelStorage = modelStorage,
            modelDownloader = modelDownloader,
            transactionRepository = transactionRepository,
            automaticProcessingPreferences = autoPrefs,
            slmProcessingPreferences = slmPrefs,
            smsWorkController = smsWorkController,
            selectedModelResidency = residency,
            appFlowCoordinator = flowCoordinator,
            homeSyncManager = homeSyncManager,
            onboardingSyncManager = onboardingSyncManager,
            onboardingRunGenerationStore = runGenStore,
            setupImportStore = setupStore,
            permissionHealthReader = permReader,
            processingConfigurationRepository = configRepo,
            smsWorkScheduler = scheduler,
            dailySyncPromptScheduler = dailyScheduler,
            appearancePreferences = appearancePrefs,
            ioDispatcher = dispatcher,
            ledgerBackupRepository = backupRepository,
            localDocumentIo = documentIo
        )
    }

    private class FakeLocalDocumentIo : LocalDocumentIo {
        var lastWritten: String? = null
        var nextRead: String = ""

        override fun writeUtf8(uri: Uri, content: String) {
            lastWritten = content
        }

        override fun readUtf8(uri: Uri, maxBytes: Int): String = nextRead
    }
}
