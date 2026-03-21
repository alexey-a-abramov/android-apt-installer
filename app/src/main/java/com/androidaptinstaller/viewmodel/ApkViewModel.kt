package com.androidaptinstaller.viewmodel

import android.app.Application
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import android.os.storage.StorageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.androidaptinstaller.model.ApkInfo
import com.androidaptinstaller.model.UpdateStatus
import com.androidaptinstaller.utils.ApkManager
import com.androidaptinstaller.utils.PreferencesManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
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

enum class SortOrder {
    RECENT,
    ALPHABETICAL
}

class ApkViewModel(application: Application) : AndroidViewModel(application) {
    private val apkManager = ApkManager(application)
    private val preferencesManager = PreferencesManager(application)
    private val autoUpdateObserversByDirectory = mutableMapOf<String, FileObserver>()
    private val watchedFileNamesByDirectory = mutableMapOf<String, Set<String>>()
    private var autoUpdatePollingJob: Job? = null
    private var autoUpdateRefreshJob: Job? = null

    private val _recentApks = MutableStateFlow<List<ApkItemState>>(emptyList())
    val recentApks: StateFlow<List<ApkItemState>> = _recentApks.asStateFlow()

    private val _ignoredApks = MutableStateFlow<List<ApkItemState>>(emptyList())
    val ignoredApks: StateFlow<List<ApkItemState>> = _ignoredApks.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _scanProgress = MutableStateFlow<Float?>(null)
    val scanProgress: StateFlow<Float?> = _scanProgress.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.valueOf(preferencesManager.getSortOrder()))
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        startAutoUpdateMonitoring()
        loadRecentApks()
    }

    override fun onCleared() {
        stopAutoUpdateMonitoring()
        super.onCleared()
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
        preferencesManager.saveSortOrder(order.name)
        applySorting()
    }

    private fun applySorting() {
        val currentList = _recentApks.value
        _recentApks.value = when (_sortOrder.value) {
            SortOrder.RECENT -> currentList.sortedByDescending { it.apkInfo.modifiedTimestamp }
            SortOrder.ALPHABETICAL -> currentList.sortedBy { it.apkInfo.appName.lowercase() }
        }
    }

    private fun startAutoUpdateMonitoring() {
        if (autoUpdatePollingJob?.isActive == true) return
        autoUpdatePollingJob = viewModelScope.launch {
            while (isActive) {
                refreshAutoUpdatedEntries()
                delay(AUTO_UPDATE_POLL_INTERVAL_MS)
            }
        }
        rebuildAutoUpdateObservers(preferencesManager.getRecentApks())
    }

    private fun stopAutoUpdateMonitoring() {
        autoUpdatePollingJob?.cancel()
        autoUpdatePollingJob = null
        autoUpdateRefreshJob?.cancel()
        autoUpdateRefreshJob = null
        autoUpdateObserversByDirectory.values.forEach { it.stopWatching() }
        autoUpdateObserversByDirectory.clear()
        watchedFileNamesByDirectory.clear()
    }

    private fun requestAutoUpdateRefresh() {
        if (autoUpdateRefreshJob?.isActive == true) return
        autoUpdateRefreshJob = viewModelScope.launch {
            refreshAutoUpdatedEntries()
        }
    }

    private fun rebuildAutoUpdateObservers(allEntries: List<ApkInfo>) {
        val watchedByDirectory = allEntries
            .asSequence()
            .filter { it.isAutoUpdateEnabled && !it.isIgnored }
            .map { File(it.filePath) }
            .filter { it.parentFile != null }
            .groupBy(
                keySelector = { it.parentFile!!.absolutePath },
                valueTransform = { it.name }
            )
            .mapValues { it.value.toSet() }

        val removedDirectories = autoUpdateObserversByDirectory.keys - watchedByDirectory.keys
        removedDirectories.forEach { directory ->
            autoUpdateObserversByDirectory.remove(directory)?.stopWatching()
            watchedFileNamesByDirectory.remove(directory)
        }

        watchedByDirectory.forEach { (directory, names) ->
            watchedFileNamesByDirectory[directory] = names
            if (autoUpdateObserversByDirectory.containsKey(directory)) return@forEach

            val observer = object : FileObserver(
                directory,
                FileObserver.CLOSE_WRITE or
                    FileObserver.MOVED_TO or
                    FileObserver.CREATE or
                    FileObserver.MODIFY or
                    FileObserver.DELETE or
                    FileObserver.DELETE_SELF
            ) {
                override fun onEvent(event: Int, path: String?) {
                    val changedName = path ?: return requestAutoUpdateRefresh()
                    val expected = watchedFileNamesByDirectory[directory] ?: emptySet()
                    if (changedName in expected) {
                        requestAutoUpdateRefresh()
                    }
                }
            }
            observer.startWatching()
            autoUpdateObserversByDirectory[directory] = observer
        }
    }

    private suspend fun refreshAutoUpdatedEntries() {
        withContext(Dispatchers.IO) {
            val existing = preferencesManager.getRecentApks()
            if (existing.isEmpty()) return@withContext

            val refreshed = existing.toMutableList()
            var changed = false

            existing.forEachIndexed { index, apkInfo ->
                if (!apkInfo.isAutoUpdateEnabled || apkInfo.isIgnored) return@forEachIndexed

                val file = File(apkInfo.filePath)
                if (!file.exists()) return@forEachIndexed

                val currentModified = file.lastModified()
                if (currentModified <= 0L || currentModified == apkInfo.modifiedTimestamp) return@forEachIndexed

                val reparsed = apkManager.parseApkFile(
                    filePath = apkInfo.filePath,
                    timestamp = apkInfo.timestamp,
                    originalSharedPath = apkInfo.originalSharedPath
                )
                val updated = reparsed?.copy(
                    lastInstalledTimestamp = apkInfo.lastInstalledTimestamp,
                    lastInstalledVersionName = apkInfo.lastInstalledVersionName,
                    lastInstalledVersionCode = apkInfo.lastInstalledVersionCode,
                    isIgnored = apkInfo.isIgnored,
                    isAutoUpdateEnabled = apkInfo.isAutoUpdateEnabled
                ) ?: apkInfo.copy(modifiedTimestamp = currentModified)

                refreshed[index] = updated
                changed = true
            }

            if (changed) {
                preferencesManager.saveRecentApks(refreshed)
                withContext(Dispatchers.Main) {
                    loadRecentApks()
                }
            } else {
                withContext(Dispatchers.Main) {
                    rebuildAutoUpdateObservers(existing)
                }
            }
        }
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
                                        isIgnored = apkInfo.isIgnored,
                                        isAutoUpdateEnabled = apkInfo.isAutoUpdateEnabled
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

                    // Save updated timestamp back to preferences if it changed
                    if (normalizedInfo.modifiedTimestamp != resolvedInfo.modifiedTimestamp) {
                        preferencesManager.updateApk(normalizedInfo)
                    }

                    val installed = apkManager.getInstalledAppDetails(normalizedInfo.packageName)
                    val status = apkManager.checkUpdateStatus(normalizedInfo)
                    
                    // Trigger auto-update if enabled and update is available
                    if (normalizedInfo.isAutoUpdateEnabled && status == UpdateStatus.UPDATE_AVAILABLE) {
                        installApk(normalizedInfo)
                    }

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

                _recentApks.value = when (_sortOrder.value) {
                    SortOrder.RECENT -> active.sortedByDescending { it.apkInfo.modifiedTimestamp }
                    SortOrder.ALPHABETICAL -> active.sortedBy { it.apkInfo.appName.lowercase() }
                }
                _ignoredApks.value = ignored
                rebuildAutoUpdateObservers(preferencesManager.getRecentApks())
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

    fun toggleAutoUpdate(apkInfo: ApkInfo, enabled: Boolean) {
        val updated = apkInfo.copy(isAutoUpdateEnabled = enabled)
        preferencesManager.updateApk(updated)
        rebuildAutoUpdateObservers(preferencesManager.getRecentApks())
        
        // Update UI state
        viewModelScope.launch {
            _recentApks.value = _recentApks.value.map { item ->
                if (item.apkInfo.packageName == apkInfo.packageName &&
                    item.apkInfo.filePath == apkInfo.filePath
                ) {
                    item.copy(apkInfo = updated)
                } else {
                    item
                }
            }
        }
        
        // If enabled and update is available, trigger install
        if (enabled) {
            val status = apkManager.checkUpdateStatus(updated)
            if (status == UpdateStatus.UPDATE_AVAILABLE) {
                installApk(updated)
            }
        }
    }

    fun installApk(apkInfo: ApkInfo) {
        try {
            apkManager.installApk(apkInfo)

            // Check installation success at 5, 12, 30, 70 seconds
            viewModelScope.launch {
                val checkIntervals = listOf(5000L, 12000L, 30000L, 70000L)
                var lastCheckTime = 0L

                for (interval in checkIntervals) {
                    val delayTime = interval - lastCheckTime
                    kotlinx.coroutines.delay(delayTime)
                    lastCheckTime = interval

                    val installed = apkManager.getInstalledAppDetails(apkInfo.packageName)
                    if (installed != null && installed.versionCode == apkInfo.versionCode) {
                        // Successfully installed - update timestamp
                        val updatedInfo = apkInfo.copy(
                            lastInstalledTimestamp = System.currentTimeMillis(),
                            lastInstalledVersionName = apkInfo.versionName,
                            lastInstalledVersionCode = apkInfo.versionCode
                        )
                        preferencesManager.updateApk(updatedInfo)

                        // Update UI state
                        _recentApks.value = _recentApks.value.map { item ->
                            if (item.apkInfo.packageName == apkInfo.packageName &&
                                item.apkInfo.filePath == apkInfo.filePath
                            ) {
                                item.copy(apkInfo = updatedInfo)
                            } else {
                                item
                            }
                        }
                        return@launch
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
        // Save ignored status immediately (synchronously)
        val ignored = apkInfo.copy(isIgnored = true)
        preferencesManager.updateApk(ignored)

        // Reload UI
        viewModelScope.launch {
            loadRecentApks()
        }
    }

    /** Moves an ignored APK back to the active list (re-checked on next load). */
    fun stopIgnoring(apkInfo: ApkInfo) {
        // Save un-ignored status immediately (synchronously)
        val updated = apkInfo.copy(isIgnored = false)
        preferencesManager.updateApk(updated)

        // Reload UI
        viewModelScope.launch {
            loadRecentApks()
        }
    }

    /** Permanently removes an ignored APK from all tracking. */
    fun deleteIgnored(apkInfo: ApkInfo) {
        // Delete immediately (synchronously)
        preferencesManager.removeApk(apkInfo)
        rebuildAutoUpdateObservers(preferencesManager.getRecentApks())

        // Update UI
        viewModelScope.launch {
            _ignoredApks.value = _ignoredApks.value.filter {
                !(it.apkInfo.packageName == apkInfo.packageName &&
                        it.apkInfo.filePath == apkInfo.filePath)
            }
        }
    }

    /** Deletes the APK file from disk and removes from tracking. */
    fun deleteApkFile(apkInfo: ApkInfo): Boolean {
        return try {
            val file = File(apkInfo.filePath)
            val deleted = if (file.exists()) file.delete() else false

            // Remove from tracking regardless
            preferencesManager.removeApk(apkInfo)
            rebuildAutoUpdateObservers(preferencesManager.getRecentApks())

            // Update UI - remove from both lists
            viewModelScope.launch {
                _recentApks.value = _recentApks.value.filter {
                    !(it.apkInfo.packageName == apkInfo.packageName &&
                            it.apkInfo.filePath == apkInfo.filePath)
                }
                _ignoredApks.value = _ignoredApks.value.filter {
                    !(it.apkInfo.packageName == apkInfo.packageName &&
                            it.apkInfo.filePath == apkInfo.filePath)
                }
            }

            if (deleted) {
                _errorMessage.value = "File deleted successfully"
            } else {
                _errorMessage.value = "File already deleted or not found"
            }
            deleted
        } catch (e: Exception) {
            _errorMessage.value = "Error deleting file: ${e.message}"
            false
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun refreshUpdateStatus() {
        loadRecentApks()
    }

    /** Re-parses every tracked APK from its stored path to pick up version/timestamp changes.
     *  Automatically removes ignored APKs if their files are gone. */
    fun refreshApkInfo() {
        viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            val recentApks = preferencesManager.getRecentApks()
            val totalItems = recentApks.size
            val expectedTimePerItem = 50L // milliseconds - estimated time to parse one APK
            val expectedDuration = totalItems * expectedTimePerItem

            _isLoading.value = true
            _errorMessage.value = null
            _scanProgress.value = if (totalItems > 0) 0f else null

            val progressJob = if (totalItems > 0) {
                launch {
                    val updateInterval = 100L
                    while (true) {
                        val elapsed = System.currentTimeMillis() - startTime
                        val progress = (elapsed.toFloat() / expectedDuration).coerceAtMost(0.99f)
                        _scanProgress.value = progress
                        kotlinx.coroutines.delay(updateInterval)
                    }
                }
            } else null

            try {
                val refreshed = recentApks.mapNotNull { existing ->
                    val file = File(existing.filePath)
                    when {
                        file.exists() -> {
                            // File exists - re-parse it
                            apkManager.parseApkFile(
                                filePath = existing.filePath,
                                timestamp = existing.timestamp,
                                originalSharedPath = existing.originalSharedPath
                            )?.copy(
                                lastInstalledTimestamp = existing.lastInstalledTimestamp,
                                lastInstalledVersionName = existing.lastInstalledVersionName,
                                lastInstalledVersionCode = existing.lastInstalledVersionCode,
                                isIgnored = existing.isIgnored,
                                isAutoUpdateEnabled = existing.isAutoUpdateEnabled
                            ) ?: existing
                        }
                        existing.isIgnored -> {
                            // File is gone and ignored - remove it completely
                            null
                        }
                        else -> {
                            // File is gone but not ignored yet - keep it (will be auto-ignored)
                            existing
                        }
                    }
                }
                preferencesManager.saveRecentApks(refreshed)
                loadRecentApks()
            } catch (e: Exception) {
                _errorMessage.value = "Error refreshing: ${e.message}"
            } finally {
                progressJob?.cancel()
                _scanProgress.value = null
                _isLoading.value = false
            }
        }
    }

    /** Refreshes only the modified dates of tracked files (lightweight pull-to-refresh).
     *  Automatically removes ignored APKs if their files are gone. */
    fun refreshModifiedDates(): Job {
        return viewModelScope.launch {
            _isLoading.value = true
            try {
                val updated = withContext(Dispatchers.IO) {
                    val current = preferencesManager.getRecentApks()
                    var changed = false

                    val refreshed = current.mapNotNull { existing ->
                        val file = File(existing.filePath)
                        when {
                            file.exists() -> {
                                val currentModified = file.lastModified()
                                if (currentModified > 0L && currentModified != existing.modifiedTimestamp) {
                                    changed = true
                                    existing.copy(modifiedTimestamp = currentModified)
                                } else {
                                    existing
                                }
                            }
                            existing.isIgnored -> {
                                changed = true
                                null
                            }
                            else -> existing
                        }
                    }

                    if (changed) {
                        preferencesManager.saveRecentApks(refreshed)
                    }
                    refreshed
                }

                // Lightweight UI refresh: only swap apkInfo for currently shown items.
                val updatedByKey = updated.associateBy { "${it.packageName}|${it.filePath}" }
                val active = _recentApks.value.mapNotNull { item ->
                    updatedByKey["${item.apkInfo.packageName}|${item.apkInfo.filePath}"]?.let { info ->
                        item.copy(apkInfo = info)
                    }
                }
                val ignored = _ignoredApks.value.mapNotNull { item ->
                    updatedByKey["${item.apkInfo.packageName}|${item.apkInfo.filePath}"]?.let { info ->
                        item.copy(apkInfo = info)
                    }
                }

                _recentApks.value = when (_sortOrder.value) {
                    SortOrder.RECENT -> active.sortedByDescending { it.apkInfo.modifiedTimestamp }
                    SortOrder.ALPHABETICAL -> active.sortedBy { it.apkInfo.appName.lowercase() }
                }
                _ignoredApks.value = ignored
                rebuildAutoUpdateObservers(updated)
            } catch (e: Exception) {
                _errorMessage.value = "Error refreshing dates: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Recursively scans ALL available storage including Termux root, internal storage, and external SD cards for all APK files. */
    fun scanSharedStorage() {
        viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            val expectedDuration = preferencesManager.getLastScanDuration()
            _isLoading.value = true
            _errorMessage.value = null
            _scanProgress.value = if (expectedDuration > 0) 0f else null

            val progressJob = if (expectedDuration > 0) {
                launch {
                    val updateInterval = 100L
                    while (true) {
                        val elapsed = System.currentTimeMillis() - startTime
                        val progress = (elapsed.toFloat() / expectedDuration).coerceAtMost(0.99f)
                        _scanProgress.value = progress
                        kotlinx.coroutines.delay(updateInterval)
                    }
                }
            } else null

            try {
                val scanRoots = mutableListOf<File>()

                // Add Termux home if it exists
                val termuxRoot = File("/data/data/com.termux/files/home")
                if (termuxRoot.exists() && termuxRoot.isDirectory) {
                    scanRoots.add(termuxRoot)
                }

                // Get all storage volumes using StorageManager
                val storageManager = getApplication<Application>().getSystemService(android.content.Context.STORAGE_SERVICE) as StorageManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    storageManager.storageVolumes.forEach { volume ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            volume.directory?.let { dir ->
                                if (dir.exists() && dir.isDirectory && dir.canRead()) {
                                    scanRoots.add(dir)
                                }
                            }
                        }
                    }
                }

                // Fallback: Add common storage paths
                listOf(
                    Environment.getExternalStorageDirectory(),
                    File("/storage/emulated/0"),
                    File("/sdcard")
                ).forEach { dir ->
                    if (dir.exists() && dir.isDirectory && dir.canRead()) {
                        scanRoots.add(dir)
                    }
                }

                // Also scan /storage directory for external SD cards
                val storageDir = File("/storage")
                if (storageDir.exists() && storageDir.isDirectory) {
                    storageDir.listFiles()?.forEach { dir ->
                        if (dir.isDirectory &&
                            dir.canRead() &&
                            !dir.name.equals("emulated", ignoreCase = true) &&
                            !dir.name.equals("self", ignoreCase = true)) {
                            scanRoots.add(dir)
                        }
                    }
                }

                // Remove duplicates by canonical path
                val uniqueRoots = scanRoots.distinctBy { root ->
                    runCatching { root.canonicalPath }.getOrElse { root.absolutePath }
                }.filter { it.exists() && it.isDirectory }

                val ignoredEntries = preferencesManager.getRecentApks().filter { it.isIgnored }

                val apkFiles = withContext(Dispatchers.IO) {
                    val collected = mutableListOf<File>()
                    uniqueRoots.forEach { root ->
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

                val actualDuration = System.currentTimeMillis() - startTime
                preferencesManager.saveLastScanDuration(actualDuration)

                _errorMessage.value = "Scan complete — found $added APK(s)"
                loadRecentApks()
            } catch (e: Exception) {
                _errorMessage.value = "Scan error: ${e.message}"
            } finally {
                progressJob?.cancel()
                _scanProgress.value = null
                _isLoading.value = false
            }
        }
    }

    companion object {
        private const val AUTO_UPDATE_POLL_INTERVAL_MS = 30_000L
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
        // No depth limit - scan everything recursively
        val children = dir.listFiles() ?: return
        for (child in children) {
            try {
                when {
                    child.isDirectory && child.canRead() -> collect(child, result, depth + 1)
                    child.name.endsWith(".apk", ignoreCase = true) && child.canRead() -> result.add(child)
                }
            } catch (e: SecurityException) {
                // Skip directories/files we can't access
                continue
            }
        }
    }
}
