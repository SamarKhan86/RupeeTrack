package com.rupeetrack.app.domain.rules

import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.TransactionDirection

data class ResolvedCategory(
    val category: Category,
    val customCategoryName: String? = null
)

data class CategoryUpdate(
    val transactionId: Long,
    val category: Category,
    val customCategoryName: String? = null
)

/**
 * Deterministic merchant categorization engine.
 *
 * Active rules are evaluated in `createdAtEpochMs ASC, id ASC` order (first match wins).
 * Manual categories and `CREDIT` (`Income`) transactions are never overwritten.
 */
class MerchantRuleEngine {

    fun parseKeywords(keywordsCsv: String): List<String> =
        keywordsCsv
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    fun matches(
        rule: MerchantRuleEntity,
        merchantName: String,
        vpa: String?
    ): Boolean {
        if (!rule.isActive) return false
        val haystack = "$merchantName ${vpa.orEmpty()}"
        return parseKeywords(rule.keywordsCsv).any { keyword ->
            haystack.contains(keyword, ignoreCase = true)
        }
    }

    fun resolveCategoryWithCustom(
        merchantName: String,
        vpa: String?,
        direction: TransactionDirection,
        currentCategory: Category,
        currentCustomCategoryName: String?,
        isCategoryManuallySet: Boolean,
        rules: List<MerchantRuleEntity>
    ): ResolvedCategory {
        if (direction == TransactionDirection.CREDIT) {
            return ResolvedCategory(Category.INCOME, null)
        }
        if (isCategoryManuallySet) {
            return ResolvedCategory(
                category = currentCategory,
                customCategoryName = Category.normalizeCustomName(currentCategory, currentCustomCategoryName)
            )
        }

        val orderedRules = rules.sortedWith(
            compareBy<MerchantRuleEntity> { it.createdAtEpochMs }.thenBy { it.id }
        )
        val matchedRule = orderedRules.firstOrNull { matches(it, merchantName, vpa) }
        return if (matchedRule != null) {
            ResolvedCategory(
                category = matchedRule.targetCategory,
                customCategoryName = Category.normalizeCustomName(
                    matchedRule.targetCategory,
                    matchedRule.customCategoryName
                )
            )
        } else {
            ResolvedCategory(Category.UNCATEGORIZED, null)
        }
    }

    fun resolveCategoryWithCustom(
        transaction: TransactionEntity,
        rules: List<MerchantRuleEntity>
    ): ResolvedCategory = resolveCategoryWithCustom(
        merchantName = transaction.merchantName,
        vpa = transaction.vpa,
        direction = transaction.direction,
        currentCategory = transaction.category,
        currentCustomCategoryName = transaction.customCategoryName,
        isCategoryManuallySet = transaction.isCategoryManuallySet,
        rules = rules
    )

    fun resolveCategory(
        merchantName: String,
        vpa: String?,
        direction: TransactionDirection,
        currentCategory: Category,
        isCategoryManuallySet: Boolean,
        rules: List<MerchantRuleEntity>
    ): Category = resolveCategoryWithCustom(
        merchantName = merchantName,
        vpa = vpa,
        direction = direction,
        currentCategory = currentCategory,
        currentCustomCategoryName = null,
        isCategoryManuallySet = isCategoryManuallySet,
        rules = rules
    ).category

    fun resolveCategory(
        transaction: TransactionEntity,
        rules: List<MerchantRuleEntity>
    ): Category = resolveCategoryWithCustom(transaction, rules).category

    fun findRetroactiveCategoryUpdates(
        transactions: List<TransactionEntity>,
        rules: List<MerchantRuleEntity>,
        originatingTransactionId: Long? = null,
        originatingCategory: Category? = null,
        originatingCustomCategoryName: String? = null
    ): List<CategoryUpdate> {
        val updates = mutableListOf<CategoryUpdate>()
        for (tx in transactions) {
            if (
                originatingTransactionId != null &&
                tx.id == originatingTransactionId &&
                originatingCategory != null &&
                tx.direction == TransactionDirection.DEBIT
            ) {
                val normalizedCustom = Category.normalizeCustomName(
                    originatingCategory,
                    originatingCustomCategoryName
                )
                if (tx.category != originatingCategory || tx.customCategoryName != normalizedCustom) {
                    updates.add(CategoryUpdate(tx.id, originatingCategory, normalizedCustom))
                }
                continue
            }

            if (tx.direction == TransactionDirection.CREDIT || tx.isCategoryManuallySet) {
                continue
            }

            val resolved = resolveCategoryWithCustom(tx, rules)
            if (resolved.category != tx.category || resolved.customCategoryName != tx.customCategoryName) {
                updates.add(CategoryUpdate(tx.id, resolved.category, resolved.customCategoryName))
            }
        }
        return updates
    }

    fun findRetroactiveUpdates(
        transactions: List<TransactionEntity>,
        rules: List<MerchantRuleEntity>,
        originatingTransactionId: Long? = null,
        originatingCategory: Category? = null
    ): List<Pair<Long, Category>> = findRetroactiveCategoryUpdates(
        transactions = transactions,
        rules = rules,
        originatingTransactionId = originatingTransactionId,
        originatingCategory = originatingCategory
    ).map { it.transactionId to it.category }
}
