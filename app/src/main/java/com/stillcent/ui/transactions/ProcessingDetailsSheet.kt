package com.stillcent.ui.transactions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stillcent.data.model.Account
import com.stillcent.data.model.TransactionType
import com.stillcent.data.repository.SmsReviewDetails
import com.stillcent.data.repository.TransactionAuditDetails
import com.stillcent.ui.home.CashFlowFormatters
import com.stillcent.ui.home.CashFlowHeatmapMath.resolvedCurrency
import com.stillcent.ui.smsprocessing.DecisionTraceTimeline
import com.stillcent.ui.theme.AppTypography
import com.stillcent.ui.theme.DirectionBRadii
import com.stillcent.ui.theme.StillCentTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun SmsReviewDetails.toAuditDetails(
    reviewReasonSummary: String? = null
): TransactionAuditDetails = TransactionAuditDetails(
    transaction = null,
    source = source,
    operation = operation,
    trace = trace,
    selectorAttempt = null,
    persistenceDecision = persistenceDecision,
    reviewStatusLabel = "Needs Confirmation",
    summaryOutcome = reviewReasonSummary?.takeIf { it.isNotBlank() }
        ?: "This alert is waiting for your confirmation before it is saved to your ledger.",
    isManualEntry = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcessingDetailsSheet(
    auditDetails: TransactionAuditDetails?,
    accounts: List<Account> = emptyList(),
    primaryCurrency: String = "INR",
    isLoading: Boolean = false,
    onDismiss: () -> Unit
) {
    val colors = StillCentTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.canvas,
        contentColor = colors.inkPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .background(colors.ruleStrong, CircleShape)
            )
        }
    ) {
        ProcessingDetailsContent(
            auditDetails = auditDetails,
            accounts = accounts,
            primaryCurrency = primaryCurrency,
            isLoading = isLoading,
            onClose = onDismiss
        )
    }
}

@Composable
fun ProcessingDetailsContent(
    auditDetails: TransactionAuditDetails?,
    accounts: List<Account> = emptyList(),
    primaryCurrency: String = "INR",
    isLoading: Boolean = false,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = StillCentTheme.colors
    var traceExpanded by remember { mutableStateOf(false) }
    var extractorExpanded by remember { mutableStateOf(false) }
    var sourceExpanded by remember { mutableStateOf(false) }
    var dbRecordExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .navigationBarsPadding()
            .testTag("processing-details-sheet")
    ) {
        // ── Sheet Header ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Processing Details",
                    color = colors.inkPrimary,
                    style = AppTypography.titleSmallBold.copy(fontSize = 17.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "AUDIT INSPECTOR · ON-DEVICE",
                    color = colors.inkMuted,
                    style = AppTypography.eyebrow
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(DirectionBRadii.chip))
                    .background(colors.surface)
                    .border(
                        BorderStroke(DirectionBRadii.hairline, colors.rule),
                        RoundedCornerShape(DirectionBRadii.chip)
                    )
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = "Close processing details" }
                    .testTag("processing-details-close"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        HorizontalDivider(
            thickness = DirectionBRadii.hairline,
            color = colors.rule
        )

        if (isLoading && auditDetails == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = colors.vermilion,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
            return@Column
        }

        val details = auditDetails
        if (details == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Processing details are not available for this entry.",
                    color = colors.inkMuted,
                    style = AppTypography.monoBody
                )
            }
            return@Column
        }

        val tx = details.transaction
        val accountsById = remember(accounts) { accounts.associateBy { it.id } }
        val statusLabel = details.reviewStatusLabel ?: when {
            details.isManualEntry -> "Manual Entry"
            tx?.isEdited == true -> "Edited"
            else -> "Saved"
        }
        val statusLower = statusLabel.lowercase(Locale.ROOT)
        val badgeFg = when {
            statusLower.contains("confirm") || statusLower.contains("review") -> colors.amber
            statusLower.contains("manual") -> colors.inkPrimary
            else -> colors.green
        }
        val badgeBg = when {
            statusLower.contains("confirm") || statusLower.contains("review") -> colors.amberSoft
            statusLower.contains("manual") -> colors.surfaceRecessed
            else -> colors.greenSoft
        }.compositeOver(colors.surface)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ── 1. Outcome Summary Card (Always Visible) ──
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("processing-details-summary"),
                color = colors.surface,
                shape = RoundedCornerShape(DirectionBRadii.card),
                border = BorderStroke(DirectionBRadii.hairline, colors.rule),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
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
                        Text(
                            text = "OUTCOME",
                            color = colors.inkMuted,
                            style = AppTypography.eyebrow
                        )
                        Box(
                            modifier = Modifier
                                .background(badgeBg, RoundedCornerShape(DirectionBRadii.chip))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = statusLabel.uppercase(Locale.ROOT),
                                color = badgeFg,
                                style = AppTypography.eyebrowBold.copy(fontSize = 10.sp)
                            )
                        }
                    }

                    Text(
                        text = details.summaryOutcome
                            ?: "Processed locally on this device.",
                        color = colors.inkPrimary,
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (tx != null) {
                        HorizontalDivider(
                            thickness = DirectionBRadii.hairline,
                            color = colors.rule
                        )
                        val currencyCode = tx.resolvedCurrency(primaryCurrency)
                        val isCredit = tx.type == TransactionType.CREDIT
                        val amountText = CashFlowFormatters.formatAmount(
                            amount = if (isCredit) tx.amount else -tx.amount,
                            currencyCode = currencyCode,
                            signed = true
                        )
                        val accountDisplay = TimelineLedgerMath.accountDisplayLabel(tx, accountsById)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = accountDisplay,
                                color = colors.inkMuted,
                                style = AppTypography.monoBody.copy(fontSize = 11.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = amountText,
                                color = if (isCredit) colors.green else colors.inkPrimary,
                                style = AppTypography.amountCompact
                            )
                        }
                    }
                }
            }

            // ── 2. Grouped Audit Inspector Card (4 Collapsed Disclosures) ──
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "AUDIT INSPECTOR",
                    color = colors.inkMuted,
                    style = AppTypography.eyebrow,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("processing-details-inspector-card"),
                    color = colors.surface,
                    shape = RoundedCornerShape(DirectionBRadii.card),
                    border = BorderStroke(DirectionBRadii.hairline, colors.rule),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Disclosure 1: Decision Trace
                        InspectorDisclosureRow(
                            title = "Decision Trace",
                            subtitle = details.operation?.state?.replace('_', ' ') ?: "No pipeline operation",
                            expanded = traceExpanded,
                            onToggle = { traceExpanded = !traceExpanded },
                            testTag = "audit-disclosure-trace"
                        )
                        AnimatedVisibility(visible = traceExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AuditKeyValueRow("Contract release", details.operation?.contractReleaseId ?: "—")
                                AuditKeyValueRow("Operation state", details.operation?.state ?: "—")
                                AuditKeyValueRow(
                                    "Persistence gate",
                                    details.persistenceDecision?.let { "${it.result} (${it.primaryReason})" } ?: "—"
                                )
                                DecisionTraceTimeline(events = details.trace)
                            }
                        }

                        HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

                        // Disclosure 2: Extractor Request & Response
                        val selector = details.selectorAttempt
                        InspectorDisclosureRow(
                            title = "Extractor Request & Response",
                            subtitle = tx?.slmModelName ?: selector?.completion ?: "No model run recorded",
                            expanded = extractorExpanded,
                            onToggle = { extractorExpanded = !extractorExpanded },
                            testTag = "audit-disclosure-extractor"
                        )
                        AnimatedVisibility(visible = extractorExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AuditKeyValueRow("Model", tx?.slmModelName ?: "—")
                                if (tx?.slmPromptEvalMs != null || tx?.slmEvalMs != null || tx?.slmNumTokens != null) {
                                    val metrics = buildList {
                                        tx.slmPromptEvalMs?.let { add("prompt ${it}ms") }
                                        tx.slmEvalMs?.let { add("eval ${it}ms") }
                                        tx.slmNumTokens?.let { add("$it tokens") }
                                    }.joinToString(" · ")
                                    AuditKeyValueRow("Metrics", metrics)
                                }
                                AuditKeyValueRow("Completion", selector?.completion ?: "—")
                                AuditKeyValueRow("Safe error", selector?.safeErrorCode ?: "none")
                                selector?.runtimeProfileJson?.takeIf { it.isNotBlank() && it != "{}" }?.let {
                                    AuditMonoBlock(label = "RUNTIME PROFILE", content = it)
                                }
                                selector?.requestJson?.takeIf { it.isNotBlank() && it != "{}" }?.let {
                                    AuditMonoBlock(label = "REQUEST JSON", content = it)
                                }
                                selector?.rawOutput?.takeIf { it.isNotBlank() }?.let {
                                    AuditMonoBlock(label = "RAW OUTPUT", content = it)
                                }
                                selector?.validatedSelectionJson?.takeIf { it.isNotBlank() }?.let {
                                    AuditMonoBlock(label = "VALIDATED SELECTION", content = it)
                                }
                                if (selector == null && tx?.slmModelName.isNullOrBlank()) {
                                    Text(
                                        text = "No on-device extractor attempt was recorded for this entry.",
                                        color = colors.inkMuted,
                                        style = AppTypography.monoBody.copy(fontSize = 11.sp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

                        // Disclosure 3: Source Metadata
                        val src = details.source
                        InspectorDisclosureRow(
                            title = "Source Metadata",
                            subtitle = formatReceiptChannelLabel(
                                channel = src?.sourceChannel ?: tx?.sourceChannel,
                                appDisplayName = src?.sourceAppDisplayName,
                                sender = src?.sender ?: tx?.sender.orEmpty()
                            ),
                            expanded = sourceExpanded,
                            onToggle = { sourceExpanded = !sourceExpanded },
                            testTag = "audit-disclosure-source"
                        )
                        AnimatedVisibility(visible = sourceExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AuditKeyValueRow("Channel", src?.sourceChannel ?: tx?.sourceChannel ?: "—")
                                AuditKeyValueRow("Source app", src?.sourceAppDisplayName ?: src?.sourceAppPackage ?: "—")
                                AuditKeyValueRow("Sender", (src?.sender ?: tx?.sender)?.ifBlank { "—" } ?: "—")
                                AuditKeyValueRow("Retention", src?.retentionState ?: "—")
                                val rawBody = src?.rawMessage ?: tx?.rawMessage.orEmpty()
                                AuditMonoBlock(
                                    label = "RAW ALERT BODY",
                                    content = rawBody.ifBlank {
                                        if (details.isManualEntry) {
                                            "Manual entry — no external alert body."
                                        } else {
                                            "Alert body cleared for privacy or not retained."
                                        }
                                    }
                                )
                            }
                        }

                        HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

                        // Disclosure 4: Database Record Values
                        InspectorDisclosureRow(
                            title = "Database Record Values",
                            subtitle = tx?.id?.take(12)?.let { "$it…" } ?: details.operation?.id?.take(12)?.let { "$it…" } ?: "—",
                            expanded = dbRecordExpanded,
                            onToggle = { dbRecordExpanded = !dbRecordExpanded },
                            testTag = "audit-disclosure-database"
                        )
                        AnimatedVisibility(visible = dbRecordExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val op = details.operation
                                if (tx != null) {
                                    AuditKeyValueRow("Transaction ID", tx.id)
                                    AuditKeyValueRow(
                                        "Minor units",
                                        "${tx.exactMinorUnits ?: "legacy"} (${tx.currencyCode ?: primaryCurrency}, scale ${tx.currencyScale ?: "—"})"
                                    )
                                    AuditKeyValueRow("Timestamp", formatAuditEpoch(tx.date))
                                    AuditKeyValueRow("Account ID", tx.accountId)
                                    AuditKeyValueRow("Account label", tx.accountLabel ?: accountsById[tx.accountId]?.name ?: "—")
                                    AuditKeyValueRow("Precision", tx.legacyPrecisionStatus)
                                } else if (op != null) {
                                    AuditKeyValueRow("Operation ID", op.id)
                                    AuditKeyValueRow("Source ID", op.sourceId)
                                    AuditKeyValueRow("Created", formatAuditEpoch(op.createdAt))
                                    AuditKeyValueRow("Updated", formatAuditEpoch(op.updatedAt))
                                } else {
                                    Text(
                                        text = "No database transaction record linked yet.",
                                        color = colors.inkMuted,
                                        style = AppTypography.monoBody.copy(fontSize = 11.sp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorDisclosureRow(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    val colors = StillCentTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = colors.inkPrimary,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = subtitle,
                color = colors.inkMuted,
                style = AppTypography.timestamp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "Collapse $title" else "Expand $title",
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun AuditKeyValueRow(
    label: String,
    value: String
) {
    val colors = StillCentTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = colors.inkMuted,
            style = AppTypography.timestamp,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            color = colors.inkPrimary,
            style = AppTypography.monoBody.copy(fontSize = 11.sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AuditMonoBlock(
    label: String,
    content: String
) {
    val colors = StillCentTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            color = colors.inkMuted,
            style = AppTypography.eyebrowBold.copy(fontSize = 9.sp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surfaceRecessed,
            shape = RoundedCornerShape(DirectionBRadii.row),
            border = BorderStroke(DirectionBRadii.hairline, colors.rule),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Text(
                text = content,
                color = colors.inkPrimary,
                style = AppTypography.monoBody.copy(fontSize = 11.sp, lineHeight = 16.sp),
                modifier = Modifier.padding(10.dp)
            )
        }
    }
}

private fun formatAuditEpoch(epochMs: Long): String = runCatching {
    Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd · HH:mm:ss", Locale.US))
}.getOrDefault(epochMs.toString())
