# Building on Termux

This document explains how to build this Android project on Termux.

## Prerequisites

- Termux with Android SDK and build tools installed
- Java Development Kit (JDK)
- Gradle wrapper (included in the project)

## Important: Filesystem Limitations

The `/storage/emulated/0` filesystem (typically FAT32 or similar) does not support execute permissions. This means the standard `./gradlew` command will fail with "Permission denied".

## Build Commands

### Debug Build

```bash
bash gradlew assembleDebug
```

### Release Build

```bash
bash gradlew assembleRelease
```

### Clean Build

```bash
bash gradlew clean assembleDebug
```

## Key Points

1. **Always use `bash gradlew` instead of `./gradlew`** - This is required because execute permissions cannot be set on the gradlew script in this filesystem.

2. **Build output location** - The built APK will be in:
   - Debug: `app/build/outputs/apk/debug/app-debug.apk`
   - Release: `app/build/outputs/apk/release/app-release.apk`

3. **Version code auto-increment** - The build.gradle is configured to automatically increment the version code on each build.

4. **Custom AAPT2 path** - The project is configured to use Termux's AAPT2:
   ```
   android.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2
   ```

## Troubleshooting

If you encounter "Permission denied" errors:
- Ensure you're using `bash gradlew` not `./gradlew`
- Verify you're in the project root directory
- Check that gradle wrapper files exist in the project

## Recent Changes

- Modified date display to show icons instead of "Modified:" and "Installed:" text
- Dates now appear on the left with small icons on the right
- When both dates are today, only time (HH:mm) is displayed instead of full date
