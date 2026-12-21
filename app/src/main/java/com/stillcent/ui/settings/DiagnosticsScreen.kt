package com.stillcent.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.stillcent.hardware.DeviceCapabilities
import com.stillcent.hardware.SlmTier
import com.stillcent.inference.DownloadOwner
import com.stillcent.inference.SlmRuntimePhase
import com.stillcent.ui.model.ModelDownloadProgressPanel
import com.stillcent.ui.theme.AppTypography
import com.stillcent.ui.theme.DirectionBRadii
import com.stillcent.ui.theme.StillCentTheme

@Composable
fun DiagnosticsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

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

    DiagnosticsScreenContent(
        state = state,
        modelFilePath = viewModel.getModelFilePath(),
        onNavigateBack = onNavigateBack,
        onGbnfGrammarChange = viewModel::setGbnfGrammarEnabled,
        onStrictSpanCoordinatesChange = viewModel::setStrictSpanCoordinates,
        onResetSensitiveRedactionCount = viewModel::resetSensitiveRedactionDiagnostics,
        onRequestListenerRebind = viewModel::requestNotificationListenerRebind,
        onOpenNotificationListenerSettings = {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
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
        onUnloadModel = viewModel::unloadModel
    )
}

@Composable
internal fun DiagnosticsScreenContent(
    state: SettingsUiState,
    modelFilePath: String = "",
    onNavigateBack: () -> Unit = {},
    onGbnfGrammarChange: (Boolean) -> Unit = {},
    onStrictSpanCoordinatesChange: (Boolean) -> Unit = {},
    onResetSensitiveRedactionCount: () -> Unit = {},
    onRequestListenerRebind: () -> Unit = {},
    onOpenNotificationListenerSettings: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onDownloadSelectedModel: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onLoadSelectedModel: () -> Unit = {},
    onUnloadModel: () -> Unit = {}
) {
    val colors = StillCentTheme.colors

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = colors.canvas,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.canvas)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("diagnostics-back-button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.inkPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Diagnostics & Processing",
                            color = colors.inkPrimary,
                            style = AppTypography.titleSmallBold.copy(fontSize = 17.sp),
                            modifier = Modifier.testTag("diagnostics-title")
                        )
                        Text(
                            text = "ADVANCED · ON-DEVICE",
                            color = colors.inkMuted,
                            style = AppTypography.eyebrow
                        )
                    }
                }
                HorizontalDivider(
                    thickness = DirectionBRadii.hairline,
                    color = colors.rule
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(colors.canvas)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("diagnostics-screen"),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 1. SLM PROCESSING
            DirectionBSettingsSection(title = "SLM PROCESSING") {
                SlmProcessingCard(
                    gbnfGrammarEnabled = state.gbnfGrammarEnabled,
                    gbnfGrammarError = state.gbnfGrammarError,
                    onGbnfGrammarChange = onGbnfGrammarChange,
                    strictSpanCoordinates = state.strictSpanCoordinates,
                    strictSpanCoordinatesError = state.strictSpanCoordinatesError,
                    onStrictSpanCoordinatesChange = onStrictSpanCoordinatesChange
                )
            }

            // 2. PERMISSIONS & LISTENER HEALTH
            DirectionBSettingsSection(title = "PERMISSIONS & LISTENER HEALTH") {
                PermissionsAndListenerHealthSection(
                    state = state,
                    onResetSensitiveRedactionCount = onResetSensitiveRedactionCount,
                    onRequestListenerRebind = onRequestListenerRebind,
                    onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
                    onOpenAppSettings = onOpenAppSettings
                )
            }

            // 3. DEVICE HARDWARE
            DirectionBSettingsSection(title = "DEVICE HARDWARE") {
                HardwareDiagnosticsSection(
                    deviceInfo = state.deviceInfo,
                    hardwareError = state.hardwareError
                )
            }

            // 4. LLAMA ENGINE
            DirectionBSettingsSection(title = "LLAMA ENGINE") {
                LlamaEngineDiagnosticsSection(
                    state = state,
                    modelFilePath = modelFilePath,
                    onDownloadSelectedModel = onDownloadSelectedModel,
                    onCancelDownload = onCancelDownload,
                    onLoadSelectedModel = onLoadSelectedModel,
                    onUnloadModel = onUnloadModel
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
internal fun SlmProcessingCard(
    gbnfGrammarEnabled: Boolean,
    gbnfGrammarError: String?,
    onGbnfGrammarChange: (Boolean) -> Unit,
    strictSpanCoordinates: Boolean,
    strictSpanCoordinatesError: String?,
    onStrictSpanCoordinatesChange: (Boolean) -> Unit
) {
    val colors = StillCentTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
            .testTag("settings-slm-processing"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingSwitchRow(
            title = "Use GBNF grammar",
            description = "Constrains output to valid transaction JSON. Changes apply to the next alert.",
            checked = gbnfGrammarEnabled,
            enabled = true,
            onCheckedChange = onGbnfGrammarChange
        )
        gbnfGrammarError?.let { message ->
            Text(
                text = message,
                color = colors.vermilion,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SettingSwitchRow(
            title = "Strict span coordinate check",
            description = "Require exact model offset indices in the alert. When off, extracted evidence text is verified verbatim.",
            checked = strictSpanCoordinates,
            enabled = true,
            onCheckedChange = onStrictSpanCoordinatesChange
        )
        strictSpanCoordinatesError?.let { message ->
            Text(
                text = message,
                color = colors.vermilion,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun PermissionsAndListenerHealthSection(
    state: SettingsUiState,
    onResetSensitiveRedactionCount: () -> Unit,
    onRequestListenerRebind: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val colors = StillCentTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
            .testTag("diagnostics-permissions"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PermissionStatusRow("Read messages", state.readSmsPermissionGranted)
        PermissionStatusRow("Receive new alerts", state.receiveSmsPermissionGranted)
        PermissionStatusRow("Notification access", state.notificationAccessGranted)
        InfoRow(
            label = "Alert listener",
            value = when {
                !state.notificationAccessGranted -> "Not granted"
                state.notificationListenerConnected -> "Connected"
                else -> "Disconnected"
            },
            valueColor = if (state.notificationAccessGranted && state.notificationListenerConnected) {
                colors.green
            } else {
                colors.inkMuted
            }
        )
        PermissionStatusRow("Background progress", state.notificationPermissionGranted)
        PermissionStatusRow("Daily sync", state.dailyPromptNotificationsHealthy)

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 2.dp),
            thickness = DirectionBRadii.hairline,
            color = colors.rule
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sensitive redactions: ${state.sensitiveRedactionCount}",
                    color = colors.inkPrimary,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp)
                )
                Text(
                    text = if (state.sensitiveRedactionCount > 0) {
                        "Alerts hidden by Android lock-screen privacy settings."
                    } else {
                        "No alerts redacted by Android lock-screen privacy."
                    },
                    color = colors.inkMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
                )
            }
            if (state.sensitiveRedactionCount > 0) {
                TextButton(
                    onClick = onResetSensitiveRedactionCount,
                    modifier = Modifier.testTag("diagnostics-clear-redaction-button")
                ) {
                    Text(
                        text = "Clear",
                        color = colors.vermilion,
                        style = AppTypography.eyebrowBold
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!state.notificationAccessGranted) {
                DirectionBSecondaryButton(
                    label = "Notification access",
                    onClick = onOpenNotificationListenerSettings,
                    modifier = Modifier.weight(1f)
                )
            } else if (!state.notificationListenerConnected) {
                DirectionBSecondaryButton(
                    label = "Reconnect listener",
                    onClick = onRequestListenerRebind,
                    modifier = Modifier.weight(1f)
                )
            }
            DirectionBSecondaryButton(
                label = "App settings",
                onClick = onOpenAppSettings,
                modifier = Modifier
                    .weight(1f)
                    .testTag("diagnostics-app-settings-button")
            )
        }
    }
}

@Composable
private fun HardwareDiagnosticsSection(
    deviceInfo: DeviceCapabilities.DeviceInfo?,
    hardwareError: String?
) {
    val colors = StillCentTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
            .testTag("settings-hardware-diagnostics"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (hardwareError != null) {
            Text(hardwareError, color = colors.vermilion, style = MaterialTheme.typography.bodySmall)
            return
        }
        val device = deviceInfo ?: run {
            Text("Reading hardware...", color = colors.inkMuted, style = AppTypography.monoBody)
            return
        }

        InfoRow(
            label = "RAM",
            value = "${"%.1f".format(device.ramGb)} GB",
            badge = ramBadge(device.ramTier)
        )
        device.gpu?.let { gpu ->
            InfoRow(label = "GPU", value = gpu.gpuType)
            if (gpu.renderer.isNotEmpty() && gpu.gpuType != gpu.renderer) {
                LabelValue("Renderer", gpu.renderer)
            }
            LabelValue("OpenGL", gpu.version)
        }
        device.cpu?.let { cpu ->
            val features = buildString {
                append("${cpu.cores} cores · i8mm ")
                append(if (cpu.hasI8mm) "✓" else "✗")
                append(" dotprod ")
                append(if (cpu.hasDotProd) "✓" else "✗")
                append(" fp16 ")
                append(if (cpu.hasFp16) "✓" else "✗")
            }
            InfoRow(label = "CPU", value = features)
            cpu.socModel?.let { LabelValue("SoC", it) }
        } ?: InfoRow(label = "CPU", value = "Could not detect")

        InfoRow(
            label = "Storage",
            value = "${"%.1f".format(device.storage.availableGb)} GB free / ${"%.1f".format(device.storage.totalGb)} GB"
        )
        LabelValue(
            label = "Fits model",
            value = if (device.storage.canFit(DeviceCapabilities.MODEL_SIZE_BYTES)) "YES" else "NO"
        )
    }
}

@Composable
private fun LlamaEngineDiagnosticsSection(
    state: SettingsUiState,
    modelFilePath: String,
    onDownloadSelectedModel: () -> Unit,
    onCancelDownload: () -> Unit,
    onLoadSelectedModel: () -> Unit,
    onUnloadModel: () -> Unit
) {
    val colors = StillCentTheme.colors
    val ds = state.downloadState
    val activeDownloadTier = ds.artifactFileName?.let { fileName ->
        SlmTier.ALL_TIERS.find { it.modelFile == fileName }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
            .testTag("settings-llama-engine"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InfoRow(
            label = "Status",
            value = when {
                state.runtimePhase != SlmRuntimePhase.UNLOADED &&
                    state.runtimePhase != SlmRuntimePhase.READY ->
                    state.runtimePhase.name
                state.loadingModel -> "LOADING..."
                state.runtimePhase == SlmRuntimePhase.READY -> "READY"
                else -> "NOT LOADED"
            },
            valueColor = when (state.runtimePhase) {
                SlmRuntimePhase.ERROR -> colors.vermilion
                SlmRuntimePhase.READY -> colors.green
                else -> colors.inkMuted
            }
        )
        if (state.runtimeQueueDepth > 0) {
            LabelValue("Queue", "${state.runtimeQueueDepth} request(s) waiting")
        }
        state.runtimeActiveOwner?.let { owner ->
            LabelValue("Active owner", owner)
        }
        state.pendingRuntimeAction?.let { pending ->
            LabelValue("Pending", pending)
        }
        state.selectedSlm?.let { slm ->
            InfoRow(label = "Artifact", value = slm.modelFile)
            LabelValue("Size", "${"%.0f".format(slm.sizeMb.toFloat())} MB")
            if (modelFilePath.isNotBlank()) {
                val shortPath = if (modelFilePath.contains("/files/models/")) {
                    ".../models/" + modelFilePath.substringAfter("/files/models/")
                } else {
                    modelFilePath
                }
                LabelValue("Path", shortPath)
            }
        }

        state.runtimeError?.let { error ->
            Text(text = "Runtime: $error", color = colors.vermilion, style = AppTypography.monoBody)
        }
        state.modelLoadError?.takeUnless { it == state.runtimeError }?.let { error ->
            Text(text = error, color = colors.vermilion, style = AppTypography.monoBody)
        }

        if (ds.isDownloading) {
            val downloadName = activeDownloadTier?.name ?: ds.artifactFileName ?: "model"
            ModelDownloadProgressPanel(
                downloadState = ds,
                label = "Downloading $downloadName...",
                preparingLabel = "Preparing $downloadName download..."
            )
            DirectionBSecondaryButton(
                label = if (ds.owner == DownloadOwner.SETTINGS) "Cancel download" else "Managed from Home",
                enabled = ds.owner == DownloadOwner.SETTINGS,
                textColor = colors.vermilion,
                onClick = onCancelDownload
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!state.modelLoaded && !ds.isComplete) {
                    DirectionBSecondaryButton(
                        label = state.selectedSlm?.let { "Download (${it.sizeMb}MB)" } ?: "Download",
                        enabled = state.selectedSlm != null &&
                            !state.runtimeBusy &&
                            !state.flowBusy &&
                            !state.loadingModel &&
                            !state.resetRunning,
                        onClick = onDownloadSelectedModel,
                        modifier = Modifier.weight(1f)
                    )
                }
                DirectionBSecondaryButton(
                    label = if (state.loadingModel) "Loading..." else "Load Model",
                    enabled = state.canLoadModel && !state.modelPinnedByUser,
                    onClick = onLoadSelectedModel,
                    modifier = Modifier.weight(1f)
                )
                DirectionBSecondaryButton(
                    label = "Unload",
                    enabled = state.modelLoaded && state.canUnloadModel,
                    textColor = colors.vermilion,
                    onClick = onUnloadModel,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
