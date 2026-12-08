package com.rupeetrack.app.ui.screens.activity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.filter.ActivityQuickFilter
import com.rupeetrack.app.domain.filter.TransactionFilter
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.components.categoryColors
import com.rupeetrack.app.ui.components.formatTimeIst
import com.rupeetrack.app.ui.components.merchantInitials
import com.rupeetrack.app.ui.components.paymentMethodLabel
import com.rupeetrack.app.ui.theme.CurrencyFormatter
import com.rupeetrack.app.ui.theme.RupeeTrackMotion
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import com.rupeetrack.app.ui.theme.tabularNums
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ActivityScreen(
    viewModel: ActivityViewModel,
    onTransactionClick: (TransactionEntity) -> Unit,
    onQuickTagRuleClick: (TransactionEntity) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = uiState.criteria.query,
                onValueChange = viewModel::onQueryChanged,
                placeholder = {
                    Text(
                        text = "Search merchant, UPI ref, amount, note, or #tag...",
                        style = typography.bodySmall,
                        color = colors.onSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = colors.onSurfaceMuted
                    )
                },
                trailingIcon = {
                    if (uiState.criteria.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChanged("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = "Clear search",
                                tint = colors.onSurfaceMuted
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(shapes.input),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceCard,
                    unfocusedContainerColor = colors.surfaceCard,
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.onSurfaceCard,
                    unfocusedTextColor = colors.onSurfaceCard
                ),
                modifier = Modifier.fillMaxWidth()
            )

            FilterChipsRow(
                uiState = uiState,
                onSelectMonth = viewModel::selectMonth,
                onSelectQuickFilter = viewModel::selectQuickFilter,
                onSelectCategory = viewModel::selectCategory
            )

            AnimatedVisibility(
                visible = uiState.showSummaryBanner,
                enter = RupeeTrackMotion.expandFadeIn(expandMs = 180, fadeMs = 150),
                exit = RupeeTrackMotion.shrinkFadeOut(shrinkMs = 140, fadeMs = 110),
                label = "filtered_spend_summary_banner"
            ) {
                FilteredSpendSummaryBanner(
                    filteredSpendPaise = uiState.filteredSpendPaise,
                    matchCount = uiState.matchCount,
                    onClearClick = viewModel::clearAllFilters
                )
            }
        }

        if (uiState.groups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(shapes.cardLarge),
                    color = colors.surfaceCard,
                    border = BorderStroke(shapes.cardBorderWidth, colors.border)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No matching transactions",
                            style = typography.titleLarge,
                            color = colors.onSurfaceCard
                        )
                        Text(
                            text = "Try clearing filters or searching another merchant, UPI ref, or #tag.",
                            style = typography.bodySmall,
                            color = colors.onSurfaceMuted
                        )
                        if (uiState.showSummaryBanner) {
                            TextButton(onClick = viewModel::clearAllFilters) {
                                Text("Clear Filters", color = colors.primary)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.groups.forEach { group ->
                    item(key = "header_${group.date}") {
                        DateGroupHeader(
                            header = group.header,
                            dailySpendPaise = group.dailySpendPaise
                        )
                    }
                    items(
                        items = group.transactions,
                        key = { it.id }
                    ) { tx ->
                        ActivityTransactionRow(
                            transaction = tx,
                            onClick = { onTransactionClick(tx) },
                            onQuickTagRuleClick = { onQuickTagRuleClick(tx) },
                            onTagClick = viewModel::onTagClicked
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun FilterChipsRow(
    uiState: ActivityUiState,
    onSelectMonth: (YearMonth?) -> Unit,
    onSelectQuickFilter: (ActivityQuickFilter) -> Unit,
    onSelectCategory: (Category) -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography
    var monthMenuExpanded by remember { mutableStateOf(false) }

    val spendCategories = remember {
        listOf(
            Category.FOOD,
            Category.GROCERIES,
            Category.TRANSIT,
            Category.SHOPPING,
            Category.BILLS,
            Category.SUBSCRIPTIONS,
            Category.ENTERTAINMENT,
            Category.GAMES,
            Category.HEALTH,
            Category.FUEL,
            Category.EDUCATION,
            Category.TRANSFERS,
            Category.OTHERS
        )
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "month_pill") {
            Box {
                val monthSelected = uiState.criteria.month != null
                val monthLabel = uiState.criteria.month?.let {
                    "${it.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${it.year}"
                } ?: "All Months"

                Surface(
                    shape = CircleShape,
                    color = if (monthSelected) colors.primary else colors.surfaceCard,
                    border = BorderStroke(shapes.borderWidth, colors.border),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { monthMenuExpanded = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = if (monthSelected) colors.onPrimary else colors.onSurfaceCard,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = monthLabel,
                            style = typography.labelSmall,
                            color = if (monthSelected) colors.onPrimary else colors.onSurfaceCard
                        )
                    }
                }

                DropdownMenu(
                    expanded = monthMenuExpanded,
                    onDismissRequest = { monthMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("All Months") },
                        onClick = {
                            monthMenuExpanded = false
                            onSelectMonth(null)
                        }
                    )
                    uiState.availableMonths.forEach { month ->
                        val label = "${month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${month.year}"
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                monthMenuExpanded = false
                                onSelectMonth(month)
                            }
                        )
                    }
                }
            }
        }

        item(key = "quick_all") {
            val selected = uiState.criteria.quickFilter == ActivityQuickFilter.ALL && uiState.criteria.category == null
            FilterChipPill(
                label = "All",
                isSelected = selected,
                onClick = { onSelectQuickFilter(ActivityQuickFilter.ALL) }
            )
        }

        item(key = "quick_uncat") {
            val selected = uiState.criteria.quickFilter == ActivityQuickFilter.UNCATEGORIZED
            FilterChipPill(
                label = "Uncategorized (${uiState.uncategorizedCount})",
                isSelected = selected,
                onClick = { onSelectQuickFilter(ActivityQuickFilter.UNCATEGORIZED) }
            )
        }

        item(key = "quick_upi") {
            FilterChipPill(
                label = "UPI",
                isSelected = uiState.criteria.quickFilter == ActivityQuickFilter.UPI,
                onClick = { onSelectQuickFilter(ActivityQuickFilter.UPI) }
            )
        }

        item(key = "quick_card") {
            FilterChipPill(
                label = "Card",
                isSelected = uiState.criteria.quickFilter == ActivityQuickFilter.CARD,
                onClick = { onSelectQuickFilter(ActivityQuickFilter.CARD) }
            )
        }

        item(key = "quick_credits") {
            FilterChipPill(
                label = "Credits",
                isSelected = uiState.criteria.quickFilter == ActivityQuickFilter.CREDITS,
                onClick = { onSelectQuickFilter(ActivityQuickFilter.CREDITS) }
            )
        }

        items(
            items = spendCategories,
            key = { "cat_${it.name}" }
        ) { category ->
            FilterChipPill(
                label = category.displayName,
                isSelected = uiState.criteria.category == category,
                onClick = { onSelectCategory(category) }
            )
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Surface(
        shape = CircleShape,
        color = if (isSelected) colors.primary else colors.surfaceCard,
        border = BorderStroke(shapes.borderWidth, colors.border),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = typography.labelSmall,
            color = if (isSelected) colors.onPrimary else colors.onSurfaceCard,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun FilteredSpendSummaryBanner(
    filteredSpendPaise: Long,
    matchCount: Int,
    onClearClick: () -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Surface(
        shape = RoundedCornerShape(shapes.md),
        color = colors.primaryContainer,
        border = BorderStroke(shapes.borderWidth, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Filtered Total Spend: ${CurrencyFormatter.formatInr(filteredSpendPaise)}",
                    style = typography.titleMedium.tabularNums(),
                    color = colors.onPrimaryContainer
                )
                val txWord = if (matchCount == 1) "transaction" else "transactions"
                Text(
                    text = "$matchCount $txWord",
                    style = typography.labelSmall.tabularNums(),
                    color = colors.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }

            TextButton(
                onClick = onClearClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Clear",
                    style = typography.labelMedium,
                    color = colors.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun DateGroupHeader(
    header: String,
    dailySpendPaise: Long
) {
    val colors = RupeeTrackTheme.colors
    val typography = RupeeTrackTheme.typography

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = header,
            style = typography.labelMedium,
            color = colors.onSurfaceMuted
        )
        if (dailySpendPaise > 0L) {
            Text(
                text = CurrencyFormatter.formatInr(dailySpendPaise, signed = true, isCredit = false),
                style = typography.labelMedium.tabularNums(),
                color = colors.onSurfaceMuted
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityTransactionRow(
    transaction: TransactionEntity,
    onClick: () -> Unit,
    onQuickTagRuleClick: () -> Unit,
    onTagClick: (String) -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography
    val catColors = categoryColors(transaction.category)
    val isCredit = transaction.direction == TransactionDirection.CREDIT
    val tags = remember(transaction.tagsCsv) { TransactionFilter.parseTags(transaction.tagsCsv) }

    Surface(
        shape = RoundedCornerShape(shapes.card),
        color = colors.surfaceCard,
        border = BorderStroke(shapes.borderWidth, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(shapes.card))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = catColors.container,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = merchantInitials(transaction.merchantName),
                                style = typography.labelMedium,
                                color = catColors.onContainer
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = transaction.merchantName,
                            style = typography.titleMedium,
                            color = if (transaction.isExcludedFromSpend) colors.onSurfaceMuted else colors.onSurfaceCard,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${paymentMethodLabel(transaction.paymentMethod, transaction.direction)} • ${formatTimeIst(transaction.timestampEpochMs)}",
                            style = typography.bodySmall,
                            color = colors.onSurfaceMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val amountText = CurrencyFormatter.formatInr(
                    amountPaise = transaction.effectiveAmountPaise,
                    signed = true,
                    isCredit = isCredit
                )
                val amountColor = when {
                    transaction.isExcludedFromSpend -> colors.onSurfaceMuted
                    isCredit -> colors.positive
                    else -> colors.onSurfaceCard
                }
                Text(
                    text = amountText,
                    style = typography.titleMedium.tabularNums().copy(
                        textDecoration = if (transaction.isExcludedFromSpend) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = amountColor,
                    maxLines = 1
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (transaction.category == Category.UNCATEGORIZED && !isCredit) {
                    Surface(
                        shape = CircleShape,
                        color = colors.warningContainer,
                        border = BorderStroke(shapes.borderWidth, colors.warning),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onQuickTagRuleClick)
                    ) {
                        Text(
                            text = "+ Tag Rule",
                            style = typography.labelSmall,
                            color = colors.onWarningContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = catColors.container
                    ) {
                        Text(
                            text = transaction.category.displayLabel(transaction.customCategoryName),
                            style = typography.labelSmall,
                            color = catColors.onContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (transaction.isExcludedFromSpend) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceElevated
                    ) {
                        Text(
                            text = "Excluded",
                            style = typography.labelSmall,
                            color = colors.onSurfaceMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                tags.forEach { tag ->
                    Surface(
                        shape = CircleShape,
                        color = colors.infoContainer,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onTagClick(tag) }
                    ) {
                        Text(
                            text = "#$tag",
                            style = typography.labelSmall,
                            color = colors.onInfoContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
