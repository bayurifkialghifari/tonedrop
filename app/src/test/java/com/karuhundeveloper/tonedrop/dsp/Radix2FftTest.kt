package com.karuhundeveloper.tonedrop.dsp

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Test

class Radix2FftTest {

    @Test
    fun detectsExactToneBinsForAudibleAndUltrasonic() {
        val fft = Radix2Fft(ModemProfile.SYMBOL_FFT_SIZE)
        val power = DoubleArray(ModemProfile.SYMBOL_FFT_SIZE / 2 + 1)

        for (profile in ModemProfile.entries) {
            for (nibble in 0 until ModemProfile.TONE_COUNT) {
                val expectedBin = profile.toneBins[nibble]
                val freqHz = expectedBin * ModemProfile.BIN_WIDTH_HZ
                val samples = FloatArray(ModemProfile.SYMBOL_FFT_SIZE) { n ->
                    sin(2.0 * PI * freqHz * n / ModemProfile.SAMPLE_RATE).toFloat()
                }

                fft.powerSpectrumWindowed(samples, 0, power)

                var peakBin = 0
                var peakPower = -1.0
                for (k in power.indices) {
                    if (power[k] > peakPower) {
                        peakPower = power[k]
                        peakBin = k
                    }
                }
                assertEquals(
                    "Profile $profile nibble $nibble expected bin $expectedBin",
                    expectedBin,
                    peakBin,
                )
            }
        }
    }
}
