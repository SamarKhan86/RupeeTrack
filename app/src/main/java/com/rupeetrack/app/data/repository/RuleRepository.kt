package com.rupeetrack.app.data.repository

import com.rupeetrack.app.data.local.MerchantRuleDao
import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.rules.MerchantRuleEngine
import kotlinx.coroutines.flow.Flow

class RuleRepository(
    private val ruleDao: MerchantRuleDao,
    private val transactionDao: TransactionDao,
    private val ruleEngine: MerchantRuleEngine = MerchantRuleEngine()
) {
    fun observeRules(): Flow<List<MerchantRuleEntity>> = ruleDao.observeAll()

    suspend fun createRule(
        keywordsCsv: String,
        targetCategory: Category,
        customCategoryName: String? = null,
        createdAtEpochMs: Long = System.currentTimeMillis(),
        originatingTransactionId: Long? = null
    ): Long {
        val normalizedCustom = Category.normalizeCustomName(targetCategory, customCategoryName)
        val id = ruleDao.upsert(
            MerchantRuleEntity(
                keywordsCsv = keywordsCsv.trim(),
                targetCategory = targetCategory,
                customCategoryName = normalizedCustom,
                isActive = true,
                createdAtEpochMs = createdAtEpochMs
            )
        )
        applyRulesRetroactively(
            originatingTransactionId = originatingTransactionId,
            originatingCategory = targetCategory,
            originatingCustomCategoryName = normalizedCustom
        )
        return id
    }

    suspend fun updateRule(rule: MerchantRuleEntity) {
        val normalized = rule.copy(
            customCategoryName = Category.normalizeCustomName(rule.targetCategory, rule.customCategoryName)
        )
        ruleDao.update(normalized)
        if (normalized.isActive) {
            applyRulesRetroactively()
        }
    }

    suspend fun setRuleActive(ruleId: Long, isActive: Boolean) {
        val existing = ruleDao.getById(ruleId) ?: return
        ruleDao.update(existing.copy(isActive = isActive))
        if (isActive) {
            applyRulesRetroactively()
        }
    }

    suspend fun deleteRule(ruleId: Long) {
        ruleDao.deleteById(ruleId)
    }

    suspend fun applyRulesRetroactively(
        originatingTransactionId: Long? = null,
        originatingCategory: Category? = null,
        originatingCustomCategoryName: String? = null
    ): Int {
        val activeRules = ruleDao.getActive()
        val candidates = transactionDao.getNonManualDebits().toMutableList()
        if (originatingTransactionId != null && candidates.none { it.id == originatingTransactionId }) {
            transactionDao.getById(originatingTransactionId)?.let { candidates.add(it) }
        }

        val updates = ruleEngine.findRetroactiveCategoryUpdates(
            transactions = candidates,
            rules = activeRules,
            originatingTransactionId = originatingTransactionId,
            originatingCategory = originatingCategory,
            originatingCustomCategoryName = originatingCustomCategoryName
        )
        for (update in updates) {
            transactionDao.updateCategory(
                id = update.transactionId,
                category = update.category,
                customCategoryName = update.customCategoryName
            )
        }
        return updates.size
    }
}
