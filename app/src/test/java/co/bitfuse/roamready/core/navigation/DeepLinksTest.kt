package co.bitfuse.roamready.core.navigation

import co.bitfuse.roamready.core.testing.Contract
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinksTest {
    @Test
    fun `the token comes out of the API's invite url`() {
        val created = Contract.json.parseToJsonElement(Contract.text("invite_created.json")).jsonObject
        val url = created.getValue("url").jsonPrimitive.content // the server's own link format
        assertEquals("test-invite-token", DeepLinks.inviteTokenFrom(url))
        assertEquals("abc", DeepLinks.inviteTokenFrom("roamready://invite/abc/"))
    }

    @Test
    fun `anything else is not an invite`() {
        assertNull(DeepLinks.inviteTokenFrom("https://roamready.app/invite/abc"))
        assertNull(DeepLinks.inviteTokenFrom("roamready://invite/"))
        assertNull(DeepLinks.inviteTokenFrom(null))
    }

    @Test
    fun `a pasted link opens the same way a tapped one does`() {
        assertTrue(DeepLinks.openInvite("  roamready://invite/xyz  "))
        assertEquals("xyz", DeepLinks.inviteToken.value)
        DeepLinks.consumeInvite()
        assertFalse(DeepLinks.openInvite("hello"))
        assertNull(DeepLinks.inviteToken.value)
    }
}
