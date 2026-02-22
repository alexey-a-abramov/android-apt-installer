# Android APT Installer

An Android application for managing and installing APK files with version tracking.

## Features

- Browse and select APK files from your device
- View APK information (package name, version, build date)
- Track recently accessed APKs
- Install/update/reinstall applications
- Compare installed version with APK version
- Track installation history
- Ignore files you don't want to see
- Material Design UI with Jetpack Compose

## Requirements

- Android 8.0 (API 26) or higher
- Storage permissions for accessing APK files
- Install packages permission for installing APKs

## Permissions

- `REQUEST_INSTALL_PACKAGES` - Required to install APK files
- `READ_EXTERNAL_STORAGE` - Required to browse and read APK files (API ≤32)
- `MANAGE_EXTERNAL_STORAGE` - Required for full storage access (API ≥30)

## Build

```bash
./gradlew assembleDebug
```

Or use the included Makefile:

```bash
make build
```

## Installation

Install the APK on your device:

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Technology Stack

- Kotlin
- Jetpack Compose
- Material Design 3
- Android Architecture Components (ViewModel, LiveData)
- Gson for JSON serialization

## License

MIT License - see LICENSE file for details
