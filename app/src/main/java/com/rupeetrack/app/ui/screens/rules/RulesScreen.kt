package com.rupeetrack.app.ui.screens.rules

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.MailLock
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rupeetrack.app.data.local.MerchantRuleEntity
import com.rupeetrack.app.ui.components.RuleEditorSheet
import com.rupeetrack.app.ui.components.categoryColors
import com.rupeetrack.app.ui.components.formatDateTimeIst
import com.rupeetrack.app.ui.theme.RupeeTrackMotion
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import com.rupeetrack.app.ui.theme.tabularNums

@Composable
fun RulesScreen(
    viewModel: RulesViewModel,
    onNavigateToLogin: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.navigateToLogin) {
        if (uiState.navigateToLogin) {
            onNavigateToLogin()
            viewModel.consumeNavigation()
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage
        if (message != null) {
            onShowMessage(message)
            viewModel.clearStatusMessage()
        }
    }

    val colors = RupeeTrackTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ImapSyncCard(
            uiState = uiState,
            onSyncClick = viewModel::syncNow,
            onDisconnectClick = viewModel::openDisconnectDialog
        )

        MerchantRulesSection(
            uiState = uiState,
            onNewRuleClick = viewModel::openNewRuleEditor,
            onRuleClick = viewModel::openEditRuleEditor,
            onToggleRuleActive = viewModel::toggleRuleActive
        )

        Spacer(modifier = Modifier.height(8.dp))
    }

    uiState.ruleEditor?.let { editorState ->
        RuleEditorSheet(
            state = editorState,
            onDismiss = viewModel::dismissRuleEditor,
            onKeywordsChanged = viewModel::onRuleKeywordsChanged,
            onCategorySelected = viewModel::onRuleCategorySelected,
            onCustomCategoryChanged = viewModel::onRuleCustomCategoryChanged,
            onSave = viewModel::saveRule,
            onDelete = viewModel::deleteEditingRule
        )
    }

    if (uiState.isDisconnectDialogOpen) {
        DisconnectImapDialog(
            isConnected = uiState.isConnected,
            wipeData = uiState.wipeDataOnDisconnect,
            onWipeDataChanged = viewModel::onWipeDataOnDisconnectChanged,
            onConfirm = viewModel::confirmDisconnect,
            onDismiss = viewModel::dismissDisconnectDialog
        )
    }
}

@Composable
private fun ImapSyncCard(
    uiState: RulesUiState,
    onSyncClick: () -> Unit,
    onDisconnectClick: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        imageVector = Icons.Outlined.MailLock,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "IMAP Read-Only Sync",
                        style = typography.titleLarge,
                        color = colors.onSurfaceCard
                    )
                }

                val badgeBg = if (uiState.isConnected) colors.positiveContainer else colors.warningContainer
                val badgeFg = if (uiState.isConnected) colors.onPositiveContainer else colors.onWarningContainer
                val badgeLabel = if (uiState.isConnected) "Connected" else "Demo Mode"

                Surface(shape = CircleShape, color = badgeBg) {
                    Text(
                        text = badgeLabel,
                        style = typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            uiState.connectedEmail?.let { email ->
                Text(
                    text = "Mailbox: $email",
                    style = typography.bodySmall,
                    color = colors.onSurfaceMuted
                )
            }

            HorizontalDivider(thickness = shapes.borderWidth, color = colors.border.copy(alpha = 0.45f))

            SyncMetaRow(label = "Bank Sender", value = uiState.senderAddress)
            SyncMetaRow(
                label = "Last Parsed Alert",
                value = uiState.lastParsedAlertEpochMs?.let { formatDateTimeIst(it) } ?: "No alerts yet"
            )
            SyncMetaRow(
                label = "Alerts This Month",
                value = uiState.alertsParsedThisMonth.toString()
            )

            Button(
                onClick = onSyncClick,
                enabled = !uiState.isSyncing,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = uiState.isSyncing,
                    transitionSpec = { RupeeTrackMotion.iconSwapTransform() },
                    contentAlignment = Alignment.Center,
                    label = "rules_sync_indicator",
                    modifier = Modifier.size(18.dp)
                ) { syncing ->
                    if (syncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sync Email Alerts Now")
            }

            Text(
                text = "100% local on-device parsing • Zero cloud uploads",
                style = typography.bodySmall,
                color = colors.onSurfaceMuted
            )

            OutlinedButton(
                onClick = onDisconnectClick,
                shape = CircleShape,
                border = BorderStroke(shapes.borderWidth, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.LinkOff,
                    contentDescription = null,
                    tint = colors.negative,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (uiState.isConnected) "Disconnect / Reconfigure IMAP" else "Connect Real IMAP Mailbox",
                    style = typography.labelMedium,
                    color = colors.negative
                )
            }
        }
    }
}

@Composable
private fun SyncMetaRow(label: String, value: String) {
    val colors = RupeeTrackTheme.colors
    val typography = RupeeTrackTheme.typography

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = typography.bodySmall,
            color = colors.onSurfaceMuted
        )
        Text(
            text = value,
            style = typography.labelMedium.tabularNums(),
            color = colors.onSurfaceCard,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MerchantRulesSection(
    uiState: RulesUiState,
    onNewRuleClick: () -> Unit,
    onRuleClick: (MerchantRuleEntity) -> Unit,
    onToggleRuleActive: (Long, Boolean) -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Merchant Rules",
                    style = typography.headlineMedium,
                    color = colors.onSurface
                )
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer
                ) {
                    Text(
                        text = "${uiState.activeRuleCount} Active",
                        style = typography.labelSmall.tabularNums(),
                        color = colors.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            OutlinedButton(
                onClick = onNewRuleClick,
                shape = CircleShape,
                border = BorderStroke(shapes.borderWidth, colors.border),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "New Rule",
                    style = typography.labelMedium,
                    color = colors.primary
                )
            }
        }

        if (uiState.rules.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(shapes.card),
                color = colors.surfaceCard,
                border = BorderStroke(shapes.borderWidth, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No merchant rules yet. Tap + New Rule to auto-categorize HDFC alerts.",
                    style = typography.bodySmall,
                    color = colors.onSurfaceMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            uiState.rules.forEach { item ->
                MerchantRuleCard(
                    item = item,
                    onClick = { onRuleClick(item.rule) },
                    onToggleActive = { active -> onToggleRuleActive(item.rule.id, active) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MerchantRuleCard(
    item: RuleItemUi,
    onClick: () -> Unit,
    onToggleActive: (Boolean) -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography
    val catColors = categoryColors(item.rule.targetCategory)

    Surface(
        shape = RoundedCornerShape(shapes.card),
        color = colors.surfaceCard,
        border = BorderStroke(shapes.borderWidth, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(shapes.card))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(shapes.sm),
                        color = colors.surfaceElevated,
                        border = BorderStroke(shapes.borderWidth, colors.border),
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) {
                        Text(
                            text = item.rule.keywordsCsv,
                            style = typography.monoSmall,
                            color = colors.onSurfaceElevated,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) {
                        Text(
                            text = "→",
                            style = typography.labelMedium,
                            color = colors.onSurfaceMuted
                        )

                        Surface(
                            shape = CircleShape,
                            color = catColors.container
                        ) {
                            Text(
                                text = item.rule.targetCategory.displayLabel(item.rule.customCategoryName),
                                style = typography.labelSmall,
                                color = catColors.onContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                val alertWord = if (item.matchedThisMonthCount == 1) "alert" else "alerts"
                Text(
                    text = "Matched ${item.matchedThisMonthCount} $alertWord this month",
                    style = typography.bodySmall.tabularNums(),
                    color = colors.onSurfaceMuted
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = item.rule.isActive,
                onCheckedChange = onToggleActive,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onPrimary,
                    checkedTrackColor = colors.primary
                )
            )
        }
    }
}

@Composable
private fun DisconnectImapDialog(
    isConnected: Boolean,
    wipeData: Boolean,
    onWipeDataChanged: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = RupeeTrackTheme.colors
    val typography = RupeeTrackTheme.typography

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceCard,
        titleContentColor = colors.onSurfaceCard,
        textContentColor = colors.onSurfaceCard,
        title = {
            Text(
                text = if (isConnected) "Disconnect IMAP?" else "Switch to IMAP Login?",
                style = typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "This clears saved IMAP credentials from Android Keystore and returns to the setup screen.",
                    style = typography.bodySmall,
                    color = colors.onSurfaceMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onWipeDataChanged(!wipeData) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = wipeData,
                        onCheckedChange = onWipeDataChanged
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Also wipe local transactions, rules, and snapshots",
                        style = typography.bodySmall,
                        color = colors.onSurfaceCard
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.negative,
                    contentColor = colors.onNegative
                )
            ) {
                Text("Continue")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.onSurfaceCard)
            }
        }
    )
}
