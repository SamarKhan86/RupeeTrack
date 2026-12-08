package com.rupeetrack.app.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rupeetrack.app.AppContainer
import com.rupeetrack.app.data.imap.ImapClient
import com.rupeetrack.app.data.prefs.ImapCredentialStore
import com.rupeetrack.app.data.prefs.ImapCredentials
import com.rupeetrack.app.data.prefs.ImapProviderPreset
import com.rupeetrack.app.data.prefs.UserPreferencesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConnectionStatusBanner(
    val isError: Boolean,
    val message: String
)

data class ImapLoginUiState(
    val selectedPreset: ImapProviderPreset = ImapProviderPreset.GMAIL,
    val email: String = "",
    val appPassword: String = "",
    val isPasswordVisible: Boolean = false,
    val host: String = ImapProviderPreset.GMAIL.defaultHost,
    val port: String = ImapProviderPreset.DEFAULT_IMAP_PORT.toString(),
    val folder: String = ImapProviderPreset.DEFAULT_IMAP_FOLDER,
    val isTestingConnection: Boolean = false,
    val isConnectingAndSyncing: Boolean = false,
    val isSeedingDemo: Boolean = false,
    val connectionStatus: ConnectionStatusBanner? = null,
    val navigateToHome: Boolean = false
) {
    val isBusy: Boolean
        get() = isTestingConnection || isConnectingAndSyncing || isSeedingDemo
}

class ImapLoginViewModel(
    private val imapClient: ImapClient,
    private val credentialStore: ImapCredentialStore,
    private val userPreferencesStore: UserPreferencesStore,
    private val syncAction: suspend () -> Unit,
    private val seedDemoAction: suspend () -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImapLoginUiState())
    val uiState: StateFlow<ImapLoginUiState> = _uiState.asStateFlow()

    fun selectPreset(preset: ImapProviderPreset) {
        _uiState.update {
            it.copy(
                selectedPreset = preset,
                host = preset.defaultHost,
                port = preset.defaultPort.toString(),
                connectionStatus = null
            )
        }
    }

    fun onEmailChanged(email: String) {
        _uiState.update { it.copy(email = email, connectionStatus = null) }
    }

    fun onAppPasswordChanged(password: String) {
        _uiState.update { it.copy(appPassword = password, connectionStatus = null) }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun onHostChanged(host: String) {
        _uiState.update {
            it.copy(
                host = host,
                selectedPreset = ImapProviderPreset.fromHost(host),
                connectionStatus = null
            )
        }
    }

    fun onPortChanged(port: String) {
        val digitsOnly = port.filter { it.isDigit() }
        _uiState.update { it.copy(port = digitsOnly, connectionStatus = null) }
    }

    fun onFolderChanged(folder: String) {
        _uiState.update { it.copy(folder = folder, connectionStatus = null) }
    }

    fun testConnection() {
        val state = _uiState.value
        if (state.isBusy) return

        val credentials = buildValidatedCredentials(state) ?: return

        _uiState.update {
            it.copy(isTestingConnection = true, connectionStatus = null)
        }

        viewModelScope.launch {
            val result = imapClient.testConnection(credentials)
            _uiState.update {
                val banner = if (result.success) {
                    val countPart = result.messageCount?.let { " • $it messages in ${credentials.folder}" }.orEmpty()
                    ConnectionStatusBanner(
                        isError = false,
                        message = "Connected (${result.latencyMs} ms)$countPart"
                    )
                } else {
                    ConnectionStatusBanner(
                        isError = true,
                        message = result.errorMessage ?: "Unable to connect to IMAP server"
                    )
                }
                it.copy(
                    isTestingConnection = false,
                    connectionStatus = banner
                )
            }
        }
    }

    fun connectAndSync() {
        val state = _uiState.value
        if (state.isBusy) return

        val credentials = buildValidatedCredentials(state) ?: return

        _uiState.update {
            it.copy(isConnectingAndSyncing = true, connectionStatus = null)
        }

        viewModelScope.launch {
            try {
                credentialStore.saveCredentials(credentials)
                userPreferencesStore.setDemoMode(false)
                syncAction()
                _uiState.update {
                    it.copy(
                        isConnectingAndSyncing = false,
                        navigateToHome = true
                    )
                }
            } catch (t: Throwable) {
                credentialStore.clearCredentials()
                _uiState.update {
                    it.copy(
                        isConnectingAndSyncing = false,
                        connectionStatus = ConnectionStatusBanner(
                            isError = true,
                            message = t.message ?: "Initial IMAP sync failed"
                        )
                    )
                }
            }
        }
    }

    fun continueWithDemoData() {
        if (_uiState.value.isBusy) return

        _uiState.update {
            it.copy(isSeedingDemo = true, connectionStatus = null)
        }

        viewModelScope.launch {
            try {
                seedDemoAction()
                _uiState.update {
                    it.copy(
                        isSeedingDemo = false,
                        navigateToHome = true
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isSeedingDemo = false,
                        connectionStatus = ConnectionStatusBanner(
                            isError = true,
                            message = t.message ?: "Unable to load demo dataset"
                        )
                    )
                }
            }
        }
    }

    fun consumeNavigation() {
        _uiState.update { it.copy(navigateToHome = false) }
    }

    private fun buildValidatedCredentials(state: ImapLoginUiState): ImapCredentials? {
        val email = state.email.trim()
        val password = state.appPassword.trim()
        val host = state.host.trim()
        val port = state.port.toIntOrNull()
        val folder = state.folder.trim().ifEmpty { ImapProviderPreset.DEFAULT_IMAP_FOLDER }

        val error = when {
            email.isEmpty() -> "Enter your email address"
            password.isEmpty() -> "Enter your App Password"
            host.isEmpty() -> "Enter an IMAP server host"
            port == null || port !in 1..65535 -> "Enter a valid port (1–65535)"
            else -> null
        }

        if (error != null) {
            _uiState.update {
                it.copy(connectionStatus = ConnectionStatusBanner(isError = true, message = error))
            }
            return null
        }

        return ImapCredentials(
            host = host,
            port = port!!,
            folder = folder,
            email = email,
            appPassword = password,
            useSsl = true
        )
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ImapLoginViewModel(
                        imapClient = appContainer.imapClient,
                        credentialStore = appContainer.credentialStore,
                        userPreferencesStore = appContainer.userPreferencesStore,
                        syncAction = {
                            appContainer.syncCoordinator.startInitialSyncAndContinueInBackground(
                                appContainer.appScope
                            )
                        },
                        seedDemoAction = { appContainer.demoDataSeeder.seedIfEmpty() }
                    ) as T
                }
            }
    }
}
