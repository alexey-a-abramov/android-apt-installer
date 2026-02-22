package com.androidaptinstaller.viewmodel

import android.app.Application
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.androidaptinstaller.model.ApkInfo
import com.androidaptinstaller.model.UpdateStatus
import com.androidaptinstaller.utils.ApkManager
import com.androidaptinstaller.utils.PreferencesManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ApkItemState(
    val apkInfo: ApkInfo,
    val updateStatus: UpdateStatus,
    val installedVersionName: String? = null,
    val installedVersionCode: Long? = null,
    val installedFirstInstallTime: Long? = null,
    val installedLastUpdateTime: Long? = null
)

class ApkViewModel(application: Application) : AndroidViewModel(application) {
    private val apkManager = ApkManager(application)
    private val preferencesManager = PreferencesManager(application)

    private val _recentApks = MutableStateFlow<List<ApkItemState>>(emptyList())
    val recentApks: StateFlow<List<ApkItemState>> = _recentApks.asStateFlow()

    private val _ignoredApks = MutableStateFlow<List<ApkItemState>>(emptyList())
    val ignoredApks: StateFlow<List<ApkItemState>> = _ignoredApks.asStateFlow()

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
                val active = mutableListOf<ApkItemState>()
                val ignored = mutableListOf<ApkItemState>()

                for (apkInfo in apks) {
                    var resolvedInfo = apkInfo

                    // Skip auto-ignore logic for items the user manually kept ignored
                    if (!resolvedInfo.isIgnored) {
                        val file = File(apkInfo.filePath)
                        if (!file.exists()) {
                            // Try to recover via original path
                            val fallbackPath = apkManager.resolveFilePathFromOriginal(apkInfo)
                            if (fallbackPath != null) {
                                val reparsed = apkManager.parseApkFile(
                                    filePath = fallbackPath,
                                    timestamp = apkInfo.timestamp,
                                    originalSharedPath = apkInfo.originalSharedPath
                                )
                                if (reparsed != null) {
                                    resolvedInfo = reparsed.copy(
                                        lastInstalledTimestamp = apkInfo.lastInstalledTimestamp,
                                        lastInstalledVersionName = apkInfo.lastInstalledVersionName,
                                        lastInstalledVersionCode = apkInfo.lastInstalledVersionCode,
                                        isIgnored = apkInfo.isIgnored
                                    )
                                    preferencesManager.updateApk(resolvedInfo)
                                }
                            }
                            // Still missing → move to ignored list automatically
                            if (!File(resolvedInfo.filePath).exists()) {
                                resolvedInfo = resolvedInfo.copy(isIgnored = true)
                                preferencesManager.updateApk(resolvedInfo)
                            }
                        }
                    }

                    val resolvedFile = File(resolvedInfo.filePath)
                    val currentModified = if (resolvedFile.exists()) resolvedFile.lastModified() else resolvedInfo.modifiedTimestamp
                    val normalizedInfo = resolvedInfo.copy(
                        modifiedTimestamp = when {
                            currentModified > 0L -> currentModified
                            resolvedInfo.modifiedTimestamp > 0L -> resolvedInfo.modifiedTimestamp
                            else -> resolvedInfo.timestamp
                        }
                    )
                    val installed = apkManager.getInstalledAppDetails(normalizedInfo.packageName)
                    val status = apkManager.checkUpdateStatus(normalizedInfo)
                    val state = ApkItemState(
                        apkInfo = normalizedInfo,
                        updateStatus = status,
                        installedVersionName = installed?.versionName,
                        installedVersionCode = installed?.versionCode,
                        installedFirstInstallTime = installed?.firstInstallTime,
                        installedLastUpdateTime = installed?.lastUpdateTime
                    )
                    if (normalizedInfo.isIgnored) ignored.add(state) else active.add(state)
                }

                _recentApks.value = active
                _ignoredApks.value = ignored
            } catch (e: Exception) {
                _errorMessage.value = "Error loading recent APKs: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Called from the system document picker (content:// URI). */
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

    /** Called from the in-app file browser. Uses the real path directly — no temp copy. */
    fun onApkFilePathSelected(filePath: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val apkInfo = apkManager.parseApkFile(filePath, originalSharedPath = filePath)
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
            viewModelScope.launch {
                val updatedInfo = apkInfo.copy(
                lastInstalledTimestamp = System.currentTimeMillis(),
                lastInstalledVersionName = apkInfo.versionName,
                lastInstalledVersionCode = apkInfo.versionCode
            )
                preferencesManager.updateApk(updatedInfo)
                _recentApks.value = _recentApks.value.map { item ->
                    if (item.apkInfo.packageName == apkInfo.packageName &&
                        item.apkInfo.filePath == apkInfo.filePath
                    ) {
                        item.copy(apkInfo = updatedInfo)
                    } else {
                        item
                    }
                }
            }
        } catch (e: Exception) {
            _errorMessage.value = "Error installing APK: ${e.message}"
        }
    }

    fun openInstalledApp(apkInfo: ApkInfo) {
        val opened = apkManager.openInstalledApp(apkInfo.packageName)
        if (!opened) {
            _errorMessage.value = "Couldn't open app"
        }
    }

    fun removeApk(apkInfo: ApkInfo) {
        viewModelScope.launch {
            val ignored = apkInfo.copy(isIgnored = true)
            preferencesManager.updateApk(ignored)
            loadRecentApks()
        }
    }

    /** Moves an ignored APK back to the active list (re-checked on next load). */
    fun stopIgnoring(apkInfo: ApkInfo) {
        viewModelScope.launch {
            val updated = apkInfo.copy(isIgnored = false)
            preferencesManager.updateApk(updated)
            loadRecentApks()
        }
    }

    /** Permanently removes an ignored APK from all tracking. */
    fun deleteIgnored(apkInfo: ApkInfo) {
        viewModelScope.launch {
            preferencesManager.removeApk(apkInfo)
            _ignoredApks.value = _ignoredApks.value.filter {
                !(it.apkInfo.packageName == apkInfo.packageName &&
                        it.apkInfo.filePath == apkInfo.filePath)
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun refreshUpdateStatus() {
        loadRecentApks()
    }

    /** Re-parses every tracked APK from its stored path to pick up version/timestamp changes. */
    fun refreshApkInfo() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val refreshed = preferencesManager.getRecentApks().map { existing ->
                    val file = File(existing.filePath)
                    if (file.exists()) {
                        apkManager.parseApkFile(
                            filePath = existing.filePath,
                            timestamp = existing.timestamp,
                            originalSharedPath = existing.originalSharedPath
                        )?.copy(
                            lastInstalledTimestamp = existing.lastInstalledTimestamp,
                            lastInstalledVersionName = existing.lastInstalledVersionName,
                            lastInstalledVersionCode = existing.lastInstalledVersionCode,
                            isIgnored = existing.isIgnored
                        ) ?: existing
                    } else {
                        existing
                    }
                }
                preferencesManager.saveRecentApks(refreshed)
                loadRecentApks()
            } catch (e: Exception) {
                _errorMessage.value = "Error refreshing: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Recursively scans Termux root + shared storage for all APK files. */
    fun scanSharedStorage() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val sharedRoot = Environment.getExternalStorageDirectory()
                val termuxRoot = File("/data/data/com.termux/files/home")
                val scanRoots = listOf(termuxRoot, sharedRoot)
                    .distinctBy { it.absolutePath }
                    .filter { it.exists() && it.isDirectory }
                val ignoredEntries = preferencesManager.getRecentApks().filter { it.isIgnored }

                val apkFiles = withContext(Dispatchers.IO) {
                    val collected = mutableListOf<File>()
                    scanRoots.forEach { root ->
                        collect(root, collected, depth = 0)
                    }
                    collected
                        .distinctBy { file ->
                            runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
                        }
                }

                var added = 0
                for (apkFile in apkFiles) {
                    val info = apkManager.parseApkFile(
                        filePath = apkFile.absolutePath,
                        originalSharedPath = apkFile.absolutePath
                    ) ?: continue
                    if (isIgnoredExactMatch(info, ignoredEntries)) continue
                    preferencesManager.addApk(info)
                    added++
                }
                _errorMessage.value = "Scan complete — found $added APK(s)"
                loadRecentApks()
            } catch (e: Exception) {
                _errorMessage.value = "Scan error: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun isIgnoredExactMatch(candidate: ApkInfo, ignoredEntries: List<ApkInfo>): Boolean {
        return ignoredEntries.any { ignored ->
            ignored.packageName == candidate.packageName &&
                ignored.versionCode == candidate.versionCode &&
                (
                    ignored.filePath == candidate.filePath ||
                        (
                            ignored.originalSharedPath != null &&
                                ignored.originalSharedPath == candidate.originalSharedPath
                            )
                    )
        }
    }

    private fun collect(dir: File, result: MutableList<File>, depth: Int) {
        if (depth > 6) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            when {
                child.isDirectory -> collect(child, result, depth + 1)
                child.name.endsWith(".apk", ignoreCase = true) -> result.add(child)
            }
        }
    }
}
