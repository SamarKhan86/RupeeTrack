package com.rupeetrack.app.domain.rules

import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.TransactionDirection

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

    fun resolveCategory(
        merchantName: String,
        vpa: String?,
        direction: TransactionDirection,
        currentCategory: Category,
        isCategoryManuallySet: Boolean,
        rules: List<MerchantRuleEntity>
    ): Category {
        if (direction == TransactionDirection.CREDIT) return Category.INCOME
        if (isCategoryManuallySet) return currentCategory

        val orderedRules = rules.sortedWith(
            compareBy<MerchantRuleEntity> { it.createdAtEpochMs }.thenBy { it.id }
        )
        return orderedRules
            .firstOrNull { matches(it, merchantName, vpa) }
            ?.targetCategory
            ?: Category.UNCATEGORIZED
    }

    fun resolveCategory(
        transaction: TransactionEntity,
        rules: List<MerchantRuleEntity>
    ): Category = resolveCategory(
        merchantName = transaction.merchantName,
        vpa = transaction.vpa,
        direction = transaction.direction,
        currentCategory = transaction.category,
        isCategoryManuallySet = transaction.isCategoryManuallySet,
        rules = rules
    )

    fun findRetroactiveUpdates(
        transactions: List<TransactionEntity>,
        rules: List<MerchantRuleEntity>,
        originatingTransactionId: Long? = null,
        originatingCategory: Category? = null
    ): List<Pair<Long, Category>> {
        val updates = mutableListOf<Pair<Long, Category>>()
        for (tx in transactions) {
            if (
                originatingTransactionId != null &&
                tx.id == originatingTransactionId &&
                originatingCategory != null &&
                tx.direction == TransactionDirection.DEBIT
            ) {
                if (tx.category != originatingCategory) {
                    updates.add(tx.id to originatingCategory)
                }
                continue
            }

            if (tx.direction == TransactionDirection.CREDIT || tx.isCategoryManuallySet) {
                continue
            }

            val resolved = resolveCategory(tx, rules)
            if (resolved != tx.category) {
                updates.add(tx.id to resolved)
            }
        }
        return updates
    }
}
