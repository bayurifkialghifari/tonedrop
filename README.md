# ToneDrop

[![CI](https://github.com/bayurifkialghifari/tonedrop/actions/workflows/ci.yml/badge.svg)](https://github.com/bayurifkialghifari/tonedrop/actions/workflows/ci.yml)
[![Release](https://github.com/bayurifkialghifari/tonedrop/actions/workflows/release.yml/badge.svg)](https://github.com/bayurifkialghifari/tonedrop/actions/workflows/release.yml)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-teal.svg)](LICENSE)

An offline, open-source Android app to **send & receive short data via sound**. ToneDrop encodes short text or small config files—Wi-Fi JSON credentials, Ed25519 SSH public keys, API tokens, or offline OTP codes—into 16-FSK audio signals with Reed-Solomon error correction and CRC-16, then decodes them via FFT on another device using only the speaker and microphone.

No Wi-Fi. No Bluetooth. No pairing. No `INTERNET` permission.

- Package: `com.karuhundeveloper.tonedrop`
- Minimum Android version: 8.0 (API 26)
- Languages: English and Indonesian (follows the system language)
- Theme: light and dark, following the system setting

<p>
  <img src="docs/screenshots/home-light.png" width="260" alt="ToneDrop light theme home screen">
  <img src="docs/screenshots/home-dark.png" width="260" alt="ToneDrop dark theme home screen">
</p>

## Download

Grab the latest APK from [Releases](https://github.com/bayurifkialghifari/tonedrop/releases/latest).

## Features

- Clear **Receive (Mic)** switch with a live **real FFT** band spectrum strip.
- Two sound modes sharing the same modem engine:
  - **Sound** (`1,875 – 3,984 Hz`): audible chirp tones for reliable room transfer.
  - **Quiet** (`17,250 – 19,359 Hz`): near-silent high tones (device-dependent speaker/mic roll-off).
- From-scratch pure-Kotlin DSP engine (`dsp/`, zero Android imports, JVM unit-tested):
  - Linear chirp preamble with band-limited normalized cross-correlation (volume & polarity independent).
  - 16-FSK modulation at `48 kHz` with `5.33 ms` guard interval and raised-cosine pulse shaping.
  - Radix-2 FFT demodulator with Hann windowing and per-symbol SNR estimation.
  - Reed-Solomon `GF(2⁸)` error correction (`RS(7,3)` header + `RS(16)` body fixing up to 8 corrupted bytes).
  - CRC-16/CCITT-FALSE verification to reject false decodes.
- **Send sheet** with Wi-Fi, Token, OTP presets, **Pick file** (Storage Access Framework for small text/JSON/key files, zero storage permission), and live frame/airtime estimates.
- **In-memory History & DSP Inspector** showing real frame size, corrected bytes, CRC status, mean SNR, and preamble score.
- Built-in **Test on 1 phone** loopback mode to verify TX → noise/burst → RS decode on a single device.
- GitHub shortcut in the header.

## How it works

1. The transmitter encodes `[version|profile, payloadLen, xor]` into an `RS(7,3)` header and `[payload, crc16]` into an `RS(N+18, N+2)` body block.
2. Each byte becomes two 16-FSK symbols (MSB nibble then LSB nibble) preceded by an `85.3 ms` linear up-chirp preamble and a `64 ms` gap.
3. The receiver runs an `8,192`-point overlap-save FFT matched filter over only the active frequency band, making preamble detection tolerant of room speech, volume variations, and inverted speaker polarity.
4. After locking the chirp peak, a `1,024`-point Hann-windowed FFT demodulates each symbol, Reed-Solomon repairs corrupted bytes, and CRC-16 verifies integrity before displaying the payload.

## Build and test

Requirements:

- JDK 21
- Android SDK with platform 36 and build tools
- An Android device or emulator with API 26+

Windows PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

Linux / macOS:

```bash
./gradlew testDebugUnitTest assembleDebug lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Install on a connected device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On MIUI/HyperOS builds where streamed install fails with `INSTALL_FAILED_USER_RESTRICTED`:

```bash
adb push app/build/outputs/apk/debug/app-debug.apk /data/local/tmp/tonedrop.apk
adb shell pm install -r -t /data/local/tmp/tonedrop.apk
```

## Honest limitations

- **Small bitrate:** ~15 bytes/s effective payload (~19 B/s raw wire rate, max **200 UTF-8 bytes** per packet; binary files like photos are not supported). Built for credentials, tokens, OTPs, and small config/key files—not photos or media:

  | Size | Example | Estimated airtime |
  | --- | --- | --- |
  | `200 B` | Wi-Fi JSON / OTP / SSH key *(current limit)* | ~12 s |
  | `1 KB` | Tiny icon / snippet | ~1 min 8 s |
  | `10 KB` | Very small thumbnail | ~11 min |
  | `100 KB` | Heavily compressed photo | ~1 h 50 min |
  | `2 MB` | Typical phone camera photo | ~37–39 hours |

- **No encryption:** Sound broadcasts are plaintext. Anyone within earshot with a microphone can decode them.
- **Quiet mode hardware variance:** Some phone speakers and microphones attenuate sharply above 18 kHz. Use **Sound** mode if **Quiet** fails on a device pair.
- **Environment:** Optimal distance is ~0.2–2 m in a quiet room with media volume around 70–85%.

## Privacy

- `AndroidManifest.xml` declares **only** `RECORD_AUDIO`. There is no `INTERNET`, network, storage, or Bluetooth permission.
- Sent, received, and loopback history lives **in memory only** and is cleared when ToneDrop closes.
- Only the selected mode (`audible` or `ultrasonic`) is stored in `SharedPreferences`.

## Documentation

- [DESIGN.md](DESIGN.md) — DSP math, frame layout, audio pipeline, and UI rules
- [CHANGELOG.md](CHANGELOG.md) — release history
- [AGENTS.md](AGENTS.md) — contributor and coding-agent guidance

## License

ToneDrop is licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE).
