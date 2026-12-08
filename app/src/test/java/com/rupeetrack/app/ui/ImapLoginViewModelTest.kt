package com.rupeetrack.app.ui

import com.rupeetrack.app.data.imap.ImapClient
import com.rupeetrack.app.data.imap.ImapConnectionTestResult
import com.rupeetrack.app.data.imap.ImapFetchResult
import com.rupeetrack.app.data.prefs.EncryptedImapCredentialStore
import com.rupeetrack.app.data.prefs.ImapCredentials
import com.rupeetrack.app.data.prefs.ImapProviderPreset
import com.rupeetrack.app.data.prefs.InMemorySharedPreferences
import com.rupeetrack.app.data.prefs.SharedPreferencesUserPreferencesStore
import com.rupeetrack.app.ui.screens.login.ImapLoginViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImapLoginViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var credentialStore: EncryptedImapCredentialStore
    private lateinit var userPreferencesStore: SharedPreferencesUserPreferencesStore
    private lateinit var fakeImapClient: FakeImapClient

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        credentialStore = EncryptedImapCredentialStore(InMemorySharedPreferences())
        userPreferencesStore = SharedPreferencesUserPreferencesStore(InMemorySharedPreferences())
        fakeImapClient = FakeImapClient()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state defaults to Gmail preset with port 993 and INBOX`() {
        val vm = createViewModel()
        val state = vm.uiState.value

        assertEquals(ImapProviderPreset.GMAIL, state.selectedPreset)
        assertEquals("imap.gmail.com", state.host)
        assertEquals("993", state.port)
        assertEquals("INBOX", state.folder)
        assertFalse(state.isPasswordVisible)
        assertFalse(state.navigateToHome)
    }

    @Test
    fun `selecting provider presets updates host and keeps port 993`() {
        val vm = createViewModel()

        vm.selectPreset(ImapProviderPreset.OUTLOOK)
        assertEquals(ImapProviderPreset.OUTLOOK, vm.uiState.value.selectedPreset)
        assertEquals("outlook.office365.com", vm.uiState.value.host)
        assertEquals("993", vm.uiState.value.port)

        vm.selectPreset(ImapProviderPreset.YAHOO)
        assertEquals(ImapProviderPreset.YAHOO, vm.uiState.value.selectedPreset)
        assertEquals("imap.mail.yahoo.com", vm.uiState.value.host)
        assertEquals("993", vm.uiState.value.port)

        vm.selectPreset(ImapProviderPreset.CUSTOM)
        assertEquals(ImapProviderPreset.CUSTOM, vm.uiState.value.selectedPreset)
        assertEquals("", vm.uiState.value.host)
        assertEquals("993", vm.uiState.value.port)
    }

    @Test
    fun `typing custom host switches selectedPreset to CUSTOM`() {
        val vm = createViewModel()

        vm.onHostChanged("mail.customdomain.in")

        assertEquals(ImapProviderPreset.CUSTOM, vm.uiState.value.selectedPreset)
        assertEquals("mail.customdomain.in", vm.uiState.value.host)
    }

    @Test
    fun `togglePasswordVisibility flips isPasswordVisible`() {
        val vm = createViewModel()
        assertFalse(vm.uiState.value.isPasswordVisible)

        vm.togglePasswordVisibility()
        assertTrue(vm.uiState.value.isPasswordVisible)

        vm.togglePasswordVisibility()
        assertFalse(vm.uiState.value.isPasswordVisible)
    }

    @Test
    fun `testConnection with blank email shows validation error without calling ImapClient`() = runTest {
        val vm = createViewModel()
        vm.onAppPasswordChanged("abcd efgh ijkl mnop")

        vm.testConnection()
        advanceUntilIdle()

        assertEquals(0, fakeImapClient.testConnectionCalls)
        assertFalse(credentialStore.hasCredentials())
        val status = vm.uiState.value.connectionStatus
        assertNotNull(status)
        assertTrue(status!!.isError)
    }

    @Test
    fun `testConnection success displays status banner without saving credentials`() = runTest {
        fakeImapClient.nextTestResult = ImapConnectionTestResult(
            success = true,
            latencyMs = 142L,
            messageCount = 38
        )
        val vm = createViewModel()
        vm.onEmailChanged("user@gmail.com")
        vm.onAppPasswordChanged("abcd efgh ijkl mnop")

        vm.testConnection()
        advanceUntilIdle()

        assertEquals(1, fakeImapClient.testConnectionCalls)
        assertFalse(credentialStore.hasCredentials())
        val status = vm.uiState.value.connectionStatus
        assertNotNull(status)
        assertFalse(status!!.isError)
        assertTrue(status.message.contains("142"))
    }

    @Test
    fun `testConnection failure displays error banner without saving credentials`() = runTest {
        fakeImapClient.nextTestResult = ImapConnectionTestResult(
            success = false,
            latencyMs = 80L,
            errorMessage = "Authentication failed"
        )
        val vm = createViewModel()
        vm.onEmailChanged("user@gmail.com")
        vm.onAppPasswordChanged("wrong-password")

        vm.testConnection()
        advanceUntilIdle()

        assertFalse(credentialStore.hasCredentials())
        val status = vm.uiState.value.connectionStatus
        assertNotNull(status)
        assertTrue(status!!.isError)
        assertTrue(status.message.contains("Authentication failed"))
    }

    @Test
    fun `connectAndSync saves credentials disables demo mode runs sync and navigates home`() = runTest {
        userPreferencesStore.setDemoMode(true)
        var syncCalled = false
        val vm = createViewModel(
            syncAction = { syncCalled = true }
        )
        vm.onEmailChanged("arjun@gmail.com")
        vm.onAppPasswordChanged("abcd efgh ijkl mnop")

        vm.connectAndSync()
        advanceUntilIdle()

        assertTrue(syncCalled)
        assertTrue(credentialStore.hasCredentials())
        assertEquals("arjun@gmail.com", credentialStore.getCredentials()?.email)
        assertFalse(userPreferencesStore.getPreferences().isDemoMode)
        assertTrue(vm.uiState.value.navigateToHome)
    }

    @Test
    fun `connectAndSync clears saved credentials and shows error if initial sync fails`() = runTest {
        val vm = createViewModel(
            syncAction = { throw IllegalStateException("IMAP timeout") }
        )
        vm.onEmailChanged("arjun@gmail.com")
        vm.onAppPasswordChanged("abcd efgh ijkl mnop")

        vm.connectAndSync()
        advanceUntilIdle()

        assertFalse(credentialStore.hasCredentials())
        assertFalse(vm.uiState.value.navigateToHome)
        val status = vm.uiState.value.connectionStatus
        assertNotNull(status)
        assertTrue(status!!.isError)
        assertTrue(status.message.contains("IMAP timeout"))
    }

    @Test
    fun `continueWithDemoData seeds demo data enables demo mode and navigates home`() = runTest {
        var seeded = false
        val vm = createViewModel(
            seedDemoAction = {
                seeded = true
                userPreferencesStore.setDemoMode(true)
            }
        )

        vm.continueWithDemoData()
        advanceUntilIdle()

        assertTrue(seeded)
        assertTrue(userPreferencesStore.getPreferences().isDemoMode)
        assertTrue(vm.uiState.value.navigateToHome)
        assertNull(vm.uiState.value.connectionStatus)
    }

    private fun createViewModel(
        syncAction: suspend () -> Unit = {},
        seedDemoAction: suspend () -> Unit = {}
    ): ImapLoginViewModel = ImapLoginViewModel(
        imapClient = fakeImapClient,
        credentialStore = credentialStore,
        userPreferencesStore = userPreferencesStore,
        syncAction = syncAction,
        seedDemoAction = seedDemoAction
    )

    private class FakeImapClient : ImapClient {
        var testConnectionCalls = 0
        var nextTestResult = ImapConnectionTestResult(
            success = true,
            latencyMs = 100L,
            messageCount = 10
        )

        override suspend fun testConnection(credentials: ImapCredentials): ImapConnectionTestResult {
            testConnectionCalls++
            return nextTestResult
        }

        override suspend fun fetchHdfcAlerts(
            credentials: ImapCredentials,
            storedUidValidity: Long?,
            lastSyncedUid: Long?,
            nowEpochMs: Long,
            batchSize: Int,
            onBatch: suspend (List<com.rupeetrack.app.domain.model.RawEmailMessage>) -> Unit
        ): ImapFetchResult {
            throw UnsupportedOperationException("Not used in ImapLoginViewModelTest")
        }
    }
}
