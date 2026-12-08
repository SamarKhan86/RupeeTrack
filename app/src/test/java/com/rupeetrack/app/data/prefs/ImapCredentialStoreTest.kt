package com.rupeetrack.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImapCredentialStoreTest {

    @Test
    fun `empty store returns null credentials and false hasCredentials`() {
        val prefs = InMemorySharedPreferences()
        val store = EncryptedImapCredentialStore(prefs)

        assertNull(store.getCredentials())
        assertFalse(store.hasCredentials())
        assertNull(store.credentialsFlow.value)
    }

    @Test
    fun `saveCredentials trims inputs defaults blank folder to INBOX and updates flow`() {
        val prefs = InMemorySharedPreferences()
        val store = EncryptedImapCredentialStore(prefs)

        store.saveCredentials(
            ImapCredentials(
                host = "  imap.gmail.com  ",
                port = 993,
                folder = "   ",
                email = "  alerts@gmail.com  ",
                appPassword = "  abcd efgh ijkl mnop  ",
                useSsl = true
            )
        )

        val saved = store.getCredentials()
        assertTrue(store.hasCredentials())
        assertEquals("imap.gmail.com", saved?.host)
        assertEquals(993, saved?.port)
        assertEquals("INBOX", saved?.folder)
        assertEquals("alerts@gmail.com", saved?.email)
        assertEquals("abcd efgh ijkl mnop", saved?.appPassword)
        assertEquals(true, saved?.useSsl)
        assertEquals(saved, store.credentialsFlow.value)
    }

    @Test
    fun `reloading store from same SharedPreferences restores saved credentials`() {
        val prefs = InMemorySharedPreferences()
        val firstStore = EncryptedImapCredentialStore(prefs)
        val input = ImapCredentials(
            host = "outlook.office365.com",
            port = 993,
            folder = "HDFC",
            email = "me@outlook.com",
            appPassword = "16charapppassword",
            useSsl = true
        )
        firstStore.saveCredentials(input)

        val reloadedStore = EncryptedImapCredentialStore(prefs)
        assertTrue(reloadedStore.hasCredentials())
        assertEquals(input, reloadedStore.getCredentials())
        assertEquals(input, reloadedStore.credentialsFlow.value)
    }

    @Test
    fun `clearCredentials wipes SharedPreferences and resets flow to null`() {
        val prefs = InMemorySharedPreferences()
        val store = EncryptedImapCredentialStore(prefs)
        store.saveCredentials(
            ImapCredentials(
                host = "imap.gmail.com",
                email = "user@gmail.com",
                appPassword = "secret-app-password"
            )
        )

        store.clearCredentials()

        assertNull(store.getCredentials())
        assertFalse(store.hasCredentials())
        assertNull(store.credentialsFlow.value)
        assertTrue(prefs.all.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `saveCredentials rejects blank host`() {
        val store = EncryptedImapCredentialStore(InMemorySharedPreferences())
        store.saveCredentials(
            ImapCredentials(host = "   ", email = "u@gmail.com", appPassword = "pass")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `saveCredentials rejects blank email`() {
        val store = EncryptedImapCredentialStore(InMemorySharedPreferences())
        store.saveCredentials(
            ImapCredentials(host = "imap.gmail.com", email = "", appPassword = "pass")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `saveCredentials rejects blank appPassword`() {
        val store = EncryptedImapCredentialStore(InMemorySharedPreferences())
        store.saveCredentials(
            ImapCredentials(host = "imap.gmail.com", email = "u@gmail.com", appPassword = "  ")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `saveCredentials rejects invalid port`() {
        val store = EncryptedImapCredentialStore(InMemorySharedPreferences())
        store.saveCredentials(
            ImapCredentials(host = "imap.gmail.com", port = 70000, email = "u@gmail.com", appPassword = "pass")
        )
    }
}
