package com.rupeetrack.app.data.imap

import com.rupeetrack.app.data.prefs.ImapCredentials
import jakarta.mail.FetchProfile
import jakarta.mail.UIDFolder
import org.eclipse.angus.mail.imap.IMAPFolder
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
        assertEquals("15000", props.getProperty("mail.imaps.connectiontimeout"))
        assertEquals("30000", props.getProperty("mail.imaps.timeout"))
        assertEquals("15000", props.getProperty("mail.imaps.writetimeout"))
    }

    @Test
    fun `buildHdfcFetchProfile batches envelope uid full message and Message-ID header`() {
        val profile = client.buildHdfcFetchProfile()

        assertTrue(profile.contains(FetchProfile.Item.ENVELOPE))
        assertTrue(profile.contains(UIDFolder.FetchProfileItem.UID))
        assertTrue(profile.contains(IMAPFolder.FetchProfileItem.MESSAGE))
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

    @Test
    fun `orderCandidatesNewestFirst reverses ascending search results before chunking so December is in first batch`() {
        val ascendingSearchResults = (1..75).map { uid ->
            val month = when {
                uid <= 25 -> "Jul"
                uid <= 50 -> "Oct"
                else -> "Dec"
            }
            uid to month
        }

        val chunks = orderCandidatesNewestFirst(ascendingSearchResults).chunked(50)

        assertEquals(2, chunks.size)
        // First chunk of 50 starts at UID 75 (Dec) down to UID 26 (Oct)
        assertEquals(75, chunks[0].first().first)
        assertEquals("Dec", chunks[0].first().second)
        assertEquals(26, chunks[0].last().first)
        // Second chunk of 25 ends at UID 1 (Jul)
        assertEquals(25, chunks[1].first().first)
        assertEquals(1, chunks[1].last().first)
        assertEquals("Jul", chunks[1].last().second)
    }
}
