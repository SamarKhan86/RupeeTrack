package com.rupeetrack.app.ui.screens.home

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rupeetrack.app.data.local.TransactionEntity
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.components.CategorySpendSlice
import com.rupeetrack.app.ui.components.SpendDonutChart
import com.rupeetrack.app.ui.components.categoryColors
import com.rupeetrack.app.ui.components.formatDateTimeIst
import com.rupeetrack.app.ui.components.formatTimeIst
import com.rupeetrack.app.ui.components.merchantInitials
import com.rupeetrack.app.ui.components.paymentMethodLabel
import com.rupeetrack.app.ui.theme.CurrencyFormatter
import com.rupeetrack.app.ui.theme.RupeeTrackMotion
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import com.rupeetrack.app.ui.theme.tabularNums
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onSeeAllTransactions: () -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.refreshMessage) {
        val message = uiState.refreshMessage
        if (message != null) {
            onShowMessage(message)
            viewModel.clearRefreshMessage()
        }
    }

    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CurrentMonthHeroCard(uiState = uiState)

        BentoStatRow(
            uiState = uiState,
            onEditBudgetClick = viewModel::openBudgetSheet
        )

        RecentTransactionsCard(
            transactions = uiState.recentTransactions,
            onSeeAllClick = onSeeAllTransactions,
            onTransactionClick = onTransactionClick
        )

        CurrentBalanceCard(
            uiState = uiState,
            onRefreshClick = viewModel::refreshBalance
        )

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (uiState.isBudgetSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissBudgetSheet,
            sheetState = sheetState,
            containerColor = colors.surfaceCard,
            contentColor = colors.onSurfaceCard,
            shape = RoundedCornerShape(topStart = shapes.cardLarge, topEnd = shapes.cardLarge)
        ) {
            EditBudgetCapSheetContent(
                inputRupees = uiState.budgetInputRupees,
                errorMessage = uiState.budgetInputError,
                onInputChanged = viewModel::onBudgetInputChanged,
                onPresetClick = viewModel::selectBudgetPreset,
                onSave = viewModel::saveBudgetCap,
                onCancel = viewModel::dismissBudgetSheet
            )
        }
    }
}

@Composable
private fun CurrentMonthHeroCard(uiState: HomeUiState) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Surface(
        shape = RoundedCornerShape(shapes.cardLarge),
        color = colors.surfaceCard,
        border = BorderStroke(shapes.cardBorderWidth, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = uiState.currentMonthTitle,
                        style = typography.headlineMedium,
                        color = colors.onSurfaceCard
                    )
                    val remainingText = if (uiState.isOverBudget) {
                        "${CurrencyFormatter.formatInr(abs(uiState.remainingBudgetPaise))} over"
                    } else {
                        "${CurrencyFormatter.formatInr(uiState.remainingBudgetPaise)} left"
                    }
                    val remainingColor = if (uiState.isOverBudget) colors.negative else colors.positive
                    Text(
                        text = remainingText,
                        style = typography.titleMedium.tabularNums(),
                        color = remainingColor
                    )
                }

                uiState.previousMonthDeltaPercent?.let { delta ->
                    val isDecrease = delta <= 0
                    val arrow = if (isDecrease) "▼" else "▲"
                    val pillBg = if (isDecrease) colors.positiveContainer else colors.negativeContainer
                    val pillFg = if (isDecrease) colors.onPositiveContainer else colors.onNegativeContainer
                    Surface(
                        shape = CircleShape,
                        color = pillBg
                    ) {
                        Text(
                            text = "$arrow ${abs(delta)}% vs ${uiState.previousMonthShortName}",
                            style = typography.labelSmall.tabularNums(),
                            color = pillFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpendDonutChart(
                    totalSpentPaise = uiState.currentMonthSpentPaise,
                    slices = uiState.allCategorySlices,
                    size = 136.dp,
                    strokeWidth = 18.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.topCategories.isEmpty()) {
                        Text(
                            text = "No spends recorded this month yet.",
                            style = typography.bodySmall,
                            color = colors.onSurfaceMuted
                        )
                    } else {
                        uiState.topCategories.forEach { slice ->
                            TopCategoryRow(slice = slice)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopCategoryRow(slice: CategorySpendSlice) {
    val colors = RupeeTrackTheme.colors
    val typography = RupeeTrackTheme.typography
    val catColors = categoryColors(slice.category)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(catColors.accent)
            )
            Text(
                text = slice.label,
                style = typography.bodySmall,
                color = colors.onSurfaceCard,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = CurrencyFormatter.formatInr(slice.amountPaise),
            style = typography.labelMedium.tabularNums(),
            color = colors.onSurfaceCard,
            maxLines = 1
        )
    }
}

@Composable
private fun BentoStatRow(
    uiState: HomeUiState,
    onEditBudgetClick: () -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Budget Cap (Tappable)
        Surface(
            shape = RoundedCornerShape(shapes.card),
            color = colors.primaryContainer,
            border = BorderStroke(shapes.borderWidth, colors.border),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(shapes.card))
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Edit budget cap",
                    onClick = onEditBudgetClick
                )
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Savings,
                        contentDescription = null,
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit",
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "Budget Cap",
                    style = typography.labelSmall,
                    color = colors.onPrimaryContainer,
                    maxLines = 1
                )
                Text(
                    text = CurrencyFormatter.formatInr(uiState.budgetCapPaise),
                    style = typography.titleMedium.tabularNums(),
                    color = colors.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Daily Avg
        Surface(
            shape = RoundedCornerShape(shapes.card),
            color = colors.infoContainer,
            border = BorderStroke(shapes.borderWidth, colors.border),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Today,
                    contentDescription = null,
                    tint = colors.onInfoContainer,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Daily Avg",
                    style = typography.labelSmall,
                    color = colors.onInfoContainer,
                    maxLines = 1
                )
                Text(
                    text = CurrencyFormatter.formatInr(uiState.dailyAveragePaise),
                    style = typography.titleMedium.tabularNums(),
                    color = colors.onInfoContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Alerts
        Surface(
            shape = RoundedCornerShape(shapes.card),
            color = colors.warningContainer,
            border = BorderStroke(shapes.borderWidth, colors.border),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    tint = colors.onWarningContainer,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Alerts",
                    style = typography.labelSmall,
                    color = colors.onWarningContainer,
                    maxLines = 1
                )
                Text(
                    text = uiState.monthlyAlertCount.toString(),
                    style = typography.titleMedium.tabularNums(),
                    color = colors.onWarningContainer,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RecentTransactionsCard(
    transactions: List<TransactionEntity>,
    onSeeAllClick: () -> Unit,
    onTransactionClick: (TransactionEntity) -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Surface(
        shape = RoundedCornerShape(shapes.cardLarge),
        color = colors.surfaceCard,
        border = BorderStroke(shapes.cardBorderWidth, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Transactions",
                    style = typography.titleLarge,
                    color = colors.onSurfaceCard
                )
                TextButton(
                    onClick = onSeeAllClick,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "See All",
                        style = typography.labelMedium,
                        color = colors.primary
                    )
                }
            }

            if (transactions.isEmpty()) {
                Text(
                    text = "No transactions synced yet. Tap Refresh or sync alerts.",
                    style = typography.bodySmall,
                    color = colors.onSurfaceMuted
                )
            } else {
                transactions.forEachIndexed { index, tx ->
                    if (index > 0) {
                        HorizontalDivider(
                            thickness = shapes.borderWidth,
                            color = colors.border.copy(alpha = 0.45f)
                        )
                    }
                    RecentTransactionRow(
                        transaction = tx,
                        onClick = { onTransactionClick(tx) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentTransactionRow(
    transaction: TransactionEntity,
    onClick: () -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val typography = RupeeTrackTheme.typography
    val catColors = categoryColors(transaction.category)
    val isCredit = transaction.direction == TransactionDirection.CREDIT

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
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
                modifier = Modifier.size(38.dp)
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
                    text = "${transaction.category.displayLabel(transaction.customCategoryName)} • ${paymentMethodLabel(transaction.paymentMethod, transaction.direction)} • ${formatTimeIst(transaction.timestampEpochMs)}",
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
}

@Composable
private fun CurrentBalanceCard(
    uiState: HomeUiState,
    onRefreshClick: () -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Surface(
        shape = RoundedCornerShape(shapes.cardLarge),
        color = colors.surfaceCard,
        border = BorderStroke(shapes.cardBorderWidth, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountBalance,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Current Balance",
                        style = typography.titleMedium,
                        color = colors.onSurfaceCard
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = colors.surfaceElevated,
                    border = BorderStroke(shapes.borderWidth, colors.border)
                ) {
                    Text(
                        text = "HDFC •• ${uiState.accountLast4}",
                        style = typography.labelSmall.tabularNums(),
                        color = colors.onSurfaceElevated,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val balanceText = uiState.currentBalancePaise?.let {
                        CurrencyFormatter.formatInr(it, showPaise = true)
                    } ?: "—"
                    Text(
                        text = balanceText,
                        style = typography.displayLargeMobile.tabularNums(),
                        color = colors.onSurfaceCard
                    )
                    val updatedText = uiState.balanceLastUpdatedEpochMs?.let {
                        "Last updated: ${formatDateTimeIst(it)}"
                    } ?: "Waiting for balance snapshot"
                    Text(
                        text = updatedText,
                        style = typography.bodySmall,
                        color = colors.onSurfaceMuted
                    )
                }

                OutlinedButton(
                    onClick = onRefreshClick,
                    enabled = !uiState.isRefreshingBalance,
                    shape = CircleShape,
                    border = BorderStroke(shapes.borderWidth, colors.border),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    AnimatedContent(
                        targetState = uiState.isRefreshingBalance,
                        transitionSpec = { RupeeTrackMotion.iconSwapTransform() },
                        contentAlignment = Alignment.Center,
                        label = "refresh_balance_indicator",
                        modifier = Modifier.size(16.dp)
                    ) { refreshing ->
                        if (refreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = colors.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Refresh",
                        style = typography.labelMedium,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditBudgetCapSheetContent(
    inputRupees: String,
    errorMessage: String?,
    onInputChanged: (String) -> Unit,
    onPresetClick: (Long) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography
    val presets = listOf(15_000L, 25_000L, 40_000L, 50_000L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Edit Monthly Budget Cap",
            style = typography.headlineMedium,
            color = colors.onSurfaceCard
        )
        Text(
            text = "Set your monthly spending target in ₹. Remaining budget and overspend alerts update immediately.",
            style = typography.bodySmall,
            color = colors.onSurfaceMuted
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                val isSelected = inputRupees == preset.toString()
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) colors.primary else colors.surfaceElevated,
                    border = BorderStroke(shapes.borderWidth, colors.border),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onPresetClick(preset) }
                ) {
                    Text(
                        text = CurrencyFormatter.formatInr(preset * 100L),
                        style = typography.labelMedium.tabularNums(),
                        color = if (isSelected) colors.onPrimary else colors.onSurfaceElevated,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        OutlinedTextField(
            value = inputRupees,
            onValueChange = onInputChanged,
            label = { Text("Monthly Budget (₹)") },
            prefix = { Text("₹ ", fontWeight = FontWeight.SemiBold) },
            singleLine = true,
            isError = errorMessage != null,
            supportingText = errorMessage?.let { msg -> { Text(msg, color = colors.negative) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(shapes.input),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.border,
                focusedTextColor = colors.onSurfaceCard,
                unfocusedTextColor = colors.onSurfaceCard
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape,
                border = BorderStroke(shapes.borderWidth, colors.border),
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel", color = colors.onSurfaceCard)
            }
            Button(
                onClick = onSave,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("Save Budget")
            }
        }
    }
}
