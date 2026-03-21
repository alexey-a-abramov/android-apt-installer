package com.androidaptinstaller.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.androidaptinstaller.R
import com.androidaptinstaller.model.UpdateStatus
import com.androidaptinstaller.ui.theme.NeonGreenDark
import com.androidaptinstaller.ui.theme.NeonGreenLight
import com.androidaptinstaller.ui.theme.UpdateGreen
import com.androidaptinstaller.ui.theme.UpdateGreenContainer
import com.androidaptinstaller.ui.theme.UpdateGreenContainerDark
import com.androidaptinstaller.ui.theme.UpdateGreenDark
import com.androidaptinstaller.viewmodel.ApkItemState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ApkListItem(
    apkItemState: ApkItemState,
    onInstallClick: () -> Unit,
    onOpenClick: () -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onIgnore: () -> Unit = {},
    onDelete: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val badgeTextColor = if (darkTheme) UpdateGreenDark else UpdateGreen
    val badgeContainerColor = if (darkTheme) UpdateGreenContainerDark else UpdateGreenContainer
    val neonGreen = if (darkTheme) NeonGreenDark else NeonGreenLight
    var expanded by remember { mutableStateOf(false) }
    var showOpenDialog by remember { mutableStateOf(false) }
    var showContextMenu by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    // Check if both dates are today (file modified + preferred "updated" timestamp)
    val updatedTimestampForDisplay = remember(
        apkItemState.installedLastUpdateTime,
        apkItemState.apkInfo.lastInstalledTimestamp
    ) {
        apkItemState.installedLastUpdateTime ?: apkItemState.apkInfo.lastInstalledTimestamp
    }
    val bothDatesAreToday = remember(apkItemState.apkInfo.modifiedTimestamp, updatedTimestampForDisplay) {
        val today = Calendar.getInstance()
        val modifiedCal = Calendar.getInstance().apply { timeInMillis = apkItemState.apkInfo.modifiedTimestamp }
        val modifiedIsToday = today.get(Calendar.YEAR) == modifiedCal.get(Calendar.YEAR) &&
                today.get(Calendar.DAY_OF_YEAR) == modifiedCal.get(Calendar.DAY_OF_YEAR)

        if (updatedTimestampForDisplay != null) {
            val installedCal = Calendar.getInstance().apply { timeInMillis = updatedTimestampForDisplay }
            val installedIsToday = today.get(Calendar.YEAR) == installedCal.get(Calendar.YEAR) &&
                    today.get(Calendar.DAY_OF_YEAR) == installedCal.get(Calendar.DAY_OF_YEAR)
            modifiedIsToday && installedIsToday
        } else {
            false
        }
    }

    val dateFormat = remember(bothDatesAreToday) {
        SimpleDateFormat(if (bothDatesAreToday) "HH:mm" else "yyyy MMM dd - HH:mm", Locale.getDefault())
    }
    val modifiedDate = remember(apkItemState.apkInfo.modifiedTimestamp, bothDatesAreToday) {
        dateFormat.format(Date(apkItemState.apkInfo.modifiedTimestamp))
    }
    val lastInstalledDate = remember(apkItemState.apkInfo.lastInstalledTimestamp, bothDatesAreToday) {
        apkItemState.apkInfo.lastInstalledTimestamp?.let {
            dateFormat.format(Date(it))
        }
    }
    val onDeviceUpdatedDate = remember(apkItemState.installedLastUpdateTime) {
        apkItemState.installedLastUpdateTime?.let {
            dateFormat.format(Date(it))
        }
    }
    val effectiveUpdatedDate = remember(lastInstalledDate, onDeviceUpdatedDate) {
        onDeviceUpdatedDate ?: lastInstalledDate
    }
    val installedDateMs = remember(
        apkItemState.installedFirstInstallTime,
        apkItemState.installedLastUpdateTime
    ) {
        when {
            apkItemState.installedFirstInstallTime == null && apkItemState.installedLastUpdateTime == null -> null
            apkItemState.installedFirstInstallTime == null -> apkItemState.installedLastUpdateTime
            apkItemState.installedLastUpdateTime == null -> apkItemState.installedFirstInstallTime
            else -> maxOf(
                apkItemState.installedFirstInstallTime,
                apkItemState.installedLastUpdateTime
            )
        }
    }
    val showNewBadge = remember(
        apkItemState.installedVersionCode,
        apkItemState.apkInfo.versionCode,
        apkItemState.apkInfo.lastInstalledVersionCode,
        apkItemState.apkInfo.modifiedTimestamp,
        apkItemState.apkInfo.lastInstalledTimestamp,
        installedDateMs
    ) {
        // Check if last installed date (via this app) is behind APK modified date
        // This indicates the APK file has been updated since last install attempt
        val lastInstalledDateBehind = if (apkItemState.apkInfo.lastInstalledTimestamp == null) {
            // Never installed via this app
            false
        } else {
            apkItemState.apkInfo.lastInstalledTimestamp < apkItemState.apkInfo.modifiedTimestamp
        }

        // If app is installed on device, check additional update conditions
        if (apkItemState.installedVersionCode != null) {
            // Check if device version is behind APK version
            val deviceVersionBehind = apkItemState.installedVersionCode < apkItemState.apkInfo.versionCode

            // Check if last installed version (via this app) is behind APK version
            val lastInstalledVersionBehind = apkItemState.apkInfo.lastInstalledVersionCode?.let {
                it < apkItemState.apkInfo.versionCode
            } ?: false

            // Check if device install date is behind APK modified date
            val deviceDateBehind = installedDateMs?.let { it < apkItemState.apkInfo.modifiedTimestamp } ?: false

            // Show badge if device needs update OR file was modified since last install
            deviceVersionBehind || lastInstalledVersionBehind || deviceDateBehind || lastInstalledDateBehind
        } else {
            // App not currently installed - only show badge if file was modified since last install attempt
            lastInstalledDateBehind
        }
    }
    val canLaunchInstalledApp = apkItemState.installedVersionCode != null
    val apkIcon = remember(apkItemState.apkInfo.filePath) {
        loadApkIcon(context, apkItemState.apkInfo.filePath)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (apkIcon != null) {
                    Image(
                        bitmap = apkIcon,
                        contentDescription = if (canLaunchInstalledApp) "Launch app" else null,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (canLaunchInstalledApp) {
                                    Modifier.clickable(
                                        onClick = onOpenClick,
                                        onClickLabel = "Launch ${apkItemState.apkInfo.appName}"
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .combinedClickable(
                            onClick = {
                                if (canLaunchInstalledApp) {
                                    showOpenDialog = true
                                }
                            },
                            onLongClick = {
                                showContextMenu = true
                            },
                            enabled = true
                        )
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = apkItemState.apkInfo.appName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (showNewBadge) neonGreen else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "v${apkItemState.apkInfo.versionName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (apkItemState.apkInfo.isAutoUpdateEnabled) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.auto_update_on),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.built_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(55.dp)
                        )
                        Text(
                            text = modifiedDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (effectiveUpdatedDate != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.updated_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(55.dp)
                            )
                            Text(
                                text = effectiveUpdatedDate,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (showNewBadge) {
                    Surface(
                        color = badgeContainerColor,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(start = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Update,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = badgeTextColor
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.update_available),
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeTextColor
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                            contentDescription = stringResource(
                                if (expanded) R.string.collapse_details else R.string.expand_details
                            ),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(
                        onClick = onInstallClick,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = stringResource(R.string.install),
                            tint = if (showNewBadge) neonGreen else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    HorizontalDivider(
                        modifier = Modifier.padding(bottom = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = apkItemState.apkInfo.isAutoUpdateEnabled,
                            onCheckedChange = onAutoUpdateChange,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.auto_update),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    DetailRow(
                        label = stringResource(R.string.full_path),
                        value = apkItemState.apkInfo.filePath
                    )
                    val originalPath = apkItemState.apkInfo.originalSharedPath
                    if (originalPath != null && originalPath != apkItemState.apkInfo.filePath) {
                        Spacer(modifier = Modifier.height(3.dp))
                        DetailRow(
                            label = stringResource(R.string.original_path),
                            value = originalPath
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = when {
                            lastInstalledDate != null -> {
                                val vn = apkItemState.apkInfo.lastInstalledVersionName
                                val vc = apkItemState.apkInfo.lastInstalledVersionCode
                                if (vn != null && vc != null) {
                                    stringResource(R.string.last_installed_version, lastInstalledDate, vn, vc.toString())
                                } else {
                                    stringResource(R.string.last_installed, lastInstalledDate)
                                }
                            }
                            onDeviceUpdatedDate != null -> stringResource(R.string.on_device_updated, onDeviceUpdatedDate)
                            else -> stringResource(R.string.never_installed)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val devVN = apkItemState.installedVersionName
                    val devVC = apkItemState.installedVersionCode
                    if (devVN != null && devVC != null) {
                        Spacer(modifier = Modifier.height(3.dp))
                        val installedViaApp = apkItemState.apkInfo.lastInstalledTimestamp != null
                        Text(
                            text = if (installedViaApp) {
                                stringResource(R.string.on_device_version, devVN, devVC.toString())
                            } else {
                                stringResource(R.string.on_device_system, devVN, devVC.toString())
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (onDeviceUpdatedDate != null) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = stringResource(R.string.on_device_updated, onDeviceUpdatedDate),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // Open app dialog
    if (showOpenDialog) {
        AlertDialog(
            onDismissRequest = { showOpenDialog = false },
            title = { Text(text = "Open ${apkItemState.apkInfo.appName}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOpenDialog = false
                        onOpenClick()
                    }
                ) {
                    Text("Open")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOpenDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Context menu
    if (showContextMenu) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showContextMenu = false }
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    Text(
                        text = apkItemState.apkInfo.appName,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    HorizontalDivider()

                    if (canLaunchInstalledApp) {
                        ContextMenuItem(
                            icon = Icons.Default.Launch,
                            text = "Launch application",
                            onClick = {
                                showContextMenu = false
                                onOpenClick()
                            }
                        )
                    }

                    ContextMenuItem(
                        icon = Icons.Default.Folder,
                        text = "Copy working folder",
                        onClick = {
                            showContextMenu = false
                            val folder = java.io.File(apkItemState.apkInfo.filePath).parent
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = android.content.ClipData.newPlainText("Folder path", folder)
                            clipboard.setPrimaryClip(clip)
                            android.widget.Toast.makeText(context, "Folder path copied", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    )

                    ContextMenuItem(
                        icon = Icons.Default.ContentCopy,
                        text = "Copy path to APK",
                        onClick = {
                            showContextMenu = false
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = android.content.ClipData.newPlainText("APK path", apkItemState.apkInfo.filePath)
                            clipboard.setPrimaryClip(clip)
                            android.widget.Toast.makeText(context, "APK path copied", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    )

                    ContextMenuItem(
                        icon = Icons.Default.VisibilityOff,
                        text = "Ignore file",
                        onClick = {
                            showContextMenu = false
                            onIgnore()
                        }
                    )

                    ContextMenuItem(
                        icon = androidx.compose.material.icons.Icons.Default.Delete,
                        text = "Delete APK file",
                        onClick = {
                            showContextMenu = false
                            showDeleteConfirmation = true
                        }
                    )
                }
            }
        }
    }

    // Delete confirmation dialog
    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Delete APK File?") },
            text = {
                Column {
                    Text("This will permanently delete the APK file from your device.")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = apkItemState.apkInfo.appName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = apkItemState.apkInfo.filePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                        onDelete()
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ContextMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val prefix = label.trimEnd()
    Text(
        text = "$prefix $value",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun loadApkIcon(context: Context, filePath: String) = runCatching {
    val packageManager = context.packageManager
    val packageInfo = packageManager.getPackageArchiveInfo(filePath, 0) ?: return null
    val applicationInfo = packageInfo.applicationInfo ?: return null
    applicationInfo.sourceDir = filePath
    applicationInfo.publicSourceDir = filePath
    applicationInfo.loadIcon(packageManager)?.toBitmap(width = 40, height = 40)?.asImageBitmap()
}.getOrNull()
