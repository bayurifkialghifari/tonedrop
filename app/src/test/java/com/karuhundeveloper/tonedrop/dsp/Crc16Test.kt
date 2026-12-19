package com.karuhundeveloper.tonedrop.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class Crc16Test {

    @Test
    fun standardCcittFalseVector() {
        val input = "123456789".encodeToByteArray()
        assertEquals(0x29B1, Crc16.compute(input))
    }

    @Test
    fun detectsSingleBitFlip() {
        val original = "tonedrop-secret-token".encodeToByteArray()
        val mutated = original.copyOf()
        mutated[5] = (mutated[5].toInt() xor 0x04).toByte()
        assertNotEquals(Crc16.compute(original), Crc16.compute(mutated))
    }
}
