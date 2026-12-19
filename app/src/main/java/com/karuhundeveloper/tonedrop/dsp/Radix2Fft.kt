package com.karuhundeveloper.tonedrop.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * In-place iterative Cooley-Tukey Radix-2 FFT with precomputed twiddle factors and Hann window.
 *
 * Pure Kotlin so both demodulation and JVM tests share the exact same transform.
 */
class Radix2Fft(val size: Int) {

    init {
        require(size >= 2 && (size and (size - 1)) == 0) {
            "FFT size must be a power of 2, got $size"
        }
    }

    private val half = size / 2
    private val bitReversed = IntArray(size)
    private val cosTable = DoubleArray(half)
    private val sinTable = DoubleArray(half)
    private val hannWindow = DoubleArray(size)

    init {
        val bits = Integer.numberOfTrailingZeros(size)
        for (i in 0 until size) {
            bitReversed[i] = Integer.reverse(i) ushr (32 - bits)
        }
        for (k in 0 until half) {
            val angle = -2.0 * PI * k / size
            cosTable[k] = cos(angle)
            sinTable[k] = sin(angle)
        }
        for (n in 0 until size) {
            hannWindow[n] = 0.5 * (1.0 - cos(2.0 * PI * n / (size - 1)))
        }
    }

    fun forward(real: DoubleArray, imag: DoubleArray) {
        transform(real, imag, inverse = false)
    }

    fun inverse(real: DoubleArray, imag: DoubleArray) {
        transform(real, imag, inverse = true)
        val invN = 1.0 / size
        for (i in 0 until size) {
            real[i] *= invN
            imag[i] *= invN
        }
    }

    /**
     * Computes power spectrum (re^2 + im^2) for a Hann-windowed real slice starting at [offset].
     * Writes the first `size / 2 + 1` bins into [outPower].
     */
    fun powerSpectrumWindowed(
        samples: FloatArray,
        offset: Int,
        outPower: DoubleArray,
        realBuf: DoubleArray = DoubleArray(size),
        imagBuf: DoubleArray = DoubleArray(size),
    ) {
        for (i in 0 until size) {
            realBuf[i] = samples[offset + i].toDouble() * hannWindow[i]
            imagBuf[i] = 0.0
        }
        forward(realBuf, imagBuf)
        val bins = size / 2 + 1
        for (k in 0 until bins) {
            val re = realBuf[k]
            val im = imagBuf[k]
            outPower[k] = re * re + im * im
        }
    }

    private fun transform(real: DoubleArray, imag: DoubleArray, inverse: Boolean) {
        for (i in 0 until size) {
            val j = bitReversed[i]
            if (j > i) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }

        val sign = if (inverse) -1.0 else 1.0
        var blockSize = 2
        while (blockSize <= size) {
            val halfBlock = blockSize / 2
            val step = size / blockSize
            var start = 0
            while (start < size) {
                var tableIdx = 0
                for (k in 0 until halfBlock) {
                    val wr = cosTable[tableIdx]
                    val wi = sinTable[tableIdx] * sign
                    val even = start + k
                    val odd = even + halfBlock

                    val tr = wr * real[odd] - wi * imag[odd]
                    val ti = wr * imag[odd] + wi * real[odd]

                    real[odd] = real[even] - tr
                    imag[odd] = imag[even] - ti
                    real[even] += tr
                    imag[even] += ti

                    tableIdx += step
                }
                start += blockSize
            }
            blockSize = blockSize shl 1
        }
    }
}
