package com.androidaptinstaller.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Update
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
import com.androidaptinstaller.ui.theme.UpdateGreen
import com.androidaptinstaller.ui.theme.UpdateGreenContainer
import com.androidaptinstaller.ui.theme.UpdateGreenContainerDark
import com.androidaptinstaller.ui.theme.UpdateGreenDark
import com.androidaptinstaller.viewmodel.ApkItemState
import java.text.DateFormat
import java.util.Date

@Composable
fun ApkListItem(
    apkItemState: ApkItemState,
    onInstallClick: () -> Unit,
    onOpenClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val badgeTextColor = if (darkTheme) UpdateGreenDark else UpdateGreen
    val badgeContainerColor = if (darkTheme) UpdateGreenContainerDark else UpdateGreenContainer
    var expanded by remember { mutableStateOf(false) }
    val modifiedDate = remember(apkItemState.apkInfo.modifiedTimestamp) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(apkItemState.apkInfo.modifiedTimestamp))
    }
    val lastInstalledDate = remember(apkItemState.apkInfo.lastInstalledTimestamp) {
        apkItemState.apkInfo.lastInstalledTimestamp?.let {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
        }
    }
    val onDeviceUpdatedDate = remember(apkItemState.installedLastUpdateTime) {
        apkItemState.installedLastUpdateTime?.let {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
        }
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
    val showNewBadge = remember(apkItemState.apkInfo.modifiedTimestamp, installedDateMs) {
        installedDateMs != null && apkItemState.apkInfo.modifiedTimestamp > installedDateMs
    }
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
                        contentDescription = null,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = apkItemState.apkInfo.appName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.version,
                            apkItemState.apkInfo.versionName,
                            apkItemState.apkInfo.versionCode
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.modified_date, modifiedDate),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = apkItemState.apkInfo.filePath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (expanded) R.string.collapse_details else R.string.expand_details
                        ),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = if (apkItemState.updateStatus == UpdateStatus.NOT_INSTALLED) {
                        onInstallClick
                    } else {
                        onOpenClick
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = when (apkItemState.updateStatus) {
                            UpdateStatus.NOT_INSTALLED -> Icons.Default.Update
                            else -> Icons.Default.PlayArrow
                        },
                        contentDescription = when (apkItemState.updateStatus) {
                            UpdateStatus.NOT_INSTALLED -> stringResource(R.string.install)
                            else -> stringResource(R.string.open_app)
                        }
                    )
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
                        text = if (lastInstalledDate != null) {
                            val vn = apkItemState.apkInfo.lastInstalledVersionName
                            val vc = apkItemState.apkInfo.lastInstalledVersionCode
                            if (vn != null && vc != null) {
                                stringResource(R.string.last_installed_version, lastInstalledDate, vn, vc.toString())
                            } else {
                                stringResource(R.string.last_installed, lastInstalledDate)
                            }
                        } else {
                            stringResource(R.string.never_installed)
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
    applicationInfo.loadIcon(packageManager)?.toBitmap(width = 30, height = 30)?.asImageBitmap()
}.getOrNull()
