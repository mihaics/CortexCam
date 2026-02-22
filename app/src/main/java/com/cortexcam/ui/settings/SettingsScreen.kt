package com.cortexcam.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cortexcam.data.UserPreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel = viewModel()) {
    val total by viewModel.totalCount.collectAsState(initial = 0)
    val processed by viewModel.processedCount.collectAsState(initial = 0)
    val queue by viewModel.queueCount.collectAsState(initial = 0)
    val failed by viewModel.failedCount.collectAsState(initial = 0)
    val discovered by viewModel.discoveredCount.collectAsState(initial = 0)
    val aiStatus by viewModel.aiStatus.collectAsState()
    val modelStatus by viewModel.modelStatus.collectAsState()

    var backfillMode by remember { mutableStateOf(viewModel.preferences.backfillMode) }
    var writeExif by remember { mutableStateOf(viewModel.preferences.writeExif) }
    var writeIptc by remember { mutableStateOf(viewModel.preferences.writeIptc) }
    var writeFilename by remember { mutableStateOf(viewModel.preferences.writeFilename) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // AI Engine Status
            Text("AI Engine", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    aiStatus.split("\n").forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Model Management
            Text("AI Model", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    if (modelStatus.modelDownloaded) {
                        val sizeMb = modelStatus.modelSizeBytes / (1024.0 * 1024.0)
                        Text(
                            "Gemma 3n model ready (%.0f MB)".format(sizeMb),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { viewModel.deleteModel() },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete Model")
                        }
                    } else if (modelStatus.isDownloading) {
                        Text("Downloading model...", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        val progress = modelStatus.downloadProgress
                        if (progress != null && progress > 0) {
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("$progress%", style = MaterialTheme.typography.bodySmall)
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { viewModel.cancelModelDownload() }) {
                            Text("Cancel")
                        }
                    } else {
                        if (!modelStatus.deviceSupported) {
                            Text(
                                "Device not supported (requires 6GB+ RAM)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(
                                "Model not downloaded",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { viewModel.downloadModel() },
                            enabled = modelStatus.deviceSupported
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Download AI Model")
                        }
                        Text(
                            "Requires Wi-Fi. ~2 GB download.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // Processing Status
            Text("Processing Status", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("$processed of $total photos processed")
                    if (total > 0) {
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { processed.toFloat() / total },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (discovered > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text("$discovered discovered (not yet analyzed)", style = MaterialTheme.typography.bodySmall)
                    }
                    if (queue > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text("$queue in queue", style = MaterialTheme.typography.bodySmall)
                    }
                    if (failed > 0) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "$failed failed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Button(
                                onClick = { viewModel.retryFailed() },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Retry All", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // Backfill
            Text("Photo Backfill", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                UserPreferences.BackfillMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = backfillMode == mode,
                        onClick = {
                            backfillMode = mode
                            viewModel.preferences.backfillMode = mode
                        },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = UserPreferences.BackfillMode.entries.size
                        )
                    ) {
                        Text(
                            when (mode) {
                                UserPreferences.BackfillMode.ALL -> "All Photos"
                                UserPreferences.BackfillMode.NEW_ONLY -> "New Only"
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { viewModel.startBackfill() }, modifier = Modifier.fillMaxWidth()) {
                Text("Scan Library")
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // Metadata Options
            Text("Metadata Options", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            SettingsToggle("Write EXIF UserComment", writeExif) {
                writeExif = it; viewModel.preferences.writeExif = it
            }
            SettingsToggle("Write IPTC Keywords", writeIptc) {
                writeIptc = it; viewModel.preferences.writeIptc = it
            }
            SettingsToggle("Rename Files", writeFilename) {
                writeFilename = it; viewModel.preferences.writeFilename = it
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // Files Access
            Text("Files Access", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            val settingsContext = LocalContext.current
            val hasFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else true
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (hasFilesAccess) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (hasFilesAccess) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            if (hasFilesAccess) "All files access granted"
                            else "All files access required to write metadata",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (!hasFilesAccess) {
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:com.cortexcam")
                                )
                                settingsContext.startActivity(intent)
                            }
                        }) {
                            Text("Grant Access")
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // Data Management
            Text("Data", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Delete All Data")
            }
            Text(
                "Removes all analysis data. Photos are not deleted.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            // About
            Text("About", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text("CortexCam v1.0", style = MaterialTheme.typography.bodyMedium)
            Text(
                "On-device: MediaPipe + Gemma 3n / ML Kit GenAI\nCloud: Gemini 2.5 Flash Lite (on-demand)",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete All Data?") },
            text = { Text("This will remove all analysis results. Photos on your device are not affected. You'll need to re-scan and re-analyze.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAllData()
                    showDeleteConfirm = false
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
