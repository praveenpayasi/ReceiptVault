package com.praveenpayasi.receiptvault.ui.expense

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.praveenpayasi.receiptvault.domain.model.Category
import com.praveenpayasi.receiptvault.domain.model.ExpenseId
import com.praveenpayasi.receiptvault.domain.money.Currency
import com.praveenpayasi.receiptvault.domain.money.MoneyFormatter
import com.praveenpayasi.receiptvault.domain.money.MoneyParseResult
import com.praveenpayasi.receiptvault.domain.money.MoneyParser
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanResult
import com.praveenpayasi.receiptvault.domain.platform.ReceiptScanner
import com.praveenpayasi.receiptvault.domain.repository.ExpenseRepository
import com.praveenpayasi.receiptvault.domain.repository.ReceiptStore
import com.praveenpayasi.receiptvault.domain.repository.SettingsRepository
import com.praveenpayasi.receiptvault.domain.rules.ExpenseError
import com.praveenpayasi.receiptvault.domain.rules.ExpenseField
import com.praveenpayasi.receiptvault.domain.rules.ExpenseInput
import com.praveenpayasi.receiptvault.domain.rules.ExpenseRules
import com.praveenpayasi.receiptvault.domain.rules.ExpenseValidation
import com.praveenpayasi.receiptvault.domain.rules.firstFor
import com.praveenpayasi.receiptvault.domain.time.TodayProvider
import com.praveenpayasi.receiptvault.ui.app.ExternalFlowTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

data class ExpenseEditorUiState(
    val isEditing: Boolean,
    val isLoading: Boolean,
    val today: LocalDate,
    val title: String = "",
    val amountText: String = "",
    val currency: Currency,
    val category: Category? = null,
    val spentOn: LocalDate,
    val note: String = "",
    val receiptFileName: String? = null,
    val receiptPath: String? = null,
    /** Parsed amount rendered back, e.g. "₹1,23,456.00", so the user sees how the input was read. */
    val amountPreview: String? = null,
    val errors: List<ExpenseError> = emptyList(),
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val isScanning: Boolean = false,
    /** The expense was deleted (e.g. by a sync) while it was being edited. */
    val isMissing: Boolean = false,
    val message: EditorMessage? = null,
) {
    val canSave: Boolean get() = !isLoading && !isSaving && !isDeleting && !isMissing
    val canDelete: Boolean get() = isEditing && !isLoading && !isDeleting && !isMissing

    fun errorFor(field: ExpenseField): ExpenseError? = errors.firstFor(field)
}

sealed interface EditorMessage {
    data class ScanFailed(
        val reason: String,
    ) : EditorMessage

    data object SaveFailed : EditorMessage

    data object DeleteFailed : EditorMessage

    data object NotFound : EditorMessage
}

sealed interface ExpenseEditorEvent {
    data object Saved : ExpenseEditorEvent

    data object Deleted : ExpenseEditorEvent
}

class ExpenseEditorViewModel(
    private val expenseId: ExpenseId?,
    private val expenses: ExpenseRepository,
    private val receipts: ReceiptStore,
    private val scanner: ReceiptScanner,
    private val externalFlows: ExternalFlowTracker,
    private val todayProvider: TodayProvider,
    private val cleanupScope: CoroutineScope,
    settings: SettingsRepository,
) : ViewModel() {
    private val state =
        todayProvider.today().let { today ->
            MutableStateFlow(
                ExpenseEditorUiState(
                    isEditing = expenseId != null,
                    isLoading = expenseId != null,
                    today = today,
                    currency = settings.settings.value.homeCurrency,
                    spentOn = today,
                ),
            )
        }
    val uiState: StateFlow<ExpenseEditorUiState> = state.asStateFlow()

    private val eventChannel = Channel<ExpenseEditorEvent>(Channel.BUFFERED)
    val events: Flow<ExpenseEditorEvent> = eventChannel.receiveAsFlow()

    /** Images scanned in this session that are not (yet) referenced by a saved expense. */
    private val unsavedScans = mutableSetOf<String>()
    private var showErrorsWhileTyping = false

    init {
        if (expenseId != null) load(expenseId)
    }

    fun onTitleChange(value: String) = edit { it.copy(title = value) }

    fun onAmountChange(value: String) = edit { it.copy(amountText = value) }

    fun onCurrencyChange(value: Currency) = edit { it.copy(currency = value) }

    fun onCategoryChange(value: Category) = edit { it.copy(category = value) }

    fun onDateChange(value: LocalDate) = edit { it.copy(spentOn = value) }

    fun onNoteChange(value: String) = edit { it.copy(note = value) }

    fun dismissMessage() = state.update { it.copy(message = null) }

    fun scanReceipt() {
        if (state.value.isScanning) return
        viewModelScope.launch {
            state.update { it.copy(isScanning = true, message = null) }
            val result =
                try {
                    externalFlows.track { scanner.scan() }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (failure: Exception) {
                    ReceiptScanResult.Failure(failure.message ?: "Scanner unavailable")
                }
            when (result) {
                is ReceiptScanResult.Success -> {
                    discardUnsaved(state.value.receiptFileName)
                    unsavedScans += result.receiptFileName
                    state.update {
                        it.copy(receiptFileName = result.receiptFileName, receiptPath = receipts.absolutePath(result.receiptFileName))
                    }
                }

                ReceiptScanResult.Cancelled -> {
                    Unit
                }

                is ReceiptScanResult.Failure -> {
                    state.update { it.copy(message = EditorMessage.ScanFailed(result.message)) }
                }
            }
            state.update { it.copy(isScanning = false) }
        }
    }

    fun removeReceipt() {
        discardUnsaved(state.value.receiptFileName)
        state.update { it.copy(receiptFileName = null, receiptPath = null) }
    }

    fun save() {
        val current = state.value
        if (!current.canSave) return
        val validation = ExpenseRules.validate(current.toInput(), todayProvider.today())
        if (validation is ExpenseValidation.Invalid) {
            showErrorsWhileTyping = true
            state.update { it.copy(errors = validation.errors) }
            return
        }
        val expense = (validation as ExpenseValidation.Valid).expense
        val receipt = current.receiptFileName
        viewModelScope.launch {
            state.update { it.copy(isSaving = true) }
            // The expense owns the scan from now on: leaving the screen mid-save must not delete it.
            val ownedScan = receipt?.takeIf { unsavedScans.remove(it) }
            try {
                withContext(NonCancellable) {
                    if (expenseId == null) {
                        expenses.create(expense, receipt)
                    } else {
                        expenses.update(expenseId, expense, receipt)
                    }
                }
                eventChannel.send(ExpenseEditorEvent.Saved)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                ownedScan?.let { unsavedScans += it }
                val missing = failure is NoSuchElementException
                state.update {
                    it
                        .copy(
                            isSaving = false,
                            isMissing = missing,
                            message = if (missing) EditorMessage.NotFound else EditorMessage.SaveFailed,
                        )
                }
            }
        }
    }

    fun delete() {
        val id = expenseId ?: return
        if (!state.value.canDelete) return
        viewModelScope.launch {
            state.update { it.copy(isDeleting = true) }
            try {
                withContext(NonCancellable) { expenses.delete(id) }
                eventChannel.send(ExpenseEditorEvent.Deleted)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                state.update { it.copy(isDeleting = false, message = EditorMessage.DeleteFailed) }
            }
        }
    }

    override fun onCleared() {
        // Leaving without saving must not leave orphaned images behind.
        val leftovers = unsavedScans.toList()
        unsavedScans.clear()
        if (leftovers.isNotEmpty()) cleanupScope.launch { leftovers.forEach { receipts.delete(it) } }
    }

    private fun load(id: ExpenseId) {
        viewModelScope.launch {
            val expense = expenses.observeExpense(id).first()
            if (expense == null) {
                state.update { it.copy(isLoading = false, isMissing = true, message = EditorMessage.NotFound) }
                return@launch
            }
            state.update {
                it.copy(
                    isLoading = false,
                    title = expense.title,
                    amountText = MoneyFormatter.formatForInput(expense.amount),
                    currency = expense.amount.currency,
                    category = expense.category,
                    spentOn = expense.spentOn,
                    note = expense.note.orEmpty(),
                    receiptFileName = expense.receiptFileName,
                    receiptPath = expense.receiptFileName?.let(receipts::absolutePath),
                )
            }
            refreshDerivedState()
        }
    }

    private fun edit(transform: (ExpenseEditorUiState) -> ExpenseEditorUiState) {
        state.update(transform)
        refreshDerivedState()
    }

    private fun refreshDerivedState() {
        state.update { current ->
            val preview = (MoneyParser.parse(current.amountText, current.currency) as? MoneyParseResult.Success)?.money
            current.copy(
                amountPreview = preview?.let { MoneyFormatter.format(it) },
                errors =
                    if (showErrorsWhileTyping) {
                        (ExpenseRules.validate(current.toInput(), todayProvider.today()) as? ExpenseValidation.Invalid)?.errors.orEmpty()
                    } else {
                        emptyList()
                    },
            )
        }
    }

    private fun discardUnsaved(fileName: String?) {
        if (fileName != null && unsavedScans.remove(fileName)) {
            cleanupScope.launch { receipts.delete(fileName) }
        }
    }

    private fun ExpenseEditorUiState.toInput() = ExpenseInput(title, amountText, currency, category, spentOn, note)
}
