# Juthoori (جذوري) — Family Tree & Heritage Android App

**Juthoori (جذوري)** is a bilingual (Arabic / English) Android application built with Kotlin, Jetpack Compose, Material 3, Firebase Authentication (Google Sign-In), Cloud Firestore, and Room offline sync.

## Package & Firebase Identity
- **Application ID:** `com.aistudio.juthoori.qvrtzm`
- **Firebase Project ID:** `gen-lang-client-0678675471`

## Download the Android APK from GitHub
When you push this repository to GitHub, the included workflow (`.github/workflows/build-apk.yml`) automatically runs unit tests and builds the installable Android APK:

1. Open your repository on GitHub and go to the **Releases** tab (or **Actions -> Build Android APK**).
2. Download **`Juthoori-Android.apk`** directly onto your Android phone and install it.

> **Optional Release Signing:** To also produce a Google Play release APK (`Juthoori-Android-Release.apk`), add `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` to your GitHub repository Secrets and register your release keystore SHA-1 in Firebase Console.

## Local Build
```bash
base64 -d debug.keystore.base64 > debug.keystore
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
The output APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
