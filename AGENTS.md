# AGENTS.md

Guidance for coding agents and contributors working in this repository.

## Build and test

Windows PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

- `local.properties` is required and gitignored.
- Compile SDK and target SDK are 36; min SDK is 26.
- `testDebugUnitTest` must pass before any commit touching `dsp/`.

## Architecture rules

- Keep everything under `dsp/` strictly free of Android imports so it stays JVM unit-testable.
- Never add `INTERNET`, `ACCESS_NETWORK_STATE`, or Bluetooth permissions to `AndroidManifest.xml`.
- Keep `PacketLog` in memory only. Never persist payloads (they may contain passwords, SSH keys, or tokens).
- Keep the microphone stopped when backgrounded (`onStop`) and while transmitting (half-duplex).
- Put every user-facing string in **both** `res/values/strings.xml` and `res/values-in/strings.xml`.

## Product & visual honesty rules

- Never invent DSP metrics or fake waveform/spectrum animations.
- Always document plaintext unencrypted broadcast and ultrasonic hardware roll-off honestly.
- One accent color: acoustic teal (`#0E7C7B` light, `#35B5AE` dark) on the warm paper/charcoal base.
- Check both light and dark themes.

## Git workflow rules

- Always initialize git at the start of development and make **atomic Conventional Commits** per logical unit (`feat:`, `fix:`, `test:`, `docs:`, `chore:`). Never squash an entire project or multi-feature batch into a single commit.
