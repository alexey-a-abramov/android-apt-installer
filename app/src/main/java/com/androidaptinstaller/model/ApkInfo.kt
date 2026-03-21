package com.androidaptinstaller.model

data class ApkInfo(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val appName: String,
    val filePath: String,
    val timestamp: Long,
    val modifiedTimestamp: Long = timestamp,
    val iconUri: String? = null,
    val originalSharedPath: String? = null,
    val lastInstalledTimestamp: Long? = null,
    val lastInstalledVersionName: String? = null,
    val lastInstalledVersionCode: Long? = null,
    val isIgnored: Boolean = false,
    val isAutoUpdateEnabled: Boolean = false
)

enum class UpdateStatus {
    NOT_INSTALLED,
    UPDATE_AVAILABLE,
    INSTALLED,
    DOWNGRADE
}
