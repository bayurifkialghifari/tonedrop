package com.karuhundeveloper.tonedrop.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MfskModemLoopbackTest {

    @Test
    fun cleanRoundTripWithRandomOffsetsBothProfiles() {
        val payload = "{\"ssid\":\"Cafe\",\"pass\":\"kopi123\"}".encodeToByteArray()
        for (profile in ModemProfile.entries) {
            for (lead in listOf(0, 137, 2500, 6100, 11000)) {
                val tx = MfskModulator.modulateToFloats(payload, profile)
                val channel = FloatArray(lead + tx.size + 8000)
                System.arraycopy(tx, 0, channel, lead, tx.size)

                val received = feedChunks(profile, channel, chunkSize = 1024)
                assertEquals("Profile $profile lead=$lead", 1, received.size)
                assertEquals(payload.decodeToString(), received[0].packet.payload.decodeToString())
                assertTrue(received[0].packet.crcOk)
                assertTrue(received[0].avgSnrDb > 20.0)
                assertTrue(received[0].preambleScore > 0.85)
            }
        }
    }

    @Test
    fun survivesLowVolumeAndPolarityInversion() {
        val payload = "OTP:482910".encodeToByteArray()
        val tx = MfskModulator.modulateToFloats(payload, ModemProfile.AUDIBLE)
        val channel = FloatArray(3000 + tx.size + 6000)
        for (i in tx.indices) {
            // 8% volume + inverted speaker polarity.
            channel[3000 + i] = -tx[i] * 0.08f
        }
        val received = feedChunks(ModemProfile.AUDIBLE, channel, chunkSize = 960)
        assertEquals(1, received.size)
        assertEquals("OTP:482910", received[0].packet.payload.decodeToString())
    }

    @Test
    fun survivesWhiteNoiseAndBurstErrorsViaReedSolomon() {
        val payload = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIToneDropDemo user@box".encodeToByteArray()
        val rng = Random(1234)
        for (profile in ModemProfile.entries) {
            val tx = MfskModulator.modulateToFloats(payload, profile)
            val lead = 4200
            val channel = FloatArray(lead + tx.size + 8000) {
                nextGaussian(rng).toFloat() * 0.08f
            }
            for (i in tx.indices) {
                channel[lead + i] += tx[i] * 0.55f
            }
            // Inject 3 short impulse bursts (simulating cough/tap) inside body symbols.
            val bodyStart = lead + ModemProfile.CHIRP_SAMPLES + ModemProfile.GAP_SAMPLES +
                (PacketCodec.HEADER_RS_BYTES * 2 + 12) * ModemProfile.SYMBOL_TOTAL_SAMPLES
            for (b in 0 until 3) {
                val burstPos = bodyStart + b * 14 * ModemProfile.SYMBOL_TOTAL_SAMPLES
                for (k in 0 until ModemProfile.SYMBOL_FFT_SIZE) {
                    channel[burstPos + k] = (nextGaussian(rng) * 0.9).toFloat()
                }
            }

            val received = feedChunks(profile, channel, chunkSize = 1536)
            assertEquals("Expected recovery for $profile", 1, received.size)
            assertEquals(payload.decodeToString(), received[0].packet.payload.decodeToString())
            assertTrue(
                "Expected RS to fix burst errors for $profile",
                received[0].packet.totalErrorsCorrected > 0,
            )
        }
    }

    @Test
    fun survivesFiftyPpmClockDrift() {
        val payload = "api_token=td_demo_0123456789abcdef0123456789".encodeToByteArray()
        val tx = MfskModulator.modulateToFloats(payload, ModemProfile.ULTRASONIC)
        val driftRatio = 1.0 + 50e-6 // +50 ppm crystal mismatch
        val outLen = (tx.size / driftRatio).toInt()
        val lead = 3500
        val channel = FloatArray(lead + outLen + 8000)
        for (i in 0 until outLen) {
            val src = i * driftRatio
            val idx = src.toInt()
            if (idx + 1 < tx.size) {
                val frac = (src - idx).toFloat()
                channel[lead + i] = tx[idx] * (1f - frac) + tx[idx + 1] * frac
            }
        }
        val received = feedChunks(ModemProfile.ULTRASONIC, channel, chunkSize = 1280)
        assertEquals(1, received.size)
        assertEquals(payload.decodeToString(), received[0].packet.payload.decodeToString())
    }

    @Test
    fun producesNoFalsePositivesOnSilenceOrNoise() {
        val rng = Random(99)
        val noise = FloatArray(ModemProfile.SAMPLE_RATE * 3) {
            (nextGaussian(rng) * 0.25).toFloat()
        }
        for (profile in ModemProfile.entries) {
            val received = feedChunks(profile, noise, chunkSize = 1024)
            assertTrue("Expected zero false decodes on noise for $profile", received.isEmpty())
        }
    }

    private fun feedChunks(
        profile: ModemProfile,
        signal: FloatArray,
        chunkSize: Int,
    ): List<RxResult> {
        val results = mutableListOf<RxResult>()
        val demod = MfskDemodulator(profile = profile) { results.add(it) }
        var pos = 0
        while (pos < signal.size) {
            val len = minOf(chunkSize, signal.size - pos)
            val chunk = signal.copyOfRange(pos, pos + len)
            demod.processFloats(chunk, len)
            pos += len
        }
        return results
    }

    private fun nextGaussian(rng: Random): Double {
        val u1 = rng.nextDouble().coerceAtLeast(1e-12)
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
    }
}
