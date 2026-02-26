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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val ignoredApks by viewModel.ignoredApks.collectAsStateWithLifecycle()

    var showAboutDialog by remember { mutableStateOf(false) }
    var showFileBrowser by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showFabMenu by remember { mutableStateOf(false) }
    var showIgnoredDialog by remember { mutableStateOf(false) }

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
                    // Refresh / re-scan output folder
                    IconButton(
                        onClick = { viewModel.refreshApkInfo() },
                        enabled = !isLoading
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.refresh_apks)
                        )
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
        floatingActionButton = {
            // The FAB's internal Surface consumes taps before any modifier can see them,
            // so we place a transparent overlay Box on top that shares the FAB's
            // interactionSource — the FAB still draws its ripple, but the overlay owns
            // all gesture handling.
            Box {
                val fabInteractionSource = remember { MutableInteractionSource() }
                FloatingActionButton(
                    onClick = {},
                    interactionSource = fabInteractionSource,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.pick_apk)
                    )
                }
                // Transparent gesture interceptor — tap opens file browser,
                // long-press opens the selector menu.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .combinedClickable(
                            interactionSource = fabInteractionSource,
                            indication = null, // FAB renders ripple via shared source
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
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                isLoading && recentApks.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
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
                                    onOpenClick = { viewModel.openInstalledApp(apkItemState.apkInfo) }
                                )
                            }
                        }
                    }
                }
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
            onDelete = { viewModel.deleteIgnored(it) },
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

@Composable
private fun IgnoredFilesDialog(
    ignoredApks: List<ApkItemState>,
    onStopIgnoring: (ApkInfo) -> Unit,
    onDelete: (ApkInfo) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ignored_files_title)) },
        text = {
            if (ignoredApks.isEmpty()) {
                Text(stringResource(R.string.no_ignored_files))
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(ignoredApks, key = { "${it.apkInfo.packageName}_${it.apkInfo.filePath}" }) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = item.apkInfo.appName,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = item.apkInfo.filePath,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                maxLines = 2
                            )
                            Text(
                                text = stringResource(R.string.file_missing),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { onStopIgnoring(item.apkInfo) }) {
                                    Text(stringResource(R.string.stop_ignoring))
                                }
                                TextButton(onClick = { onDelete(item.apkInfo) }) {
                                    Text(
                                        stringResource(R.string.delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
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
