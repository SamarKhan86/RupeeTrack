package com.rupeetrack.app.data.imap

import com.rupeetrack.app.data.prefs.ImapCredentials
import jakarta.mail.FetchProfile
import jakarta.mail.UIDFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImapClientConfigTest {

    private val client = JakartaImapClient()

    @Test
    fun `buildImapProperties disables partialfetch sets 1MB fetchsize and keeps peek enabled`() {
        val creds = ImapCredentials(
            host = "imap.gmail.com",
            port = 993,
            folder = "INBOX",
            email = "user@gmail.com",
            appPassword = "abcd efgh ijkl mnop"
        )

        val props = client.buildImapProperties(creds)

        assertEquals("false", props.getProperty("mail.imaps.partialfetch"))
        assertEquals("1048576", props.getProperty("mail.imaps.fetchsize"))
        assertEquals("true", props.getProperty("mail.imaps.peek"))
        assertEquals("true", props.getProperty("mail.imaps.ssl.checkserveridentity"))
    }

    @Test
    fun `buildHdfcFetchProfile batches envelope uid and Message-ID header`() {
        val profile = client.buildHdfcFetchProfile()

        assertTrue(profile.contains(FetchProfile.Item.ENVELOPE))
        assertTrue(profile.contains(UIDFolder.FetchProfileItem.UID))
        assertTrue(profile.headerNames.contains("Message-ID"))
    }

    @Test
    fun `sortNewestFirst orders December before November before July even if July has higher UID`() {
        data class StubMsg(val label: String, val sentMs: Long, val uid: Long)

        val julyHighUid = StubMsg("Jul", sentMs = 1_783_000_000_000L, uid = 999L)
        val novMidUid = StubMsg("Nov", sentMs = 1_794_000_000_000L, uid = 500L)
        val decLowUid = StubMsg("Dec", sentMs = 1_796_000_000_000L, uid = 100L)

        val sorted = sortNewestFirst(
            items = listOf(julyHighUid, novMidUid, decLowUid),
            sentEpochMs = { it.sentMs },
            uid = { it.uid }
        )

        assertEquals(listOf("Dec", "Nov", "Jul"), sorted.map { it.label })
    }
}
