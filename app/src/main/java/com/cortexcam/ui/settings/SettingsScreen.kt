package com.cortexcam.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cortexcam.data.UserPreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel = viewModel()) {
    val total by viewModel.totalCount.collectAsState(initial = 0)
    val processed by viewModel.processedCount.collectAsState(initial = 0)
    val queue by viewModel.queueCount.collectAsState(initial = 0)

    var backfillMode by remember { mutableStateOf(viewModel.preferences.backfillMode) }
    var writeExif by remember { mutableStateOf(viewModel.preferences.writeExif) }
    var writeIptc by remember { mutableStateOf(viewModel.preferences.writeIptc) }
    var writeFilename by remember { mutableStateOf(viewModel.preferences.writeFilename) }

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
                    if (queue > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text("$queue in queue", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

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
                                UserPreferences.BackfillMode.ALL -> "All"
                                UserPreferences.BackfillMode.SINCE_DATE -> "Date Range"
                                UserPreferences.BackfillMode.NEW_ONLY -> "New Only"
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { viewModel.startBackfill() }, modifier = Modifier.fillMaxWidth()) {
                Text("Start Backfill")
            }

            Spacer(Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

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

            Text("About", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text("CortexCam v1.0", style = MaterialTheme.typography.bodyMedium)
            Text("On-device AI: Gemini Nano via ML Kit GenAI", style = MaterialTheme.typography.bodySmall)
        }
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
