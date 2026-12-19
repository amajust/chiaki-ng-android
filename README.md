
![chiaki-ng Logo](gui/res/chiaking-logo.svg)

# chiaki-ng Android (`chiaki-ng-android`)

**chiaki-ng Android** is an Android-focused fork of [chiaki-ng](https://github.com/chiaki-ng/chiaki-ng), an open-source PlayStation 4 and PlayStation 5 Remote Play client. This repository provides prebuilt Android APKs (Android 7.0+ / `minSdk 24`, `targetSdk 35`), 16 KB page-size alignment for Android 15+ devices, touch and gamepad input fixes, and an in-app GitHub Releases auto-updater.

For build instructions, signing secrets, and upstream sync details, see [ANDROID_FORK.md](ANDROID_FORK.md).

## Download Android APK

Download the latest Android APK from [amajust/chiaki-ng-android Releases](https://github.com/amajust/chiaki-ng-android/releases):

| APK File | Target Devices | Notes |
|---|---|---|
| `*-arm64-v8a.apk` | Modern 64-bit Android phones, tablets, and handhelds | Recommended for most devices |
| `*-armeabi-v7a.apk` | Older 32-bit ARM Android devices | Smaller legacy build |
| `*-universal.apk` | Any supported Android device | Includes both `arm64-v8a` and `armeabi-v7a` |

Each release includes `SHA256SUMS.txt` for verifying APK integrity.

## What This Android Fork Adds

- **Prebuilt Android APKs via GitHub Actions:** Automated builds for `arm64-v8a`, `armeabi-v7a`, and `universal` APKs targeting Android 15 (`targetSdk 35`) with 16 KB ELF page alignment.
- **In-App Auto-Updater:** Checks [GitHub Releases](https://github.com/amajust/chiaki-ng-android/releases) directly from the app and verifies downloaded APKs against `SHA256SUMS.txt` before installation.
- **Touch & Gamepad Input Fixes:** Fixes for on-screen touch controls, touchpad state updates, and controller/gamepad input handling.
- **Upstream Compatibility:** Regularly synced with [`chiaki-ng/chiaki-ng`](https://github.com/chiaki-ng/chiaki-ng) while keeping Android-specific changes minimal.

## Frequently Asked Questions

### How do I install chiaki-ng on Android?
Download the `arm64-v8a` APK (or `universal` APK if unsure) from the [Releases page](https://github.com/amajust/chiaki-ng-android/releases) and install it on your Android device (Android 7.0 / API 24 or newer).

### How do in-app updates work?
The app checks the latest release on `amajust/chiaki-ng-android` and verifies the downloaded APK's SHA-256 checksum against `SHA256SUMS.txt` before prompting you to install.

### Where can I download chiaki-ng for Linux, Windows, macOS, or Steam Deck?
For non-Android platforms, use the official upstream [chiaki-ng](https://chiaki-ng.github.io/chiaki-ng/) downloads:
- [Upstream GitHub Releases](https://github.com/chiaki-ng/chiaki-ng/releases)
- [Flathub](https://flathub.org/apps/io.github.streetpea.Chiaki4deck)
- winget: `winget install --id=StreetPea.chiaki-ng -e`
- Homebrew: `brew install --cask streetpea/streetpea/chiaki-ng`

## Community & Disclaimer
- [chiaki-ng community Discord](https://discord.gg/tAMbRuwXDH)

This project is not endorsed or certified by Sony Interactive Entertainment LLC. Chiaki is a Free and Open Source Software Client for PlayStation 4 and PlayStation 5 Remote Play.
