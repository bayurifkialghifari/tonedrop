package com.karuhundeveloper.tonedrop.core

import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ModemMode {
    IDLE,
    LISTENING,
    TRANSMITTING,
}

/**
 * Process-wide single source of truth shared between the Activity, audio engines, and UI.
 */
object ModemState {
    private val _mode = MutableStateFlow(ModemMode.IDLE)
    val mode: StateFlow<ModemMode> = _mode.asStateFlow()

    private val _profile = MutableStateFlow(ModemProfile.AUDIBLE)
    val profile: StateFlow<ModemProfile> = _profile.asStateFlow()

    private val _txProgress = MutableStateFlow(0f)
    val txProgress: StateFlow<Float> = _txProgress.asStateFlow()

    private val _rxLocked = MutableStateFlow(false)
    val rxLocked: StateFlow<Boolean> = _rxLocked.asStateFlow()

    private val _spectrum = MutableStateFlow(FloatArray(SPECTRUM_BARS))
    val spectrum: StateFlow<FloatArray> = _spectrum.asStateFlow()

    private val _rms = MutableStateFlow(0f)
    val rms: StateFlow<Float> = _rms.asStateFlow()

    private val _lastPacket = MutableStateFlow<PacketEntry?>(null)
    val lastPacket: StateFlow<PacketEntry?> = _lastPacket.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    const val SPECTRUM_BARS = 24

    fun setMode(mode: ModemMode) {
        _mode.value = mode
        if (mode == ModemMode.IDLE) {
            _txProgress.value = 0f
            _rxLocked.value = false
            _rms.value = 0f
            _spectrum.value = FloatArray(SPECTRUM_BARS)
        }
    }

    fun setProfile(profile: ModemProfile) {
        _profile.value = profile
    }

    fun setTxProgress(progress: Float) {
        _txProgress.value = progress.coerceIn(0f, 1f)
    }

    fun updateSpectrum(bars: FloatArray, rms: Float, locked: Boolean) {
        _spectrum.value = bars
        _rms.value = rms
        _rxLocked.value = locked
    }

    fun setLastPacket(entry: PacketEntry?) {
        _lastPacket.value = entry
    }

    fun error(message: String) {
        _errors.tryEmit(message)
    }

    fun event(message: String) {
        _events.tryEmit(message)
    }
}
