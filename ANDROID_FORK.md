# chiaki-ng Android Fork Guide

This repository is an Android-focused fork of [`chiaki-ng/chiaki-ng`](https://github.com/chiaki-ng/chiaki-ng).

## Automatic Android Releases

Merging a PR or pushing to `main` automatically runs [`.github/workflows/android-release.yml`](.github/workflows/android-release.yml), which:

1. Runs Android unit tests (`testDebugUnitTest`).
2. Builds `arm64-v8a`, `armeabi-v7a`, and `universal` release APKs (with 16 KB page alignment and `targetSdk 35`).
3. Publishes a GitHub Release with all APKs and `SHA256SUMS.txt`.

You can also trigger a build manually from **Actions → Build & Release Android APK → Run workflow**.

### Optional: Persistent Release Signing

By default, CI signs release APKs with the debug key so they are installable right away. To sign with your own release keystore (recommended for seamless upgrades across all future builds), add these repository secrets under **Settings → Secrets and variables → Actions**:

- `ANDROID_KEYSTORE_BASE64`: Base64-encoded `.jks` / `.keystore` file (`base64 -i release.keystore | pbcopy`)
- `ANDROID_KEYSTORE_PASSWORD`: Keystore password
- `ANDROID_KEY_ALIAS`: Key alias
- `ANDROID_KEY_PASSWORD`: Key password

## Syncing with Upstream (`chiaki-ng/chiaki-ng`)

All fork customizations are intentionally kept minimal so upstream merges stay conflict-free:

- **Option 1 (GitHub Actions):** Go to **Actions → Sync Upstream chiaki-ng → Run workflow**. If upstream has new commits, it opens a PR into `main`; merging that PR automatically builds & releases the updated Android APKs.
- **Option 2 (GitHub UI):** Click **Sync fork** on the repository homepage.
- **Option 3 (CLI):**
  ```bash
  git fetch upstream main
  git merge upstream/main
  git push origin main
  ```

## Local Android Build

Prerequisites: Android SDK (`platforms;android-35`, `cmake;3.22.1`, `ndk;28.2.13676358`), JDK 17+, `protoc`, and Python `protobuf`.

```bash
cd android
# Fast single-ABI build for modern phones/tablets:
./gradlew assembleDebug -PchiakiAbis=arm64-v8a

# Release split APKs (arm64-v8a, armeabi-v7a, universal):
./gradlew assembleRelease -PchiakiSplitApks=true
```
