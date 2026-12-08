package com.rupeetrack.app.data.prefs

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

enum class ThemeMode {
    KAWAII_DARK,
    CREAM_STUDIO
}

data class UserPreferences(
    val monthlyBudgetPaise: Long = DEFAULT_MONTHLY_BUDGET_PAISE,
    val themeMode: ThemeMode = ThemeMode.KAWAII_DARK,
    val isDemoMode: Boolean = false
) {
    companion object {
        const val DEFAULT_MONTHLY_BUDGET_PAISE = 2_500_000L
    }
}

interface UserPreferencesStore {
    val preferencesFlow: StateFlow<UserPreferences>
    val monthlyBudgetPaiseFlow: Flow<Long>
    val themeModeFlow: Flow<ThemeMode>
    val isDemoModeFlow: Flow<Boolean>

    fun getPreferences(): UserPreferences
    fun setMonthlyBudgetPaise(budgetPaise: Long)
    fun setThemeMode(themeMode: ThemeMode)
    fun toggleThemeMode(): ThemeMode
    fun setDemoMode(isDemoMode: Boolean)
}

class SharedPreferencesUserPreferencesStore internal constructor(
    private val prefs: SharedPreferences
) : UserPreferencesStore {

    private val _preferencesFlow = MutableStateFlow(readFromPrefs())
    override val preferencesFlow: StateFlow<UserPreferences> = _preferencesFlow.asStateFlow()

    override val monthlyBudgetPaiseFlow: Flow<Long> =
        preferencesFlow.map { it.monthlyBudgetPaise }.distinctUntilChanged()

    override val themeModeFlow: Flow<ThemeMode> =
        preferencesFlow.map { it.themeMode }.distinctUntilChanged()

    override val isDemoModeFlow: Flow<Boolean> =
        preferencesFlow.map { it.isDemoMode }.distinctUntilChanged()

    override fun getPreferences(): UserPreferences = _preferencesFlow.value

    override fun setMonthlyBudgetPaise(budgetPaise: Long) {
        require(budgetPaise > 0L) { "Monthly budget must be greater than zero paise" }
        prefs.edit().putLong(KEY_MONTHLY_BUDGET_PAISE, budgetPaise).apply()
        _preferencesFlow.value = _preferencesFlow.value.copy(monthlyBudgetPaise = budgetPaise)
    }

    override fun setThemeMode(themeMode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, themeMode.name).apply()
        _preferencesFlow.value = _preferencesFlow.value.copy(themeMode = themeMode)
    }

    override fun toggleThemeMode(): ThemeMode {
        val next = when (_preferencesFlow.value.themeMode) {
            ThemeMode.KAWAII_DARK -> ThemeMode.CREAM_STUDIO
            ThemeMode.CREAM_STUDIO -> ThemeMode.KAWAII_DARK
        }
        setThemeMode(next)
        return next
    }

    override fun setDemoMode(isDemoMode: Boolean) {
        prefs.edit().putBoolean(KEY_IS_DEMO_MODE, isDemoMode).apply()
        _preferencesFlow.value = _preferencesFlow.value.copy(isDemoMode = isDemoMode)
    }

    private fun readFromPrefs(): UserPreferences {
        val budget = prefs.getLong(
            KEY_MONTHLY_BUDGET_PAISE,
            UserPreferences.DEFAULT_MONTHLY_BUDGET_PAISE
        ).takeIf { it > 0L } ?: UserPreferences.DEFAULT_MONTHLY_BUDGET_PAISE

        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.KAWAII_DARK.name)
        val theme = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.KAWAII_DARK

        val demoMode = prefs.getBoolean(KEY_IS_DEMO_MODE, false)

        return UserPreferences(
            monthlyBudgetPaise = budget,
            themeMode = theme,
            isDemoMode = demoMode
        )
    }

    companion object {
        private const val PREFS_FILE_NAME = "rupeetrack_user_preferences"
        private const val KEY_MONTHLY_BUDGET_PAISE = "monthly_budget_paise"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_IS_DEMO_MODE = "is_demo_mode"

        fun create(context: Context): SharedPreferencesUserPreferencesStore =
            SharedPreferencesUserPreferencesStore(
                context.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)
            )
    }
}
