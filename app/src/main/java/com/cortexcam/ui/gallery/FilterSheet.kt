package com.cortexcam.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    scenes: List<String>,
    moods: List<String>,
    selectedScene: String?,
    selectedMood: String?,
    onSceneSelected: (String?) -> Unit,
    onMoodSelected: (String?) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(16.dp)) {
        Text("Filters", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))

        if (scenes.isNotEmpty()) {
            Text("Scene", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                scenes.forEach { scene ->
                    FilterChip(
                        selected = scene == selectedScene,
                        onClick = {
                            onSceneSelected(if (scene == selectedScene) null else scene)
                        },
                        label = { Text(scene) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (moods.isNotEmpty()) {
            Text("Mood", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                moods.forEach { mood ->
                    FilterChip(
                        selected = mood == selectedMood,
                        onClick = {
                            onMoodSelected(if (mood == selectedMood) null else mood)
                        },
                        label = { Text(mood) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        TextButton(
            onClick = onClearAll,
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("Clear all")
        }
    }
}
