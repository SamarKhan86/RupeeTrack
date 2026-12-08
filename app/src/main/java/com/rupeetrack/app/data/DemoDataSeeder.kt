package com.rupeetrack.app.data

import com.rupeetrack.app.data.local.BalanceSnapshotDao
import com.rupeetrack.app.data.local.BalanceSnapshotEntity
import com.rupeetrack.app.data.local.MerchantRuleDao
import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.data.local.SyncStateDao
import com.rupeetrack.app.data.local.SyncStateEntity
import com.rupeetrack.app.data.local.TransactionDao
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.data.prefs.UserPreferencesStore
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.PaymentMethod
import com.rupeetrack.app.domain.model.SnapshotSource
import com.rupeetrack.app.domain.model.TransactionDirection
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * Seeds a realistic 6-month local Indian HDFC dataset for exploring all 5 screens
 * without live IMAP credentials, and supports clean reset when switching to real IMAP.
 */
class DemoDataSeeder(
    private val transactionDao: TransactionDao,
    private val merchantRuleDao: MerchantRuleDao,
    private val balanceSnapshotDao: BalanceSnapshotDao,
    private val syncStateDao: SyncStateDao,
    private val userPreferencesStore: UserPreferencesStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun seedIfEmpty(): Boolean {
        if (transactionDao.getAll().isNotEmpty() || balanceSnapshotDao.getLatest() != null) {
            return false
        }

        val now = clock()
        val currentMonth = YearMonth.from(Instant.ofEpochMilli(now).atZone(IST_ZONE))

        val rules = listOf(
            MerchantRuleEntity(
                keywordsCsv = "ZOMATO, SWIGGY, KIIT KAFE, TASTY RESTAURANT",
                targetCategory = Category.FOOD,
                isActive = true,
                createdAtEpochMs = now - 60_000L
            ),
            MerchantRuleEntity(
                keywordsCsv = "BLINKIT, ZEPTO, BIGBASKET",
                targetCategory = Category.GROCERIES,
                isActive = true,
                createdAtEpochMs = now - 50_000L
            ),
            MerchantRuleEntity(
                keywordsCsv = "UBER, RAPIDO, OLA, IRCTC",
                targetCategory = Category.TRANSIT,
                isActive = true,
                createdAtEpochMs = now - 40_000L
            ),
            MerchantRuleEntity(
                keywordsCsv = "AMAZON, FLIPKART, MYNTRA",
                targetCategory = Category.SHOPPING,
                isActive = true,
                createdAtEpochMs = now - 30_000L
            ),
            MerchantRuleEntity(
                keywordsCsv = "JIO, AIRTEL, SPOTIFY, GOOGLE PLAY",
                targetCategory = Category.SUBSCRIPTIONS,
                isActive = true,
                createdAtEpochMs = now - 20_000L
            )
        )
        rules.forEach { merchantRuleDao.upsert(it) }

        val demoTransactions = buildSixMonthTransactions(currentMonth, now)
        demoTransactions.forEach { transactionDao.insertIgnore(it) }

        val weeklyAnchorTime = monthDayEpochMs(currentMonth, dayOfMonth = 2, hour = 23, minute = 59)
            .coerceAtMost(now - 3_600_000L)

        balanceSnapshotDao.insertIgnore(
            BalanceSnapshotEntity(
                emailMessageId = "<demo-deposit-anchor@hdfcbank.bank.in>",
                accountLast4 = DEMO_ACCOUNT_LAST4,
                amountPaise = 3_420_000L,
                sourceType = SnapshotSource.DEPOSIT_ALERT,
                asOfTimestampEpochMs = monthDayEpochMs(currentMonth.minusMonths(1), 28, 18, 0),
                receivedTimestampEpochMs = monthDayEpochMs(currentMonth.minusMonths(1), 28, 18, 1)
            )
        )
        balanceSnapshotDao.insertIgnore(
            BalanceSnapshotEntity(
                emailMessageId = "<demo-weekly-anchor@hdfcbank.bank.in>",
                accountLast4 = DEMO_ACCOUNT_LAST4,
                amountPaise = 2_895_400L,
                sourceType = SnapshotSource.WEEKLY_BALANCE,
                asOfTimestampEpochMs = weeklyAnchorTime,
                receivedTimestampEpochMs = weeklyAnchorTime + 60_000L,
                reconciledDriftPaise = 0L
            )
        )

        val latestTxTime = demoTransactions.maxOf { it.timestampEpochMs }
        syncStateDao.upsert(
            SyncStateEntity(
                id = SyncStateEntity.SINGLETON_ID,
                uidValidity = 1L,
                lastSyncedUid = demoTransactions.size.toLong(),
                lastSyncTimestampEpochMs = now,
                lastParsedAlertTimestampEpochMs = latestTxTime
            )
        )

        userPreferencesStore.setDemoMode(true)
        return true
    }

    suspend fun clearDemoData(keepUserTransactions: Boolean = false) {
        if (!keepUserTransactions) {
            transactionDao.deleteAll()
            merchantRuleDao.deleteAll()
            balanceSnapshotDao.deleteAll()
            syncStateDao.deleteAll()
        }
        userPreferencesStore.setDemoMode(false)
    }

    private fun buildSixMonthTransactions(
        currentMonth: YearMonth,
        nowEpochMs: Long
    ): List<TransactionEntity> {
        val list = mutableListOf<TransactionEntity>()
        var seq = 1L

        fun addDebit(
            monthOffset: Long,
            day: Int,
            hour: Int,
            minute: Int,
            merchant: String,
            vpa: String?,
            amountPaise: Long,
            category: Category,
            paymentMethod: PaymentMethod = PaymentMethod.UPI,
            cardLast4: String? = null,
            note: String? = null,
            tagsCsv: String? = null,
            isExcluded: Boolean = false
        ) {
            val ym = currentMonth.minusMonths(monthOffset)
            val safeDay = day.coerceAtMost(ym.lengthOfMonth())
            val ts = monthDayEpochMs(ym, safeDay, hour, minute).coerceAtMost(nowEpochMs - seq * 60_000L)
            list.add(
                TransactionEntity(
                    emailMessageId = "<demo-tx-$seq@hdfcbank.bank.in>",
                    imapUid = seq,
                    referenceNo = "96776353${1000 + seq}",
                    direction = TransactionDirection.DEBIT,
                    paymentMethod = paymentMethod,
                    accountLast4 = DEMO_ACCOUNT_LAST4,
                    cardLast4 = cardLast4,
                    vpa = vpa,
                    merchantName = merchant,
                    originalAmountPaise = amountPaise,
                    effectiveAmountPaise = amountPaise,
                    category = category,
                    isExcludedFromSpend = isExcluded,
                    note = note,
                    tagsCsv = tagsCsv,
                    timestampEpochMs = ts
                )
            )
            seq++
        }

        fun addCredit(
            monthOffset: Long,
            day: Int,
            hour: Int,
            minute: Int,
            sender: String,
            amountPaise: Long
        ) {
            val ym = currentMonth.minusMonths(monthOffset)
            val safeDay = day.coerceAtMost(ym.lengthOfMonth())
            val ts = monthDayEpochMs(ym, safeDay, hour, minute).coerceAtMost(nowEpochMs - seq * 60_000L)
            list.add(
                TransactionEntity(
                    emailMessageId = "<demo-cr-$seq@hdfcbank.bank.in>",
                    imapUid = seq,
                    referenceNo = "CNRBH00179597$seq",
                    direction = TransactionDirection.CREDIT,
                    paymentMethod = PaymentMethod.BANK_TRANSFER,
                    accountLast4 = DEMO_ACCOUNT_LAST4,
                    cardLast4 = null,
                    vpa = null,
                    merchantName = sender,
                    originalAmountPaise = amountPaise,
                    effectiveAmountPaise = amountPaise,
                    category = Category.INCOME,
                    timestampEpochMs = ts
                )
            )
            seq++
        }

        // Current month (offset 0) — rich mix including recent rows, temp auth, #tags, and uncategorized
        addCredit(0, 1, 10, 15, "SAROJ KHAN", 1_500_000L)
        addDebit(0, 2, 13, 10, "KIIT KAFE 9 A", "******9621@ybl", 18_500L, Category.FOOD, note = "lunch #hostel", tagsCsv = "hostel")
        addDebit(0, 3, 20, 45, "ZOMATO", "zomato@hdfcbank", 42_000L, Category.FOOD, note = "late night #pizza #hostel", tagsCsv = "pizza,hostel")
        addDebit(0, 4, 9, 20, "BLINKIT", "blinkit@icici", 68_400L, Category.GROCERIES)
        addDebit(0, 5, 0, 32, "DISCORD* TEMPORARYAUTH", null, 9_213L, Category.UNCATEGORIZED, paymentMethod = PaymentMethod.DEBIT_CARD, cardLast4 = "4794")
        addDebit(0, 6, 17, 5, "AJAY KUMAR SETHI", "******7910@unitype", 14_000L, Category.UNCATEGORIZED)
        addDebit(0, 7, 19, 30, "UBER INDIA", "uber@axisbank", 26_500L, Category.TRANSIT)
        addDebit(0, 8, 11, 0, "SPOTIFY INDIA", "spotify@hdfcbank", 11_900L, Category.SUBSCRIPTIONS)

        // Prior 5 months (offsets 1..5) so Trends 6-month bar chart is populated
        val monthlyProfiles = listOf(
            1L to listOf(
                Triple("SWIGGY", Category.FOOD, 52_000L),
                Triple("ZEPTO", Category.GROCERIES, 49_500L),
                Triple("AMAZON PAY", Category.SHOPPING, 115_000L),
                Triple("RAPIDO", Category.TRANSIT, 18_000L)
            ),
            2L to listOf(
                Triple("ZOMATO", Category.FOOD, 44_000L),
                Triple("BIGBASKET", Category.GROCERIES, 62_000L),
                Triple("IRCTC", Category.TRANSIT, 89_000L),
                Triple("LOCAL BOOKSTORE", Category.UNCATEGORIZED, 31_000L)
            ),
            3L to listOf(
                Triple("M S TASTY RESTAURANT", Category.FOOD, 38_500L),
                Triple("FLIPKART", Category.SHOPPING, 145_000L),
                Triple("JIO PREPAID", Category.SUBSCRIPTIONS, 29_900L),
                Triple("UBER INDIA", Category.TRANSIT, 24_500L)
            ),
            4L to listOf(
                Triple("SWIGGY", Category.FOOD, 61_000L),
                Triple("BLINKIT", Category.GROCERIES, 41_000L),
                Triple("GOA BEACH SHACK", Category.ENTERTAINMENT, 95_000L),
                Triple("GOOGLE PLAY", Category.SUBSCRIPTIONS, 48_876L)
            ),
            5L to listOf(
                Triple("KIIT KAFE 9 A", Category.FOOD, 29_000L),
                Triple("ZEPTO", Category.GROCERIES, 53_000L),
                Triple("MYNTRA", Category.SHOPPING, 84_000L),
                Triple("APOLLO PHARMACY", Category.HEALTH, 22_000L)
            )
        )

        for ((offset, items) in monthlyProfiles) {
            addCredit(offset, 1, 10, 0, "SAROJ KHAN", 1_200_000L)
            items.forEachIndexed { idx, (merchant, category, amount) ->
                val isGoa = merchant.contains("GOA")
                addDebit(
                    monthOffset = offset,
                    day = 4 + idx * 5,
                    hour = 14 + idx,
                    minute = 15,
                    merchant = merchant,
                    vpa = "${merchant.lowercase().replace(" ", "")}@ybl",
                    amountPaise = amount,
                    category = category,
                    note = if (isGoa) "weekend trip #goa" else null,
                    tagsCsv = if (isGoa) "goa" else null
                )
            }
        }

        return list
    }

    private fun monthDayEpochMs(
        yearMonth: YearMonth,
        dayOfMonth: Int,
        hour: Int,
        minute: Int
    ): Long = yearMonth.atDay(dayOfMonth)
        .atTime(hour, minute, 0)
        .atZone(IST_ZONE)
        .toInstant()
        .toEpochMilli()

    companion object {
        private const val DEMO_ACCOUNT_LAST4 = "6885"
        private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    }
}
