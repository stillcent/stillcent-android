package com.stillcent.ui.transactions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stillcent.data.model.Account
import com.stillcent.data.model.TransactionType
import com.stillcent.data.repository.CurrencyScaleRegistry
import com.stillcent.ui.common.CurrencyFormatter
import com.stillcent.ui.theme.AppTypography
import com.stillcent.ui.theme.DirectionBRadii
import com.stillcent.ui.theme.StillCentTheme
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ManualTransactionDraft(
    val direction: TransactionType = TransactionType.DEBIT,
    val amountText: String = "",
    val currencyCode: String = "INR",
    val counterparty: String = "",
    val selectedAccountId: String? = null,
    val newAccountName: String = "",
    val occurredAtEpochMs: Long = System.currentTimeMillis(),
    val note: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualTransactionSheet(
    accounts: List<Account>,
    primaryCurrency: String,
    isBusy: Boolean = false,
    errorMessage: String? = null,
    onSave: (
        amountMinorUnits: Long,
        currencyCode: String,
        type: TransactionType,
        counterparty: String,
        selectedAccountId: String?,
        newAccountName: String,
        occurredAtEpochMs: Long,
        note: String
    ) -> Unit,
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
        ManualTransactionContent(
            accounts = accounts,
            primaryCurrency = primaryCurrency,
            isBusy = isBusy,
            errorMessage = errorMessage,
            onSave = onSave,
            onClose = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualTransactionContent(
    accounts: List<Account>,
    primaryCurrency: String,
    isBusy: Boolean = false,
    errorMessage: String? = null,
    onSave: (
        amountMinorUnits: Long,
        currencyCode: String,
        type: TransactionType,
        counterparty: String,
        selectedAccountId: String?,
        newAccountName: String,
        occurredAtEpochMs: Long,
        note: String
    ) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = StillCentTheme.colors
    val normalizedDefaultCurrency = CurrencyFormatter.normalizeCode(primaryCurrency, "INR")
    var draft by remember(accounts, normalizedDefaultCurrency) {
        mutableStateOf(
            ManualTransactionDraft(
                currencyCode = normalizedDefaultCurrency,
                selectedAccountId = accounts.firstOrNull()?.id,
                occurredAtEpochMs = System.currentTimeMillis()
            )
        )
    }
    var showCurrencyMenu by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingPickedDate by remember { mutableStateOf<LocalDate?>(null) }

    val amountFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { amountFocusRequester.requestFocus() }
    }

    val currencies = remember(normalizedDefaultCurrency) {
        buildList {
            add(normalizedDefaultCurrency)
            CurrencyScaleRegistry.supportedCodes.forEach { code ->
                if (code != normalizedDefaultCurrency) add(code)
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.inkPrimary,
        unfocusedBorderColor = colors.rule,
        focusedTextColor = colors.inkPrimary,
        unfocusedTextColor = colors.inkPrimary,
        focusedLabelColor = colors.inkPrimary,
        unfocusedLabelColor = colors.inkMuted,
        cursorColor = colors.vermilion,
        focusedContainerColor = colors.surface,
        unfocusedContainerColor = colors.surface
    )

    val parsedMinorUnits = remember(draft.amountText, draft.currencyCode) {
        parseManualAmountMinorUnits(draft.amountText, draft.currencyCode)
    }
    val hasValidAccount =
        !draft.selectedAccountId.isNullOrBlank() || draft.newAccountName.trim().isNotEmpty()
    val canSubmit = !isBusy &&
        parsedMinorUnits != null &&
        parsedMinorUnits > 0L &&
        draft.counterparty.trim().isNotEmpty() &&
        hasValidAccount

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .navigationBarsPadding()
            .testTag("manual-transaction-sheet")
    ) {
        // ── Sheet Header ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).semantics { heading() }) {
                Text(
                    text = "QUICK ADD",
                    color = colors.inkMuted,
                    style = AppTypography.eyebrow
                )
                Text(
                    text = "Add Transaction",
                    color = colors.inkPrimary,
                    style = AppTypography.titleSmallBold
                )
            }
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
                    .semantics { contentDescription = "Close manual entry" }
                    .testTag("manual-entry-close"),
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

        HorizontalDivider(thickness = DirectionBRadii.hairline, color = colors.rule)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ── Centered Amount-First Hero Card ──
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surface,
                shape = RoundedCornerShape(DirectionBRadii.card),
                border = BorderStroke(DirectionBRadii.hairline, colors.rule),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Segmented direction toggle: Outflow (−) | Inflow (+)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DirectionBRadii.chip))
                            .background(colors.surfaceRecessed)
                            .border(
                                BorderStroke(DirectionBRadii.hairline, colors.rule),
                                RoundedCornerShape(DirectionBRadii.chip)
                            )
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            TransactionType.DEBIT to "Outflow (−)",
                            TransactionType.CREDIT to "Inflow (+)"
                        ).forEach { (dir, label) ->
                            val selected = draft.direction == dir
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(DirectionBRadii.chip))
                                    .clickable(role = Role.RadioButton) {
                                        draft = draft.copy(direction = dir)
                                    }
                                    .testTag("manual-direction-${dir.name.lowercase(Locale.ROOT)}"),
                                color = if (selected) colors.inkPrimary else colors.surfaceRecessed,
                                shape = RoundedCornerShape(DirectionBRadii.chip),
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (selected) colors.canvas else colors.inkMuted
                                    )
                                }
                            }
                        }
                    }

                    // Large centered tabular monospace amount input
                    val amountColor = if (draft.direction == TransactionType.CREDIT) {
                        colors.green
                    } else {
                        colors.inkPrimary
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = CurrencyFormatter.symbolFor(draft.currencyCode),
                            color = colors.inkMuted,
                            style = AppTypography.amountCompact.copy(
                                fontSize = 26.sp,
                                lineHeight = 32.sp
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier.weight(1f, fill = false),
                            contentAlignment = Alignment.Center
                        ) {
                            if (draft.amountText.isEmpty()) {
                                Text(
                                    text = "0.00",
                                    color = colors.inkMuted.copy(alpha = 0.55f),
                                    style = AppTypography.amountCompact.copy(
                                        fontSize = 34.sp,
                                        lineHeight = 40.sp,
                                        textAlign = TextAlign.Center
                                    )
                                )
                            }
                            BasicTextField(
                                value = draft.amountText,
                                onValueChange = { draft = draft.copy(amountText = it) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = AppTypography.amountCompact.copy(
                                    fontSize = 34.sp,
                                    lineHeight = 40.sp,
                                    color = amountColor,
                                    textAlign = TextAlign.Center
                                ),
                                cursorBrush = SolidColor(colors.vermilion),
                                modifier = Modifier
                                    .focusRequester(amountFocusRequester)
                                    .testTag("manual-amount-input")
                            )
                        }
                    }

                    // Compact currency pill selector
                    Box {
                        Surface(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { showCurrencyMenu = true }
                                .testTag("manual-currency-selector"),
                            color = colors.surfaceRecessed,
                            shape = CircleShape,
                            border = BorderStroke(DirectionBRadii.hairline, colors.rule),
                            tonalElevation = 0.dp,
                            shadowElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${CurrencyFormatter.symbolFor(draft.currencyCode)} ${draft.currencyCode}",
                                    style = AppTypography.eyebrowBold,
                                    color = colors.inkPrimary
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Select currency",
                                    tint = colors.inkMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showCurrencyMenu,
                            onDismissRequest = { showCurrencyMenu = false },
                            containerColor = colors.surface
                        ) {
                            currencies.forEach { code ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = CurrencyFormatter.displayLabelFor(code),
                                            color = if (code == draft.currencyCode) {
                                                colors.vermilion
                                            } else {
                                                colors.inkPrimary
                                            },
                                            fontWeight = if (code == draft.currencyCode) {
                                                FontWeight.SemiBold
                                            } else {
                                                FontWeight.Normal
                                            }
                                        )
                                    },
                                    onClick = {
                                        draft = draft.copy(currencyCode = code)
                                        showCurrencyMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // ── Details Card ──
            Surface(
                modifier = Modifier.fillMaxWidth(),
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = draft.counterparty,
                        onValueChange = { draft = draft.copy(counterparty = it) },
                        label = { Text("Counterparty", style = AppTypography.timestamp) },
                        placeholder = { Text("e.g. Acme Coffee", color = colors.inkMuted) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual-counterparty-input")
                    )

                    // Account chips + quick account option
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "ACCOUNT",
                            color = colors.inkMuted,
                            style = AppTypography.eyebrow
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            accounts.forEach { account ->
                                val selected = draft.selectedAccountId == account.id
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(DirectionBRadii.chip))
                                        .clickable(role = Role.RadioButton) {
                                            draft = draft.copy(
                                                selectedAccountId = account.id,
                                                newAccountName = ""
                                            )
                                        },
                                    color = if (selected) colors.inkPrimary else colors.surfaceRecessed,
                                    shape = RoundedCornerShape(DirectionBRadii.chip),
                                    border = BorderStroke(
                                        DirectionBRadii.hairline,
                                        if (selected) colors.inkPrimary else colors.rule
                                    )
                                ) {
                                    Text(
                                        text = account.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) colors.canvas else colors.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }

                            val createSelected = draft.selectedAccountId == null
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(DirectionBRadii.chip))
                                    .clickable(role = Role.RadioButton) {
                                        draft = draft.copy(selectedAccountId = null)
                                    },
                                color = if (createSelected) colors.inkPrimary else colors.surfaceRecessed,
                                shape = RoundedCornerShape(DirectionBRadii.chip),
                                border = BorderStroke(
                                    DirectionBRadii.hairline,
                                    if (createSelected) colors.inkPrimary else colors.rule
                                )
                            ) {
                                Text(
                                    text = "+ New Account",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (createSelected) colors.canvas else colors.inkPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }

                        if (draft.selectedAccountId == null) {
                            OutlinedTextField(
                                value = draft.newAccountName,
                                onValueChange = { draft = draft.copy(newAccountName = it) },
                                label = { Text("New account name", style = AppTypography.timestamp) },
                                placeholder = { Text("e.g. Cash / Wallet", color = colors.inkMuted) },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manual-new-account-input")
                            )
                        }
                    }

                    // Editable Date & Time row
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DirectionBRadii.row))
                            .clickable(role = Role.Button) { showDatePicker = true }
                            .testTag("manual-date-time-row"),
                        color = colors.surfaceRecessed,
                        shape = RoundedCornerShape(DirectionBRadii.row),
                        border = BorderStroke(DirectionBRadii.hairline, colors.rule),
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    tint = colors.inkMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Date & Time",
                                    color = colors.inkMuted,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = formatManualDateTime(draft.occurredAtEpochMs),
                                    color = colors.inkPrimary,
                                    style = AppTypography.monoBody
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.inkMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = draft.note,
                        onValueChange = { draft = draft.copy(note = it) },
                        label = { Text("Note (optional)", style = AppTypography.timestamp) },
                        placeholder = { Text("Optional context stored locally", color = colors.inkMuted) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual-note-input")
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = colors.vermilion,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Text(
                text = "Saved directly to your local ledger — great for cash or split expenses.",
                color = colors.inkMuted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val minorUnits = parsedMinorUnits ?: return@Button
                    onSave(
                        minorUnits,
                        draft.currencyCode,
                        draft.direction,
                        draft.counterparty.trim(),
                        draft.selectedAccountId,
                        draft.newAccountName.trim(),
                        draft.occurredAtEpochMs,
                        draft.note.trim()
                    )
                },
                enabled = canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("manual-save-button"),
                shape = RoundedCornerShape(DirectionBRadii.row),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.inkPrimary,
                    contentColor = colors.canvas
                )
            ) {
                Text(
                    text = if (isBusy) "Saving…" else "Save Transaction",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showDatePicker) {
        val currentZdt = remember(draft.occurredAtEpochMs) {
            Instant.ofEpochMilli(draft.occurredAtEpochMs).atZone(ZoneId.systemDefault())
        }
        val initialUtcMillis = remember(currentZdt) {
            currentZdt.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedUtcMillis = datePickerState.selectedDateMillis
                        if (selectedUtcMillis != null) {
                            pendingPickedDate = Instant.ofEpochMilli(selectedUtcMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        } else {
                            pendingPickedDate = currentZdt.toLocalDate()
                        }
                        showDatePicker = false
                        showTimePicker = true
                    }
                ) {
                    Text("Next", color = colors.vermilion)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = colors.inkMuted)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val currentZdt = remember(draft.occurredAtEpochMs) {
            Instant.ofEpochMilli(draft.occurredAtEpochMs).atZone(ZoneId.systemDefault())
        }
        val timePickerState = rememberTimePickerState(
            initialHour = currentZdt.hour,
            initialMinute = currentZdt.minute
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = colors.surface,
            titleContentColor = colors.inkPrimary,
            textContentColor = colors.inkPrimary,
            title = { Text("Select time") },
            text = {
                TimePicker(state = timePickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedDate = pendingPickedDate ?: currentZdt.toLocalDate()
                        val updatedZdt = ZonedDateTime.of(
                            pickedDate,
                            LocalTime.of(timePickerState.hour, timePickerState.minute),
                            ZoneId.systemDefault()
                        )
                        draft = draft.copy(occurredAtEpochMs = updatedZdt.toInstant().toEpochMilli())
                        showTimePicker = false
                    }
                ) {
                    Text("Done", color = colors.vermilion)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel", color = colors.inkMuted)
                }
            }
        )
    }
}

private val MANUAL_DATE_FORMATTER = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
private val MANUAL_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

internal fun formatManualDateTime(
    epochMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zoneId)
): String {
    val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
    val datePart = when (zdt.toLocalDate()) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> zdt.format(MANUAL_DATE_FORMATTER)
    }
    return "$datePart · ${zdt.format(MANUAL_TIME_FORMATTER)}"
}

internal fun parseManualAmountMinorUnits(raw: String, currencyCode: String): Long? {
    val cleaned = raw.trim().replace(",", ".")
    if (cleaned.isEmpty()) return null
    val scale = CurrencyScaleRegistry.scale(currencyCode) ?: 2
    val bd = runCatching { BigDecimal(cleaned) }.getOrNull() ?: return null
    if (bd.compareTo(BigDecimal.ZERO) <= 0) return null
    val scaled = bd.movePointRight(scale)
    if (scaled.stripTrailingZeros().scale() > 0) return null
    return runCatching { scaled.setScale(0, RoundingMode.UNNECESSARY).longValueExact() }.getOrNull()
}
