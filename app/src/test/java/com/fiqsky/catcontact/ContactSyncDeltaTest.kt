package com.fiqsky.catcontact

import com.fiqsky.catcontact.data.local.ContactSyncCache
import com.fiqsky.catcontact.data.model.LocalContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactSyncDeltaTest {

    @Test
    fun `computeDelta uploads only new or renamed contacts`() {
        val current = listOf(
            LocalContact("1", "Budi", "0811111111", "62811111111"),
            LocalContact("2", "Ani Baru", "0822222222", "62822222222"),
            LocalContact("3", "Citra", "0833333333", "62833333333")
        )
        val cached = mapOf(
            "62811111111" to "Budi",
            "62822222222" to "Ani Lama"
        )

        val delta = ContactSyncCache.computeDelta(current, cached)

        assertEquals(2, delta.size)
        assertEquals("62822222222", delta[0].normalizedNumber)
        assertEquals("62833333333", delta[1].normalizedNumber)
    }

    @Test
    fun `computeDelta returns empty when all contacts match cache within 60 chars`() {
        val longName = "A".repeat(75)
        val current = listOf(
            LocalContact("1", longName, "0811111111", "62811111111")
        )
        val cached = mapOf(
            "62811111111" to "A".repeat(60)
        )

        val delta = ContactSyncCache.computeDelta(current, cached)
        assertTrue(delta.isEmpty())
    }
}
