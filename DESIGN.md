# Design

## Overview

ToneDrop is a single-module Android app (Kotlin + Jetpack Compose) built around a pure-Kotlin DSP core with zero Android dependencies.

```
app/src/main/java/com/karuhundeveloper/tonedrop/
├── MainActivity.kt          Mic permission, lifecycle, half-duplex control
├── ToneDropApp.kt           Restores saved band profile
├── dsp/                     Pure Kotlin (zero Android imports)
│   ├── GaloisField.kt       GF(2^8) with primitive poly 0x11D
│   ├── ReedSolomon.kt       Systematic encoder + BM/Chien/Forney decoder
│   ├── Crc16.kt             CRC-16/CCITT-FALSE
│   ├── Radix2Fft.kt         Iterative Cooley-Tukey FFT + Hann window
│   ├── ModemProfile.kt      Audible (1.9–4.0 kHz) & Ultrasonic (17.25–19.36 kHz)
│   ├── PacketCodec.kt       RS(7,3) header + RS(N+18, N+2) body + CRC-16
│   ├── MfskModulator.kt     Chirp preamble + 16-FSK + raised-cosine shaping
│   └── MfskDemodulator.kt   Streaming band-limited FFT NCC + symbol decoder
├── audio/
│   ├── ToneTransmitter.kt   48 kHz AudioTrack MODE_STREAM playback
│   ├── ToneReceiver.kt      48 kHz AudioRecord (UNPROCESSED -> VOICE_RECOGNITION)
│   └── LoopbackTester.kt    In-memory TX -> noise/burst -> RX verification
├── core/
│   ├── ModemState.kt        Process-wide StateFlow for UI & audio engines
│   ├── PacketLog.kt         Memory-only ring buffer (200 entries)
│   └── Prefs.kt             Saves only selected ModemProfile
├── ui/
│   ├── ToneDropRoot.kt      Navigation, sheets, clipboard, snackbars
│   ├── HomeScreen.kt        Brand, Listen toggle, band pill, live FFT, Send card
│   ├── SendSheet.kt         Payload editor, presets, live airtime estimate
│   ├── HistoryScreen.kt     RX/TX/Loopback log + DSP Inspector sheet
│   ├── Sheets.kt            Menu and How-it-works sheets
│   ├── Components.kt        ToneDropMark, ListenToggle, MiniSpectrumStrip
│   └── theme/Theme.kt       Warm light/dark palette with acoustic-teal accent
└── util/Format.kt           Duration, SNR, score, timestamp formatting
```

## DSP parameters (`Fs = 48,000 Hz`)

- **Symbol FFT size:** `1,024` samples (`21.33 ms`, bin width `Δf = 46.875 Hz`)
- **Guard interval:** `256` samples (`5.33 ms`) → total symbol `1,280` samples (`26.67 ms`)
- **Tone spacing:** `3` FFT bins (`140.625 Hz`), 16 tones (`4 bits/symbol`)
- **Audible band:** bins `40..85` (`1,875.0 – 3,984.375 Hz`)
- **Ultrasonic band:** bins `368..413` (`17,250.0 – 19,359.375 Hz`)
- **Pulse shaping:** `2 ms` (`96` samples) raised-cosine ramp at symbol edges
- **Preamble:** `4,096`-sample (`85.33 ms`) linear up-chirp + `3,072`-sample (`64 ms`) silence gap
- **Correlation FFT:** `8,192` samples, hop `4,096` samples, band-limited inverse FFT energy normalization (`|corr| / sqrt(bandEnergy)`)

## Frame format

| Segment | Size | Protection |
| --- | --- | --- |
| Header | `3 B` data (`[ver|profile, len, xor]`) + `4 B` ECC | `RS(7, 3)` — fixes up to `2` bytes |
| Body | `1..200 B` payload + `2 B` CRC-16 + `16 B` ECC | `RS(N+18, N+2)` — fixes up to `8` bytes |

A `33 B` Wi-Fi JSON payload produces a `58 B` wire frame (`116` symbols) taking **`~3.3 s`** total airtime including preamble, gap, and tail.

## Half-duplex & privacy rules

- `MainActivity` stops `ToneReceiver` before starting `ToneTransmitter` so the device never decodes its own speaker output.
- The microphone is released in `onStop()`; there is no background recording service.
- `PacketLog` stays in memory only and is never written to `SharedPreferences`, files, or a database.
- `AndroidManifest.xml` intentionally omits `INTERNET`, `ACCESS_NETWORK_STATE`, and Bluetooth permissions.

## UI design rules

- Mirrors the calm, warm, anti-slop structure of `../adblocker` (TeddyGuard): `#FAF7F2` / `#0F0D0B` base, rounded `26 dp` bottom card, single elevation level, bilingual EN/ID strings.
- Uses a single distinct **acoustic-teal** accent (`#0E7C7B` light, `#35B5AE` dark).
- No decorative gradients, no fake charts, no looping idle animations. `MiniSpectrumStrip` renders real FFT bin magnitudes only while listening.
