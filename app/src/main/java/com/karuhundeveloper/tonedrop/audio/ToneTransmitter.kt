package com.karuhundeveloper.tonedrop.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.karuhundeveloper.tonedrop.dsp.MfskModulator
import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import com.karuhundeveloper.tonedrop.dsp.PacketCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class TxSummary(
    val payloadBytes: Int,
    val frameBytes: Int,
    val durationMs: Long,
)

/**
 * Plays a modulated 16-FSK PCM buffer using `AudioTrack.MODE_STATIC` for sample-accurate timing.
 */
class ToneTransmitter {

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var cancelled = false

    suspend fun transmit(
        payload: ByteArray,
        profile: ModemProfile,
        onProgress: (Float) -> Unit,
    ): Result<TxSummary> = withContext(Dispatchers.Default) {
        cancelled = false
        var track: AudioTrack? = null
        try {
            val frame = PacketCodec.encode(payload, profile)
            val pcm = MfskModulator.modulateToPcm16(payload, profile)
            val byteSize = pcm.size * 2

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(ModemProfile.SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                return@withContext Result.failure(IllegalStateException("AudioTrack init failed"))
            }

            val written = track.write(pcm, 0, pcm.size)
            if (written < 0) {
                return@withContext Result.failure(IllegalStateException("AudioTrack write failed: $written"))
            }

            activeTrack = track
            track.play()

            val totalFrames = pcm.size.toFloat().coerceAtLeast(1f)
            val durationMs = (pcm.size * 1000L) / ModemProfile.SAMPLE_RATE

            while (!cancelled) {
                val head = track.playbackHeadPosition.coerceAtLeast(0)
                val progress = (head / totalFrames).coerceIn(0f, 1f)
                onProgress(progress)
                if (head >= pcm.size) break
                delay(40)
            }

            if (cancelled) {
                Result.failure(CancellationException("Transmission cancelled"))
            } else {
                onProgress(1f)
                Result.success(
                    TxSummary(
                        payloadBytes = frame.payloadBytes,
                        frameBytes = frame.totalFrameBytes,
                        durationMs = durationMs,
                    ),
                )
            }
        } catch (e: CancellationException) {
            Result.failure(e)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            activeTrack = null
            runCatching {
                track?.pause()
                track?.flush()
                track?.stop()
            }
            runCatching { track?.release() }
        }
    }

    fun cancel() {
        cancelled = true
        runCatching {
            activeTrack?.pause()
            activeTrack?.flush()
            activeTrack?.stop()
        }
    }
}
