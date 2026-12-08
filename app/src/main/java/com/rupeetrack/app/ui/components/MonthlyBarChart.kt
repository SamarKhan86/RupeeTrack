package com.rupeetrack.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import com.rupeetrack.app.ui.theme.tabularNums
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

data class MonthlyBarItem(
    val month: YearMonth,
    val totalSpentPaise: Long,
    val isSelected: Boolean
)

@Composable
fun MonthlyBarChart(
    bars: List<MonthlyBarItem>,
    onSelectMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    val maxSpent = bars.maxOfOrNull { it.totalSpentPaise }?.coerceAtLeast(1L) ?: 1L
    val maxBarHeight = 124.dp

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        bars.forEach { bar ->
            val ratio = (bar.totalSpentPaise.toFloat() / maxSpent.toFloat()).coerceIn(0f, 1f)
            val barHeight = if (bar.totalSpentPaise == 0L) 6.dp else (maxBarHeight * ratio).coerceAtLeast(10.dp)

            val barColor = when {
                bar.isSelected -> colors.primary
                colors.isDark -> colors.primaryContainer
                else -> colors.negative.copy(alpha = 0.72f)
            }
            val labelColor = if (bar.isSelected) colors.onSurfaceCard else colors.onSurfaceMuted
            val monthShort = bar.month.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(shapes.sm))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Inspect $monthShort ${bar.month.year}",
                        onClick = { onSelectMonth(bar.month) }
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatCompactRupees(bar.totalSpentPaise),
                    style = typography.labelSmall.tabularNums().copy(
                        fontWeight = if (bar.isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(maxBarHeight),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                        color = barColor,
                        border = if (bar.isSelected) {
                            BorderStroke(shapes.borderWidth, colors.border)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height(barHeight)
                    ) {}
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(shapes.sm))
                        .background(if (bar.isSelected) colors.primaryContainer else colors.surfaceCard)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = monthShort,
                        style = typography.labelSmall.copy(
                            fontWeight = if (bar.isSelected) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (bar.isSelected) colors.onPrimaryContainer else colors.onSurfaceMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun formatCompactRupees(amountPaise: Long): String {
    val rupees = amountPaise / 100L
    return when {
        rupees >= 100_000L -> String.format(Locale.ENGLISH, "₹%.1fL", rupees / 100_000.0)
        rupees >= 1_000L -> String.format(Locale.ENGLISH, "₹%.1fk", rupees / 1_000.0)
        else -> "₹$rupees"
    }
}
