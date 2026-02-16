package com.devupdater.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.devupdater.model.ApkInfo
import com.devupdater.model.UpdateStatus
import java.io.File

class ApkManager(private val context: Context) {
    private val packageManager: PackageManager = context.packageManager

    fun parseApk(uri: Uri): ApkInfo? {
        val filePath = getRealPathFromUri(uri) ?: return null
        return parseApkFile(filePath)
    }

    fun parseApkFile(filePath: String, timestamp: Long = System.currentTimeMillis()): ApkInfo? {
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
                iconUri = null
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun checkUpdateStatus(apkInfo: ApkInfo): UpdateStatus {
        return try {
            val installedInfo = packageManager.getPackageInfo(apkInfo.packageName, 0)
            val installedVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                installedInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                installedInfo.versionCode.toLong()
            }

            when {
                apkInfo.versionCode > installedVersionCode -> UpdateStatus.UPDATE_AVAILABLE
                apkInfo.versionCode == installedVersionCode -> UpdateStatus.INSTALLED
                else -> UpdateStatus.DOWNGRADE
            }
        } catch (e: PackageManager.NameNotFoundException) {
            UpdateStatus.NOT_INSTALLED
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

    fun getInstalledVersion(packageName: String): String? {
        return try {
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            packageInfo.versionName
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }
}
