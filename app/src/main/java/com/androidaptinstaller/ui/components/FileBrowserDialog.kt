package com.androidaptinstaller.ui.components

import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

val DEFAULT_BROWSE_ROOT: String = Environment.getExternalStorageDirectory().absolutePath

enum class BrowserMode { PickFile, PickDirectory }

@Composable
fun FileBrowserDialog(
    initialPath: String = DEFAULT_BROWSE_ROOT,
    mode: BrowserMode = BrowserMode.PickFile,
    onDismiss: () -> Unit,
    onResult: (String) -> Unit       // file path (PickFile) or directory path (PickDirectory)
) {
    var currentPath by remember { mutableStateOf(initialPath) }
    var pathInput by remember { mutableStateOf(initialPath) }
    var pathError by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    fun navigateTo(path: String) {
        val dir = File(path)
        if (dir.exists() && dir.isDirectory) {
            currentPath = path
            pathInput = path
            pathError = false
        } else {
            pathError = true
        }
    }

    val entries = remember(currentPath) {
        File(currentPath).listFiles()
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?: emptyList()
    }

    val parentPath = remember(currentPath) {
        File(currentPath).parent?.takeIf { it != currentPath }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {

                // ── Header ────────────────────────────────────────────────
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { parentPath?.let { navigateTo(it) } },
                            enabled = parentPath != null
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = "Go up",
                                tint = if (parentPath != null)
                                    MaterialTheme.colorScheme.onPrimary
                                else
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.38f)
                            )
                        }
                        Text(
                            text = if (mode == BrowserMode.PickDirectory) "Select Folder" else "Browse Files",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // ── Path input ────────────────────────────────────────────
                OutlinedTextField(
                    value = pathInput,
                    onValueChange = { pathInput = it; pathError = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    singleLine = true,
                    isError = pathError,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    label = { Text("Path") },
                    supportingText = if (pathError) {
                        { Text("Directory not found") }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        keyboard?.hide()
                        navigateTo(pathInput.trim())
                    }),
                    trailingIcon = {
                        TextButton(onClick = {
                            keyboard?.hide()
                            navigateTo(pathInput.trim())
                        }) { Text("Go") }
                    }
                )

                HorizontalDivider()

                // ── Entry list ────────────────────────────────────────────
                if (entries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nothing here",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(entries) { entry ->
                            val isApk = !entry.isDirectory &&
                                entry.name.endsWith(".apk", ignoreCase = true)
                            val isSelectable = entry.isDirectory ||
                                (mode == BrowserMode.PickFile && isApk)
                            EntryRow(
                                entry = entry,
                                dimmed = !isSelectable,
                                onClick = if (isSelectable) {
                                    {
                                        if (entry.isDirectory) navigateTo(entry.absolutePath)
                                        else onResult(entry.absolutePath)
                                    }
                                } else null
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }

                // ── Footer ─────────────────────────────────────────────────
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }

                    if (mode == BrowserMode.PickDirectory) {
                        Button(onClick = { onResult(currentPath) }) {
                            Text("Select this folder")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(entry: File, dimmed: Boolean, onClick: (() -> Unit)?) {
    val alpha = if (dimmed) 0.38f else 1f
    val rowModifier = if (onClick != null) {
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)
    } else {
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
    }
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Android,
            contentDescription = null,
            tint = when {
                entry.isDirectory -> MaterialTheme.colorScheme.primary.copy(alpha = alpha)
                !dimmed -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
            },
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!entry.isDirectory) {
                Text(
                    text = entry.absolutePath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
