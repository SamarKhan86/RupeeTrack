package com.rupeetrack.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rupeetrack.app.R
import com.rupeetrack.app.data.prefs.ThemeMode
import com.rupeetrack.app.ui.navigation.Routes
import com.rupeetrack.app.ui.theme.RupeeTrackMotion
import com.rupeetrack.app.ui.theme.RupeeTrackTheme

@Composable
fun RupeeTrackTopBar(
    themeMode: ThemeMode,
    statusBadgeText: String,
    showSyncButton: Boolean,
    isSyncing: Boolean,
    onToggleTheme: () -> Unit,
    onSyncClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.headerBackground)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.rupeetrack_logo),
                contentDescription = "RupeeTrack",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val badgeBackground = if (colors.isDark) colors.surfaceCard else colors.infoContainer
                val badgeContentColor = if (colors.isDark) colors.info else colors.onInfoContainer

                Surface(
                    shape = CircleShape,
                    color = badgeBackground,
                    border = BorderStroke(shapes.borderWidth, colors.border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = badgeContentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = statusBadgeText,
                            style = typography.labelSmall,
                            color = badgeContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val themeIcon = when (themeMode) {
                    ThemeMode.KAWAII_DARK -> Icons.Outlined.LightMode
                    ThemeMode.CREAM_STUDIO -> Icons.Outlined.DarkMode
                }
                val themeIconTint = if (colors.isDark) colors.warning else colors.onSurfaceMuted
                val themeDesc = when (themeMode) {
                    ThemeMode.KAWAII_DARK -> "Switch to Cream Studio"
                    ThemeMode.CREAM_STUDIO -> "Switch to Kawaii Dark"
                }

                Surface(
                    shape = CircleShape,
                    color = colors.surfaceCard,
                    border = BorderStroke(shapes.borderWidth, colors.border),
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = themeDesc,
                            onClick = onToggleTheme
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = themeIcon,
                            contentDescription = themeDesc,
                            tint = themeIconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (showSyncButton) {
                    val syncIconTint = if (colors.isDark) colors.onSurface else colors.onSurfaceMuted
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceCard,
                        border = BorderStroke(shapes.borderWidth, colors.border),
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = !isSyncing,
                                role = Role.Button,
                                onClickLabel = "Manual sync email alerts",
                                onClick = onSyncClick
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(
                                targetState = isSyncing,
                                transitionSpec = { RupeeTrackMotion.iconSwapTransform() },
                                contentAlignment = Alignment.Center,
                                label = "sync_indicator",
                                modifier = Modifier.size(18.dp)
                            ) { syncing ->
                                if (syncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Sync,
                                        contentDescription = "Manual sync email alerts",
                                        tint = syncIconTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(
            thickness = shapes.cardBorderWidth,
            color = colors.border
        )
    }
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

private val bottomNavTabs = listOf(
    BottomNavTab(
        route = Routes.HOME,
        label = "Home",
        icon = Icons.Outlined.Home,
        selectedIcon = Icons.Rounded.Home
    ),
    BottomNavTab(
        route = Routes.TRENDS,
        label = "Trends",
        icon = Icons.Outlined.BarChart,
        selectedIcon = Icons.Outlined.BarChart
    ),
    BottomNavTab(
        route = Routes.ACTIVITY,
        label = "Activity",
        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
        selectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong
    ),
    BottomNavTab(
        route = Routes.RULES,
        label = "Rules",
        icon = Icons.Outlined.Tune,
        selectedIcon = Icons.Outlined.Tune
    )
)

@Composable
fun FloatingPillBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = colors.dockBackground,
            border = BorderStroke(shapes.cardBorderWidth, colors.border),
            shadowElevation = if (colors.isDark) 0.dp else 4.dp,
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                bottomNavTabs.forEach { tab ->
                    val isSelected = currentRoute == tab.route
                    val itemBackground = if (isSelected) colors.primary else colors.dockBackground
                    val itemContentColor = if (isSelected) colors.onPrimary else colors.onSurfaceMuted

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(itemBackground)
                            .clickable(
                                role = Role.Tab,
                                onClick = { onNavigate(tab.route) }
                            )
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) tab.selectedIcon else tab.icon,
                            contentDescription = tab.label,
                            tint = itemContentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tab.label,
                            style = typography.labelSmall,
                            color = itemContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
