package com.rupeetrack.app.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rupeetrack.app.AppContainer
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.repository.RuleRepository
import com.rupeetrack.app.domain.filter.TagExtractor
import com.rupeetrack.app.domain.model.Category
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TransactionDetailUiState(
    val transaction: TransactionEntity,
    val selectedCategory: Category,
    val customCategoryInput: String = "",
    val amountInput: String,
    val amountError: String? = null,
    val isExcludedFromSpend: Boolean,
    val noteInput: String,
    val extractedTags: List<String>,
    val isSaving: Boolean = false
)

data class QuickTagRuleUiState(
    val transaction: TransactionEntity,
    val keywordInput: String,
    val selectedCategory: Category,
    val customCategoryInput: String = "",
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

class TransactionDetailViewModel(
    private val transactionDao: TransactionDao,
    private val ruleRepository: RuleRepository
) : ViewModel() {

    private val _detailState = MutableStateFlow<TransactionDetailUiState?>(null)
    val detailState: StateFlow<TransactionDetailUiState?> = _detailState.asStateFlow()

    private val _quickTagState = MutableStateFlow<QuickTagRuleUiState?>(null)
    val quickTagState: StateFlow<QuickTagRuleUiState?> = _quickTagState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun openDetail(transaction: TransactionEntity) {
        val note = transaction.note.orEmpty()
        _detailState.value = TransactionDetailUiState(
            transaction = transaction,
            selectedCategory = transaction.category,
            customCategoryInput = transaction.customCategoryName.orEmpty(),
            amountInput = TagExtractor.formatPaiseForInput(transaction.effectiveAmountPaise),
            isExcludedFromSpend = transaction.isExcludedFromSpend,
            noteInput = note,
            extractedTags = TagExtractor.extractTags(note)
        )
    }

    fun dismissDetail() {
        _detailState.value = null
    }

    fun onCategorySelected(category: Category) {
        _detailState.update { current ->
            current?.copy(
                selectedCategory = category,
                customCategoryInput = if (category == Category.OTHERS) current.customCategoryInput else ""
            )
        }
    }

    fun onCustomCategoryChanged(customName: String) {
        _detailState.update { it?.copy(customCategoryInput = customName) }
    }

    fun onAmountInputChanged(input: String) {
        val filtered = input.filter { it.isDigit() || it == '.' || it == ',' }
        _detailState.update { it?.copy(amountInput = filtered, amountError = null) }
    }

    fun resetAmountToOriginal() {
        _detailState.update { current ->
            current?.copy(
                amountInput = TagExtractor.formatPaiseForInput(current.transaction.originalAmountPaise),
                amountError = null
            )
        }
    }

    fun onExcludeToggled(excluded: Boolean) {
        _detailState.update { it?.copy(isExcludedFromSpend = excluded) }
    }

    fun onNoteChanged(note: String) {
        _detailState.update {
            it?.copy(
                noteInput = note,
                extractedTags = TagExtractor.extractTags(note)
            )
        }
    }

    fun appendHashPrefix() {
        _detailState.update { current ->
            if (current == null) return@update null
            val prefix = if (current.noteInput.isEmpty() || current.noteInput.endsWith(" ")) "#" else " #"
            val updated = current.noteInput + prefix
            current.copy(
                noteInput = updated,
                extractedTags = TagExtractor.extractTags(updated)
            )
        }
    }

    fun saveDetail() {
        val current = _detailState.value ?: return
        if (current.isSaving) return

        val parsedPaise = TagExtractor.parseRupeesToPaise(current.amountInput)
        if (parsedPaise == null) {
            _detailState.update { it?.copy(amountError = "Enter a valid amount greater than ₹0") }
            return
        }

        val tx = current.transaction
        val isAmountEdited = parsedPaise != tx.originalAmountPaise
        val normalizedCustom = Category.normalizeCustomName(
            current.selectedCategory,
            current.customCategoryInput
        )
        val categoryChanged = current.selectedCategory != tx.category || normalizedCustom != tx.customCategoryName
        val isCategoryManual = tx.isCategoryManuallySet || categoryChanged
        val cleanNote = current.noteInput.trim().ifEmpty { null }
        val tagsCsv = TagExtractor.extractTagsCsv(cleanNote)

        _detailState.update { it?.copy(isSaving = true) }
        viewModelScope.launch {
            transactionDao.update(
                tx.copy(
                    effectiveAmountPaise = parsedPaise,
                    isAmountEdited = isAmountEdited,
                    category = current.selectedCategory,
                    customCategoryName = normalizedCustom,
                    isCategoryManuallySet = isCategoryManual,
                    isExcludedFromSpend = current.isExcludedFromSpend,
                    note = cleanNote,
                    tagsCsv = tagsCsv
                )
            )
            _detailState.value = null
            _feedbackMessage.value = "Transaction updated"
        }
    }

    fun openQuickTagRuleFromDetail() {
        val tx = _detailState.value?.transaction ?: return
        _detailState.value = null
        openQuickTagRule(tx)
    }

    fun openQuickTagRule(transaction: TransactionEntity) {
        val defaultCategory = if (transaction.category == Category.UNCATEGORIZED || transaction.category.isCreditOnly) {
            Category.FOOD
        } else {
            transaction.category
        }
        _quickTagState.value = QuickTagRuleUiState(
            transaction = transaction,
            keywordInput = transaction.merchantName.trim(),
            selectedCategory = defaultCategory,
            customCategoryInput = if (defaultCategory == Category.OTHERS) transaction.customCategoryName.orEmpty() else ""
        )
    }

    fun dismissQuickTagRule() {
        _quickTagState.value = null
    }

    fun onQuickTagKeywordChanged(keyword: String) {
        _quickTagState.update { it?.copy(keywordInput = keyword, errorMessage = null) }
    }

    fun onQuickTagCategorySelected(category: Category) {
        _quickTagState.update { current ->
            current?.copy(
                selectedCategory = category,
                customCategoryInput = if (category == Category.OTHERS) current.customCategoryInput else ""
            )
        }
    }

    fun onQuickTagCustomCategoryChanged(customName: String) {
        _quickTagState.update { it?.copy(customCategoryInput = customName) }
    }

    fun saveQuickTagRule() {
        val current = _quickTagState.value ?: return
        if (current.isSaving) return

        val keywords = current.keywordInput.trim()
        if (keywords.split(',').none { it.trim().isNotEmpty() }) {
            _quickTagState.update { it?.copy(errorMessage = "Enter at least one merchant keyword") }
            return
        }

        val normalizedCustom = Category.normalizeCustomName(
            current.selectedCategory,
            current.customCategoryInput
        )
        _quickTagState.update { it?.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            ruleRepository.createRule(
                keywordsCsv = keywords,
                targetCategory = current.selectedCategory,
                customCategoryName = normalizedCustom,
                originatingTransactionId = current.transaction.id
            )
            _quickTagState.value = null
            _feedbackMessage.value = "Rule saved & applied to ${current.selectedCategory.displayLabel(normalizedCustom)}"
        }
    }

    fun clearFeedbackMessage() {
        _feedbackMessage.value = null
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TransactionDetailViewModel(
                        transactionDao = appContainer.database.transactionDao(),
                        ruleRepository = appContainer.ruleRepository
                    ) as T
                }
            }
    }
}
