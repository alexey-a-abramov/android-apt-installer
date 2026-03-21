package com.androidaptinstaller.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidaptinstaller.BuildConfig
import com.androidaptinstaller.R
import com.androidaptinstaller.model.ApkInfo
import com.androidaptinstaller.ui.components.ApkListItem
import com.androidaptinstaller.ui.components.BrowserMode
import com.androidaptinstaller.ui.components.DEFAULT_BROWSE_ROOT
import com.androidaptinstaller.ui.components.FileBrowserDialog
import com.androidaptinstaller.viewmodel.ApkItemState
import com.androidaptinstaller.viewmodel.ApkViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MainScreen(
    viewModel: ApkViewModel,
    modifier: Modifier = Modifier
) {
    val recentApks by viewModel.recentApks.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val ignoredApks by viewModel.ignoredApks.collectAsStateWithLifecycle()

    var showAboutDialog by remember { mutableStateOf(false) }
    var showFileBrowser by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFabMenu by remember { mutableStateOf(false) }
    var showIgnoredDialog by remember { mutableStateOf(false) }

    val pullToRefreshState = rememberPullToRefreshState()

    LaunchedEffect(pullToRefreshState.isRefreshing) {
        if (pullToRefreshState.isRefreshing) {
            viewModel.refreshModifiedDates().join()
            pullToRefreshState.endRefresh()
        }
    }

    val pickApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.onApkSelected(it) }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(message = it, duration = SnackbarDuration.Short)
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    // Add APK button with long-press menu
                    val addInteractionSource = remember { MutableInteractionSource() }
                    Box {
                        IconButton(
                            onClick = {},
                            interactionSource = addInteractionSource
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.pick_apk)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .combinedClickable(
                                    interactionSource = addInteractionSource,
                                    indication = null,
                                    onClick = { showFileBrowser = true },
                                    onLongClick = { showFabMenu = true }
                                )
                        )
                        DropdownMenu(
                            expanded = showFabMenu,
                            onDismissRequest = { showFabMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("System file picker") },
                                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                onClick = {
                                    showFabMenu = false
                                    pickApkLauncher.launch("application/vnd.android.package-archive")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Browse storage") },
                                leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                                onClick = {
                                    showFabMenu = false
                                    showFileBrowser = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Scan for APKs") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                onClick = {
                                    showFabMenu = false
                                    viewModel.scanSharedStorage()
                                }
                            )
                        }
                    }
                    // Sorting options
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.Sort,
                                contentDescription = "Sort order"
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Recent First") },
                                onClick = {
                                    showSortMenu = false
                                    viewModel.setSortOrder(com.androidaptinstaller.viewmodel.SortOrder.RECENT)
                                },
                                trailingIcon = {
                                    if (sortOrder == com.androidaptinstaller.viewmodel.SortOrder.RECENT) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Alphabetical") },
                                onClick = {
                                    showSortMenu = false
                                    viewModel.setSortOrder(com.androidaptinstaller.viewmodel.SortOrder.ALPHABETICAL)
                                },
                                trailingIcon = {
                                    if (sortOrder == com.androidaptinstaller.viewmodel.SortOrder.ALPHABETICAL) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                }
                            )
                        }
                    }
                    // Overflow menu
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More options"
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            if (ignoredApks.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                R.string.ignored_files,
                                                ignoredApks.size
                                            )
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.VisibilityOff, contentDescription = null)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showIgnoredDialog = true
                                    }
                                )
                                HorizontalDivider()
                            }
                            DropdownMenuItem(
                                text = { Text("Scan for APKs") },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.scanSharedStorage()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.about)) },
                                onClick = {
                                    showOverflowMenu = false
                                    showAboutDialog = true
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (scanProgress != null) {
                LinearProgressIndicator(
                    progress = { scanProgress!! },
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (isLoading && recentApks.isEmpty()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(pullToRefreshState.nestedScrollConnection)
            ) {
                when {
                    isLoading && recentApks.isEmpty() -> {
                        // Empty on purpose: LinearProgressIndicator is shown above
                    }
                    recentApks.isEmpty() -> {
                        EmptyState(modifier = Modifier.align(Alignment.Center))
                    }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        item {
                            Text(
                                text = stringResource(R.string.recent_apks),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        items(
                            items = recentApks,
                            key = { "${it.apkInfo.packageName}_${it.apkInfo.timestamp}" }
                        ) { apkItemState ->
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    if (value == SwipeToDismissBoxValue.EndToStart) {
                                        viewModel.removeApk(apkItemState.apkInfo)
                                        true
                                    } else {
                                        false
                                    }
                                }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = false,
                                backgroundContent = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 12.dp, vertical = 3.dp)
                                            .background(
                                                color = Color(0xFFFF6F00),
                                                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                                            ),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VisibilityOff,
                                            contentDescription = "Ignore",
                                            tint = Color.White,
                                            modifier = Modifier.padding(end = 20.dp)
                                        )
                                    }
                                }
                            ) {
                                ApkListItem(
                                    apkItemState = apkItemState,
                                    onInstallClick = { viewModel.installApk(apkItemState.apkInfo) },
                                    onOpenClick = { viewModel.openInstalledApp(apkItemState.apkInfo) },
                                    onAutoUpdateChange = { enabled ->
                                        viewModel.toggleAutoUpdate(apkItemState.apkInfo, enabled)
                                    },
                                    onIgnore = { viewModel.removeApk(apkItemState.apkInfo) },
                                    onDelete = { viewModel.deleteApkFile(apkItemState.apkInfo) }
                                )
                            }
                        }
                    }
                }
            }

            PullToRefreshContainer(
                state = pullToRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

    // ── File browser — pick an APK ─────────────────────────────────────────
    if (showFileBrowser) {
        FileBrowserDialog(
            initialPath = DEFAULT_BROWSE_ROOT,
            mode = BrowserMode.PickFile,
            onDismiss = { showFileBrowser = false },
            onResult = { path ->
                showFileBrowser = false
                viewModel.onApkFilePathSelected(path)
            }
        )
    }

    // ── Ignored files dialog ───────────────────────────────────────────────
    if (showIgnoredDialog) {
        IgnoredFilesDialog(
            ignoredApks = ignoredApks,
            onStopIgnoring = { viewModel.stopIgnoring(it) },
            onDeleteFromTracking = { viewModel.deleteIgnored(it) },
            onDeleteFile = { viewModel.deleteApkFile(it) },
            onDismiss = { showIgnoredDialog = false }
        )
    }

    // ── About dialog ──────────────────────────────────────────────────────
    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val buildDate = remember {
        val dateFormat = java.text.SimpleDateFormat("yyyy MMM dd - HH:mm:ss", java.util.Locale.getDefault())
        dateFormat.format(java.util.Date(BuildConfig.BUILD_TIME))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Android APT Installer helps you manage and install APK files on your device.",
                    style = MaterialTheme.typography.bodyMedium
                )
                HorizontalDivider()
                Text(
                    text = "What it does:",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "• Track APK files across all storage volumes\n" +
                           "• Detect when apps have updates available\n" +
                           "• Install APKs with a single tap\n" +
                           "• Launch installed apps directly\n" +
                           "• Remember installation history\n" +
                           "• Scan entire device for APK files",
                    style = MaterialTheme.typography.bodySmall
                )
                HorizontalDivider()
                Text(
                    text = "Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Built: $buildDate",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IgnoredFilesDialog(
    ignoredApks: List<ApkItemState>,
    onStopIgnoring: (ApkInfo) -> Unit,
    onDeleteFromTracking: (ApkInfo) -> Unit,
    onDeleteFile: (ApkInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var deleteConfirmationItem by remember { mutableStateOf<ApkInfo?>(null) }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ignored_files_title)) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { paddingValues ->
        if (ignoredApks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.no_ignored_files),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(ignoredApks, key = { "${it.apkInfo.packageName}_${it.apkInfo.filePath}" }) { item ->
                    val apkIcon = remember(item.apkInfo.filePath) {
                        loadApkIcon(context, item.apkInfo.filePath)
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 3.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (apkIcon != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = apkIcon,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }

                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = item.apkInfo.appName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.file_missing),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            IconButton(
                                onClick = { onStopIgnoring(item.apkInfo) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Default.Undo,
                                    contentDescription = stringResource(R.string.stop_ignoring),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            IconButton(
                                onClick = { deleteConfirmationItem = item.apkInfo },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete file",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }

    // Confirmation dialog for file deletion
    deleteConfirmationItem?.let { apkInfo ->
        AlertDialog(
            onDismissRequest = { deleteConfirmationItem = null },
            title = { Text("Delete APK File?") },
            text = {
                Column {
                    Text("Do you want to delete the APK file from disk or just remove it from the ignored list?")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = apkInfo.appName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = apkInfo.filePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFile(apkInfo)
                        deleteConfirmationItem = null
                    }
                ) {
                    Text("Delete File", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { deleteConfirmationItem = null }) {
                        Text("Cancel")
                    }
                    TextButton(
                        onClick = {
                            onDeleteFromTracking(apkInfo)
                            deleteConfirmationItem = null
                        }
                    ) {
                        Text("Remove from List")
                    }
                }
            }
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.Android,
            contentDescription = null,
            modifier = Modifier.size(120.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.no_recent_apks),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.tap_to_add),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
            textAlign = TextAlign.Center
        )
    }
}

private fun loadApkIcon(context: android.content.Context, filePath: String) = runCatching {
    val packageManager = context.packageManager
    val packageInfo = packageManager.getPackageArchiveInfo(filePath, 0) ?: return@runCatching null
    val applicationInfo = packageInfo.applicationInfo ?: return@runCatching null
    applicationInfo.sourceDir = filePath
    applicationInfo.publicSourceDir = filePath
    applicationInfo.loadIcon(packageManager)?.toBitmap(width = 40, height = 40)?.asImageBitmap()
}.getOrNull()
