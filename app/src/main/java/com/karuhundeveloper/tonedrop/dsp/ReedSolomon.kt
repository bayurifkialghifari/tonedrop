package com.karuhundeveloper.tonedrop.dsp

/**
 * Result of a successful Reed-Solomon decode.
 *
 * [data] contains the original message bytes (parity stripped), and [correctedErrors]
 * reports how many byte symbols were repaired.
 */
data class RsDecodeResult(
    val data: ByteArray,
    val correctedErrors: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RsDecodeResult) return false
        return correctedErrors == other.correctedErrors && data.contentEquals(other.data)
    }

    override fun hashCode(): Int = 31 * data.contentHashCode() + correctedErrors
}

/**
 * Systematic Reed-Solomon encoder and decoder over GF(2^8) (FCR = 0).
 *
 * Corrects up to `eccBytes / 2` arbitrary byte errors per codeword (max total codeword = 255).
 * Polynomials in encode use descending powers (`[highest ... constant]`); Berlekamp-Massey
 * and Forney use ascending powers (`[constant ... highest]`).
 */
class ReedSolomon(val eccBytes: Int) {

    init {
        require(eccBytes in 2..128 && eccBytes % 2 == 0) {
            "eccBytes must be an even number in 2..128, got $eccBytes"
        }
    }

    val maxCorrectableErrors: Int = eccBytes / 2

    private val generator: IntArray = buildGenerator(eccBytes)

    /**
     * Encodes [message] and returns a new array of length `message.size + eccBytes`.
     */
    fun encode(message: ByteArray): ByteArray {
        val total = message.size + eccBytes
        require(total <= 255) { "RS codeword length $total exceeds GF(2^8) limit of 255" }

        val work = IntArray(total)
        for (i in message.indices) {
            work[i] = message[i].toInt() and 0xFF
        }

        // Synthetic division by monic generator polynomial.
        for (i in message.indices) {
            val coef = work[i]
            if (coef != 0) {
                for (j in 1 until generator.size) {
                    work[i + j] = work[i + j] xor GaloisField.mul(generator[j], coef)
                }
            }
        }

        val out = ByteArray(total)
        System.arraycopy(message, 0, out, 0, message.size)
        for (i in 0 until eccBytes) {
            out[message.size + i] = work[message.size + i].toByte()
        }
        return out
    }

    /**
     * Decodes a received [codeword] of length `messageLen + eccBytes`.
     *
     * Returns `null` if more than [maxCorrectableErrors] byte errors occurred or if
     * syndromes remain non-zero after repair.
     */
    fun decode(codeword: ByteArray): RsDecodeResult? {
        val n = codeword.size
        if (n <= eccBytes || n > 255) return null

        val received = IntArray(n) { codeword[it].toInt() and 0xFF }
        val syndromes = computeSyndromes(received)
        if (syndromes.all { it == 0 }) {
            return RsDecodeResult(codeword.copyOf(n - eccBytes), correctedErrors = 0)
        }

        val errLoc = findErrorLocator(syndromes)
        val numErrors = errLoc.size - 1
        if (numErrors <= 0 || numErrors > maxCorrectableErrors) return null

        val errPositions = chienSearch(errLoc, n) ?: return null
        if (errPositions.size != numErrors) return null

        val errEval = findErrorEvaluator(syndromes, errLoc)
        val repaired = received.copyOf()

        for (pos in errPositions) {
            val power = n - 1 - pos
            val x = GaloisField.exp(power)
            val xInv = GaloisField.exp(-power)

            val numerator = GaloisField.mul(x, evalAscending(errEval, xInv))
            val denominator = evalFormalDerivative(errLoc, xInv)
            if (denominator == 0) return null

            val magnitude = GaloisField.div(numerator, denominator)
            repaired[pos] = repaired[pos] xor magnitude
        }

        // Verify the repaired codeword really satisfies every syndrome.
        if (computeSyndromes(repaired).any { it != 0 }) return null

        val data = ByteArray(n - eccBytes) { repaired[it].toByte() }
        return RsDecodeResult(data, correctedErrors = numErrors)
    }

    private fun computeSyndromes(received: IntArray): IntArray {
        val syndromes = IntArray(eccBytes)
        for (i in 0 until eccBytes) {
            val root = GaloisField.exp(i)
            var acc = 0
            for (byteVal in received) {
                acc = GaloisField.mul(acc, root) xor byteVal
            }
            syndromes[i] = acc
        }
        return syndromes
    }

    /**
     * Berlekamp-Massey algorithm producing Λ(x) in ascending powers:
     * Λ(x) = 1 + Λ_1 x + ... + Λ_ν x^ν.
     */
    private fun findErrorLocator(syndromes: IntArray): IntArray {
        var errLoc = intArrayOf(1)
        var oldLoc = intArrayOf(1)
        var lfsrLen = 0
        var shift = 1
        var prevDiscrepancy = 1

        for (i in 0 until eccBytes) {
            var discrepancy = syndromes[i]
            for (j in 1..lfsrLen) {
                if (j < errLoc.size) {
                    discrepancy = discrepancy xor GaloisField.mul(errLoc[j], syndromes[i - j])
                }
            }

            if (discrepancy == 0) {
                shift++
            } else {
                val temp = errLoc.copyOf()
                val scale = GaloisField.div(discrepancy, prevDiscrepancy)
                val needed = maxOf(errLoc.size, oldLoc.size + shift)
                val next = IntArray(needed)
                System.arraycopy(errLoc, 0, next, 0, errLoc.size)
                for (k in oldLoc.indices) {
                    next[k + shift] = next[k + shift] xor GaloisField.mul(scale, oldLoc[k])
                }
                errLoc = trimAscending(next)

                if (2 * lfsrLen <= i) {
                    lfsrLen = i + 1 - lfsrLen
                    oldLoc = temp
                    prevDiscrepancy = discrepancy
                    shift = 1
                } else {
                    shift++
                }
            }
        }
        return errLoc
    }

    private fun chienSearch(errLoc: IntArray, codewordLength: Int): List<Int>? {
        val expected = errLoc.size - 1
        val positions = ArrayList<Int>(expected)
        for (pos in 0 until codewordLength) {
            val power = codewordLength - 1 - pos
            val xInv = GaloisField.exp(-power)
            if (evalAscending(errLoc, xInv) == 0) {
                positions.add(pos)
            }
        }
        return if (positions.size == expected) positions else null
    }

    /**
     * Ω(x) = S(x) * Λ(x) mod x^eccBytes (ascending powers).
     */
    private fun findErrorEvaluator(syndromes: IntArray, errLoc: IntArray): IntArray {
        val omega = IntArray(eccBytes)
        for (i in 0 until eccBytes) {
            val s = syndromes[i]
            if (s == 0) continue
            for (j in errLoc.indices) {
                val deg = i + j
                if (deg < eccBytes) {
                    omega[deg] = omega[deg] xor GaloisField.mul(s, errLoc[j])
                }
            }
        }
        return omega
    }

    private fun evalAscending(poly: IntArray, x: Int): Int {
        var acc = 0
        for (i in poly.indices.reversed()) {
            acc = GaloisField.mul(acc, x) xor poly[i]
        }
        return acc
    }

    /**
     * In GF(2^m), even-degree terms vanish in the formal derivative:
     * Λ'(x) = Λ_1 + Λ_3 x^2 + Λ_5 x^4 + ...
     */
    private fun evalFormalDerivative(errLoc: IntArray, x: Int): Int {
        val x2 = GaloisField.mul(x, x)
        var acc = 0
        var pow = 1
        var i = 1
        while (i < errLoc.size) {
            acc = acc xor GaloisField.mul(errLoc[i], pow)
            pow = GaloisField.mul(pow, x2)
            i += 2
        }
        return acc
    }

    private fun trimAscending(poly: IntArray): IntArray {
        var last = poly.size - 1
        while (last > 0 && poly[last] == 0) last--
        return poly.copyOf(last + 1)
    }

    companion object {
        private fun buildGenerator(eccBytes: Int): IntArray {
            var gen = intArrayOf(1)
            for (i in 0 until eccBytes) {
                val factor = intArrayOf(1, GaloisField.exp(i))
                gen = mulDescending(gen, factor)
            }
            return gen
        }

        private fun mulDescending(a: IntArray, b: IntArray): IntArray {
            val out = IntArray(a.size + b.size - 1)
            for (i in a.indices) {
                if (a[i] == 0) continue
                for (j in b.indices) {
                    out[i + j] = out[i + j] xor GaloisField.mul(a[i], b[j])
                }
            }
            return out
        }
    }
}
