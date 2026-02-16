package com.devupdater.model

data class ApkInfo(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val appName: String,
    val filePath: String,
    val timestamp: Long,
    val modifiedTimestamp: Long = timestamp,
    val iconUri: String? = null
)

enum class UpdateStatus {
    NOT_INSTALLED,
    UPDATE_AVAILABLE,
    INSTALLED,
    DOWNGRADE
}
