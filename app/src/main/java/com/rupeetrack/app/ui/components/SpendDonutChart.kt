package com.rupeetrack.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.ui.theme.CurrencyFormatter
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import com.rupeetrack.app.ui.theme.tabularNums

data class CategorySpendSlice(
    val category: Category,
    val amountPaise: Long,
    val sharePercent: Int,
    val label: String = category.displayName
)

@Composable
fun SpendDonutChart(
    totalSpentPaise: Long,
    slices: List<CategorySpendSlice>,
    modifier: Modifier = Modifier,
    size: Dp = 152.dp,
    strokeWidth: Dp = 20.dp,
    centerLabel: String = "Spent"
) {
    val colors = RupeeTrackTheme.colors
    val typography = RupeeTrackTheme.typography

    val sliceColors = slices.map { categoryColors(it.category).accent }
    val trackColor = colors.surfaceElevated

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(
                width = this.size.width - strokePx,
                height = this.size.height - strokePx
            )
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx)
            )

            if (totalSpentPaise > 0L && slices.isNotEmpty()) {
                var startAngle = -90f
                val gapDegrees = if (slices.size > 1) 2.5f else 0f
                slices.forEachIndexed { index, slice ->
                    val fraction = slice.amountPaise.toFloat() / totalSpentPaise.toFloat()
                    val rawSweep = fraction * 360f
                    val sweep = (rawSweep - gapDegrees).coerceAtLeast(1.5f)
                    drawArc(
                        color = sliceColors[index],
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                    )
                    startAngle += rawSweep
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = typography.labelSmall,
                color = colors.onSurfaceMuted,
                maxLines = 1
            )
            Text(
                text = CurrencyFormatter.formatInr(totalSpentPaise),
                style = typography.titleLarge.tabularNums(),
                color = colors.onSurfaceCard,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
