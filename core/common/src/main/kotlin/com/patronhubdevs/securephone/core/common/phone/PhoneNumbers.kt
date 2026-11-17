package com.patronhubdevs.securephone.core.common.phone

/** Pure phone-number helpers. Region-aware formatting is delegated to the platform (PhoneNumberUtils). */
object PhoneNumbers {
    /** Number of trailing digits used for matching (mirrors the idea of Android's "min match"). */
    const val MATCH_DIGITS = 10
    const val MAX_DIAL_LENGTH = 40

    /** Keeps dialable characters: digits (any Unicode script mapped to ASCII), '*', '#', and a leading '+'. */
    fun sanitizeDialable(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) {
            when {
                ch == '*' || ch == '#' -> sb.append(ch)
                ch == '+' && sb.isEmpty() -> sb.append(ch)
                Character.isDigit(ch) -> sb.append(('0' + Character.digit(ch, 10)))
            }
            if (sb.length >= MAX_DIAL_LENGTH) break
        }
        return sb.toString()
    }

    fun digitsOnly(raw: String): String = sanitizeDialable(raw).filter { it in '0'..'9' }

    /** Stable key for equality/blocking: digits only, last [MATCH_DIGITS] digits. Empty if no digits. */
    fun matchKey(raw: String): String {
        val d = digitsOnly(raw)
        return if (d.length > MATCH_DIGITS) d.takeLast(MATCH_DIGITS) else d
    }

    fun isPlausibleNumber(raw: String): Boolean = digitsOnly(raw).length in 3..20 && !raw.any { it == '*' || it == '#' }

    /** Appends [ch] to [current] if allowed; returns the new input. */
    fun append(current: String, ch: Char): String =
        if (current.length >= MAX_DIAL_LENGTH) current else sanitizeDialable(current + ch)

    fun deleteLast(current: String): String = if (current.isEmpty()) current else current.dropLast(1)
}
