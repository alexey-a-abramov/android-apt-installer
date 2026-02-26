package com.androidaptinstaller.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.androidaptinstaller.model.ApkInfo
import com.androidaptinstaller.model.UpdateStatus
import java.io.File

class ApkManager(private val context: Context) {
    private val packageManager: PackageManager = context.packageManager
    data class InstalledAppDetails(
        val versionName: String?,
        val versionCode: Long,
        val firstInstallTime: Long,
        val lastUpdateTime: Long
    )

    fun parseApk(uri: Uri): ApkInfo? {
        val originalSharedPath = uri.toString()
        val filePath = getRealPathFromUri(uri) ?: return null
        return parseApkFile(filePath, originalSharedPath = originalSharedPath)
    }

    fun parseApkFile(filePath: String, timestamp: Long = System.currentTimeMillis(), originalSharedPath: String? = null): ApkInfo? {
        return try {
            val file = File(filePath)
            val packageInfo = packageManager.getPackageArchiveInfo(
                filePath,
                PackageManager.GET_META_DATA
            ) ?: return null

            packageInfo.applicationInfo?.sourceDir = filePath
            packageInfo.applicationInfo?.publicSourceDir = filePath

            val appName = packageInfo.applicationInfo?.let {
                packageManager.getApplicationLabel(it).toString()
            } ?: packageInfo.packageName ?: "Unknown"

            ApkInfo(
                packageName = packageInfo.packageName ?: "",
                versionName = packageInfo.versionName ?: "Unknown",
                versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    packageInfo.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    packageInfo.versionCode.toLong()
                },
                appName = appName,
                filePath = filePath,
                timestamp = timestamp,
                modifiedTimestamp = file.lastModified(),
                iconUri = null,
                originalSharedPath = originalSharedPath
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun checkUpdateStatus(apkInfo: ApkInfo): UpdateStatus {
        val installed = getInstalledAppDetails(apkInfo.packageName) ?: return UpdateStatus.NOT_INSTALLED
        return when {
            apkInfo.versionCode > installed.versionCode -> UpdateStatus.UPDATE_AVAILABLE
            apkInfo.versionCode < installed.versionCode -> UpdateStatus.DOWNGRADE
            else -> {
                val apkModified = if (apkInfo.modifiedTimestamp > 0L) apkInfo.modifiedTimestamp else apkInfo.timestamp
                val installedDate = maxOf(installed.lastUpdateTime, installed.firstInstallTime)
                if (apkModified > installedDate) UpdateStatus.UPDATE_AVAILABLE else UpdateStatus.INSTALLED
            }
        }
    }

    fun installApk(apkInfo: ApkInfo) {
        try {
            val file = File(apkInfo.filePath)
            if (!file.exists()) return

            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
            } else {
                Uri.fromFile(file)
            }

            val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                data = uri
                putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                putExtra(Intent.EXTRA_RETURN_RESULT, false)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }

            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun openInstalledApp(packageName: String): Boolean {
        return try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            if (intent == null) {
                android.util.Log.e("ApkManager", "No launch intent for package: $packageName")
                return false
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            android.util.Log.e("ApkManager", "Failed to launch app: $packageName", e)
            e.printStackTrace()
            false
        }
    }

    private fun getRealPathFromUri(uri: Uri): String? {
        return when {
            uri.scheme == "file" -> uri.path
            uri.scheme == "content" -> {
                // Try to get path from content URI
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        // Create a temporary file
                        val tempFile = File(context.cacheDir, "temp_${System.currentTimeMillis()}.apk")
                        tempFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                        tempFile.absolutePath
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            }
            else -> uri.path
        }
    }

    fun isOriginalPathAccessible(apkInfo: ApkInfo): Boolean {
        val original = apkInfo.originalSharedPath ?: return false
        return try {
            val uri = Uri.parse(original)
            when {
                uri.scheme == "content" -> context.contentResolver.openInputStream(uri)?.use { true } ?: false
                uri.scheme == "file" -> File(uri.path ?: return false).exists()
                else -> File(original).exists()
            }
        } catch (e: Exception) {
            false
        }
    }

    fun resolveFilePathFromOriginal(apkInfo: ApkInfo): String? {
        val original = apkInfo.originalSharedPath ?: return null
        return try {
            val uri = Uri.parse(original)
            when {
                uri.scheme == "file" -> uri.path?.takeIf { File(it).exists() }
                uri.scheme == "content" -> null // can't resolve without fresh copy
                else -> original.takeIf { File(it).exists() }
            }
        } catch (e: Exception) {
            null
        }
    }

    fun getInstalledVersion(packageName: String): String? {
        return try {
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            packageInfo.versionName
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

    /** Returns (versionName, versionCode) for the currently installed app, or (null, null). */
    fun getInstalledPackageVersion(packageName: String): Pair<String?, Long?> {
        val details = getInstalledAppDetails(packageName) ?: return Pair(null, null)
        return Pair(details.versionName, details.versionCode)
    }

    fun getInstalledAppDetails(packageName: String): InstalledAppDetails? {
        return try {
            val info = packageManager.getPackageInfo(packageName, 0)
            InstalledAppDetails(
                versionName = info.versionName,
                versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                },
                firstInstallTime = info.firstInstallTime,
                lastUpdateTime = info.lastUpdateTime
            )
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }
}
