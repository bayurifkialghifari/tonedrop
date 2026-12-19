package com.karuhundeveloper.tonedrop.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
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
 * Plays a modulated 16-FSK PCM buffer using `AudioTrack.MODE_STREAM`.
 *
 * `MODE_STATIC` fails on many MIUI/Qualcomm devices when the contiguous shared-memory
 * buffer exceeds AudioFlinger's client heap limit for multi-second 48 kHz frames.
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

            val minBufBytes = AudioTrack.getMinBufferSize(
                ModemProfile.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBufBytes <= 0) {
                return@withContext Result.failure(
                    IllegalStateException("AudioTrack min buffer unavailable ($minBufBytes)"),
                )
            }
            val streamBufBytes = maxOf(minBufBytes * 2, CHUNK_SAMPLES * 4)

            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(ModemProfile.SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(streamBufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                return@withContext Result.failure(
                    IllegalStateException("AudioTrack init failed (state=${track.state})"),
                )
            }

            activeTrack = track
            track.play()

            val totalSamples = pcm.size
            val totalFloat = totalSamples.toFloat().coerceAtLeast(1f)
            val durationMs = (totalSamples * 1000L) / ModemProfile.SAMPLE_RATE

            var offset = 0
            while (!cancelled && offset < totalSamples) {
                val toWrite = minOf(CHUNK_SAMPLES, totalSamples - offset)
                val written = track.write(pcm, offset, toWrite, AudioTrack.WRITE_BLOCKING)
                if (written < 0) {
                    return@withContext Result.failure(
                        IllegalStateException("AudioTrack write failed ($written)"),
                    )
                }
                offset += written
                val head = track.playbackHeadPosition.coerceAtLeast(0)
                onProgress((head / totalFloat).coerceIn(0f, 1f))
            }

            // Wait for buffered tail samples to finish playing through the speaker.
            val waitDeadlineMs = System.currentTimeMillis() + 2_000L
            while (!cancelled && System.currentTimeMillis() < waitDeadlineMs) {
                val head = track.playbackHeadPosition.coerceAtLeast(0)
                onProgress((head / totalFloat).coerceIn(0f, 1f))
                if (head >= totalSamples) break
                delay(30)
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
            Log.e(TAG, "Transmit failed", t)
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

    companion object {
        private const val TAG = "ToneTransmitter"
        private const val CHUNK_SAMPLES = 4_096
    }
}
