package com.karuhundeveloper.tonedrop.dsp

import kotlin.math.roundToLong

private const val SAMPLE_RATE_VALUE = 48_000
private const val SYMBOL_FFT_SIZE_VALUE = 1_024
private const val TONE_COUNT_VALUE = 16
private const val BIN_STEP_VALUE = 3
private const val BIN_WIDTH_VALUE = SAMPLE_RATE_VALUE.toDouble() / SYMBOL_FFT_SIZE_VALUE

/**
 * Acoustic modulation profile shared by modulator, demodulator, and UI duration estimates.
 *
 * Every tone sits on an exact integer FFT bin at 48 kHz (`Δf = 46.875 Hz`) spaced by 3 bins
 * (`140.625 Hz`) to maximize orthogonality and adjacent-bin rejection.
 */
enum class ModemProfile(
    val id: Int,
    val prefKey: String,
    val baseBin: Int,
) {
    /** Audible sci-fi / R2-D2 tones in the sweet spot of phone speakers (1,875 – 3,984 Hz). */
    AUDIBLE(id = 0, prefKey = "audible", baseBin = 40),

    /** Near-ultrasonic tones (17,250 – 19,359 Hz), well below the 24 kHz Nyquist limit. */
    ULTRASONIC(id = 1, prefKey = "ultrasonic", baseBin = 368),
    ;

    val toneBins: IntArray = IntArray(TONE_COUNT_VALUE) { nibble -> baseBin + nibble * BIN_STEP_VALUE }
    val lowFreqHz: Double = toneBins.first() * BIN_WIDTH_VALUE
    val highFreqHz: Double = toneBins.last() * BIN_WIDTH_VALUE

    /**
     * Exact total airtime (ms) for a UTF-8 payload of [payloadBytes] including preamble,
     * gap, RS header, RS body, CRC-16, and trailing silence.
     */
    fun estimateDurationMs(payloadBytes: Int): Long {
        val clamped = payloadBytes.coerceIn(0, MAX_PAYLOAD_BYTES)
        val headerSymbols = PacketCodec.HEADER_RS_BYTES * SYMBOLS_PER_BYTE
        val bodyBytes = clamped + PacketCodec.CRC_BYTES + PacketCodec.BODY_ECC_BYTES
        val bodySymbols = bodyBytes * SYMBOLS_PER_BYTE
        val totalSamples = CHIRP_SAMPLES +
            GAP_SAMPLES +
            (headerSymbols + bodySymbols) * SYMBOL_TOTAL_SAMPLES +
            TAIL_SAMPLES
        return (totalSamples * 1000.0 / SAMPLE_RATE).roundToLong()
    }

    companion object {
        const val SAMPLE_RATE = 48_000
        const val SYMBOL_FFT_SIZE = 1_024
        const val GUARD_SAMPLES = 256
        const val SYMBOL_TOTAL_SAMPLES = SYMBOL_FFT_SIZE + GUARD_SAMPLES // 1,280 (26.67 ms)
        const val RAMP_SAMPLES = 96 // 2 ms raised-cosine ramp at symbol edges

        const val TONE_COUNT = 16
        const val BIN_STEP = 3
        const val SYMBOLS_PER_BYTE = 2
        const val BIN_WIDTH_HZ = SAMPLE_RATE.toDouble() / SYMBOL_FFT_SIZE // 46.875 Hz

        const val CHIRP_SAMPLES = 4_096 // 85.33 ms
        const val GAP_SAMPLES = 3_072 // 64.00 ms
        const val TAIL_SAMPLES = 2_400 // 50.00 ms
        const val CORR_FFT_SIZE = 8_192
        const val CORR_HOP_SAMPLES = 4_096

        const val MAX_PAYLOAD_BYTES = 200
        const val PROTOCOL_VERSION = 1

        fun fromId(id: Int): ModemProfile? = entries.firstOrNull { it.id == id }
        fun fromPrefKey(key: String?): ModemProfile =
            entries.firstOrNull { it.prefKey == key } ?: AUDIBLE
    }
}
