package com.karuhundeveloper.tonedrop.dsp

/**
 * Galois Field GF(2^8) with primitive polynomial x^8 + x^4 + x^3 + x^2 + 1 (0x11D).
 *
 * Pure Kotlin (no Android imports) so all error-correction code stays JVM unit-testable.
 */
object GaloisField {
    private const val PRIMITIVE_POLY = 0x11D
    const val SIZE = 256
    private const val MAX_ORDER = 255

    private val expTable = IntArray(SIZE * 2)
    private val logTable = IntArray(SIZE)

    init {
        var x = 1
        for (i in 0 until MAX_ORDER) {
            expTable[i] = x
            logTable[x] = i
            x = x shl 1
            if (x and SIZE != 0) {
                x = x xor PRIMITIVE_POLY
            }
        }
        // Duplicate the table so multiplication/division never need modulo on hot paths.
        for (i in MAX_ORDER until expTable.size) {
            expTable[i] = expTable[i - MAX_ORDER]
        }
    }

    fun exp(power: Int): Int {
        val normalized = ((power % MAX_ORDER) + MAX_ORDER) % MAX_ORDER
        return expTable[normalized]
    }

    fun log(value: Int): Int {
        require(value in 1 until SIZE) { "log(0) is undefined in GF(2^8)" }
        return logTable[value]
    }

    fun add(a: Int, b: Int): Int = a xor b

    fun mul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return expTable[logTable[a] + logTable[b]]
    }

    fun div(a: Int, b: Int): Int {
        require(b != 0) { "Division by zero in GF(2^8)" }
        if (a == 0) return 0
        return expTable[logTable[a] + MAX_ORDER - logTable[b]]
    }

    fun inverse(value: Int): Int {
        require(value != 0) { "inverse(0) is undefined in GF(2^8)" }
        return expTable[MAX_ORDER - logTable[value]]
    }
}
