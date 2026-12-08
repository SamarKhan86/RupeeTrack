package com.rupeetrack.app.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ImapProviderPreset(
    val displayName: String,
    val defaultHost: String,
    val defaultPort: Int = DEFAULT_IMAP_PORT,
    val defaultFolder: String = DEFAULT_IMAP_FOLDER
) {
    GMAIL("Gmail", "imap.gmail.com"),
    OUTLOOK("Outlook", "outlook.office365.com"),
    YAHOO("Yahoo", "imap.mail.yahoo.com"),
    CUSTOM("Custom", "");

    companion object {
        const val DEFAULT_IMAP_PORT = 993
        const val DEFAULT_IMAP_FOLDER = "INBOX"

        fun fromHost(host: String): ImapProviderPreset {
            val normalized = host.trim()
            if (normalized.isEmpty()) return CUSTOM
            return entries.firstOrNull { preset ->
                preset != CUSTOM && preset.defaultHost.equals(normalized, ignoreCase = true)
            } ?: CUSTOM
        }
    }
}

data class ImapCredentials(
    val host: String,
    val port: Int = ImapProviderPreset.DEFAULT_IMAP_PORT,
    val folder: String = ImapProviderPreset.DEFAULT_IMAP_FOLDER,
    val email: String,
    val appPassword: String,
    val useSsl: Boolean = true
) {
    override fun toString(): String =
        "ImapCredentials(host='$host', port=$port, folder='$folder', email='$email', appPassword='***', useSsl=$useSsl)"
}

interface ImapCredentialStore {
    val credentialsFlow: StateFlow<ImapCredentials?>
    fun getCredentials(): ImapCredentials?
    fun hasCredentials(): Boolean
    fun saveCredentials(credentials: ImapCredentials)
    fun clearCredentials()
}

class EncryptedImapCredentialStore internal constructor(
    private val prefs: SharedPreferences
) : ImapCredentialStore {

    private val _credentialsFlow = MutableStateFlow(readFromPrefs())
    override val credentialsFlow: StateFlow<ImapCredentials?> = _credentialsFlow.asStateFlow()

    override fun getCredentials(): ImapCredentials? = _credentialsFlow.value

    override fun hasCredentials(): Boolean = getCredentials() != null

    override fun saveCredentials(credentials: ImapCredentials) {
        val host = credentials.host.trim()
        val email = credentials.email.trim()
        val appPassword = credentials.appPassword.trim()
        val folder = credentials.folder.trim().ifEmpty { ImapProviderPreset.DEFAULT_IMAP_FOLDER }
        val port = credentials.port

        require(host.isNotEmpty()) { "IMAP host must not be blank" }
        require(port in 1..65535) { "IMAP port must be between 1 and 65535" }
        require(email.isNotEmpty()) { "IMAP email must not be blank" }
        require(appPassword.isNotEmpty()) { "IMAP app password must not be blank" }

        val normalized = ImapCredentials(
            host = host,
            port = port,
            folder = folder,
            email = email,
            appPassword = appPassword,
            useSsl = credentials.useSsl
        )

        prefs.edit()
            .putString(KEY_HOST, normalized.host)
            .putInt(KEY_PORT, normalized.port)
            .putString(KEY_FOLDER, normalized.folder)
            .putString(KEY_EMAIL, normalized.email)
            .putString(KEY_APP_PASSWORD, normalized.appPassword)
            .putBoolean(KEY_USE_SSL, normalized.useSsl)
            .apply()

        _credentialsFlow.value = normalized
    }

    override fun clearCredentials() {
        prefs.edit()
            .remove(KEY_HOST)
            .remove(KEY_PORT)
            .remove(KEY_FOLDER)
            .remove(KEY_EMAIL)
            .remove(KEY_APP_PASSWORD)
            .remove(KEY_USE_SSL)
            .apply()

        _credentialsFlow.value = null
    }

    private fun readFromPrefs(): ImapCredentials? {
        val host = prefs.getString(KEY_HOST, null)?.trim().orEmpty()
        val email = prefs.getString(KEY_EMAIL, null)?.trim().orEmpty()
        val appPassword = prefs.getString(KEY_APP_PASSWORD, null)?.trim().orEmpty()
        if (host.isEmpty() || email.isEmpty() || appPassword.isEmpty()) {
            return null
        }
        val port = prefs.getInt(KEY_PORT, ImapProviderPreset.DEFAULT_IMAP_PORT)
            .takeIf { it in 1..65535 } ?: ImapProviderPreset.DEFAULT_IMAP_PORT
        val folder = prefs.getString(KEY_FOLDER, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: ImapProviderPreset.DEFAULT_IMAP_FOLDER
        val useSsl = prefs.getBoolean(KEY_USE_SSL, true)

        return ImapCredentials(
            host = host,
            port = port,
            folder = folder,
            email = email,
            appPassword = appPassword,
            useSsl = useSsl
        )
    }

    companion object {
        private const val PREFS_FILE_NAME = "rupeetrack_imap_credentials"
        private const val KEY_HOST = "imap_host"
        private const val KEY_PORT = "imap_port"
        private const val KEY_FOLDER = "imap_folder"
        private const val KEY_EMAIL = "imap_email"
        private const val KEY_APP_PASSWORD = "imap_app_password"
        private const val KEY_USE_SSL = "imap_use_ssl"

        fun create(context: Context): EncryptedImapCredentialStore {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            val encryptedPrefs = EncryptedSharedPreferences.create(
                context,
                PREFS_FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
            return EncryptedImapCredentialStore(encryptedPrefs)
        }
    }
}
