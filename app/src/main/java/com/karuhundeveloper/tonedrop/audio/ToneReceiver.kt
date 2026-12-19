package com.karuhundeveloper.tonedrop.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import com.karuhundeveloper.tonedrop.core.ModemState
import com.karuhundeveloper.tonedrop.dsp.MfskDemodulator
import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import com.karuhundeveloper.tonedrop.dsp.RxResult
import com.karuhundeveloper.tonedrop.dsp.SpectrumFrame
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Captures 48 kHz mono PCM from the microphone and feeds the streaming [MfskDemodulator].
 *
 * Prefers `UNPROCESSED` audio (when supported by hardware) and falls back to
 * `VOICE_RECOGNITION` to avoid aggressive AGC/noise suppression attenuating tones.
 */
class ToneReceiver(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onSpectrum: (SpectrumFrame) -> Unit,
    private val onPacket: (RxResult) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val running = AtomicBoolean(false)
    private var job: Job? = null

    val isRunning: Boolean
        get() = running.get()

    @SuppressLint("MissingPermission")
    fun start(profile: ModemProfile): Boolean {
        if (running.getAndSet(true)) return true

        val minBuf = AudioRecord.getMinBufferSize(
            ModemProfile.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            running.set(false)
            onError("Microphone buffer unavailable")
            return false
        }

        val bufferBytes = maxOf(minBuf * 2, ModemProfile.CORR_HOP_SAMPLES * 2)
        val record = createAudioRecord(bufferBytes)
        if (record == null) {
            running.set(false)
            onError("Could not initialize microphone")
            return false
        }

        val demod = MfskDemodulator(
            profile = profile,
            spectrumBarCount = ModemState.SPECTRUM_BARS,
            onSpectrum = onSpectrum,
            onPacket = onPacket,
        )

        job = scope.launch(Dispatchers.Default) {
            val readBuf = ShortArray(READ_CHUNK_SAMPLES)
            try {
                record.startRecording()
                if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    onError("Microphone could not start recording")
                    return@launch
                }
                while (running.get()) {
                    val read = record.read(readBuf, 0, readBuf.size)
                    if (read > 0) {
                        demod.processPcm16(readBuf, read)
                    } else if (read < 0) {
                        onError("Microphone read error ($read)")
                        break
                    }
                }
            } catch (t: Throwable) {
                if (running.get()) {
                    onError(t.message ?: "Microphone error")
                }
            } finally {
                running.set(false)
                runCatching { record.stop() }
                runCatching { record.release() }
            }
        }
        return true
    }

    fun stop() {
        running.set(false)
        job?.cancel()
        job = null
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(bufferBytes: Int): AudioRecord? {
        val sources = buildList {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val supportsUnprocessed =
                audioManager?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
            if (supportsUnprocessed) {
                add(MediaRecorder.AudioSource.UNPROCESSED)
            }
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            add(MediaRecorder.AudioSource.MIC)
        }

        for (source in sources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    ModemProfile.SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            runCatching { candidate?.release() }
        }
        return null
    }

    companion object {
        private const val READ_CHUNK_SAMPLES = 2_048
    }
}
