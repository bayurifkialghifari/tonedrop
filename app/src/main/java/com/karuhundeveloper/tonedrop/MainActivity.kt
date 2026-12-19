package com.karuhundeveloper.tonedrop

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.karuhundeveloper.tonedrop.audio.LoopbackTester
import com.karuhundeveloper.tonedrop.audio.ToneReceiver
import com.karuhundeveloper.tonedrop.audio.ToneTransmitter
import com.karuhundeveloper.tonedrop.core.ModemMode
import com.karuhundeveloper.tonedrop.core.ModemState
import com.karuhundeveloper.tonedrop.core.PacketDirection
import com.karuhundeveloper.tonedrop.core.PacketLog
import com.karuhundeveloper.tonedrop.core.Prefs
import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import com.karuhundeveloper.tonedrop.ui.ToneDropRoot
import com.karuhundeveloper.tonedrop.ui.theme.ToneDropTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val transmitter = ToneTransmitter()
    private lateinit var receiver: ToneReceiver
    private var txJob: Job? = null
    private var runningLoopback by mutableStateOf(false)

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            ModemState.error(getString(R.string.error_mic_permission))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        receiver = ToneReceiver(
            context = applicationContext,
            scope = lifecycleScope,
            onSpectrum = { frame ->
                ModemState.updateSpectrum(frame.bars, frame.rms, frame.locked)
            },
            onPacket = { result ->
                val text = result.packet.payload.decodeToString()
                PacketLog.append(
                    direction = PacketDirection.RX,
                    text = text,
                    profile = result.packet.profile,
                    payloadBytes = result.packet.payload.size,
                    frameBytes = result.packet.frameBytes,
                    headerErrorsCorrected = result.packet.headerErrorsCorrected,
                    bodyErrorsCorrected = result.packet.bodyErrorsCorrected,
                    crcOk = result.packet.crcOk,
                    avgSnrDb = result.avgSnrDb,
                    preambleScore = result.preambleScore,
                    durationMs = result.durationMs,
                )
                ModemState.event(getString(R.string.rx_received_message, result.packet.payload.size))
            },
            onError = { message ->
                ModemState.setMode(ModemMode.IDLE)
                updateKeepScreenOn(false)
                ModemState.error(message)
            },
        )

        setContent {
            ToneDropTheme {
                ToneDropRoot(
                    onToggleListen = ::toggleListen,
                    onSelectProfile = ::selectProfile,
                    onTransmit = ::transmit,
                    onRunLoopback = ::runLoopbackTest,
                    runningLoopback = runningLoopback,
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Release mic cleanly when backgrounded (no background recording service).
        if (ModemState.mode.value == ModemMode.LISTENING) {
            stopListening()
        }
    }

    override fun onDestroy() {
        receiver.stop()
        transmitter.cancel()
        txJob?.cancel()
        super.onDestroy()
    }

    private fun toggleListen(enable: Boolean) {
        if (!enable) {
            stopListening()
            return
        }
        if (ModemState.mode.value == ModemMode.TRANSMITTING) return

        val hasPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            startListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startListening() {
        if (receiver.isRunning) return
        val ok = receiver.start(ModemState.profile.value)
        if (ok) {
            ModemState.setMode(ModemMode.LISTENING)
            updateKeepScreenOn(true)
        }
    }

    private fun stopListening() {
        receiver.stop()
        if (ModemState.mode.value == ModemMode.LISTENING) {
            ModemState.setMode(ModemMode.IDLE)
        }
        updateKeepScreenOn(false)
    }

    private fun selectProfile(profile: ModemProfile) {
        if (ModemState.mode.value != ModemMode.IDLE) return
        ModemState.setProfile(profile)
        Prefs.setProfile(this, profile)
    }

    private fun transmit(text: String, profile: ModemProfile) {
        val payload = text.encodeToByteArray()
        if (payload.isEmpty() || payload.size > ModemProfile.MAX_PAYLOAD_BYTES) return

        // Half-duplex: stop listening so we do not decode our own speaker output.
        stopListening()
        selectProfile(profile)

        ModemState.setTxProgress(0f)
        ModemState.setMode(ModemMode.TRANSMITTING)
        updateKeepScreenOn(true)

        txJob?.cancel()
        txJob = lifecycleScope.launch {
            val result = transmitter.transmit(payload, profile) { progress ->
                ModemState.setTxProgress(progress)
            }
            ModemState.setMode(ModemMode.IDLE)
            updateKeepScreenOn(false)

            result.onSuccess { summary ->
                PacketLog.append(
                    direction = PacketDirection.TX,
                    text = text,
                    profile = profile,
                    payloadBytes = summary.payloadBytes,
                    frameBytes = summary.frameBytes,
                    durationMs = summary.durationMs,
                )
                ModemState.event(getString(R.string.tx_sent_message, summary.payloadBytes))
            }.onFailure { err ->
                if (err !is CancellationException) {
                    val detail = err.message?.takeIf { it.isNotBlank() }
                    val msg = if (detail != null) {
                        "${getString(R.string.error_tx_failed)} ($detail)"
                    } else {
                        getString(R.string.error_tx_failed)
                    }
                    ModemState.error(msg)
                }
            }
        }
    }

    private fun runLoopbackTest() {
        if (runningLoopback) return
        runningLoopback = true
        val profile = ModemState.profile.value
        lifecycleScope.launch {
            val result = LoopbackTester.run(profile)
            runningLoopback = false
            if (result != null) {
                val text = result.packet.payload.decodeToString()
                PacketLog.append(
                    direction = PacketDirection.LOOPBACK,
                    text = text,
                    profile = result.packet.profile,
                    payloadBytes = result.packet.payload.size,
                    frameBytes = result.packet.frameBytes,
                    headerErrorsCorrected = result.packet.headerErrorsCorrected,
                    bodyErrorsCorrected = result.packet.bodyErrorsCorrected,
                    crcOk = result.packet.crcOk,
                    avgSnrDb = result.avgSnrDb,
                    preambleScore = result.preambleScore,
                    durationMs = result.durationMs,
                )
                ModemState.event(
                    getString(R.string.loopback_ok, result.packet.totalErrorsCorrected),
                )
            } else {
                ModemState.error(getString(R.string.loopback_failed))
            }
        }
    }

    private fun updateKeepScreenOn(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
