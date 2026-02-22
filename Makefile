# ──────────────────────────────────────────────────────────────────────────────
# DevUpdater build helper
#
# Shared-storage detection
# ────────────────────────
# FAT32 (Android shared storage: /storage/emulated/, /sdcard/) does not store
# the Unix execute bit, so `./gradlew` always fails with "Permission denied".
# We detect the path and call `bash gradlew` when running from shared storage,
# and the normal `./gradlew` otherwise.
# ──────────────────────────────────────────────────────────────────────────────

# Absolute directory of this Makefile (project root), even when make is
# invoked from a different directory.
PROJECT_DIR := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
GRADLEW     := $(PROJECT_DIR)gradlew
DEBUG_APK   := $(PROJECT_DIR)app/build/outputs/apk/debug/app-debug.apk

# Detect shared / FAT storage by looking for the well-known mount prefixes.
ifneq (,$(or \
    $(findstring /storage/emulated/,$(PROJECT_DIR)), \
    $(findstring /sdcard/,$(PROJECT_DIR)), \
    $(findstring /storage/self/,$(PROJECT_DIR))))
    GRADLE := bash $(GRADLEW)
    $(info [build] Shared storage detected — using: bash gradlew)
else
    GRADLE := $(GRADLEW)
    $(info [build] Normal filesystem — using: ./gradlew)
endif

GRADLE_OPTS := -p $(PROJECT_DIR)

# ── Targets ───────────────────────────────────────────────────────────────────

.DEFAULT_GOAL := debug

.PHONY: debug release clean install

## Build a debug APK (default target)
debug:
	$(GRADLE) $(GRADLE_OPTS) assembleDebug

## Build a release APK
release:
	$(GRADLE) $(GRADLE_OPTS) assembleRelease

## Delete all build outputs
clean:
	$(GRADLE) $(GRADLE_OPTS) clean

## Build debug APK and install it via adb
install: debug
	adb install -r $(DEBUG_APK)
