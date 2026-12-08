package com.rupeetrack.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.domain.model.TransactionDirection
import com.rupeetrack.app.ui.theme.CurrencyFormatter
import com.rupeetrack.app.ui.theme.RupeeTrackMotion
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import com.rupeetrack.app.ui.theme.tabularNums

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionDetailSheet(
    state: TransactionDetailUiState,
    onDismiss: () -> Unit,
    onCategorySelected: (Category) -> Unit,
    onCustomCategoryChanged: (String) -> Unit,
    onAmountInputChanged: (String) -> Unit,
    onResetAmountToOriginal: () -> Unit,
    onExcludeToggled: (Boolean) -> Unit,
    onNoteChanged: (String) -> Unit,
    onAppendHash: () -> Unit,
    onCreateRuleClick: () -> Unit,
    onSave: () -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tx = state.transaction
    val isCredit = tx.direction == TransactionDirection.CREDIT

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceCard,
        contentColor = colors.onSurfaceCard,
        shape = RoundedCornerShape(topStart = shapes.cardLarge, topEnd = shapes.cardLarge)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header & Metadata
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tx.merchantName,
                    style = typography.headlineMedium,
                    color = colors.onSurfaceCard
                )
                val methodLabel = paymentMethodLabel(tx.paymentMethod, tx.direction)
                val sourceDetail = when {
                    !tx.vpa.isNullOrBlank() -> "VPA ${tx.vpa}"
                    !tx.cardLast4.isNullOrBlank() -> "Card •• ${tx.cardLast4}"
                    else -> "A/c •• ${tx.accountLast4}"
                }
                Text(
                    text = "$methodLabel • $sourceDetail",
                    style = typography.bodySmall,
                    color = colors.onSurfaceMuted
                )
                val refPart = tx.referenceNo?.let { " • Ref $it" }.orEmpty()
                Text(
                    text = "${formatDateTimeIst(tx.timestampEpochMs)}$refPart",
                    style = typography.bodySmall.tabularNums(),
                    color = colors.onSurfaceMuted
                )
                if (tx.isAmountEdited) {
                    Text(
                        text = "Original email: ${CurrencyFormatter.formatInr(tx.originalAmountPaise, showPaise = true)}",
                        style = typography.labelSmall.tabularNums(),
                        color = colors.warning
                    )
                }
            }

            HorizontalDivider(thickness = shapes.borderWidth, color = colors.border.copy(alpha = 0.5f))

            // Category Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Category",
                        style = typography.titleMedium,
                        color = colors.onSurfaceCard
                    )
                    if (!isCredit) {
                        TextButton(
                            onClick = onCreateRuleClick,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Create Merchant Rule",
                                style = typography.labelMedium,
                                color = colors.primary
                            )
                        }
                    }
                }

                if (isCredit) {
                    Surface(
                        shape = CircleShape,
                        color = colors.positiveContainer,
                        border = BorderStroke(shapes.borderWidth, colors.positive)
                    ) {
                        Text(
                            text = Category.INCOME.displayName,
                            style = typography.labelMedium,
                            color = colors.onPositiveContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    val spendCategories = Category.entries.filter { !it.isCreditOnly }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        spendCategories.forEach { category ->
                            val selected = state.selectedCategory == category
                            Surface(
                                shape = CircleShape,
                                color = if (selected) colors.primary else colors.surfaceElevated,
                                border = BorderStroke(shapes.borderWidth, colors.border),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onCategorySelected(category) }
                            ) {
                                Text(
                                    text = category.displayName,
                                    style = typography.labelSmall,
                                    color = if (selected) colors.onPrimary else colors.onSurfaceElevated,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = state.selectedCategory == Category.OTHERS,
                        enter = RupeeTrackMotion.expandFadeIn(expandMs = 180, fadeMs = 150),
                        exit = RupeeTrackMotion.shrinkFadeOut(shrinkMs = 140, fadeMs = 110),
                        label = "custom_category_field"
                    ) {
                        OutlinedTextField(
                            value = state.customCategoryInput,
                            onValueChange = onCustomCategoryChanged,
                            label = { Text("Custom Category Name") },
                            placeholder = { Text("Custom category (e.g. Gym, Hostel)") },
                            singleLine = true,
                            shape = RoundedCornerShape(shapes.input),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.border,
                                focusedTextColor = colors.onSurfaceCard,
                                unfocusedTextColor = colors.onSurfaceCard
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Edit Amount
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Effective Spend Amount",
                        style = typography.titleMedium,
                        color = colors.onSurfaceCard
                    )
                    TextButton(
                        onClick = onResetAmountToOriginal,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Reset to Original",
                            style = typography.labelSmall,
                            color = colors.primary
                        )
                    }
                }

                OutlinedTextField(
                    value = state.amountInput,
                    onValueChange = onAmountInputChanged,
                    prefix = { Text("₹ ", fontWeight = FontWeight.SemiBold) },
                    singleLine = true,
                    isError = state.amountError != null,
                    supportingText = state.amountError?.let { msg -> { Text(msg, color = colors.negative) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(shapes.input),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.onSurfaceCard,
                        unfocusedTextColor = colors.onSurfaceCard
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Exclude from Spend Toggle
            Surface(
                shape = RoundedCornerShape(shapes.md),
                color = colors.surfaceElevated,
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
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Exclude from monthly spend",
                            style = typography.titleMedium,
                            color = colors.onSurfaceElevated
                        )
                        Text(
                            text = "Keeps row visible and preserves real HDFC bank balance.",
                            style = typography.bodySmall,
                            color = colors.onSurfaceMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = state.isExcludedFromSpend,
                        onCheckedChange = onExcludeToggled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onPrimary,
                            checkedTrackColor = colors.primary
                        )
                    )
                }
            }

            // Note & #tag Editor
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Note & #tags",
                        style = typography.titleMedium,
                        color = colors.onSurfaceCard
                    )
                    OutlinedButton(
                        onClick = onAppendHash,
                        shape = CircleShape,
                        border = BorderStroke(shapes.borderWidth, colors.border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "+ #tag",
                            style = typography.labelSmall,
                            color = colors.primary
                        )
                    }
                }

                OutlinedTextField(
                    value = state.noteInput,
                    onValueChange = onNoteChanged,
                    placeholder = { Text("e.g. shared dinner #hostel #goa") },
                    maxLines = 3,
                    shape = RoundedCornerShape(shapes.input),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.onSurfaceCard,
                        unfocusedTextColor = colors.onSurfaceCard
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                var lastExtractedTags by remember { mutableStateOf<List<String>>(emptyList()) }
                if (state.extractedTags.isNotEmpty()) {
                    lastExtractedTags = state.extractedTags
                }
                AnimatedVisibility(
                    visible = state.extractedTags.isNotEmpty(),
                    enter = RupeeTrackMotion.expandFadeIn(expandMs = 160, fadeMs = 140),
                    exit = RupeeTrackMotion.shrinkFadeOut(shrinkMs = 120, fadeMs = 100),
                    label = "extracted_tags_row"
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        lastExtractedTags.forEach { tag ->
                            Surface(
                                shape = CircleShape,
                                color = colors.infoContainer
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

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    border = BorderStroke(shapes.borderWidth, colors.border),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", color = colors.onSurfaceCard)
                }
                Button(
                    onClick = onSave,
                    enabled = !state.isSaving,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Changes")
                }
            }
        }
    }
}
