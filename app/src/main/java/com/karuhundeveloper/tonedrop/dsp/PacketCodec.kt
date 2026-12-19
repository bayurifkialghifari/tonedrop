package com.karuhundeveloper.tonedrop.dsp

/**
 * Wire format for ToneDrop acoustic frames.
 *
 * Frame layout:
 * - Header (3 bytes + 4 RS ECC = 7 bytes): `[version(4b)|profile(4b), payloadLen, headerXor]`
 * - Body   (payload + 2 CRC + 16 RS ECC): `[payload (1..200B), crcHi, crcLo, rsEcc (16B)]`
 *
 * Separating a tiny RS(7,3) header lets the demodulator determine the exact body length
 * reliably before waiting for the variable-length body symbols.
 */
data class EncodedFrame(
    val headerRs: ByteArray,
    val bodyRs: ByteArray,
    val profile: ModemProfile,
    val payloadBytes: Int,
) {
    val totalFrameBytes: Int = headerRs.size + bodyRs.size

    fun toCombinedBytes(): ByteArray = headerRs + bodyRs

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncodedFrame) return false
        return profile == other.profile &&
            payloadBytes == other.payloadBytes &&
            headerRs.contentEquals(other.headerRs) &&
            bodyRs.contentEquals(other.bodyRs)
    }

    override fun hashCode(): Int =
        31 * (31 * headerRs.contentHashCode() + bodyRs.contentHashCode()) + payloadBytes
}

data class DecodedHeader(
    val profile: ModemProfile,
    val payloadBytes: Int,
    val errorsCorrected: Int,
)

data class DecodedPacket(
    val payload: ByteArray,
    val profile: ModemProfile,
    val headerErrorsCorrected: Int,
    val bodyErrorsCorrected: Int,
    val crcOk: Boolean,
    val frameBytes: Int,
) {
    val totalErrorsCorrected: Int = headerErrorsCorrected + bodyErrorsCorrected

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedPacket) return false
        return profile == other.profile &&
            headerErrorsCorrected == other.headerErrorsCorrected &&
            bodyErrorsCorrected == other.bodyErrorsCorrected &&
            crcOk == other.crcOk &&
            frameBytes == other.frameBytes &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int =
        31 * (31 * payload.contentHashCode() + headerErrorsCorrected) + bodyErrorsCorrected
}

object PacketCodec {
    const val HEADER_DATA_BYTES = 3
    const val HEADER_ECC_BYTES = 4
    const val HEADER_RS_BYTES = HEADER_DATA_BYTES + HEADER_ECC_BYTES // 7

    const val CRC_BYTES = 2
    const val BODY_ECC_BYTES = 16

    private const val HEADER_XOR_SALT = 0xA5

    private val headerRs = ReedSolomon(HEADER_ECC_BYTES)
    private val bodyRs = ReedSolomon(BODY_ECC_BYTES)

    fun bodyRsLength(payloadBytes: Int): Int = payloadBytes + CRC_BYTES + BODY_ECC_BYTES

    fun encode(payload: ByteArray, profile: ModemProfile): EncodedFrame {
        require(payload.isNotEmpty()) { "Payload cannot be empty" }
        require(payload.size <= ModemProfile.MAX_PAYLOAD_BYTES) {
            "Payload size ${payload.size} exceeds max ${ModemProfile.MAX_PAYLOAD_BYTES} bytes"
        }

        val verProfile = ((ModemProfile.PROTOCOL_VERSION and 0x0F) shl 4) or (profile.id and 0x0F)
        val lenByte = payload.size and 0xFF
        val headerXor = verProfile xor lenByte xor HEADER_XOR_SALT

        val headerData = byteArrayOf(
            verProfile.toByte(),
            lenByte.toByte(),
            headerXor.toByte(),
        )
        val encodedHeader = headerRs.encode(headerData)

        val crc = Crc16.compute(payload)
        val bodyData = ByteArray(payload.size + CRC_BYTES)
        System.arraycopy(payload, 0, bodyData, 0, payload.size)
        bodyData[payload.size] = ((crc ushr 8) and 0xFF).toByte()
        bodyData[payload.size + 1] = (crc and 0xFF).toByte()
        val encodedBody = bodyRs.encode(bodyData)

        return EncodedFrame(
            headerRs = encodedHeader,
            bodyRs = encodedBody,
            profile = profile,
            payloadBytes = payload.size,
        )
    }

    fun decodeHeader(encodedHeader: ByteArray): DecodedHeader? {
        if (encodedHeader.size != HEADER_RS_BYTES) return null
        val rsResult = headerRs.decode(encodedHeader) ?: return null
        val data = rsResult.data
        if (data.size != HEADER_DATA_BYTES) return null

        val verProfile = data[0].toInt() and 0xFF
        val lenByte = data[1].toInt() and 0xFF
        val xorByte = data[2].toInt() and 0xFF

        if ((verProfile xor lenByte xor HEADER_XOR_SALT) != xorByte) return null

        val version = (verProfile ushr 4) and 0x0F
        if (version != ModemProfile.PROTOCOL_VERSION) return null

        val profile = ModemProfile.fromId(verProfile and 0x0F) ?: return null
        if (lenByte !in 1..ModemProfile.MAX_PAYLOAD_BYTES) return null

        return DecodedHeader(
            profile = profile,
            payloadBytes = lenByte,
            errorsCorrected = rsResult.correctedErrors,
        )
    }

    fun decodeBody(header: DecodedHeader, encodedBody: ByteArray): DecodedPacket? {
        if (encodedBody.size != bodyRsLength(header.payloadBytes)) return null
        val rsResult = bodyRs.decode(encodedBody) ?: return null
        val data = rsResult.data
        if (data.size != header.payloadBytes + CRC_BYTES) return null

        val payload = data.copyOf(header.payloadBytes)
        val receivedCrc = ((data[header.payloadBytes].toInt() and 0xFF) shl 8) or
            (data[header.payloadBytes + 1].toInt() and 0xFF)
        val expectedCrc = Crc16.compute(payload)
        if (receivedCrc != expectedCrc) return null

        return DecodedPacket(
            payload = payload,
            profile = header.profile,
            headerErrorsCorrected = header.errorsCorrected,
            bodyErrorsCorrected = rsResult.correctedErrors,
            crcOk = true,
            frameBytes = HEADER_RS_BYTES + encodedBody.size,
        )
    }

    fun decodeCombined(bytes: ByteArray): DecodedPacket? {
        if (bytes.size <= HEADER_RS_BYTES + CRC_BYTES + BODY_ECC_BYTES) return null
        val header = decodeHeader(bytes.copyOfRange(0, HEADER_RS_BYTES)) ?: return null
        val bodyEnd = HEADER_RS_BYTES + bodyRsLength(header.payloadBytes)
        if (bytes.size < bodyEnd) return null
        return decodeBody(header, bytes.copyOfRange(HEADER_RS_BYTES, bodyEnd))
    }
}
