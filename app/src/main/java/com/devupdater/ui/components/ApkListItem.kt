package com.devupdater.ui.components

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.devupdater.R
import com.devupdater.model.UpdateStatus
import com.devupdater.ui.theme.UpdateGreen
import com.devupdater.ui.theme.UpdateGreenContainer
import com.devupdater.viewmodel.ApkItemState
import java.text.DateFormat
import java.util.Date

@Composable
fun ApkListItem(
    apkItemState: ApkItemState,
    onInstallClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val modifiedDate = remember(apkItemState.apkInfo.modifiedTimestamp) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(apkItemState.apkInfo.modifiedTimestamp))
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

                if (apkItemState.updateStatus == UpdateStatus.UPDATE_AVAILABLE) {
                    Surface(
                        color = UpdateGreenContainer,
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
                                tint = UpdateGreen
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.update_available),
                                style = MaterialTheme.typography.labelSmall,
                                color = UpdateGreen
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
                    onClick = onInstallClick,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = when (apkItemState.updateStatus) {
                            UpdateStatus.UPDATE_AVAILABLE -> Icons.Default.Update
                            UpdateStatus.NOT_INSTALLED -> Icons.Default.Update
                            else -> Icons.Default.PlayArrow
                        },
                        contentDescription = when (apkItemState.updateStatus) {
                            UpdateStatus.UPDATE_AVAILABLE -> stringResource(R.string.update)
                            UpdateStatus.INSTALLED -> stringResource(R.string.reinstall)
                            else -> stringResource(R.string.install)
                        }
                    )
                }
            }
        }
    }
}

private fun loadApkIcon(context: Context, filePath: String) = runCatching {
    val packageManager = context.packageManager
    val packageInfo = packageManager.getPackageArchiveInfo(filePath, 0) ?: return null
    val applicationInfo = packageInfo.applicationInfo ?: return null
    applicationInfo.sourceDir = filePath
    applicationInfo.publicSourceDir = filePath
    applicationInfo.loadIcon(packageManager)?.toBitmap(width = 30, height = 30)?.asImageBitmap()
}.getOrNull()
