package com.rupeetrack.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProviderPresetsTest {

    @Test
    fun `gmail outlook yahoo and custom presets expose expected hosts port and folder`() {
        assertEquals("imap.gmail.com", ImapProviderPreset.GMAIL.defaultHost)
        assertEquals(993, ImapProviderPreset.GMAIL.defaultPort)
        assertEquals("INBOX", ImapProviderPreset.GMAIL.defaultFolder)

        assertEquals("outlook.office365.com", ImapProviderPreset.OUTLOOK.defaultHost)
        assertEquals(993, ImapProviderPreset.OUTLOOK.defaultPort)
        assertEquals("INBOX", ImapProviderPreset.OUTLOOK.defaultFolder)

        assertEquals("imap.mail.yahoo.com", ImapProviderPreset.YAHOO.defaultHost)
        assertEquals(993, ImapProviderPreset.YAHOO.defaultPort)
        assertEquals("INBOX", ImapProviderPreset.YAHOO.defaultFolder)

        assertEquals("", ImapProviderPreset.CUSTOM.defaultHost)
        assertEquals(993, ImapProviderPreset.CUSTOM.defaultPort)
        assertEquals("INBOX", ImapProviderPreset.CUSTOM.defaultFolder)
    }

    @Test
    fun `fromHost matches known hosts case-insensitively and falls back to custom`() {
        assertEquals(ImapProviderPreset.GMAIL, ImapProviderPreset.fromHost("  IMAP.GMAIL.COM "))
        assertEquals(ImapProviderPreset.OUTLOOK, ImapProviderPreset.fromHost("Outlook.Office365.com"))
        assertEquals(ImapProviderPreset.YAHOO, ImapProviderPreset.fromHost("imap.mail.yahoo.com"))
        assertEquals(ImapProviderPreset.CUSTOM, ImapProviderPreset.fromHost("imap.fastmail.com"))
        assertEquals(ImapProviderPreset.CUSTOM, ImapProviderPreset.fromHost("   "))
    }

    @Test
    fun `credentials toString redacts appPassword`() {
        val creds = ImapCredentials(
            host = "imap.gmail.com",
            port = 993,
            folder = "INBOX",
            email = "user@gmail.com",
            appPassword = "super-secret-password"
        )

        val rendered = creds.toString()
        assertFalse(rendered.contains("super-secret-password"))
    }
}
