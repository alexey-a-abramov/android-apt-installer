package com.devupdater.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.devupdater.model.ApkInfo
import com.devupdater.model.UpdateStatus
import com.devupdater.utils.ApkManager
import com.devupdater.utils.PreferencesManager
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ApkItemState(
    val apkInfo: ApkInfo,
    val updateStatus: UpdateStatus
)

class ApkViewModel(application: Application) : AndroidViewModel(application) {
    private val apkManager = ApkManager(application)
    private val preferencesManager = PreferencesManager(application)

    private val _recentApks = MutableStateFlow<List<ApkItemState>>(emptyList())
    val recentApks: StateFlow<List<ApkItemState>> = _recentApks.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        loadRecentApks()
    }

    fun loadRecentApks() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val apks = preferencesManager.getRecentApks()
                _recentApks.value = apks.map { apkInfo ->
                    val file = File(apkInfo.filePath)
                    val currentModified = if (file.exists()) file.lastModified() else apkInfo.modifiedTimestamp
                    val normalizedInfo = apkInfo.copy(
                        modifiedTimestamp = when {
                            currentModified > 0L -> currentModified
                            apkInfo.modifiedTimestamp > 0L -> apkInfo.modifiedTimestamp
                            else -> apkInfo.timestamp
                        }
                    )
                    ApkItemState(
                        apkInfo = normalizedInfo,
                        updateStatus = apkManager.checkUpdateStatus(normalizedInfo)
                    )
                }
            } catch (e: Exception) {
                _errorMessage.value = "Error loading recent APKs: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun onApkSelected(uri: Uri) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val apkInfo = apkManager.parseApk(uri)
                if (apkInfo != null) {
                    preferencesManager.addApk(apkInfo)
                    loadRecentApks()
                } else {
                    _errorMessage.value = "Failed to parse APK file"
                }
            } catch (e: Exception) {
                _errorMessage.value = "Error reading APK: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun installApk(apkInfo: ApkInfo) {
        try {
            apkManager.installApk(apkInfo)
        } catch (e: Exception) {
            _errorMessage.value = "Error installing APK: ${e.message}"
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun refreshUpdateStatus() {
        loadRecentApks()
    }

    fun refreshApkInfo() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                // Check for built APK in the build output directory
                val buildApkPath = "/root/projects/devupdater/app/build/outputs/apk/debug/app-debug.apk"
                val buildApkFile = File(buildApkPath)

                if (buildApkFile.exists()) {
                    val buildApkInfo = apkManager.parseApkFile(buildApkPath)
                    if (buildApkInfo != null) {
                        _errorMessage.value = "Build APK found: ${buildApkInfo.appName} v${buildApkInfo.versionName} (${buildApkInfo.versionCode})"

                        // Optionally add it to recent APKs if not already present
                        val existingApks = preferencesManager.getRecentApks()
                        val alreadyExists = existingApks.any {
                            it.filePath == buildApkPath ||
                            (it.packageName == buildApkInfo.packageName &&
                             it.versionCode == buildApkInfo.versionCode)
                        }

                        if (!alreadyExists) {
                            preferencesManager.addApk(buildApkInfo)
                        }
                    } else {
                        _errorMessage.value = "Build APK exists but failed to parse version info"
                    }
                } else {
                    _errorMessage.value = "Build APK not found at: $buildApkPath"
                }

                // Refresh existing APKs in the list
                val refreshed = preferencesManager.getRecentApks().map { existing ->
                    apkManager.parseApkFile(
                        filePath = existing.filePath,
                        timestamp = existing.timestamp
                    ) ?: existing
                }
                preferencesManager.saveRecentApks(refreshed)
                loadRecentApks()
            } catch (e: Exception) {
                _errorMessage.value = "Error refreshing APK info: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
