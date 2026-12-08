package com.rupeetrack.app.data.prefs

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserPreferencesStoreTest {

    @Test
    fun `default preferences use 2500000 paise budget KAWAII_DARK theme and demoMode false`() = runTest {
        val store = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())

        val prefs = store.getPreferences()
        assertEquals(2_500_000L, prefs.monthlyBudgetPaise)
        assertEquals(ThemeMode.KAWAII_DARK, prefs.themeMode)
        assertFalse(prefs.isDemoMode)
        assertEquals(2_500_000L, store.monthlyBudgetPaiseFlow.first())
        assertEquals(ThemeMode.KAWAII_DARK, store.themeModeFlow.first())
        assertFalse(store.isDemoModeFlow.first())
    }

    @Test
    fun `setMonthlyBudgetPaise persists and emits updated value`() = runTest {
        val backingPrefs = InMemorySharedPreferences()
        val store = SharedPreferencesUserPreferencesStore(backingPrefs)

        store.setMonthlyBudgetPaise(3_500_000L)

        assertEquals(3_500_000L, store.getPreferences().monthlyBudgetPaise)
        assertEquals(3_500_000L, store.monthlyBudgetPaiseFlow.first())
        assertEquals(3_500_000L, store.preferencesFlow.value.monthlyBudgetPaise)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `setMonthlyBudgetPaise rejects zero or negative budget`() {
        val store = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())
        store.setMonthlyBudgetPaise(0L)
    }

    @Test
    fun `setThemeMode and toggleThemeMode switch between KAWAII_DARK and CREAM_STUDIO`() = runTest {
        val store = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())

        val firstToggle = store.toggleThemeMode()
        assertEquals(ThemeMode.CREAM_STUDIO, firstToggle)
        assertEquals(ThemeMode.CREAM_STUDIO, store.themeModeFlow.first())

        val secondToggle = store.toggleThemeMode()
        assertEquals(ThemeMode.KAWAII_DARK, secondToggle)
        assertEquals(ThemeMode.KAWAII_DARK, store.themeModeFlow.first())

        store.setThemeMode(ThemeMode.CREAM_STUDIO)
        assertEquals(ThemeMode.CREAM_STUDIO, store.getPreferences().themeMode)
    }

    @Test
    fun `setDemoMode persists and emits on isDemoModeFlow`() = runTest {
        val store = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())

        store.setDemoMode(true)
        assertTrue(store.getPreferences().isDemoMode)
        assertTrue(store.isDemoModeFlow.first())

        store.setDemoMode(false)
        assertFalse(store.getPreferences().isDemoMode)
        assertFalse(store.isDemoModeFlow.first())
    }

    @Test
    fun `unknown stored theme mode falls back safely to KAWAII_DARK`() {
        val backingPrefs = InMemorySharedPreferences()
        backingPrefs.edit().putString("theme_mode", "UNKNOWN_THEME").apply()

        val store = SharedPreferencesUserPreferencesStore(backingPrefs)
        assertEquals(ThemeMode.KAWAII_DARK, store.getPreferences().themeMode)
    }

    @Test
    fun `reloading store from same SharedPreferences restores persisted preferences`() {
        val backingPrefs = InMemorySharedPreferences()
        val first = SharedPreferencesUserPreferencesStore(backingPrefs)
        first.setMonthlyBudgetPaise(4_200_000L)
        first.setThemeMode(ThemeMode.CREAM_STUDIO)
        first.setDemoMode(true)

        val reloaded = SharedPreferencesUserPreferencesStore(backingPrefs)
        assertEquals(4_200_000L, reloaded.getPreferences().monthlyBudgetPaise)
        assertEquals(ThemeMode.CREAM_STUDIO, reloaded.getPreferences().themeMode)
        assertTrue(reloaded.getPreferences().isDemoMode)
    }
}
