package com.karuhundeveloper.tonedrop.dsp

import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReedSolomonTest {

    @Test
    fun galoisFieldIdentities() {
        for (a in 1 until 256) {
            assertEquals(1, GaloisField.mul(a, GaloisField.inverse(a)))
            assertEquals(a, GaloisField.div(GaloisField.mul(a, 73), 73))
            assertEquals(0, GaloisField.add(a, a))
        }
        assertEquals(0, GaloisField.mul(0, 123))
        assertEquals(0, GaloisField.div(0, 123))
    }

    @Test
    fun roundTripWithoutErrors() {
        val rs = ReedSolomon(eccBytes = 16)
        val payload = "{\"ssid\":\"Warkop\",\"pass\":\"kopisusu123\"}".encodeToByteArray()
        val encoded = rs.encode(payload)
        assertEquals(payload.size + 16, encoded.size)

        val decoded = rs.decode(encoded)
        assertNotNull(decoded)
        assertArrayEquals(payload, decoded!!.data)
        assertEquals(0, decoded.correctedErrors)
    }

    @Test
    fun correctsUpToMaxErrorsForBodyAndHeader() {
        val rng = Random(42)

        // Header RS(7, 3) -> corrects up to 2 byte errors.
        val headerRs = ReedSolomon(eccBytes = 4)
        repeat(50) {
            val msg = ByteArray(3) { rng.nextInt(256).toByte() }
            val codeword = headerRs.encode(msg)
            val positions = (0 until codeword.size).shuffled(rng).take(2)
            for (pos in positions) {
                codeword[pos] = (codeword[pos].toInt() xor (1 + rng.nextInt(255))).toByte()
            }
            val result = headerRs.decode(codeword)
            assertNotNull("Expected RS(7,3) to fix 2 errors at $positions", result)
            assertArrayEquals(msg, result!!.data)
            assertEquals(2, result.correctedErrors)
        }

        // Body RS(N+16, N) -> corrects up to 8 byte errors including edges.
        val bodyRs = ReedSolomon(eccBytes = 16)
        val edgePayload = ByteArray(120) { (it * 7 + 13).toByte() }
        val edgeCodeword = bodyRs.encode(edgePayload)
        val edgePositions = listOf(0, 1, 15, 42, 77, 119, edgeCodeword.size - 2, edgeCodeword.size - 1)
        for (pos in edgePositions) {
            edgeCodeword[pos] = (edgeCodeword[pos].toInt() xor 0x5A).toByte()
        }
        val edgeDecoded = bodyRs.decode(edgeCodeword)
        assertNotNull(edgeDecoded)
        assertArrayEquals(edgePayload, edgeDecoded!!.data)
        assertEquals(8, edgeDecoded.correctedErrors)
    }

    @Test
    fun rejectsUncorrectableErrors() {
        val rs = ReedSolomon(eccBytes = 16)
        val payload = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIMockKeyData".encodeToByteArray()
        val codeword = rs.encode(payload)
        // Corrupt 10 bytes (> maxCorrectableErrors = 8).
        for (i in 0 until 10) {
            codeword[i * 3] = (codeword[i * 3].toInt() xor 0xFF).toByte()
        }
        val decoded = rs.decode(codeword)
        assertNull(decoded)
    }
}
