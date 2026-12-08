package com.rupeetrack.app.ui.screens.login

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailLock
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rupeetrack.app.data.prefs.ImapProviderPreset
import com.rupeetrack.app.data.prefs.ThemeMode
import com.rupeetrack.app.ui.components.RupeeTrackTopBar
import com.rupeetrack.app.ui.theme.RupeeTrackMotion
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import com.rupeetrack.app.ui.theme.tabularNums

@Composable
fun ImapLoginScreen(
    viewModel: ImapLoginViewModel,
    themeMode: ThemeMode,
    onToggleTheme: () -> Unit,
    onNavigateToHome: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.navigateToHome) {
        if (uiState.navigateToHome) {
            onNavigateToHome()
            viewModel.consumeNavigation()
        }
    }

    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        RupeeTrackTopBar(
            themeMode = themeMode,
            statusBadgeText = "100% Local • Read-Only",
            showSyncButton = false,
            isSyncing = false,
            onToggleTheme = onToggleTheme
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                // Intro Block
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = colors.warningContainer,
                        border = BorderStroke(shapes.borderWidth, colors.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MailLock,
                                contentDescription = null,
                                tint = colors.onWarningContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "First-Time Setup",
                                style = typography.labelSmall,
                                color = colors.onWarningContainer
                            )
                        }
                    }

                    Text(
                        text = "Connect your bank alert email",
                        style = typography.displayLargeMobile,
                        color = colors.onSurface
                    )

                    Text(
                        text = "Sign in via read-only IMAP so RupeeTrack can parse UPI and bank alert emails directly on your phone.",
                        style = typography.bodyMedium,
                        color = colors.onSurfaceMuted
                    )
                }

                // Email Provider Quick-Select
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Email Provider",
                        style = typography.labelMedium,
                        color = colors.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ImapProviderPreset.entries.forEach { preset ->
                            val isSelected = uiState.selectedPreset == preset
                            val chipBg = if (isSelected) colors.primary else colors.surfaceCard
                            val chipFg = if (isSelected) colors.onPrimary else colors.onSurfaceMuted
                            val chipBorder = if (isSelected) {
                                BorderStroke(shapes.borderWidth, colors.primary)
                            } else {
                                BorderStroke(shapes.borderWidth, colors.border)
                            }

                            Surface(
                                shape = CircleShape,
                                color = chipBg,
                                border = chipBorder,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .clickable(
                                        enabled = !uiState.isBusy,
                                        role = Role.RadioButton,
                                        onClick = { viewModel.selectPreset(preset) }
                                    )
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = preset.displayName,
                                        style = typography.labelSmall,
                                        color = chipFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Credentials Card
                Surface(
                    shape = RoundedCornerShape(shapes.cardLarge),
                    color = colors.surfaceCard,
                    border = BorderStroke(shapes.cardBorderWidth, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Email Address
                        LabeledTextField(
                            label = "Email Address",
                            value = uiState.email,
                            onValueChange = viewModel::onEmailChanged,
                            placeholder = "you@gmail.com",
                            enabled = !uiState.isBusy,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            )
                        )

                        // App Password
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "App Password",
                                    style = typography.labelMedium,
                                    color = colors.onSurface
                                )
                                val badgeColor = if (colors.isDark) colors.positive else colors.onSurfaceMuted
                                Text(
                                    text = passwordHintForPreset(uiState.selectedPreset),
                                    style = typography.labelSmall,
                                    color = badgeColor
                                )
                            }

                            OutlinedTextField(
                                value = uiState.appPassword,
                                onValueChange = viewModel::onAppPasswordChanged,
                                enabled = !uiState.isBusy,
                                singleLine = true,
                                textStyle = typography.monoSmall.copy(color = colors.onSurface),
                                placeholder = {
                                    Text(
                                        text = "•••• •••• •••• ••••",
                                        style = typography.monoSmall,
                                        color = colors.onSurfaceMuted
                                    )
                                },
                                visualTransformation = if (uiState.isPasswordVisible) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = viewModel::togglePasswordVisibility) {
                                        Icon(
                                            imageVector = if (uiState.isPasswordVisible) {
                                                Icons.Outlined.VisibilityOff
                                            } else {
                                                Icons.Outlined.Visibility
                                            },
                                            contentDescription = if (uiState.isPasswordVisible) {
                                                "Hide app password"
                                            } else {
                                                "Show app password"
                                            },
                                            tint = colors.onSurfaceMuted
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(shapes.input),
                                colors = inputFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                text = "Requires 2-Step Verification enabled. Never uses your main email password.",
                                style = typography.bodySmall,
                                color = colors.onSurfaceMuted
                            )
                        }

                        // Server Host & Port
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LabeledTextField(
                                label = "IMAP Server",
                                value = uiState.host,
                                onValueChange = viewModel::onHostChanged,
                                placeholder = "imap.example.com",
                                enabled = !uiState.isBusy,
                                textStyle = typography.monoSmall,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.weight(2f)
                            )
                            LabeledTextField(
                                label = "Port",
                                value = uiState.port,
                                onValueChange = viewModel::onPortChanged,
                                placeholder = "993",
                                enabled = !uiState.isBusy,
                                textStyle = typography.monoSmall.tabularNums(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Folder
                        LabeledTextField(
                            label = "Folder",
                            value = uiState.folder,
                            onValueChange = viewModel::onFolderChanged,
                            placeholder = "INBOX",
                            enabled = !uiState.isBusy,
                            textStyle = typography.monoSmall,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Done
                            )
                        )

                        HorizontalDivider(
                            thickness = shapes.borderWidth,
                            color = colors.border
                        )

                        // SSL / TLS Badge & Test Connection
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.positiveContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = colors.onPositiveContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "SSL / TLS",
                                        style = typography.labelSmall,
                                        color = colors.onPositiveContainer
                                    )
                                }
                            }

                            TextButton(
                                onClick = viewModel::testConnection,
                                enabled = !uiState.isBusy
                            ) {
                                if (uiState.isTestingConnection) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.primary
                                    )
                                } else {
                                    Text(
                                        text = "Test Connection",
                                        style = typography.labelMedium,
                                        color = colors.primary
                                    )
                                }
                            }
                        }

                        // Inline Test/Error Status Banner
                        var lastStatusBanner by remember { mutableStateOf<ConnectionStatusBanner?>(null) }
                        if (uiState.connectionStatus != null) {
                            lastStatusBanner = uiState.connectionStatus
                        }
                        AnimatedVisibility(
                            visible = uiState.connectionStatus != null,
                            enter = RupeeTrackMotion.expandFadeIn(expandMs = 200, fadeMs = 160),
                            exit = RupeeTrackMotion.shrinkFadeOut(shrinkMs = 150, fadeMs = 120),
                            label = "imap_connection_status"
                        ) {
                            lastStatusBanner?.let { banner ->
                                val bannerBg = if (banner.isError) colors.negativeContainer else colors.positiveContainer
                                val bannerFg = if (banner.isError) colors.onNegativeContainer else colors.onPositiveContainer
                                Surface(
                                    shape = RoundedCornerShape(shapes.input),
                                    color = bannerBg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = banner.message,
                                        style = typography.labelSmall,
                                        color = bannerFg,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }

                        // Primary CTA
                        Button(
                            onClick = viewModel::connectAndSync,
                            enabled = !uiState.isBusy,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            if (uiState.isConnectingAndSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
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
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = if (uiState.isConnectingAndSyncing) {
                                    "Syncing 6-Month Alerts..."
                                } else {
                                    "Connect & Sync Alerts"
                                },
                                style = typography.labelMedium
                            )
                        }
                    }
                }
            }

            // Footer Trust & Demo Data Entry
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Credentials are encrypted in Android Keystore. Zero cloud servers.",
                    style = typography.bodySmall,
                    color = colors.onSurfaceMuted,
                    textAlign = TextAlign.Center
                )
                TextButton(
                    onClick = viewModel::continueWithDemoData,
                    enabled = !uiState.isBusy
                ) {
                    if (uiState.isSeedingDemo) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                    }
                    Text(
                        text = "Continue with Demo Data",
                        style = typography.labelMedium,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = RupeeTrackTheme.typography.bodyMedium,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = typography.labelMedium,
            color = colors.onSurface
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = textStyle.copy(color = colors.onSurface),
            placeholder = {
                Text(
                    text = placeholder,
                    style = textStyle,
                    color = colors.onSurfaceMuted
                )
            },
            keyboardOptions = keyboardOptions,
            shape = RoundedCornerShape(shapes.input),
            colors = inputFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun inputFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = RupeeTrackTheme.colors.surfaceElevated,
    unfocusedContainerColor = RupeeTrackTheme.colors.surfaceElevated,
    disabledContainerColor = RupeeTrackTheme.colors.surfaceElevated,
    focusedBorderColor = RupeeTrackTheme.colors.primary,
    unfocusedBorderColor = RupeeTrackTheme.colors.border,
    disabledBorderColor = RupeeTrackTheme.colors.border,
    cursorColor = RupeeTrackTheme.colors.primary
)

private fun passwordHintForPreset(preset: ImapProviderPreset): String = when (preset) {
    ImapProviderPreset.GMAIL -> "16-char Google App Password"
    ImapProviderPreset.OUTLOOK -> "Microsoft App Password"
    ImapProviderPreset.YAHOO -> "Yahoo App Password"
    ImapProviderPreset.CUSTOM -> "IMAP Account Password"
}
