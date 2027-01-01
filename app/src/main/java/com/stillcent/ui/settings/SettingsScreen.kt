package com.stillcent.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.stillcent.data.repository.ProcessingConfigurationRepository
import com.stillcent.hardware.DeviceCapabilities
import com.stillcent.hardware.SlmTier
import com.stillcent.inference.DownloadOwner
import com.stillcent.pipeline.DailySyncSchedule
import com.stillcent.pipeline.SmsProcessingMode
import com.stillcent.ui.common.CurrencyFormatter
import com.stillcent.ui.model.ModelDownloadProgressPanel
import com.stillcent.ui.theme.AppTypography
import com.stillcent.ui.theme.AppearanceMode
import com.stillcent.ui.theme.DirectionBRadii
import com.stillcent.ui.theme.StillCentTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SettingsScreen(
    onOpenDiagnostics: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = StillCentTheme.colors
    var showEraseConfirmation by rememberSaveable { mutableStateOf(false) }
    var showMonitoredAppsSheet by rememberSaveable { mutableStateOf(false) }
    var showAccountsSheet by rememberSaveable { mutableStateOf(false) }
    val versionName = remember(context) { viewModel.appVersionName() }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionHealth()
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionHealth()
    }
    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportLedgerCsv(uri)
        }
    }
    val exportJsonBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportLedgerJsonBackup(uri)
        }
    }
    val restoreJsonBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.restoreLedgerJsonBackup(uri)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionHealth()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    SettingsScreenContent(
        state = state,
        versionName = versionName,
        onOpenDiagnostics = onOpenDiagnostics,
        onPrimaryCurrencySelected = viewModel::selectPrimaryCurrency,
        onConfirmPrimaryCurrency = viewModel::confirmPrimaryCurrency,
        onAppearanceModeSelected = viewModel::setAppearanceMode,
        onSmsProcessingModeSelected = { mode ->
            viewModel.setSmsProcessingMode(mode)
            if (
                shouldRequestNotificationPermissionForMode(
                    mode = mode,
                    sdkInt = Build.VERSION.SDK_INT,
                    notificationRuntimePermissionGranted =
                        state.notificationRuntimePermissionGranted
                )
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onDailySyncScheduleSelected = viewModel::setDailySyncSchedule,
        onRequestSmsPermissions = {
            smsPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
            )
        },
        onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onOpenAppSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            )
        },
        onDownloadSelectedModel = viewModel::downloadSelectedModel,
        onCancelDownload = viewModel::cancelDownload,
        onLoadSelectedModel = viewModel::loadSelectedModel,
        onStartRecommendedUpgrade = viewModel::startRecommendedModelUpgrade,
        onCancelRecommendedUpgrade = viewModel::cancelRecommendedModelUpgrade,
        onRequestErase = { showEraseConfirmation = true },
        onExportCsv = {
            val stamp = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            exportCsvLauncher.launch("stillcent-ledger-$stamp.csv")
        },
        onExportJsonBackup = {
            val stamp = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            exportJsonBackupLauncher.launch("stillcent-backup-$stamp.json")
        },
        onRestoreJsonBackup = {
            restoreJsonBackupLauncher.launch(
                arrayOf("application/json", "text/plain", "application/octet-stream")
            )
        },
        onAppNotificationsCaptureChange = viewModel::setAppNotificationsEnabled,
        onBankSmsEnabledChange = viewModel::setBankSmsEnabled,
        onImportPastSms = viewModel::startPastSmsImport,
        onOpenNotificationListenerSettings = {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        },
        onOpenMonitoredApps = {
            viewModel.refreshMonitoredApps()
            showMonitoredAppsSheet = true
        },
        onRequestListenerRebind = viewModel::requestNotificationListenerRebind,
        onOpenAccountsManagement = { showAccountsSheet = true }
    )

    if (showMonitoredAppsSheet) {
        MonitoredAppsSheet(
            apps = state.monitoredApps,
            onToggleApp = viewModel::setMonitoredAppEnabled,
            onRefreshInstalled = viewModel::refreshMonitoredApps,
            onDismiss = { showMonitoredAppsSheet = false }
        )
    }

    if (showAccountsSheet) {
        AccountsManagementSheet(
            accounts = state.accounts,
            onRenameAccount = viewModel::renameAccount,
            onMergeAccounts = viewModel::mergeAccounts,
            onDismiss = { showAccountsSheet = false }
        )
    }

    if (showEraseConfirmation) {
        AlertDialog(
            onDismissRequest = { showEraseConfirmation = false },
            containerColor = colors.surface,
            titleContentColor = colors.inkPrimary,
            textContentColor = colors.inkMuted,
            title = {
                Text(
                    text = "Erase all local data?",
                    style = AppTypography.titleSmallBold
                )
            },
            text = {
                Text(
                    text = "This permanently deletes your transactions, accounts, saved alerts, " +
                        "and setup progress from StillCent. Your downloaded on-device AI " +
                        "model stays on this phone.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEraseConfirmation = false
                        viewModel.resetOnboarding {
                            (context as? Activity)?.recreate()
                        }
                    },
                    modifier = Modifier.testTag("settings-confirm-erase-button")
                ) {
                    Text(
                        text = "Erase data",
                        color = colors.vermilion,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showEraseConfirmation = false }) {
                    Text(
                        text = "Cancel",
                        color = colors.inkMuted,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}

@Composable
internal fun SettingsScreenContent(
    state: SettingsUiState,
    versionName: String = "0.1.0",
    onOpenDiagnostics: () -> Unit = {},
    onPrimaryCurrencySelected: (String) -> Unit = {},
    onConfirmPrimaryCurrency: () -> Unit = {},
    onAppearanceModeSelected: (AppearanceMode) -> Unit = {},
    onSmsProcessingModeSelected: (SmsProcessingMode) -> Unit = {},
    onDailySyncScheduleSelected: (Int, Int) -> Unit = { _, _ -> },
    onRequestSmsPermissions: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onDownloadSelectedModel: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onLoadSelectedModel: () -> Unit = {},
    onStartRecommendedUpgrade: () -> Unit = {},
    onCancelRecommendedUpgrade: () -> Unit = {},
    onRequestErase: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onExportJsonBackup: () -> Unit = {},
    onRestoreJsonBackup: () -> Unit = {},
    onAppNotificationsCaptureChange: (Boolean) -> Unit = {},
    onBankSmsEnabledChange: (Boolean) -> Unit = {},
    onImportPastSms: () -> Unit = {},
    onOpenNotificationListenerSettings: () -> Unit = {},
    onOpenMonitoredApps: () -> Unit = {},
    onRequestListenerRebind: () -> Unit = {},
    onOpenAccountsManagement: () -> Unit = {}
) {
    val colors = StillCentTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("settings-screen"),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(
            text = "Settings",
            color = colors.inkPrimary,
            style = AppTypography.titleSmallBold.copy(fontSize = 18.sp),
            modifier = Modifier.testTag("settings-title")
        )

        // 1. GENERAL
        GeneralSettingsGroup(
            state = state,
            onPrimaryCurrencySelected = onPrimaryCurrencySelected,
            onConfirmPrimaryCurrency = onConfirmPrimaryCurrency,
            onAppearanceModeSelected = onAppearanceModeSelected
        )

        // 2. ACCOUNTS
        DirectionBSettingsSection(title = "ACCOUNTS") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onOpenAccountsManagement)
                    .padding(14.dp)
                    .testTag("settings-manage-accounts-row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Manage Accounts (${state.accounts.size})",
                        color = colors.inkPrimary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = "Rename accounts or merge duplicates",
                        color = colors.inkMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "›",
                    color = colors.inkMuted,
                    style = AppTypography.titleSmallBold.copy(fontSize = 18.sp)
                )
            }
        }

        // 3. ALERT CAPTURE & SYNC
        AlertCaptureAndSyncGroup(
            state = state,
            onSmsProcessingModeSelected = onSmsProcessingModeSelected,
            onDailySyncScheduleSelected = onDailySyncScheduleSelected,
            onRequestSmsPermissions = onRequestSmsPermissions,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onOpenAppSettings = onOpenAppSettings,
            onAppNotificationsCaptureChange = onAppNotificationsCaptureChange,
            onBankSmsEnabledChange = onBankSmsEnabledChange,
            onImportPastSms = onImportPastSms,
            onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
            onOpenMonitoredApps = onOpenMonitoredApps,
            onRequestListenerRebind = onRequestListenerRebind
        )

        // 4. ON-DEVICE AI
        OnDeviceAiGroup(
            state = state,
            onDownloadSelectedModel = onDownloadSelectedModel,
            onCancelDownload = onCancelDownload,
            onLoadSelectedModel = onLoadSelectedModel,
            onStartRecommendedUpgrade = onStartRecommendedUpgrade,
            onCancelRecommendedUpgrade = onCancelRecommendedUpgrade
        )

        // 5. PRIVACY & DATA
        PrivacyAndDataGroup(
            state = state,
            onExportCsv = onExportCsv,
            onExportJsonBackup = onExportJsonBackup,
            onRestoreJsonBackup = onRestoreJsonBackup,
            onErase = onRequestErase
        )

        // 6. ADVANCED
        DirectionBSettingsSection(title = "ADVANCED") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onOpenDiagnostics)
                    .padding(14.dp)
                    .testTag("settings-diagnostics-toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Diagnostics & Processing",
                        color = colors.inkPrimary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = "Permissions, device hardware, and on-device engine",
                        color = colors.inkMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "›",
                    color = colors.inkMuted,
                    style = AppTypography.titleSmallBold.copy(fontSize = 18.sp)
                )
            }
        }

        // 7. QUIET FOOTER
        Text(
            text = "StillCent · v$versionName",
            color = colors.inkMuted,
            style = AppTypography.timestamp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 12.dp)
                .testTag("settings-version-footer")
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// Group 1: General (Primary Currency & Appearance)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun GeneralSettingsGroup(
    state: SettingsUiState,
    onPrimaryCurrencySelected: (String) -> Unit,
    onConfirmPrimaryCurrency: () -> Unit,
    onAppearanceModeSelected: (AppearanceMode) -> Unit
) {
    val colors = StillCentTheme.colors
    var currencyMenuExpanded by remember { mutableStateOf(false) }
    val currencyChanged = state.primaryCurrency != state.confirmedPrimaryCurrency

    DirectionBSettingsSection(title = "GENERAL") {
        // Primary Currency (Inline confirmation only when changed)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Primary currency",
                        color = colors.inkPrimary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = "Used when an alert doesn't specify a currency. Existing transactions keep their original currency.",
                        color = colors.inkMuted,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        ),
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(DirectionBRadii.chip))
                            .background(colors.surfaceRecessed)
                            .border(
                                BorderStroke(DirectionBRadii.hairline, colors.rule),
                                RoundedCornerShape(DirectionBRadii.chip)
                            )
                            .clickable(role = Role.DropdownList) { currencyMenuExpanded = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("settings-currency-picker")
                    ) {
                        Text(
                            text = "${CurrencyFormatter.symbolFor(state.primaryCurrency)} ${state.primaryCurrency} ▾",
                            color = colors.inkPrimary,
                            style = AppTypography.monoBodyBold.copy(fontSize = 12.sp)
                        )
                    }
                    DropdownMenu(
                        expanded = currencyMenuExpanded,
                        onDismissRequest = { currencyMenuExpanded = false },
                        modifier = Modifier.background(colors.surface)
                    ) {
                        ProcessingConfigurationRepository.SUPPORTED.sorted().forEach { currency ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = CurrencyFormatter.displayLabelFor(currency),
                                        color = if (currency == state.primaryCurrency) {
                                            colors.vermilion
                                        } else {
                                            colors.inkPrimary
                                        },
                                        style = AppTypography.monoBodyBold
                                    )
                                },
                                onClick = {
                                    onPrimaryCurrencySelected(currency)
                                    currencyMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            if (currencyChanged) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DirectionBRadii.row))
                        .clickable(
                            role = Role.Button,
                            onClick = onConfirmPrimaryCurrency
                        )
                        .testTag("settings-confirm-currency-button"),
                    color = colors.inkPrimary,
                    shape = RoundedCornerShape(DirectionBRadii.row),
                    border = BorderStroke(DirectionBRadii.hairline, colors.inkPrimary),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Confirm ${state.primaryCurrency}",
                            color = colors.canvas,
                            style = AppTypography.monoBodyBold.copy(fontSize = 12.sp)
                        )
                    }
                }
            }

            state.primaryCurrencyError?.let { error ->
                Text(
                    text = error,
                    color = colors.vermilion,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

        // Appearance Switcher (Auto | Light | Dark)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Appearance",
                        color = colors.inkPrimary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = "Paper Light / Carbon Dark",
                        color = colors.inkMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                AppearanceSegmentedControl(
                    selectedMode = state.appearanceMode,
                    onSelectMode = onAppearanceModeSelected
                )
            }
            state.appearanceModeError?.let { error ->
                Text(
                    text = error,
                    color = colors.vermilion,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
internal fun AppearanceSegmentedControl(
    selectedMode: AppearanceMode,
    onSelectMode: (AppearanceMode) -> Unit
) {
    val colors = StillCentTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(DirectionBRadii.chip))
            .background(colors.surfaceRecessed)
            .border(
                BorderStroke(DirectionBRadii.hairline, colors.rule),
                RoundedCornerShape(DirectionBRadii.chip)
            )
            .padding(2.dp)
            .testTag("settings-appearance-control"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppearanceMode.entries.forEach { mode ->
            val isSelected = mode == selectedMode
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSelected) colors.surface else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelectMode(mode) }
                    .semantics { selected = isSelected }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
                    .testTag("settings-appearance-${mode.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.label,
                    color = if (isSelected) colors.inkPrimary else colors.inkMuted,
                    style = if (isSelected) AppTypography.eyebrowBold else AppTypography.eyebrow,
                    maxLines = 1
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// Group 3: Alert Capture & Sync
// ═══════════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertCaptureAndSyncGroup(
    state: SettingsUiState,
    onSmsProcessingModeSelected: (SmsProcessingMode) -> Unit,
    onDailySyncScheduleSelected: (Int, Int) -> Unit,
    onRequestSmsPermissions: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onAppNotificationsCaptureChange: (Boolean) -> Unit = {},
    onBankSmsEnabledChange: (Boolean) -> Unit = {},
    onImportPastSms: () -> Unit = {},
    onOpenNotificationListenerSettings: () -> Unit = {},
    onOpenMonitoredApps: () -> Unit = {},
    onRequestListenerRebind: () -> Unit = {}
) {
    val colors = StillCentTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showTimePickerDialog by rememberSaveable { mutableStateOf(false) }
    var is24Hour by remember(context) {
        mutableStateOf(runCatching { DateFormat.is24HourFormat(context) }.getOrDefault(false))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                is24Hour = runCatching { DateFormat.is24HourFormat(context) }.getOrDefault(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val formattedScheduleTime = remember(state.dailySyncSchedule, is24Hour) {
        formatDailySyncScheduleTime(state.dailySyncSchedule, is24Hour)
    }
    val dailyModeSelected = state.smsProcessingMode == SmsProcessingMode.DAILY_PROMPT
    val needsSmsAttention = state.bankSmsEnabled && !state.smsPermissionGranted
    val needsNotificationAttention =
        !state.notificationPermissionGranted ||
            (dailyModeSelected && !state.dailyPromptNotificationsHealthy)
    val showPermissionsAttentionBlock = needsSmsAttention || needsNotificationAttention

    DirectionBSettingsSection(title = "ALERT CAPTURE & SYNC") {
        // Multi-channel toggles: App Notifications & Optional Bank SMS
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Notifications",
                        color = colors.inkPrimary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = if (state.notificationAccessGranted) {
                            if (state.notificationListenerConnected) {
                                "Active · ${state.monitoredApps.count { it.enabled }} monitored apps"
                            } else {
                                "Granted · listener disconnected"
                            }
                        } else {
                            "Notification access not granted yet"
                        },
                        color = if (state.notificationAccessGranted && state.notificationListenerConnected) {
                            colors.green
                        } else {
                            colors.inkMuted
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
                    )
                }
                Switch(
                    checked = state.captureAppNotificationsEnabled,
                    onCheckedChange = onAppNotificationsCaptureChange,
                    colors = directionBSwitchColors(),
                    modifier = Modifier.testTag("settings-app-notifications-switch")
                )
            }

            if (state.captureAppNotificationsEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!state.notificationAccessGranted) {
                        DirectionBSecondaryButton(
                            label = "Allow Notification Access",
                            onClick = onOpenNotificationListenerSettings,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings-notification-access-button")
                        )
                    } else if (!state.notificationListenerConnected) {
                        DirectionBSecondaryButton(
                            label = "Reconnect Alert Listener",
                            onClick = onRequestListenerRebind,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings-reconnect-listener-button")
                        )
                    }
                    DirectionBSecondaryButton(
                        label = "Monitored Apps",
                        onClick = onOpenMonitoredApps,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings-monitored-apps-button")
                    )
                }
            }

            HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bank SMS Alerts",
                        color = colors.inkPrimary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = if (state.bankSmsEnabled) {
                            "Reads bank & card SMS alerts on this phone"
                        } else {
                            "Off — SMS permission not requested"
                        },
                        color = colors.inkMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
                    )
                }
                Switch(
                    checked = state.bankSmsEnabled,
                    onCheckedChange = onBankSmsEnabledChange,
                    colors = directionBSwitchColors(),
                    modifier = Modifier.testTag("settings-bank-sms-switch")
                )
            }
            if (state.bankSmsEnabled && state.readSmsPermissionGranted) {
                OutlinedButton(
                    onClick = onImportPastSms,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings-import-past-sms-button"),
                    shape = RoundedCornerShape(DirectionBRadii.row),
                    border = BorderStroke(DirectionBRadii.hairline, colors.ruleStrong),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.inkPrimary
                    )
                ) {
                    Text(
                        text = "Import Past Bank SMS",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

        // Sync Timing
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sync Timing",
                    color = colors.inkPrimary,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                SmsProcessingModeSegmentedControl(
                    selectedMode = state.smsProcessingMode,
                    enabled = !state.automaticProcessingChangeRunning,
                    onSelectMode = onSmsProcessingModeSelected
                )
            }

            Text(
                text = when (state.smsProcessingMode) {
                    SmsProcessingMode.MANUAL ->
                        "Incoming alerts wait quietly until you tap Sync on Home."
                    SmsProcessingMode.DAILY_PROMPT ->
                        "Incoming alerts wait for one daily reminder when new alerts are ready."
                    SmsProcessingMode.INSTANT ->
                        "Incoming alerts are read automatically as they arrive. Clear alerts are saved; anything uncertain waits for your check."
                },
                color = colors.inkMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp)
            )

            if (dailyModeSelected) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daily reminder time",
                            color = colors.inkPrimary,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        Text(
                            text = "Quiet when no new alerts are waiting.",
                            color = colors.inkMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .alpha(if (state.automaticProcessingChangeRunning) 0.5f else 1f)
                            .clip(RoundedCornerShape(DirectionBRadii.chip))
                            .background(colors.surfaceRecessed)
                            .border(
                                BorderStroke(DirectionBRadii.hairline, colors.rule),
                                RoundedCornerShape(DirectionBRadii.chip)
                            )
                            .clickable(
                                enabled = !state.automaticProcessingChangeRunning,
                                role = Role.Button
                            ) {
                                showTimePickerDialog = true
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("settings-daily-time-chip")
                    ) {
                        Text(
                            text = formattedScheduleTime,
                            color = colors.inkPrimary,
                            style = AppTypography.monoBodyBold.copy(fontSize = 12.sp)
                        )
                    }
                }
            }

            if (state.automaticProcessingChangeRunning) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = colors.vermilion,
                    trackColor = colors.rule
                )
            }
            state.automaticProcessingError?.let { error ->
                Text(
                    text = error,
                    color = colors.vermilion,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        // Streamlined Permissions: only shown on top-level Settings when attention is needed
        if (showPermissionsAttentionBlock) {
            HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.bankSmsEnabled && !state.readSmsPermissionGranted) {
                    PermissionStatusRow("Read messages", false)
                }
                if (state.bankSmsEnabled && !state.receiveSmsPermissionGranted) {
                    PermissionStatusRow("Receive new alerts", false)
                }
                if (!state.notificationPermissionGranted) {
                    PermissionStatusRow("Background progress notifications", false)
                }
                if (dailyModeSelected && !state.dailyPromptNotificationsHealthy) {
                    PermissionStatusRow("Daily sync notifications", false)
                }

                if (needsSmsAttention) {
                    Text(
                        text = "SMS access is incomplete. Historical scans need Read messages; automatic capture needs Receive new alerts.",
                        color = colors.vermilion,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    DirectionBSecondaryButton(
                        label = "Restore SMS access",
                        onClick = onRequestSmsPermissions,
                        modifier = Modifier.testTag("settings-restore-sms-button")
                    )
                }

                if (needsNotificationAttention) {
                    Text(
                        text = when {
                            state.notificationPermissionRequired &&
                                !state.notificationRuntimePermissionGranted ->
                                if (dailyModeSelected) {
                                    "Allow notifications so StillCent can post your daily sync reminder and background progress."
                                } else {
                                    "Allow notifications so Android can show progress when a download or sync continues in the background."
                                }
                            !state.appNotificationsEnabled ->
                                "Notifications are turned off for StillCent in Android settings. Re-enable them to see background progress and daily reminders."
                            dailyModeSelected && !state.dailyPromptChannelEnabled ->
                                "The Daily Transaction Sync notification channel is turned off. Re-enable it in Android settings to receive daily reminders."
                            !state.progressNotificationChannelEnabled ->
                                "The SMS Transaction Sync notification channel is turned off. Re-enable it in Android settings to see background progress."
                            else ->
                                "Notifications need attention in Android settings."
                        },
                        color = colors.inkMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.notificationPermissionRequired &&
                        !state.notificationRuntimePermissionGranted
                    ) {
                        DirectionBSecondaryButton(
                            label = "Allow notifications",
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings-allow-notifications-button")
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(DirectionBRadii.row))
                            .clickable(role = Role.Button, onClick = onOpenAppSettings)
                            .testTag("settings-app-settings-button"),
                        color = Color.Transparent,
                        shape = RoundedCornerShape(DirectionBRadii.row),
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp
                    ) {
                        Text(
                            text = "App settings",
                            color = colors.inkMuted,
                            style = AppTypography.monoBody.copy(fontSize = 12.sp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }

    if (showTimePickerDialog) {
        val screenHeightDp = LocalConfiguration.current.screenHeightDp
        var useCompactInput by rememberSaveable(showTimePickerDialog, screenHeightDp) {
            mutableStateOf(shouldDefaultToCompactTimeInput(screenHeightDp))
        }
        val timePickerState = rememberTimePickerState(
            initialHour = state.dailySyncSchedule.hour,
            initialMinute = state.dailySyncSchedule.minute,
            is24Hour = is24Hour
        )
        val timePickerColors = TimePickerDefaults.colors(
            clockDialColor = colors.surfaceRecessed,
            selectorColor = colors.vermilion,
            containerColor = colors.surface,
            periodSelectorBorderColor = colors.rule,
            clockDialSelectedContentColor = Color(0xFFFAF8F4),
            clockDialUnselectedContentColor = colors.inkPrimary,
            periodSelectorSelectedContainerColor = colors.vermilion.copy(alpha = 0.14f),
            periodSelectorUnselectedContainerColor = colors.surfaceRecessed,
            periodSelectorSelectedContentColor = colors.vermilion,
            periodSelectorUnselectedContentColor = colors.inkMuted,
            timeSelectorSelectedContainerColor = colors.vermilion.copy(alpha = 0.14f),
            timeSelectorUnselectedContainerColor = colors.surfaceRecessed,
            timeSelectorSelectedContentColor = colors.vermilion,
            timeSelectorUnselectedContentColor = colors.inkPrimary
        )
        AlertDialog(
            onDismissRequest = { showTimePickerDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.inkPrimary,
            textContentColor = colors.inkPrimary,
            modifier = Modifier.testTag("settings-daily-time-dialog"),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daily reminder time",
                        style = AppTypography.titleSmallBold
                    )
                    TextButton(
                        onClick = { useCompactInput = !useCompactInput },
                        modifier = Modifier.testTag("settings-daily-time-mode-toggle")
                    ) {
                        Text(
                            text = if (useCompactInput) "Clock" else "Keyboard",
                            color = colors.inkMuted,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (useCompactInput) {
                        TimeInput(
                            state = timePickerState,
                            colors = timePickerColors
                        )
                    } else {
                        TimePicker(
                            state = timePickerState,
                            colors = timePickerColors
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTimePickerDialog = false
                        onDailySyncScheduleSelected(
                            timePickerState.hour,
                            timePickerState.minute
                        )
                    },
                    modifier = Modifier.testTag("settings-daily-time-confirm")
                ) {
                    Text(
                        text = "Save",
                        color = colors.vermilion,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePickerDialog = false }) {
                    Text(
                        text = "Cancel",
                        color = colors.inkMuted,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}

internal fun shouldRequestNotificationPermissionForMode(
    mode: SmsProcessingMode,
    sdkInt: Int,
    notificationRuntimePermissionGranted: Boolean
): Boolean =
    (mode == SmsProcessingMode.DAILY_PROMPT || mode == SmsProcessingMode.INSTANT) &&
        sdkInt >= Build.VERSION_CODES.TIRAMISU &&
        !notificationRuntimePermissionGranted

internal fun shouldDefaultToCompactTimeInput(screenHeightDp: Int): Boolean =
    screenHeightDp < 600

@Composable
internal fun SmsProcessingModeSegmentedControl(
    selectedMode: SmsProcessingMode,
    enabled: Boolean,
    onSelectMode: (SmsProcessingMode) -> Unit
) {
    val colors = StillCentTheme.colors
    Row(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(DirectionBRadii.chip))
            .background(colors.surfaceRecessed)
            .border(
                BorderStroke(DirectionBRadii.hairline, colors.rule),
                RoundedCornerShape(DirectionBRadii.chip)
            )
            .padding(2.dp)
            .testTag("settings-sms-mode-control"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SmsProcessingMode.entries.forEach { mode ->
            val isSelected = mode == selectedMode
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSelected) colors.surface else Color.Transparent)
                    .clickable(enabled = enabled, role = Role.Tab) { onSelectMode(mode) }
                    .semantics { selected = isSelected }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
                    .testTag("settings-sms-mode-${mode.storageValue}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.label,
                    color = if (isSelected) colors.inkPrimary else colors.inkMuted,
                    style = if (isSelected) AppTypography.eyebrowBold else AppTypography.eyebrow,
                    maxLines = 1
                )
            }
        }
    }
}

internal fun formatDailySyncScheduleTime(
    schedule: DailySyncSchedule,
    is24Hour: Boolean,
    locale: Locale = Locale.getDefault()
): String {
    val localTime = LocalTime.of(schedule.hour, schedule.minute)
    val pattern = if (is24Hour) "HH:mm" else "h:mm a"
    return localTime.format(DateTimeFormatter.ofPattern(pattern, locale))
}

// ═══════════════════════════════════════════════════════════════════════════════
// Group 4: On-Device AI (Compact Consumer Card)
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun OnDeviceAiGroup(
    state: SettingsUiState,
    onDownloadSelectedModel: () -> Unit,
    onCancelDownload: () -> Unit,
    onLoadSelectedModel: () -> Unit,
    onStartRecommendedUpgrade: () -> Unit,
    onCancelRecommendedUpgrade: () -> Unit
) {
    val colors = StillCentTheme.colors
    val download = state.downloadState
    val activeDownloadTier = download.artifactFileName?.let { fileName ->
        SlmTier.ALL_TIERS.find { it.modelFile == fileName }
    }

    DirectionBSettingsSection(title = "ON-DEVICE AI") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val selected = state.selectedSlm
            if (selected == null) {
                Text(
                    text = "No compatible on-device model is available for this phone.",
                    color = colors.vermilion,
                    style = MaterialTheme.typography.bodySmall
                )
                return@Column
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selected.name,
                    color = colors.inkPrimary,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val statusLabel = when {
                    state.modelLoaded -> "Ready"
                    download.isComplete -> "Downloaded"
                    download.isDownloading -> "Downloading"
                    else -> "Not prepared"
                }
                Text(
                    text = statusLabel,
                    color = when {
                        state.modelLoaded -> colors.green
                        download.isDownloading -> colors.vermilion
                        else -> colors.inkMuted
                    },
                    style = AppTypography.monoBodyBold.copy(fontSize = 12.sp)
                )
            }

            Text(
                text = "Alerts are read privately on this phone. Model downloads only start when you confirm.",
                color = colors.inkMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp)
            )

            val initialDownload = state.initialSetupDownloadState
            val upgrade = state.upgradeRecommendation
            if (initialDownload != null) {
                ModelDownloadProgressPanel(
                    downloadState = initialDownload,
                    label = "Downloading the first on-device model...",
                    preparingLabel = "Preparing the first on-device model download..."
                )
            } else if (!state.initialSetupModelPrepared) {
                Text(
                    text = "Prepare the on-device model from Home to start reading payment alerts automatically.",
                    color = colors.inkMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp)
                )
            } else if (download.isDownloading) {
                val downloadName = activeDownloadTier?.name ?: download.artifactFileName ?: "model"
                ModelDownloadProgressPanel(
                    downloadState = download,
                    label = "Downloading $downloadName...",
                    preparingLabel = "Preparing $downloadName download..."
                )
                DirectionBSecondaryButton(
                    label = if (download.owner == DownloadOwner.SETTINGS) {
                        "Cancel download"
                    } else {
                        "Managed from Home"
                    },
                    enabled = download.owner == DownloadOwner.SETTINGS,
                    onClick = onCancelDownload
                )
            } else if (upgrade.isUpgradeAvailable) {
                RecommendedModelUpgradeSection(
                    state = state,
                    onStartUpgrade = onStartRecommendedUpgrade,
                    onCancelUpgrade = onCancelRecommendedUpgrade
                )
            } else if (!download.isComplete) {
                DirectionBPrimaryButton(
                    label = "Prepare model (${selected.sizeMb} MB)",
                    enabled = !state.runtimeBusy &&
                        !state.flowBusy &&
                        !state.loadingModel &&
                        !state.resetRunning,
                    onClick = onDownloadSelectedModel
                )
            } else if (!state.modelPinnedByUser) {
                DirectionBPrimaryButton(
                    label = if (state.loadingModel) "Loading..." else "Use downloaded model",
                    enabled = state.canLoadModel,
                    onClick = onLoadSelectedModel
                )
            }

            state.modelLoadError?.let { error ->
                Text(
                    text = error,
                    color = colors.vermilion,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun RecommendedModelUpgradeSection(
    state: SettingsUiState,
    onStartUpgrade: () -> Unit,
    onCancelUpgrade: () -> Unit
) {
    val colors = StillCentTheme.colors
    val upgrade = state.upgradeRecommendation
    val target = upgrade.recommendedSlm ?: return
    val wasCancelled = !upgrade.isRunning && upgrade.statusMessage == "Cancelled"

    HorizontalDivider(
        modifier = Modifier.padding(vertical = 4.dp),
        thickness = DirectionBRadii.hairline,
        color = colors.rule
    )
    Text(
        text = "UPDATE AVAILABLE",
        color = colors.vermilion,
        style = AppTypography.eyebrowBold
    )
    Text(
        text = target.name,
        color = colors.inkPrimary,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
    )
    Text(
        text = "A higher-quality on-device model is available (~${"%.1f".format(target.sizeGb)} GB). " +
            "Your current model stays active until the update finishes.",
        color = colors.inkMuted,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp)
    )

    when {
        upgrade.isDownloading && !upgrade.isCancelling -> {
            ModelDownloadProgressPanel(
                downloadState = upgrade.downloadState,
                preparingLabel = "Preparing model update download..."
            )
        }
        upgrade.isRunning -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.vermilion
                )
                Column {
                    Text(
                        text = when {
                            upgrade.isCancelling -> "Cancelling model update..."
                            upgrade.isApplying -> "Activating model..."
                            else -> "Preparing model update..."
                        },
                        color = colors.inkPrimary,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                    )
                    upgrade.statusMessage?.let { message ->
                        Text(
                            text = message,
                            color = colors.inkMuted,
                            style = AppTypography.timestamp
                        )
                    }
                }
            }
        }
        else -> {
            upgrade.error?.let { error ->
                Text(
                    text = error,
                    color = colors.vermilion,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            upgrade.startBlockedMessage?.let { message ->
                Text(
                    text = message,
                    color = colors.inkMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            DirectionBPrimaryButton(
                label = when {
                    wasCancelled -> "Resume update"
                    upgrade.error != null -> "Retry update"
                    else -> "Download and use update"
                },
                enabled = upgrade.startBlockedMessage == null &&
                    !state.flowBusy &&
                    !state.resetRunning &&
                    !state.loadingModel,
                onClick = onStartUpgrade
            )
        }
    }

    if (upgrade.canCancel) {
        DirectionBSecondaryButton(
            label = "Cancel update",
            onClick = onCancelUpgrade
        )
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// Group 5: Privacy & Data
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun PrivacyAndDataGroup(
    state: SettingsUiState,
    onExportCsv: () -> Unit,
    onExportJsonBackup: () -> Unit,
    onRestoreJsonBackup: () -> Unit,
    onErase: () -> Unit
) {
    val colors = StillCentTheme.colors
    val eraseBg = colors.vermilionSoft.compositeOver(colors.surface)

    DirectionBSettingsSection(title = "PRIVACY & DATA") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Your transactions and original alerts are encrypted and stored only on this phone. Non-transaction messages are discarded after processing. No cloud sync or tracking.",
                color = colors.inkPrimary,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp)
            )
        }

        HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .testTag("settings-export-backup-section"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Export & Backup",
                    color = colors.inkPrimary,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Text(
                    text = "Save a local CSV spreadsheet or versioned JSON backup on this phone. Raw alert bodies are excluded.",
                    color = colors.inkMuted,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DirectionBSecondaryButton(
                    label = "Export CSV",
                    enabled = state.canExportOrRestoreBackup,
                    onClick = onExportCsv,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings-export-csv-button")
                )
                DirectionBSecondaryButton(
                    label = "Export JSON",
                    enabled = state.canExportOrRestoreBackup,
                    onClick = onExportJsonBackup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings-export-json-button")
                )
            }

            DirectionBSecondaryButton(
                label = "Restore JSON Backup",
                enabled = state.canExportOrRestoreBackup,
                onClick = onRestoreJsonBackup,
                modifier = Modifier.testTag("settings-restore-json-button")
            )

            if (state.backupOperationRunning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("settings-backup-progress")
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = colors.vermilion
                    )
                    Text(
                        text = "Working on local file...",
                        color = colors.inkMuted,
                        style = AppTypography.timestamp
                    )
                }
            }

            if (!state.canExportOrRestoreBackup && !state.backupOperationRunning) {
                Text(
                    text = "Export and restore are available once active sync finishes.",
                    color = colors.inkMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    modifier = Modifier.testTag("settings-backup-busy-hint")
                )
            }

            state.backupStatusMessage?.let { status ->
                Text(
                    text = status,
                    color = colors.green,
                    style = AppTypography.monoBody.copy(fontSize = 11.sp),
                    modifier = Modifier.testTag("settings-backup-status")
                )
            }

            state.backupErrorMessage?.let { error ->
                Text(
                    text = error,
                    color = colors.vermilion,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    modifier = Modifier.testTag("settings-backup-error")
                )
            }
        }

        HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (state.canResetOnboarding) 1f else 0.45f)
                    .clip(RoundedCornerShape(DirectionBRadii.row))
                    .clickable(
                        enabled = state.canResetOnboarding,
                        role = Role.Button,
                        onClick = onErase
                    )
                    .testTag("settings-erase-button"),
                color = eraseBg,
                shape = RoundedCornerShape(DirectionBRadii.row),
                border = BorderStroke(DirectionBRadii.hairline, colors.vermilion),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.resetRunning) {
                            "Erasing..."
                        } else {
                            "Erase All Local Data"
                        },
                        color = colors.vermilion,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
            if (!state.canResetOnboarding && !state.resetRunning) {
                Text(
                    text = "Erase is available once active sync or model work finishes.",
                    color = colors.inkMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// Shared Rams Counterbalance Settings Primitives
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
internal fun DirectionBSettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = StillCentTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            color = colors.inkMuted,
            style = AppTypography.eyebrow,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surface,
            shape = RoundedCornerShape(DirectionBRadii.card),
            border = BorderStroke(DirectionBRadii.hairline, colors.rule),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
internal fun DirectionBPrimaryButton(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = StillCentTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(DirectionBRadii.row))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        color = colors.inkPrimary,
        shape = RoundedCornerShape(DirectionBRadii.row),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = colors.canvas,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DirectionBSecondaryButton(
    label: String,
    enabled: Boolean = true,
    textColor: Color = StillCentTheme.colors.inkPrimary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = StillCentTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(DirectionBRadii.chip))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        color = colors.surfaceRecessed,
        shape = RoundedCornerShape(DirectionBRadii.chip),
        border = BorderStroke(DirectionBRadii.hairline, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = textColor,
                style = AppTypography.monoBody.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun PermissionStatusRow(label: String, granted: Boolean) {
    val colors = StillCentTheme.colors
    InfoRow(
        label = label,
        value = if (granted) "Allowed" else "Needs attention",
        valueColor = if (granted) colors.green else colors.vermilion
    )
}

@Composable
internal fun directionBSwitchColors() = StillCentTheme.colors.let { colors ->
    SwitchDefaults.colors(
        checkedThumbColor = Color(0xFFFAF8F4),
        checkedTrackColor = colors.vermilion,
        checkedBorderColor = colors.vermilion,
        uncheckedThumbColor = colors.surface,
        uncheckedTrackColor = colors.surfaceRecessed,
        uncheckedBorderColor = colors.ruleStrong
    )
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = StillCentTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.inkPrimary,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = description,
                color = colors.inkMuted,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                ),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = null,
            colors = directionBSwitchColors()
        )
    }
}

@Composable
internal fun InfoRow(
    label: String,
    value: String,
    badge: Pair<String, Color>? = null,
    valueColor: Color = StillCentTheme.colors.inkPrimary
) {
    val colors = StillCentTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.inkMuted,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                color = valueColor,
                style = AppTypography.monoBody.copy(fontSize = 11.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            badge?.let { (text, color) ->
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = text,
                    color = color,
                    style = AppTypography.eyebrowBold.copy(fontSize = 10.sp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(color.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
internal fun LabelValue(label: String, value: String) {
    val colors = StillCentTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (label.isNotEmpty()) {
            Text(
                text = label,
                color = colors.inkMuted,
                style = AppTypography.timestamp
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = value,
            color = colors.inkMuted,
            style = AppTypography.timestamp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ramBadge(tier: DeviceCapabilities.RamTier): Pair<String, Color> {
    val colors = StillCentTheme.colors
    return when (tier) {
        DeviceCapabilities.RamTier.OK -> "OK" to colors.green
        DeviceCapabilities.RamTier.WARNING -> "WARNING" to colors.amber
        DeviceCapabilities.RamTier.BLOCKED -> "BLOCKED" to colors.vermilion
    }
}
