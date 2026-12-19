package com.karuhundeveloper.tonedrop.dsp

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class SpectrumFrame(
    /** Normalized bar heights (0..1) across the active profile's frequency band. */
    val bars: FloatArray,
    /** Normalized RMS amplitude of the latest audio chunk (0..1). */
    val rms: Float,
    /** True when a chirp preamble has been detected and symbol decoding is in progress. */
    val locked: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpectrumFrame) return false
        return rms == other.rms && locked == other.locked && bars.contentEquals(other.bars)
    }

    override fun hashCode(): Int = 31 * (31 * bars.contentHashCode() + rms.hashCode()) + locked.hashCode()
}

data class RxResult(
    val packet: DecodedPacket,
    val avgSnrDb: Double,
    val preambleScore: Double,
    val durationMs: Long,
)

/**
 * Streaming 16-FSK demodulator with band-limited FFT normalized cross-correlation preamble sync.
 *
 * Designed for 48 kHz mono input:
 * 1. In `SEARCHING`, runs an 8192-pt overlap-save FFT matched filter over `[minBin..maxBin]`
 *    with Parseval-exact local energy normalization so volume changes, polarity inversion,
 *    and out-of-band room noise do not break ultrasonic or audible detection.
 * 2. Once a preamble peaks above [PREAMBLE_THRESHOLD], waits one extra hop if the peak sits
 *    near the hop boundary so the true maximum is locked with sub-millisecond precision.
 * 3. Decodes the RS(7,3) header to obtain exact body length, then collects body symbols,
 *    computes real per-symbol SNR, repairs byte errors with RS(N+18, N+2), and checks CRC-16.
 */
class MfskDemodulator(
    val profile: ModemProfile,
    private val spectrumBarCount: Int = 24,
    private val onSpectrum: ((SpectrumFrame) -> Unit)? = null,
    private val onPacket: (RxResult) -> Unit,
) {

    private enum class State {
        SEARCHING,
        DECODING_HEADER,
        DECODING_BODY,
    }

    private val corrFft = Radix2Fft(ModemProfile.CORR_FFT_SIZE)
    private val symFft = Radix2Fft(ModemProfile.SYMBOL_FFT_SIZE)

    private val chirpTemplate = MfskModulator.buildChirpTemplate(profile)
    private val chirpConjReal = DoubleArray(ModemProfile.CORR_FFT_SIZE)
    private val chirpConjImag = DoubleArray(ModemProfile.CORR_FFT_SIZE)

    private val corrMinBin: Int
    private val corrMaxBin: Int

    // Reusable scratch buffers for zero-allocation steady-state audio loops.
    private val fftRe = DoubleArray(ModemProfile.CORR_FFT_SIZE)
    private val fftIm = DoubleArray(ModemProfile.CORR_FFT_SIZE)
    private val bandRe = DoubleArray(ModemProfile.CORR_FFT_SIZE)
    private val bandIm = DoubleArray(ModemProfile.CORR_FFT_SIZE)
    private val prodRe = DoubleArray(ModemProfile.CORR_FFT_SIZE)
    private val prodIm = DoubleArray(ModemProfile.CORR_FFT_SIZE)
    private val prefixEnergy = DoubleArray(ModemProfile.CORR_FFT_SIZE + 1)

    private val symPower = DoubleArray(ModemProfile.SYMBOL_FFT_SIZE / 2 + 1)
    private val symRe = DoubleArray(ModemProfile.SYMBOL_FFT_SIZE)
    private val symIm = DoubleArray(ModemProfile.SYMBOL_FFT_SIZE)

    // Sliding sample buffer anchored by absolute sample index [bufferStartSample].
    private var sampleBuf = FloatArray(ModemProfile.CORR_FFT_SIZE * 4)
    private var bufferStartSample = 0L
    private var bufferedCount = 0
    private var nextSearchStart = 0L

    private var state = State.SEARCHING
    private var pendingPeakSample = -1L
    private var pendingPeakScore = 0.0
    private var lockedPreambleScore = 0.0

    private var nextSymbolSample = 0L
    private var headerNibbles = IntArray(PacketCodec.HEADER_RS_BYTES * ModemProfile.SYMBOLS_PER_BYTE)
    private var headerNibbleCount = 0
    private var decodedHeader: DecodedHeader? = null
    private var bodyNibbles = IntArray(0)
    private var bodyNibbleCount = 0
    private var snrSumDb = 0.0
    private var snrCount = 0

    // Tracks latest chunk RMS for real UI feedback.
    private var lastRms = 0f

    init {
        val scale = ModemProfile.CORR_FFT_SIZE.toDouble() / ModemProfile.SYMBOL_FFT_SIZE
        val minSymBin = (profile.toneBins.first() - 3).coerceAtLeast(1)
        val maxSymBin = (profile.toneBins.last() + 3).coerceAtMost(ModemProfile.SYMBOL_FFT_SIZE / 2 - 1)
        corrMinBin = (minSymBin * scale).toInt().coerceAtLeast(1)
        corrMaxBin = (maxSymBin * scale).toInt().coerceAtMost(ModemProfile.CORR_FFT_SIZE / 2 - 1)

        // Precompute conjugate spectrum of the unit-norm chirp template (zero outside band).
        for (i in chirpTemplate.indices) {
            chirpConjReal[i] = chirpTemplate[i].toDouble()
        }
        corrFft.forward(chirpConjReal, chirpConjImag)
        val half = ModemProfile.CORR_FFT_SIZE / 2
        for (k in 0 until ModemProfile.CORR_FFT_SIZE) {
            val mirror = if (k <= half) k else ModemProfile.CORR_FFT_SIZE - k
            if (mirror in corrMinBin..corrMaxBin) {
                chirpConjImag[k] = -chirpConjImag[k]
            } else {
                chirpConjReal[k] = 0.0
                chirpConjImag[k] = 0.0
            }
        }
    }

    fun reset() {
        bufferStartSample = 0L
        bufferedCount = 0
        nextSearchStart = 0L
        state = State.SEARCHING
        pendingPeakSample = -1L
        pendingPeakScore = 0.0
        lockedPreambleScore = 0.0
        headerNibbleCount = 0
        decodedHeader = null
        bodyNibbleCount = 0
        snrSumDb = 0.0
        snrCount = 0
        lastRms = 0f
    }

    /** Feeds 16-bit PCM samples from Android `AudioRecord`. */
    fun processPcm16(samples: ShortArray, count: Int = samples.size) {
        if (count <= 0) return
        val floats = FloatArray(count) { samples[it] / 32768f }
        processFloats(floats, count)
    }

    /** Feeds normalized float samples in `[-1, 1]`. */
    fun processFloats(samples: FloatArray, count: Int = samples.size) {
        if (count <= 0) return
        lastRms = computeRms(samples, count)
        appendSamples(samples, count)
        advance()
    }

    private fun advance() {
        var progressed = true
        while (progressed) {
            progressed = when (state) {
                State.SEARCHING -> trySearchPreamble()
                State.DECODING_HEADER -> tryDecodeHeader()
                State.DECODING_BODY -> tryDecodeBody()
            }
        }
        compactBuffer()
    }

    private fun trySearchPreamble(): Boolean {
        val winSize = ModemProfile.CORR_FFT_SIZE
        val hop = ModemProfile.CORR_HOP_SAMPLES
        val availableEnd = bufferStartSample + bufferedCount

        if (nextSearchStart + winSize > availableEnd) {
            return false
        }

        val relStart = (nextSearchStart - bufferStartSample).toInt()
        for (i in 0 until winSize) {
            fftRe[i] = sampleBuf[relStart + i].toDouble()
            fftIm[i] = 0.0
        }
        corrFft.forward(fftRe, fftIm)

        // Emit real band spectrum bars derived straight from the FFT magnitudes.
        emitSpectrumFromCorrFft()

        val half = winSize / 2
        for (k in 0 until winSize) {
            val mirror = if (k <= half) k else winSize - k
            if (mirror in corrMinBin..corrMaxBin) {
                val xr = fftRe[k]
                val xi = fftIm[k]
                val cr = chirpConjReal[k]
                val ci = chirpConjImag[k]
                bandRe[k] = xr
                bandIm[k] = xi
                prodRe[k] = xr * cr - xi * ci
                prodIm[k] = xr * ci + xi * cr
            } else {
                bandRe[k] = 0.0
                bandIm[k] = 0.0
                prodRe[k] = 0.0
                prodIm[k] = 0.0
            }
        }

        corrFft.inverse(bandRe, bandIm)
        corrFft.inverse(prodRe, prodIm)

        prefixEnergy[0] = 0.0
        for (i in 0 until winSize) {
            val v = bandRe[i]
            prefixEnergy[i + 1] = prefixEnergy[i] + v * v
        }

        val chirpLen = ModemProfile.CHIRP_SAMPLES
        var bestLag = -1
        var bestScore = 0.0
        for (lag in 0..hop) {
            val energy = prefixEnergy[lag + chirpLen] - prefixEnergy[lag]
            if (energy < MIN_BAND_ENERGY) continue
            val score = abs(prodRe[lag]) / sqrt(energy)
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }

        val windowOrigin = nextSearchStart
        nextSearchStart += hop

        // Confirm peak across one extra hop so boundary peaks always pick the true global max.
        if (bestLag >= 0 && bestScore >= PREAMBLE_THRESHOLD) {
            val candidateSample = windowOrigin + bestLag
            if (pendingPeakSample < 0L || bestScore > pendingPeakScore) {
                pendingPeakSample = candidateSample
                pendingPeakScore = bestScore
            }
            if (bestLag < hop - BOUNDARY_MARGIN_SAMPLES && candidateSample == pendingPeakSample) {
                lockAt(pendingPeakSample, pendingPeakScore)
                return true
            }
            return true
        }

        if (pendingPeakSample >= 0L) {
            lockAt(pendingPeakSample, pendingPeakScore)
            return true
        }

        return true
    }

    private fun lockAt(chirpStartSample: Long, score: Double) {
        lockedPreambleScore = score
        pendingPeakSample = -1L
        pendingPeakScore = 0.0
        nextSymbolSample = chirpStartSample + ModemProfile.CHIRP_SAMPLES + ModemProfile.GAP_SAMPLES
        headerNibbleCount = 0
        decodedHeader = null
        bodyNibbleCount = 0
        snrSumDb = 0.0
        snrCount = 0
        state = State.DECODING_HEADER
    }

    private fun tryDecodeHeader(): Boolean {
        val availableEnd = bufferStartSample + bufferedCount
        if (nextSymbolSample + ModemProfile.SYMBOL_FFT_SIZE > availableEnd) {
            return false
        }

        val offset = (nextSymbolSample - bufferStartSample).toInt()
        val (nibble, snrDb) = demodulateSymbol(offset)
        headerNibbles[headerNibbleCount++] = nibble
        snrSumDb += snrDb
        snrCount++
        nextSymbolSample += ModemProfile.SYMBOL_TOTAL_SAMPLES

        if (headerNibbleCount == headerNibbles.size) {
            val headerBytes = nibblesToBytes(headerNibbles, headerNibbleCount)
            val header = PacketCodec.decodeHeader(headerBytes)
            if (header == null || header.profile != profile) {
                // False trigger or unrecoverable header: resume searching just after the bad start.
                val resumeAt = nextSymbolSample - headerNibbles.size * ModemProfile.SYMBOL_TOTAL_SAMPLES
                resumeSearching(max(resumeAt, bufferStartSample))
                return true
            }
            decodedHeader = header
            val bodyBytes = PacketCodec.bodyRsLength(header.payloadBytes)
            bodyNibbles = IntArray(bodyBytes * ModemProfile.SYMBOLS_PER_BYTE)
            bodyNibbleCount = 0
            state = State.DECODING_BODY
        }
        return true
    }

    private fun tryDecodeBody(): Boolean {
        val header = decodedHeader ?: run {
            resumeSearching(nextSymbolSample)
            return true
        }
        val availableEnd = bufferStartSample + bufferedCount
        if (nextSymbolSample + ModemProfile.SYMBOL_FFT_SIZE > availableEnd) {
            return false
        }

        val offset = (nextSymbolSample - bufferStartSample).toInt()
        val (nibble, snrDb) = demodulateSymbol(offset)
        bodyNibbles[bodyNibbleCount++] = nibble
        snrSumDb += snrDb
        snrCount++
        nextSymbolSample += ModemProfile.SYMBOL_TOTAL_SAMPLES

        if (bodyNibbleCount == bodyNibbles.size) {
            val bodyBytes = nibblesToBytes(bodyNibbles, bodyNibbleCount)
            val packet = PacketCodec.decodeBody(header, bodyBytes)
            if (packet != null) {
                val avgSnr = if (snrCount > 0) snrSumDb / snrCount else 0.0
                onPacket(
                    RxResult(
                        packet = packet,
                        avgSnrDb = avgSnr,
                        preambleScore = lockedPreambleScore,
                        durationMs = profile.estimateDurationMs(packet.payload.size),
                    ),
                )
            }
            resumeSearching(nextSymbolSample)
        }
        return true
    }

    private fun resumeSearching(fromSample: Long) {
        state = State.SEARCHING
        pendingPeakSample = -1L
        pendingPeakScore = 0.0
        decodedHeader = null
        headerNibbleCount = 0
        bodyNibbleCount = 0
        nextSearchStart = max(fromSample, bufferStartSample)
    }

    private fun demodulateSymbol(offset: Int): Pair<Int, Double> {
        symFft.powerSpectrumWindowed(sampleBuf, offset, symPower, symRe, symIm)
        val toneBins = profile.toneBins

        var bestNibble = 0
        var bestPower = -1.0
        var otherSum = 0.0
        val bandMagnitudes = FloatArray(ModemProfile.TONE_COUNT)

        for (n in 0 until ModemProfile.TONE_COUNT) {
            val bin = toneBins[n]
            // Sum tiny ±1 neighbor energy to absorb slight frequency offsets.
            val p = symPower[bin] + 0.25 * (symPower[bin - 1] + symPower[bin + 1])
            bandMagnitudes[n] = sqrt(p).toFloat()
            otherSum += p
            if (p > bestPower) {
                bestPower = p
                bestNibble = n
            }
        }

        val noiseMean = ((otherSum - bestPower) / (ModemProfile.TONE_COUNT - 1)).coerceAtLeast(1e-12)
        val snrDb = 10.0 * log10((bestPower / noiseMean).coerceAtLeast(1e-12))

        onSpectrum?.let { callback ->
            val maxMag = bandMagnitudes.maxOrNull()?.coerceAtLeast(1e-6f) ?: 1f
            val bars = FloatArray(spectrumBarCount) { i ->
                val src = (i * ModemProfile.TONE_COUNT) / spectrumBarCount
                (bandMagnitudes[src] / maxMag).coerceIn(0f, 1f)
            }
            callback(SpectrumFrame(bars = bars, rms = lastRms, locked = true))
        }

        return bestNibble to snrDb
    }

    private fun emitSpectrumFromCorrFft() {
        val callback = onSpectrum ?: return
        val span = (corrMaxBin - corrMinBin + 1).coerceAtLeast(1)
        val raw = FloatArray(spectrumBarCount)
        var maxMag = 1e-6f
        for (b in 0 until spectrumBarCount) {
            val startBin = corrMinBin + (b * span) / spectrumBarCount
            val endBin = (corrMinBin + ((b + 1) * span) / spectrumBarCount).coerceAtLeast(startBin + 1)
            var peak = 0.0
            for (k in startBin until endBin.coerceAtMost(corrMaxBin + 1)) {
                val m = sqrt(fftRe[k] * fftRe[k] + fftIm[k] * fftIm[k])
                if (m > peak) peak = m
            }
            val f = peak.toFloat()
            raw[b] = f
            if (f > maxMag) maxMag = f
        }
        // Gentle floor keeps ambient silence near zero instead of amplifying thermal noise.
        val scale = max(maxMag, 6.0f)
        for (b in 0 until spectrumBarCount) {
            raw[b] = (raw[b] / scale).coerceIn(0f, 1f)
        }
        callback(SpectrumFrame(bars = raw, rms = lastRms, locked = false))
    }

    private fun nibblesToBytes(nibbles: IntArray, count: Int): ByteArray {
        val out = ByteArray(count / 2)
        for (i in out.indices) {
            val hi = nibbles[i * 2] and 0x0F
            val lo = nibbles[i * 2 + 1] and 0x0F
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun appendSamples(samples: FloatArray, count: Int) {
        val required = bufferedCount + count
        if (required > sampleBuf.size) {
            val newSize = max(required, sampleBuf.size * 2)
            sampleBuf = sampleBuf.copyOf(newSize)
        }
        System.arraycopy(samples, 0, sampleBuf, bufferedCount, count)
        bufferedCount += count
    }

    private fun compactBuffer() {
        val keepFrom = when (state) {
            State.SEARCHING -> {
                val earliest = if (pendingPeakSample >= 0L) {
                    minOf(nextSearchStart, pendingPeakSample)
                } else {
                    nextSearchStart
                }
                earliest
            }
            State.DECODING_HEADER, State.DECODING_BODY -> nextSymbolSample
        }
        val drop = (keepFrom - bufferStartSample).toInt()
        if (drop > 0) {
            if (drop <= bufferedCount) {
                val remaining = bufferedCount - drop
                System.arraycopy(sampleBuf, drop, sampleBuf, 0, remaining)
                bufferedCount = remaining
                bufferStartSample += drop
            } else {
                // Never advance bufferStartSample past the actual next incoming sample.
                bufferStartSample += bufferedCount
                bufferedCount = 0
            }
        }
    }

    private fun computeRms(samples: FloatArray, count: Int): Float {
        var sum = 0.0
        for (i in 0 until count) {
            val v = samples[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / count).toFloat().coerceIn(0f, 1f)
    }

    companion object {
        const val PREAMBLE_THRESHOLD = 0.42
        private const val MIN_BAND_ENERGY = 1e-4
        private const val BOUNDARY_MARGIN_SAMPLES = 256
    }
}
