package com.karuhundeveloper.tonedrop.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketCodecTest {

    @Test
    fun roundTripVariousPayloads() {
        val samples = listOf(
            "A",
            "849201",
            "{\"ssid\":\"KopiKenangan\",\"pass\":\"eskopisusu\"}",
            "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIMockKeyForTestingOnly user@laptop",
            "Halo dunia! 🔊🚀",
            "x".repeat(ModemProfile.MAX_PAYLOAD_BYTES),
        )

        for (profile in ModemProfile.entries) {
            for (text in samples) {
                val raw = text.encodeToByteArray()
                val encoded = PacketCodec.encode(raw, profile)
                val decoded = PacketCodec.decodeCombined(encoded.toCombinedBytes())
                assertNotNull(decoded)
                assertTrue(decoded!!.crcOk)
                assertEquals(profile, decoded.profile)
                assertEquals(0, decoded.totalErrorsCorrected)
                assertArrayEquals(raw, decoded.payload)
            }
        }
    }

    @Test
    fun repairsHeaderAndBodyErrors() {
        val raw = "{\"api_token\":\"td_live_99a8b7c6\"}".encodeToByteArray()
        val encoded = PacketCodec.encode(raw, ModemProfile.AUDIBLE)
        val combined = encoded.toCombinedBytes()

        // Corrupt 1 header byte and 5 body bytes.
        combined[2] = (combined[2].toInt() xor 0x33).toByte()
        combined[10] = (combined[10].toInt() xor 0xFF).toByte()
        combined[15] = (combined[15].toInt() xor 0x0F).toByte()
        combined[22] = (combined[22].toInt() xor 0x80).toByte()
        combined[29] = (combined[29].toInt() xor 0x55).toByte()
        combined[combined.lastIndex] = (combined[combined.lastIndex].toInt() xor 0xAA).toByte()

        val decoded = PacketCodec.decodeCombined(combined)
        assertNotNull(decoded)
        assertEquals(1, decoded!!.headerErrorsCorrected)
        assertEquals(5, decoded.bodyErrorsCorrected)
        assertArrayEquals(raw, decoded.payload)
    }

    @Test
    fun rejectsCorruptHeaderAndTruncatedBody() {
        val encoded = PacketCodec.encode("hello".encodeToByteArray(), ModemProfile.AUDIBLE)
        val combined = encoded.toCombinedBytes()

        // Truncated.
        assertNull(PacketCodec.decodeCombined(combined.copyOf(combined.size - 1)))

        // Bad header beyond RS(7,3) capacity (3 bytes corrupted).
        val badHeader = combined.copyOf()
        badHeader[0] = (badHeader[0].toInt() xor 0xFF).toByte()
        badHeader[1] = (badHeader[1].toInt() xor 0xFF).toByte()
        badHeader[2] = (badHeader[2].toInt() xor 0xFF).toByte()
        assertNull(PacketCodec.decodeCombined(badHeader))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedPayload() {
        PacketCodec.encode(ByteArray(ModemProfile.MAX_PAYLOAD_BYTES + 1), ModemProfile.AUDIBLE)
    }
}
