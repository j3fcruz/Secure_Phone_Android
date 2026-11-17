package com.patronhubdevs.securephone.core.common.t9

import java.text.Normalizer

/** T9 (phone keypad) matching for contact names. Pure and allocation-light. */
object T9 {
    private val groups = mapOf(
        '2' to "abc", '3' to "def", '4' to "ghi", '5' to "jkl",
        '6' to "mno", '7' to "pqrs", '8' to "tuv", '9' to "wxyz",
    )
    private val letterToDigit: Map<Char, Char> =
        buildMap { groups.forEach { (d, letters) -> letters.forEach { put(it, d) } } }

    private val diacritics = Regex("\\p{M}+")

    private fun fold(s: String): String =
        diacritics.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase()

    /** Letters -> keypad digits; digits kept; everything else becomes a separator (' '). */
    fun encodeTokens(name: String): List<String> {
        val tokens = ArrayList<String>()
        val cur = StringBuilder()
        for (ch in fold(name)) {
            val d = letterToDigit[ch] ?: if (ch in '0'..'9') ch else null
            if (d != null) cur.append(d) else if (cur.isNotEmpty()) { tokens += cur.toString(); cur.clear() }
        }
        if (cur.isNotEmpty()) tokens += cur.toString()
        return tokens
    }

    /** True when [query] (digits 2-9/0-1) is a prefix of any name word, or of the words joined. */
    fun matchesName(name: String, query: String): Boolean {
        if (query.isEmpty() || query.any { it !in '0'..'9' }) return false
        val tokens = encodeTokens(name)
        return tokens.any { it.startsWith(query) } || tokens.joinToString("").startsWith(query)
    }

    /** Pre-encoded form for large in-memory indexes. */
    fun matchesEncoded(tokens: List<String>, query: String): Boolean {
        if (query.isEmpty()) return false
        return tokens.any { it.startsWith(query) } || tokens.joinToString("").startsWith(query)
    }
}
