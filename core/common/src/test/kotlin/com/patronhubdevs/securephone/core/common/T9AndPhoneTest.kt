package com.patronhubdevs.securephone.core.common

import com.patronhubdevs.securephone.core.common.phone.PhoneNumbers
import com.patronhubdevs.securephone.core.common.t9.T9
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class T9AndPhoneTest {
    @Test fun t9MatchesWordPrefix() {
        assertTrue(T9.matchesName("Alice Johnson", "2542"))   // ALIC
        assertTrue(T9.matchesName("Alice Johnson", "5646"))   // JOHN (second word)
        assertFalse(T9.matchesName("Alice Johnson", "999"))
    }
    @Test fun t9FoldsDiacriticsAndCase() {
        assertTrue(T9.matchesName("Zoë Éclair", "963"))       // ZOE (Z=9 O=6 E=3)
        assertTrue(T9.matchesName("ÉCLAIR", "32524"))
    }
    @Test fun t9RejectsEmptyAndNonDigitQueries() {
        assertFalse(T9.matchesName("Bob", ""))
        assertFalse(T9.matchesName("Bob", "2a"))
    }
    @Test fun sanitizeKeepsDialableOnly() {
        assertEquals("+14155550123", PhoneNumbers.sanitizeDialable("+1 (415) 555-0123"))
        assertEquals("*123#", PhoneNumbers.sanitizeDialable("*123#"))
        assertEquals("1234", PhoneNumbers.sanitizeDialable("1+2+3+4"))      // '+' only leading
    }
    @Test fun sanitizeMapsNonAsciiDigits() {
        assertEquals("0123", PhoneNumbers.sanitizeDialable("\u0660\u0661\u0662\u0663")) // Arabic-Indic digits
    }
    @Test fun matchKeyIsFormatInsensitiveAndTruncated() {
        assertEquals(PhoneNumbers.matchKey("+1 415 555 0123"), PhoneNumbers.matchKey("(415) 555-0123"))
        assertEquals(10, PhoneNumbers.matchKey("+441234567890123").length)
        assertEquals("911", PhoneNumbers.matchKey("911"))
    }
    @Test fun inputEditing() {
        var s = ""
        "12*#".forEach { s = PhoneNumbers.append(s, it) }
        assertEquals("12*#", s)
        s = PhoneNumbers.deleteLast(s)
        assertEquals("12*", s)
        assertEquals("", PhoneNumbers.deleteLast(""))
        val long = "1".repeat(PhoneNumbers.MAX_DIAL_LENGTH)
        assertEquals(long, PhoneNumbers.append(long, '2'))
    }
    @Test fun plausibility() {
        assertTrue(PhoneNumbers.isPlausibleNumber("+1 415 555 0123"))
        assertFalse(PhoneNumbers.isPlausibleNumber("12"))
        assertFalse(PhoneNumbers.isPlausibleNumber("*123#"))
    }
}
