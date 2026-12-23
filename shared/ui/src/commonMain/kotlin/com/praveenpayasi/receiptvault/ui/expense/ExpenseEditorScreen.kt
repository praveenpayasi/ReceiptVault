package com.praveenpayasi.receiptvault.ui.expense

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.rules.ExpenseField
import com.praveenpayasi.receiptvault.domain.rules.ExpenseRules
import com.praveenpayasi.receiptvault.ui.components.AppIcons
import com.praveenpayasi.receiptvault.ui.components.categoryLabel
import com.praveenpayasi.receiptvault.ui.components.expenseErrorText
import com.praveenpayasi.receiptvault.ui.format.DisplayFormats
import com.praveenpayasi.receiptvault.ui.resources.Res
import com.praveenpayasi.receiptvault.ui.resources.action_back
import com.praveenpayasi.receiptvault.ui.resources.action_cancel
import com.praveenpayasi.receiptvault.ui.resources.action_delete
import com.praveenpayasi.receiptvault.ui.resources.action_delete_expense
import com.praveenpayasi.receiptvault.ui.resources.action_ok
import com.praveenpayasi.receiptvault.ui.resources.action_pick_date
import com.praveenpayasi.receiptvault.ui.resources.action_remove
import com.praveenpayasi.receiptvault.ui.resources.action_rescan
import com.praveenpayasi.receiptvault.ui.resources.action_save
import com.praveenpayasi.receiptvault.ui.resources.action_scan_receipt
import com.praveenpayasi.receiptvault.ui.resources.amount_reads_as
import com.praveenpayasi.receiptvault.ui.resources.delete_confirm_body
import com.praveenpayasi.receiptvault.ui.resources.delete_confirm_title
import com.praveenpayasi.receiptvault.ui.resources.editor_title_edit
import com.praveenpayasi.receiptvault.ui.resources.editor_title_new
import com.praveenpayasi.receiptvault.ui.resources.field_amount
import com.praveenpayasi.receiptvault.ui.resources.field_category
import com.praveenpayasi.receiptvault.ui.resources.field_currency
import com.praveenpayasi.receiptvault.ui.resources.field_date
import com.praveenpayasi.receiptvault.ui.resources.field_note
import com.praveenpayasi.receiptvault.ui.resources.field_note_counter
import com.praveenpayasi.receiptvault.ui.resources.field_title
import com.praveenpayasi.receiptvault.ui.resources.message_delete_failed
import com.praveenpayasi.receiptvault.ui.resources.message_not_found
import com.praveenpayasi.receiptvault.ui.resources.message_save_failed
import com.praveenpayasi.receiptvault.ui.resources.message_scan_failed
import com.praveenpayasi.receiptvault.ui.resources.receipt_hint
import com.praveenpayasi.receiptvault.ui.resources.receipt_image_description
import com.praveenpayasi.receiptvault.ui.resources.receipt_scanning
import com.praveenpayasi.receiptvault.ui.resources.receipt_section
import com.praveenpayasi.receiptvault.ui.theme.style
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Instant

@Composable
fun ExpenseEditorRoute(
    expenseId: String?,
    onDone: () -> Unit,
    viewModel: ExpenseEditorViewModel = koinViewModel { parametersOf(expenseId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { currentOnDone() }
    }
    ExpenseEditorScreen(
        state = state,
        actions =
            EditorActions(
                onBack = onDone,
                onTitleChange = viewModel::onTitleChange,
                onAmountChange = viewModel::onAmountChange,
                onCurrencyChange = viewModel::onCurrencyChange,
                onCategoryChange = viewModel::onCategoryChange,
                onDateChange = viewModel::onDateChange,
                onNoteChange = viewModel::onNoteChange,
                onScan = viewModel::scanReceipt,
                onRemoveReceipt = viewModel::removeReceipt,
                onSave = viewModel::save,
                onDelete = viewModel::delete,
                onMessageShown = viewModel::dismissMessage,
            ),
    )
}

data class EditorActions(
    val onBack: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onAmountChange: (String) -> Unit = {},
    val onCurrencyChange: (Currency) -> Unit = {},
    val onCategoryChange: (Category) -> Unit = {},
    val onDateChange: (LocalDate) -> Unit = {},
    val onNoteChange: (String) -> Unit = {},
    val onScan: () -> Unit = {},
    val onRemoveReceipt: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseEditorScreen(
    state: ExpenseEditorUiState,
    actions: EditorActions,
    modifier: Modifier = Modifier,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var pickDate by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        val text =
            when (message) {
                is EditorMessage.ScanFailed -> getString(Res.string.message_scan_failed, message.reason)
                EditorMessage.SaveFailed -> getString(Res.string.message_save_failed)
                EditorMessage.DeleteFailed -> getString(Res.string.message_delete_failed)
                EditorMessage.NotFound -> getString(Res.string.message_not_found)
            }
        actions.onMessageShown()
        scope.launch { snackbar.showSnackbar(text) }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = actions.onBack, modifier = Modifier.testTag("action_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.action_back))
                    }
                },
                title = { Text(stringResource(if (state.isEditing) Res.string.editor_title_edit else Res.string.editor_title_new)) },
                actions = {
                    if (state.canDelete) {
                        IconButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("action_delete")) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.action_delete_expense))
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = actions.onSave,
                    enabled = state.canSave,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(16.dp)
                            .heightIn(min = 52.dp)
                            .testTag("action_save"),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(Res.string.action_save))
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AmountField(state, actions)

            OutlinedTextField(
                value = state.title,
                onValueChange = actions.onTitleChange,
                label = { Text(stringResource(Res.string.field_title)) },
                singleLine = true,
                isError = state.errorFor(ExpenseField.TITLE) != null,
                supportingText = state.errorFor(ExpenseField.TITLE)?.let { { Text(expenseErrorText(it, state.currency.code)) } },
                modifier = Modifier.fillMaxWidth().testTag("field_title"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.field_category), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Category.entries.forEach { category ->
                        FilterChip(
                            selected = state.category == category,
                            onClick = { actions.onCategoryChange(category) },
                            label = { Text("${category.style.emoji}  ${categoryLabel(category)}") },
                            modifier = Modifier.testTag("category_${category.name}"),
                        )
                    }
                }
                state.errorFor(ExpenseField.CATEGORY)?.let {
                    Text(
                        expenseErrorText(it, state.currency.code),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            DateRow(
                date = state.spentOn,
                error = state.errorFor(ExpenseField.DATE)?.let { expenseErrorText(it, state.currency.code) },
                onClick = { pickDate = true },
            )

            OutlinedTextField(
                value = state.note,
                onValueChange = actions.onNoteChange,
                label = { Text(stringResource(Res.string.field_note)) },
                minLines = 2,
                isError = state.errorFor(ExpenseField.NOTE) != null,
                supportingText = {
                    Text(
                        state.errorFor(ExpenseField.NOTE)?.let { expenseErrorText(it, state.currency.code) }
                            ?: stringResource(Res.string.field_note_counter, state.note.length, ExpenseRules.NOTE_MAX_LENGTH),
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag("field_note"),
            )

            ReceiptSection(state, actions)
            Spacer(Modifier.size(8.dp))
        }
    }

    if (pickDate) {
        DateDialog(
            selected = state.spentOn,
            today = state.today,
            onDismiss = { pickDate = false },
            onPick = {
                pickDate = false
                actions.onDateChange(it)
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(Res.string.delete_confirm_title)) },
            text = { Text(stringResource(Res.string.delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        actions.onDelete()
                    },
                    modifier = Modifier.testTag("confirm_delete"),
                ) { Text(stringResource(Res.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(Res.string.action_cancel)) } },
        )
    }
}

@Composable
private fun AmountField(
    state: ExpenseEditorUiState,
    actions: EditorActions,
) {
    var currencyMenu by remember { mutableStateOf(false) }
    val error = state.errorFor(ExpenseField.AMOUNT)
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box {
            OutlinedButton(
                onClick = { currencyMenu = true },
                modifier = Modifier.padding(top = 8.dp).heightIn(min = 56.dp).testTag("field_currency"),
            ) {
                Text("${state.currency.symbol} ${state.currency.code}")
                Icon(Icons.Filled.ArrowDropDown, contentDescription = stringResource(Res.string.field_currency))
            }
            DropdownMenu(expanded = currencyMenu, onDismissRequest = { currencyMenu = false }) {
                Currency.entries.forEach { currency ->
                    DropdownMenuItem(
                        text = { Text("${currency.symbol}  ${currency.code}") },
                        onClick = {
                            currencyMenu = false
                            actions.onCurrencyChange(currency)
                        },
                    )
                }
            }
        }
        OutlinedTextField(
            value = state.amountText,
            onValueChange = actions.onAmountChange,
            label = { Text(stringResource(Res.string.field_amount)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            isError = error != null,
            supportingText = {
                when {
                    error != null -> Text(expenseErrorText(error, state.currency.code))
                    state.amountPreview != null -> Text(stringResource(Res.string.amount_reads_as, state.amountPreview))
                }
            },
            modifier = Modifier.weight(1f).testTag("field_amount"),
        )
    }
}

@Composable
private fun DateRow(
    date: LocalDate,
    error: String?,
    onClick: () -> Unit,
) {
    Column {
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("field_date")) {
            Icon(Icons.Filled.DateRange, contentDescription = stringResource(Res.string.action_pick_date))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(Res.string.field_date), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text(DisplayFormats.fullDate(date), style = MaterialTheme.typography.bodyLarge)
        }
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(
    selected: LocalDate,
    today: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    // Material's DatePicker speaks UTC-midnight millis; convert at the edge.
    val todayMillis = today.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
    val pickerState =
        rememberDatePickerState(
            initialSelectedDateMillis = selected.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis

                    override fun isSelectableYear(year: Int): Boolean = year in ExpenseRules.EARLIEST_DATE.year..today.year
                },
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { millis ->
                    onPick(Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date)
                } ?: onDismiss()
            }) { Text(stringResource(Res.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    ) {
        DatePicker(state = pickerState)
    }
}

@Composable
private fun ReceiptSection(
    state: ExpenseEditorUiState,
    actions: EditorActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.receipt_section), style = MaterialTheme.typography.titleSmall)
        val path = state.receiptPath
        if (path != null) {
            AsyncImage(
                model = receiptImageModel(path),
                contentDescription = stringResource(Res.string.receipt_image_description),
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 260.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                        .testTag("receipt_image"),
            )
        } else {
            Text(
                stringResource(Res.string.receipt_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = actions.onScan, enabled = !state.isScanning, modifier = Modifier.testTag("action_scan")) {
                if (state.isScanning) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.receipt_scanning))
                } else {
                    Icon(AppIcons.Camera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (path == null) Res.string.action_scan_receipt else Res.string.action_rescan))
                }
            }
            if (path != null) {
                TextButton(onClick = actions.onRemoveReceipt) { Text(stringResource(Res.string.action_remove)) }
            }
        }
    }
}

/** Coil maps an okio [okio.Path] straight to a file URI, so paths with spaces (iOS "Application Support") need no escaping. */
internal fun receiptImageModel(absolutePath: String): Any = absolutePath.toPath()
