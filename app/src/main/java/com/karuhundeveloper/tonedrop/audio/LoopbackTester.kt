package com.karuhundeveloper.tonedrop.audio

import com.karuhundeveloper.tonedrop.dsp.MfskDemodulator
import com.karuhundeveloper.tonedrop.dsp.MfskModulator
import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import com.karuhundeveloper.tonedrop.dsp.PacketCodec
import com.karuhundeveloper.tonedrop.dsp.RxResult
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs the real in-memory TX -> simulated noise + burst corruption -> RX DSP pipeline
 * so developers can inspect Reed-Solomon error correction and FFT metrics with one device.
 */
object LoopbackTester {

    suspend fun run(profile: ModemProfile): RxResult? = withContext(Dispatchers.Default) {
        val sampleJson = "{\"demo\":\"tonedrop\",\"mode\":\"${profile.prefKey}\",\"ok\":true}"
        val payload = sampleJson.encodeToByteArray()
        val tx = MfskModulator.modulateToFloats(payload, profile)

        val rng = Random(System.currentTimeMillis())
        val lead = 3_200
        val channel = FloatArray(lead + tx.size + 8_000) {
            (nextGaussian(rng) * 0.06).toFloat()
        }
        for (i in tx.indices) {
            channel[lead + i] += tx[i] * 0.65f
        }

        // Inject two short impulse bursts to demonstrate live Reed-Solomon byte recovery.
        val bodyStart = lead + ModemProfile.CHIRP_SAMPLES + ModemProfile.GAP_SAMPLES +
            (PacketCodec.HEADER_RS_BYTES * 2 + 8) * ModemProfile.SYMBOL_TOTAL_SAMPLES
        for (b in 0 until 2) {
            val pos = bodyStart + b * 12 * ModemProfile.SYMBOL_TOTAL_SAMPLES
            if (pos + ModemProfile.SYMBOL_FFT_SIZE < channel.size) {
                for (k in 0 until ModemProfile.SYMBOL_FFT_SIZE) {
                    channel[pos + k] = (nextGaussian(rng) * 0.85).toFloat()
                }
            }
        }

        var decoded: RxResult? = null
        val demod = MfskDemodulator(profile = profile) { result ->
            decoded = result
        }
        var cursor = 0
        val chunk = 1_536
        while (cursor < channel.size) {
            val len = minOf(chunk, channel.size - cursor)
            demod.processFloats(channel.copyOfRange(cursor, cursor + len), len)
            cursor += len
        }
        decoded
    }

    private fun nextGaussian(rng: Random): Double {
        val u1 = rng.nextDouble().coerceAtLeast(1e-12)
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
    }
}
