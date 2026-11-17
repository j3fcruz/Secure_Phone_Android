package com.patronhubdevs.securephone.core.crypto

enum class PinViolation { TOO_SHORT, TOO_LONG, NON_DIGIT, REPEATED_DIGITS, SEQUENTIAL_DIGITS, COMMON_PIN }

object PinPolicy {
    const val MIN_LENGTH = 6
    const val MAX_LENGTH = 12
    private val common = setOf(
        "123456", "1234567", "12345678", "123456789", "000000", "111111", "121212", "112233", "123123",
        "654321", "696969", "159753", "123321", "202020", "111222", "789456", "147258", "112211", "131313",
    )

    fun validate(pin: CharArray): List<PinViolation> {
        val v = mutableListOf<PinViolation>()
        if (pin.size < MIN_LENGTH) v += PinViolation.TOO_SHORT
        if (pin.size > MAX_LENGTH) v += PinViolation.TOO_LONG
        if (pin.any { it !in '0'..'9' }) { v += PinViolation.NON_DIGIT; return v }
        if (pin.isNotEmpty() && pin.all { it == pin[0] }) v += PinViolation.REPEATED_DIGITS
        if (pin.size >= 3 && isSequential(pin)) v += PinViolation.SEQUENTIAL_DIGITS
        if (String(pin) in common) v += PinViolation.COMMON_PIN
        return v
    }

    private fun isSequential(p: CharArray): Boolean {
        val up = (1 until p.size).all { p[it] - p[it - 1] == 1 }
        val down = (1 until p.size).all { p[it - 1] - p[it] == 1 }
        return up || down
    }
}
