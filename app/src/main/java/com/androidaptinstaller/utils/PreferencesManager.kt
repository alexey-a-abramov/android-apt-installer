package com.androidaptinstaller.utils

import android.content.Context
import android.content.SharedPreferences
import android.os.Environment
import com.androidaptinstaller.model.ApkInfo
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val gson = Gson()
    private val externalBackupFile: File by lazy {
        @Suppress("DEPRECATION")
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        File(downloads, BACKUP_DIR_NAME).resolve(BACKUP_FILE_NAME)
    }

    fun saveRecentApks(apks: List<ApkInfo>) {
        val json = gson.toJson(apks.take(MAX_RECENT_APKS))
        // Use commit() for immediate synchronous write instead of apply()
        prefs.edit().putString(KEY_RECENT_APKS, json).commit()
        saveBackupToExternalStorage(json)
    }

    fun getRecentApks(): List<ApkInfo> {
        val json = prefs.getString(KEY_RECENT_APKS, null)
        val fromPrefs = if (json != null) parseApkList(json) else emptyList()
        if (fromPrefs.isNotEmpty()) return fromPrefs

        // Fallback for reinstall cases: restore from external backup if prefs are empty/corrupt.
        val restored = readBackupFromExternalStorage()
        if (restored.isNotEmpty()) {
            saveRecentApks(restored)
        }
        return restored
    }

    fun addApk(apkInfo: ApkInfo) {
        val currentApks = getRecentApks().toMutableList()
        currentApks.removeAll { isDuplicate(it, apkInfo) }
        currentApks.add(0, apkInfo)
        saveRecentApks(currentApks.take(MAX_RECENT_APKS))
    }

    /**
     * Two entries are considered duplicates if any of the following hold:
     * 1. Identical file path.
     * 2. Both have a non-null originalSharedPath that is equal (same source file,
     *    even if one was copied to a temp location).
     * 3. One's originalSharedPath equals the other's filePath (content-URI copy scenario).
     * 4. Same package name + same version code + same file basename
     *    (same build re-added under a different absolute path).
     */
    private fun isDuplicate(existing: ApkInfo, incoming: ApkInfo): Boolean {
        if (existing.filePath == incoming.filePath) return true

        val existingOriginal = existing.originalSharedPath
        val incomingOriginal = incoming.originalSharedPath
        if (existingOriginal != null && incomingOriginal != null &&
            existingOriginal == incomingOriginal) return true
        if (existingOriginal != null && existingOriginal == incoming.filePath) return true
        if (incomingOriginal != null && incomingOriginal == existing.filePath) return true

        return existing.packageName == incoming.packageName &&
            existing.versionCode == incoming.versionCode &&
            File(existing.filePath).name == File(incoming.filePath).name
    }

    fun removeApk(apkInfo: ApkInfo) {
        val currentApks = getRecentApks().toMutableList()
        currentApks.removeAll { it.packageName == apkInfo.packageName && it.filePath == apkInfo.filePath }
        saveRecentApks(currentApks)
    }

    fun updateApk(apkInfo: ApkInfo) {
        val currentApks = getRecentApks().toMutableList()
        val index = currentApks.indexOfFirst {
            it.packageName == apkInfo.packageName && it.filePath == apkInfo.filePath
        }
        if (index != -1) {
            currentApks[index] = apkInfo
            saveRecentApks(currentApks)
        }
    }

    fun saveLastScanDuration(durationMs: Long) {
        prefs.edit().putLong(KEY_LAST_SCAN_DURATION, durationMs).apply()
    }

    fun getLastScanDuration(): Long {
        return prefs.getLong(KEY_LAST_SCAN_DURATION, 0L)
    }

    fun saveSortOrder(order: String) {
        prefs.edit().putString(KEY_SORT_ORDER, order).apply()
    }

    fun getSortOrder(): String {
        return prefs.getString(KEY_SORT_ORDER, "RECENT") ?: "RECENT"
    }

    companion object {
        private const val PREFS_NAME = "devupdater_prefs"
        private const val KEY_RECENT_APKS = "recent_apks"
        private const val KEY_LAST_SCAN_DURATION = "last_scan_duration"
        private const val KEY_SORT_ORDER = "sort_order"
        private const val MAX_RECENT_APKS = 20
        private const val BACKUP_DIR_NAME = "DevUpdater"
        private const val BACKUP_FILE_NAME = "recent_apks_backup.json"
    }

    private fun parseApkList(json: String): List<ApkInfo> {
        return try {
            val type = object : TypeToken<List<ApkInfo>>() {}.type
            gson.fromJson<List<ApkInfo>>(json, type)?.take(MAX_RECENT_APKS) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveBackupToExternalStorage(json: String) {
        runCatching {
            externalBackupFile.parentFile?.mkdirs()
            externalBackupFile.writeText(json)
        }
    }

    private fun readBackupFromExternalStorage(): List<ApkInfo> {
        return runCatching {
            if (!externalBackupFile.exists()) return emptyList()
            val backupJson = externalBackupFile.readText()
            parseApkList(backupJson)
        }.getOrDefault(emptyList())
    }
}
