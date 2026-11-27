
===== FILE: README.md =====

<div align="center">

# Gallerix

**A fast, modern, privacy-first gallery app for Android.**

Browse your photos and videos instantly, edit them, organize them, and lock private folders in an encrypted Vault.

![Platform](https://img.shields.io/badge/platform-Android%2011%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Version](https://img.shields.io/badge/version-1.0.0-9E47FF)
![License](https://img.shields.io/badge/license-add%20yours-lightgrey)

</div>

---

## Features

### Fast by design
- The newest 300 items appear almost immediately, then the rest of the library loads in the background.
- Small 256 px thumbnails, a lazy grid with stable keys, and all file work done off the main thread.
- One shared video player, released properly when you leave the viewer.
- Ships with R8 shrinking and a Baseline Profile for quicker cold starts.
- The library refreshes by itself when you take a new photo.

### Browse
- Four tabs: **Recent**, **Albums**, **Vault**, **Settings**.
- Recent is grouped by day (Today, Yesterday, then dates).
- Albums are built from your device folders.
- Pinch the grid to change the number of columns.

### Viewer
- Swipe between photos, videos and GIFs.
- Pinch-to-zoom and double-tap zoom.
- Swipe down to close, with a slide-away animation.
- Videos and GIFs loop (can be turned off in Settings).
- Share, edit, move, delete and view file details from the bottom bar.

### Edit
- Crop (free, 1:1, 4:3, 3:4, 16:9), rotate 90Â°, mirror, flip, and tilt/straighten.
- Undo.
- Saves as a **new copy** (your original is never changed) in **JPG, PNG or WEBP**, with quality control.

### Organize
- Move files between media folders, or create a new folder.
- Copy any file to a folder of your choice with the system folder picker.
- Delete with Android's own confirmation.

### Vault
- Hide a whole album: its files are **encrypted** and removed from the gallery and from other apps.
- Unlock with your **phone lock** (fingerprint, face, PIN, pattern or password) or a separate **Gallerix PIN**.
- The vault locks itself whenever the app leaves the screen.
- Screenshots and the recent-apps preview are blocked on Vault screens.
- Unhide to restore files to their original folders.

### Look and feel
- Material 3 with a purple-to-cyan palette taken from the app icon.
- Follows the system light and dark mode, or override it in Settings.

---

## Privacy and security

- Gallerix works entirely on your device. It does **not** request internet access, and it has no ads, analytics or accounts.
- Vault files are encrypted with AES-256 streaming encryption ([Tink](https://github.com/tink-crypto/tink-java)). The key is held in the **Android Keystore**.
- A Gallerix PIN is never stored. Only a salted PBKDF2 hash of it is saved.

**Please know the limits:**
- Uninstalling Gallerix or clearing its data **permanently deletes the Vault**. Use Unhide first to keep a file.
- Vault videos are decrypted into a temporary file in the app's private cache while they play, then removed.
- A rooted or compromised phone cannot be fully protected.

---

## Requirements

- Android **11 (API 30)** or newer.

## Install

1. Open the [**Releases**](../../releases) page and download the latest `.apk`.
2. On your phone, allow **Install unknown apps** for the app you use to open the file.
3. Open the APK and install.

## Build from source

You need [Android Studio](https://developer.android.com/studio) (latest stable) and a recent JDK, both of which come with Android Studio.

```bash
git clone https://github.com/YOUR-USERNAME/Gallerix.git
```

1. Open the folder in Android Studio and let Gradle sync.
2. Pick a device or emulator and press **Run**.
3. For a faster, realistic build, switch the `app` variant to **release** in *Build Variants*.

> A release build must be signed with **your own keystore**. Do not commit keystores, passwords or `local.properties` to the repository.

---

## Tech stack

| Area | Library |
|---|---|
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| Navigation | Navigation Compose |
| Images, GIF, video thumbnails | Coil 3 |
| Video playback | AndroidX Media3 (ExoPlayer) |
| Settings | Jetpack DataStore |
| Lock screen | AndroidX Biometric |
| Vault encryption | Google Tink, Android Keystore |
| Performance | R8, Baseline Profile |

## Project structure

```
com.astrix.gallerix
  data        MediaStore access, view models, vault storage, file operations, settings
  ui
    recent    albums    viewer    editor    vault    settings
    components    theme
```

---

## Known limitations

- Videos and GIFs cannot be edited.
- Converting to HEIC or AVIF is not supported (Android cannot encode them natively). JPG, PNG and WEBP work.
- Moving or deleting files always shows an Android confirmation dialog. This is required by the system.
- Images can only be moved into `Pictures` or `DCIM`, and videos into `Movies` or `DCIM`. Use Copy for other places.
- Vault photos do not support pinch-to-zoom yet.
- Multi-select (batch actions) is not included yet.

## Roadmap

- [ ] Multi-select with batch move, delete, hide and share
- [ ] Pinch-to-zoom for Vault photos
- [ ] Trash / recycle bin
- [ ] Search and favorites
- [ ] Streaming decryption for Vault videos
- [ ] Custom pattern lock for the Vault
- [ ] Smooth animated column resizing

## Contributing

Issues and pull requests are welcome. For larger changes, please open an issue first so we can talk it through.

## License

Add your chosen license here (for example MIT or Apache 2.0) and include a `LICENSE` file in the repository.

---

<div align="center">

Made with Kotlin and Jetpack Compose.

</div>


===== FILE: app\build.gradle.kts =====

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.astrix.gallerix"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.astrix.gallerix"
        minSdk = 30
        //noinspection OldTargetApi
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // TEMPORARY, only to test the release build on your own phone.
            // Delete this line before you publish:
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.profileinstaller)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    "baselineProfile"(project(":baselineprofile"))
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Images, video thumbnails and GIFs
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.coil.gif)

    // Video player
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)

    // Navigation, ViewModel, extra icons, splash, biometrics, settings storage
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.paging.compose)
    implementation(libs.tink.android)
}
