# Changelog

## v0.1.1 — 2026-12-19

- Switch `ToneTransmitter` from `AudioTrack.MODE_STATIC` to `AudioTrack.MODE_STREAM` to fix `"Could not play audio signal"` failures on MIUI/Qualcomm devices with multi-second 48 kHz frames.
- Include the underlying `AudioTrack` error detail in the transmit failure snackbar.
- Document atomic Conventional Commits workflow in `AGENTS.md`.

## v0.1.0 — 2026-12-19

Initial open-source release of **ToneDrop**.

- Pure-Kotlin DSP engine (`dsp/`, zero Android imports, 16 JVM unit tests):
  - `GF(2^8)` arithmetic and systematic Reed-Solomon (`RS(7,3)` header + `RS(16)` body fixing up to 8 byte errors).
  - CRC-16/CCITT-FALSE verification.
  - Radix-2 FFT with Hann windowing and band-limited normalized cross-correlation preamble sync.
  - 16-FSK modulation at `48 kHz` with raised-cosine pulse shaping and `5.33 ms` guard interval.
- Two sound modes: **Sound** (`1,875–3,984 Hz`) and **Quiet** (`17,250–19,359 Hz`).
- Simple offline Compose UI with acoustic-teal accent, light/dark themes, and English/Indonesian localization.
- Send sheet with Wi-Fi / Token / OTP presets and small text/config **Pick file** support (Storage Access Framework, max 200 UTF-8 bytes).
- In-memory **History** & **DSP Inspector** showing real frame size, corrected bytes, CRC status, mean SNR, and preamble score.
- Built-in **Test on 1 phone** loopback mode to verify Reed-Solomon recovery without a second device.
- `RECORD_AUDIO` only — zero `INTERNET`, network, or Bluetooth permissions.
