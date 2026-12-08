package com.rupeetrack.app.ui.screens.trends

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rupeetrack.app.ui.components.CategorySpendSlice
import com.rupeetrack.app.ui.components.MonthlyBarChart
import com.rupeetrack.app.ui.components.SpendDonutChart
import com.rupeetrack.app.ui.components.categoryColors
import com.rupeetrack.app.ui.theme.CurrencyFormatter
import com.rupeetrack.app.ui.theme.RupeeTrackMotion
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import com.rupeetrack.app.ui.theme.tabularNums
import java.time.YearMonth
import kotlin.math.abs

@Composable
fun TrendsScreen(
    viewModel: TrendsViewModel,
    onViewMonthTransactions: (YearMonth) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = RupeeTrackTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        MonthlySpendsCard(
            uiState = uiState,
            onSelectMonth = viewModel::selectMonth
        )

        SelectedMonthBreakdownCard(
            uiState = uiState,
            onViewTransactionsClick = { onViewMonthTransactions(uiState.selectedMonth) }
        )

        SelectedMonthBudgetCard(uiState = uiState)

        TrendsStatRow(uiState = uiState)

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun MonthlySpendsCard(
    uiState: TrendsUiState,
    onSelectMonth: (YearMonth) -> Unit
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Monthly Spends",
                        style = typography.headlineMedium,
                        color = colors.onSurfaceCard
                    )
                    Text(
                        text = "Tap a bar to inspect",
                        style = typography.bodySmall,
                        color = colors.onSurfaceMuted
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer
                ) {
                    Text(
                        text = uiState.selectedMonthTitle,
                        style = typography.labelSmall,
                        color = colors.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            MonthlyBarChart(
                bars = uiState.monthlyBars,
                onSelectMonth = onSelectMonth
            )
        }
    }
}

@Composable
private fun SelectedMonthBreakdownCard(
    uiState: TrendsUiState,
    onViewTransactionsClick: () -> Unit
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
            modifier = Modifier
                .animateContentSize(animationSpec = RupeeTrackMotion.CardResizeSpring)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${uiState.selectedMonthTitle} Breakdown",
                        style = typography.titleLarge,
                        color = colors.onSurfaceCard
                    )
                    Text(
                        text = "Total ${CurrencyFormatter.formatInr(uiState.selectedMonthTotalSpentPaise)}",
                        style = typography.bodyMedium.tabularNums(),
                        color = colors.onSurfaceMuted
                    )
                }

                uiState.priorMonthDeltaPercent?.let { delta ->
                    val isDecrease = delta <= 0
                    val arrow = if (isDecrease) "▼" else "▲"
                    val bg = if (isDecrease) colors.positiveContainer else colors.negativeContainer
                    val fg = if (isDecrease) colors.onPositiveContainer else colors.onNegativeContainer
                    Surface(shape = CircleShape, color = bg) {
                        Text(
                            text = "$arrow ${abs(delta)}% vs ${uiState.priorMonthShortName}",
                            style = typography.labelSmall.tabularNums(),
                            color = fg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
                    totalSpentPaise = uiState.selectedMonthTotalSpentPaise,
                    slices = uiState.categoryBreakdown,
                    size = 128.dp,
                    strokeWidth = 17.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.categoryBreakdown.isEmpty()) {
                        Text(
                            text = "No spends recorded in ${uiState.selectedMonthTitle}.",
                            style = typography.bodySmall,
                            color = colors.onSurfaceMuted
                        )
                    } else {
                        uiState.categoryBreakdown.take(5).forEach { slice ->
                            BreakdownCategoryRow(slice = slice)
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onViewTransactionsClick,
                shape = CircleShape,
                border = BorderStroke(shapes.borderWidth, colors.border),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "View ${uiState.selectedMonthTitle} Transactions",
                    style = typography.labelMedium,
                    color = colors.primary
                )
                Spacer(modifier = Modifier.size(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun BreakdownCategoryRow(slice: CategorySpendSlice) {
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
            text = "${CurrencyFormatter.formatInr(slice.amountPaise)} (${CurrencyFormatter.formatPercent(slice.sharePercent)})",
            style = typography.labelSmall.tabularNums(),
            color = colors.onSurfaceMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun SelectedMonthBudgetCard(uiState: TrendsUiState) {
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
                    text = "${uiState.selectedMonthTitle} Budget",
                    style = typography.titleMedium,
                    color = colors.onSurfaceCard
                )
                val remainingText = if (uiState.isOverBudget) {
                    "${CurrencyFormatter.formatInr(abs(uiState.remainingBudgetPaise))} over"
                } else {
                    "${CurrencyFormatter.formatInr(uiState.remainingBudgetPaise)} left"
                }
                Text(
                    text = remainingText,
                    style = typography.labelMedium.tabularNums(),
                    color = if (uiState.isOverBudget) colors.negative else colors.positive
                )
            }

            val animatedProgress by animateFloatAsState(
                targetValue = uiState.budgetProgress,
                animationSpec = RupeeTrackMotion.ProgressSpring,
                label = "budget_progress"
            )
            val animatedProgressColor by animateColorAsState(
                targetValue = if (uiState.isOverBudget) colors.negative else colors.positive,
                animationSpec = RupeeTrackMotion.colorTween(180),
                label = "budget_progress_color"
            )

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = animatedProgressColor,
                trackColor = colors.surfaceElevated,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
            )

            Text(
                text = "${CurrencyFormatter.formatInr(uiState.selectedMonthTotalSpentPaise)} / ${CurrencyFormatter.formatInr(uiState.budgetCapPaise)}",
                style = typography.bodySmall.tabularNums(),
                color = colors.onSurfaceMuted
            )
        }
    }
}

@Composable
private fun TrendsStatRow(uiState: TrendsUiState) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                    color = colors.onInfoContainer
                )
                Text(
                    text = CurrencyFormatter.formatInr(uiState.dailyAveragePaise),
                    style = typography.titleMedium.tabularNums(),
                    color = colors.onInfoContainer,
                    maxLines = 1
                )
            }
        }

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
                    imageVector = Icons.Outlined.AccountBalanceWallet,
                    contentDescription = null,
                    tint = colors.onWarningContainer,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Top Spend",
                    style = typography.labelSmall,
                    color = colors.onWarningContainer
                )
                Text(
                    text = uiState.topSpendSlice?.label ?: "—",
                    style = typography.titleMedium,
                    color = colors.onWarningContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(shapes.card),
            color = colors.positiveContainer,
            border = BorderStroke(shapes.borderWidth, colors.border),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.QrCode2,
                    contentDescription = null,
                    tint = colors.onPositiveContainer,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "UPI Share",
                    style = typography.labelSmall,
                    color = colors.onPositiveContainer
                )
                Text(
                    text = CurrencyFormatter.formatPercent(uiState.upiSharePercent),
                    style = typography.titleMedium.tabularNums(),
                    color = colors.onPositiveContainer,
                    maxLines = 1
                )
            }
        }
    }
}
