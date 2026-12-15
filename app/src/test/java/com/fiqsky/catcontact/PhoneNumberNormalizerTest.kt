package com.fiqsky.catcontact

import com.fiqsky.catcontact.util.PhoneNumberNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumberNormalizerTest {

    @Test
    fun `normalizes local 08 prefix to 628 and removes symbols`() {
        assertEquals("6281234567890", PhoneNumberNormalizer.normalize("0812-3456-7890"))
        assertEquals("6281234567890", PhoneNumberNormalizer.normalize("0812 3456 7890"))
        assertEquals("6281234567890", PhoneNumberNormalizer.normalize("(0812) 3456-7890"))
    }

    @Test
    fun `preserves existing 62 and other international country codes`() {
        assertEquals("6281234567890", PhoneNumberNormalizer.normalize("+62 812-3456-7890"))
        assertEquals("6281234567890", PhoneNumberNormalizer.normalize("6281234567890"))
        assertEquals("16502530000", PhoneNumberNormalizer.normalize("+1 (650) 253-0000"))
        assertEquals("6591234567", PhoneNumberNormalizer.normalize("+65 9123 4567"))
    }

    @Test
    fun `ignores short numbers, blank inputs, and USSD codes`() {
        assertNull(PhoneNumberNormalizer.normalize(null))
        assertNull(PhoneNumberNormalizer.normalize("   "))
        assertNull(PhoneNumberNormalizer.normalize("*888#"))
        assertNull(PhoneNumberNormalizer.normalize("#123*1#"))
        assertNull(PhoneNumberNormalizer.normalize("0812345")) // < 8 digits
        assertNull(PhoneNumberNormalizer.normalize("1234567")) // < 8 digits
    }

    @Test
    fun `validates contact display name`() {
        assertFalse(PhoneNumberNormalizer.isValidContactName(null))
        assertFalse(PhoneNumberNormalizer.isValidContactName("   "))
        assertTrue(PhoneNumberNormalizer.isValidContactName("Budi Santoso"))
    }
}
