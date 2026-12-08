package com.rupeetrack.app.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rupeetrack.app.AppContainer
import com.rupeetrack.app.ui.components.FloatingPillBottomBar
import com.rupeetrack.app.ui.components.QuickTagRuleSheet
import com.rupeetrack.app.ui.components.RupeeTrackTopBar
import com.rupeetrack.app.ui.components.TransactionDetailSheet
import com.rupeetrack.app.ui.components.TransactionDetailViewModel
import com.rupeetrack.app.ui.screens.activity.ActivityScreen
import com.rupeetrack.app.ui.screens.activity.ActivityViewModel
import com.rupeetrack.app.ui.screens.home.HomeScreen
import com.rupeetrack.app.ui.screens.home.HomeViewModel
import com.rupeetrack.app.ui.screens.login.ImapLoginScreen
import com.rupeetrack.app.ui.screens.login.ImapLoginViewModel
import com.rupeetrack.app.ui.screens.trends.TrendsScreen
import com.rupeetrack.app.ui.screens.trends.TrendsViewModel
import com.rupeetrack.app.ui.theme.RupeeTrackTheme
import kotlinx.coroutines.launch
import java.time.YearMonth

object Routes {
    const val IMAP_LOGIN = "imap_login"
    const val HOME = "home"
    const val TRENDS = "trends"
    const val ACTIVITY = "activity"
    const val RULES = "rules"
}

@Composable
fun RupeeTrackApp(appContainer: AppContainer) {
    val preferences by appContainer.userPreferencesStore.preferencesFlow.collectAsStateWithLifecycle()
    val credentials by appContainer.credentialStore.credentialsFlow.collectAsStateWithLifecycle()

    RupeeTrackTheme(themeMode = preferences.themeMode) {
        val colors = RupeeTrackTheme.colors
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        var isSyncing by remember { mutableStateOf(false) }
        var pendingActivityMonth by remember { mutableStateOf<YearMonth?>(null) }

        val detailViewModel: TransactionDetailViewModel = viewModel(
            factory = TransactionDetailViewModel.factory(appContainer)
        )
        val detailState by detailViewModel.detailState.collectAsStateWithLifecycle()
        val quickTagState by detailViewModel.quickTagState.collectAsStateWithLifecycle()
        val detailFeedback by detailViewModel.feedbackMessage.collectAsStateWithLifecycle()

        LaunchedEffect(detailFeedback) {
            val msg = detailFeedback
            if (msg != null) {
                snackbarHostState.showSnackbar(msg)
                detailViewModel.clearFeedbackMessage()
            }
        }

        val initialRoute = remember {
            if (appContainer.credentialStore.hasCredentials() ||
                appContainer.userPreferencesStore.getPreferences().isDemoMode
            ) {
                Routes.HOME
            } else {
                Routes.IMAP_LOGIN
            }
        }

        val showChrome = currentRoute != null && currentRoute != Routes.IMAP_LOGIN
        val statusBadgeText = when {
            preferences.isDemoMode -> "Demo Mode • Local"
            credentials != null -> "IMAP Synced • Local Only"
            else -> "100% Local • Read-Only"
        }

        Scaffold(
            containerColor = colors.surface,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (showChrome) {
                    RupeeTrackTopBar(
                        themeMode = preferences.themeMode,
                        statusBadgeText = statusBadgeText,
                        showSyncButton = credentials != null,
                        isSyncing = isSyncing,
                        onToggleTheme = { appContainer.userPreferencesStore.toggleThemeMode() },
                        onSyncClick = {
                            if (credentials != null && !isSyncing) {
                                isSyncing = true
                                coroutineScope.launch {
                                    try {
                                        val result = appContainer.syncCoordinator.syncNow()
                                        snackbarHostState.showSnackbar(
                                            "Synced ${result.newTransactionsCount} new alerts"
                                        )
                                    } catch (t: Throwable) {
                                        snackbarHostState.showSnackbar(
                                            t.message ?: "IMAP sync failed"
                                        )
                                    } finally {
                                        isSyncing = false
                                    }
                                }
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (showChrome) {
                    FloatingPillBottomBar(
                        currentRoute = currentRoute,
                        onNavigate = { route ->
                            if (route != currentRoute) {
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = initialRoute,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                composable(Routes.IMAP_LOGIN) {
                    val loginViewModel: ImapLoginViewModel = viewModel(
                        factory = ImapLoginViewModel.factory(appContainer)
                    )
                    ImapLoginScreen(
                        viewModel = loginViewModel,
                        themeMode = preferences.themeMode,
                        onToggleTheme = { appContainer.userPreferencesStore.toggleThemeMode() },
                        onNavigateToHome = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.IMAP_LOGIN) { inclusive = true }
                            }
                        }
                    )
                }
                composable(Routes.HOME) {
                    val homeViewModel: HomeViewModel = viewModel(
                        factory = HomeViewModel.factory(appContainer)
                    )
                    HomeScreen(
                        viewModel = homeViewModel,
                        onSeeAllTransactions = {
                            navController.navigate(Routes.ACTIVITY) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onTransactionClick = detailViewModel::openDetail,
                        onShowMessage = { message ->
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(message)
                            }
                        }
                    )
                }
                composable(Routes.TRENDS) {
                    val trendsViewModel: TrendsViewModel = viewModel(
                        factory = TrendsViewModel.factory(appContainer)
                    )
                    TrendsScreen(
                        viewModel = trendsViewModel,
                        onViewMonthTransactions = { selectedMonth ->
                            pendingActivityMonth = selectedMonth
                            navController.navigate(Routes.ACTIVITY) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
                composable(Routes.ACTIVITY) {
                    val activityViewModel: ActivityViewModel = viewModel(
                        factory = ActivityViewModel.factory(appContainer)
                    )
                    LaunchedEffect(pendingActivityMonth) {
                        val month = pendingActivityMonth
                        if (month != null) {
                            activityViewModel.selectMonth(month)
                            pendingActivityMonth = null
                        }
                    }
                    ActivityScreen(
                        viewModel = activityViewModel,
                        onTransactionClick = detailViewModel::openDetail,
                        onQuickTagRuleClick = detailViewModel::openQuickTagRule
                    )
                }
                composable(Routes.RULES) {
                    ShellPlaceholderScreen(
                        title = "Merchant Rules",
                        subtitle = "Read-only IMAP sync controls and deterministic rules."
                    )
                }
            }

            detailState?.let { state ->
                TransactionDetailSheet(
                    state = state,
                    onDismiss = detailViewModel::dismissDetail,
                    onCategorySelected = detailViewModel::onCategorySelected,
                    onAmountInputChanged = detailViewModel::onAmountInputChanged,
                    onResetAmountToOriginal = detailViewModel::resetAmountToOriginal,
                    onExcludeToggled = detailViewModel::onExcludeToggled,
                    onNoteChanged = detailViewModel::onNoteChanged,
                    onAppendHash = detailViewModel::appendHashPrefix,
                    onCreateRuleClick = detailViewModel::openQuickTagRuleFromDetail,
                    onSave = detailViewModel::saveDetail
                )
            }

            quickTagState?.let { state ->
                QuickTagRuleSheet(
                    state = state,
                    onDismiss = detailViewModel::dismissQuickTagRule,
                    onKeywordChanged = detailViewModel::onQuickTagKeywordChanged,
                    onCategorySelected = detailViewModel::onQuickTagCategorySelected,
                    onSave = detailViewModel::saveQuickTagRule
                )
            }
        }
    }
}

@Composable
private fun ShellPlaceholderScreen(
    title: String,
    subtitle: String
) {
    val colors = RupeeTrackTheme.colors
    val shapes = RupeeTrackTheme.shapes
    val typography = RupeeTrackTheme.typography

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(shapes.cardLarge),
            color = colors.surfaceCard,
            border = BorderStroke(shapes.cardBorderWidth, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = typography.headlineMedium,
                    color = colors.onSurfaceCard
                )
                Text(
                    text = subtitle,
                    style = typography.bodyMedium,
                    color = colors.onSurfaceMuted
                )
            }
        }
    }
}
