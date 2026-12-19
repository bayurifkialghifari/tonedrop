package com.karuhundeveloper.tonedrop.core

import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PacketDirection {
    RX,
    TX,
    LOOPBACK,
}

data class PacketEntry(
    val id: Long,
    val direction: PacketDirection,
    val timestampMs: Long,
    val text: String,
    val profile: ModemProfile,
    val payloadBytes: Int,
    val frameBytes: Int,
    val headerErrorsCorrected: Int,
    val bodyErrorsCorrected: Int,
    val crcOk: Boolean,
    val avgSnrDb: Double?,
    val preambleScore: Double?,
    val durationMs: Long,
) {
    val totalErrorsCorrected: Int = headerErrorsCorrected + bodyErrorsCorrected
}

/**
 * In-memory ring buffer of sent, received, and loopback packets.
 *
 * Intentionally never written to disk because payloads may contain Wi-Fi passwords,
 * SSH keys, API tokens, or OTP codes.
 */
object PacketLog {
    private const val MAX_ENTRIES = 200
    private val nextId = AtomicLong(1L)
    private val lock = Any()
    private val buffer = ArrayDeque<PacketEntry>(MAX_ENTRIES)

    private val _entries = MutableStateFlow<List<PacketEntry>>(emptyList())
    val entries: StateFlow<List<PacketEntry>> = _entries.asStateFlow()

    fun append(
        direction: PacketDirection,
        text: String,
        profile: ModemProfile,
        payloadBytes: Int,
        frameBytes: Int,
        headerErrorsCorrected: Int = 0,
        bodyErrorsCorrected: Int = 0,
        crcOk: Boolean = true,
        avgSnrDb: Double? = null,
        preambleScore: Double? = null,
        durationMs: Long,
    ): PacketEntry {
        val entry = PacketEntry(
            id = nextId.getAndIncrement(),
            direction = direction,
            timestampMs = System.currentTimeMillis(),
            text = text,
            profile = profile,
            payloadBytes = payloadBytes,
            frameBytes = frameBytes,
            headerErrorsCorrected = headerErrorsCorrected,
            bodyErrorsCorrected = bodyErrorsCorrected,
            crcOk = crcOk,
            avgSnrDb = avgSnrDb,
            preambleScore = preambleScore,
            durationMs = durationMs,
        )
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) {
                buffer.removeLast()
            }
            buffer.addFirst(entry)
            _entries.value = buffer.toList()
        }
        ModemState.setLastPacket(entry)
        return entry
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
        ModemState.setLastPacket(null)
    }
}
