# AK90 Radio

Android voice-radio prototype. Current development version: **0.2.0**.

## Build
The repository contains the Android Gradle project directly. GitHub Actions builds a debug APK on every push to `main` and on manual dispatch.

## Current scope
- Pearl white and premium gold Compose interface.
- Runtime microphone, Bluetooth Connect and Android 13+ notification permission requests.
- Bluetooth Classic RFCOMM one-peer prototype; devices must be paired in Android settings.
- Basic PCM voice transmission and two-way mode.
- GitHub Releases version check; users are directed to the release page to review and install an update.

## Update behavior
Android does not permit third-party apps to silently install APK updates. Outside Google Play, an update must be downloaded from a trusted release and the user must approve installation. The in-app checker looks for a newer published GitHub Release. A release must be published with an APK asset for users to obtain an update. If distributed through Google Play, use Play In-App Updates instead.

## Important limitations
A green build confirms compilation, not real-device Bluetooth/audio behavior. This phase supports one paired Bluetooth peer at a time. Group radio, multi-peer transport, background microphone foreground service, WebRTC/internet calling and Google Play distribution remain future work. Test on two physical Android phones before relying on it.
