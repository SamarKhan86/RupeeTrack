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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.rupeetrack.app.domain.model.Category
import com.rupeetrack.app.ui.screens.rules.RuleEditorUiState
import com.rupeetrack.app.ui.theme.RupeeTrackMotion
import com.rupeetrack.app.ui.theme.RupeeTrackTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RuleEditorSheet(
    state: RuleEditorUiState,
    onDismiss: () -> Unit,
    onKeywordsChanged: (String) -> Unit,
    onCategorySelected: (Category) -> Unit,
    onCustomCategoryChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = state.editingRule != null
    val spendCategories = Category.entries.filter { !it.isCreditOnly && it != Category.UNCATEGORIZED }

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
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEditing) "Edit Merchant Rule" else "New Merchant Rule",
                    style = typography.headlineMedium,
                    color = colors.onSurfaceCard
                )
                if (isEditing) {
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Delete Rule",
                            style = typography.labelMedium,
                            color = colors.negative
                        )
                    }
                }
            }

            Text(
                text = "Comma-separated keywords match case-insensitively against merchant name and VPA, and apply retroactively to non-manual alerts.",
                style = typography.bodySmall,
                color = colors.onSurfaceMuted
            )

            OutlinedTextField(
                value = state.keywordsInput,
                onValueChange = onKeywordsChanged,
                label = { Text("Keywords (e.g. ZOMATO, SWIGGY)") },
                textStyle = typography.monoSmall,
                singleLine = true,
                isError = state.errorMessage != null,
                supportingText = state.errorMessage?.let { msg -> { Text(msg, color = colors.negative) } },
                shape = RoundedCornerShape(shapes.input),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.onSurfaceCard,
                    unfocusedTextColor = colors.onSurfaceCard
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Target Category",
                style = typography.titleMedium,
                color = colors.onSurfaceCard
            )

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
                    Text(if (isEditing) "Save Rule" else "Add Rule")
                }
            }
        }
    }
}
