package com.cortexcam.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PhotoDetailScreen(
    photoId: Long,
    onBack: () -> Unit,
    viewModel: PhotoDetailViewModel = viewModel()
) {
    LaunchedEffect(photoId) { viewModel.loadPhoto(photoId) }
    val photo by viewModel.photo.collectAsState()
    val currentPhoto = photo ?: return

    val scaffoldState = rememberBottomSheetScaffoldState(
        bottomSheetState = rememberStandardBottomSheetState(initialValue = SheetValue.PartiallyExpanded)
    )

    BottomSheetScaffold(
        scaffoldState = scaffoldState,
        sheetPeekHeight = 120.dp,
        topBar = {
            TopAppBar(
                title = { Text(currentPhoto.label ?: currentPhoto.displayName) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.reanalyze() }) {
                        Icon(Icons.Default.Refresh, "Re-analyze")
                    }
                    IconButton(onClick = { /* TODO: share */ }) {
                        Icon(Icons.Default.Share, "Share")
                    }
                }
            )
        },
        sheetContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (currentPhoto.label != null) {
                    Text("Label", style = MaterialTheme.typography.labelLarge)
                    Text(currentPhoto.label, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                }
                if (currentPhoto.scene != null) {
                    Text("Scene", style = MaterialTheme.typography.labelLarge)
                    Text(currentPhoto.scene, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                }
                if (currentPhoto.mood != null) {
                    Text("Mood", style = MaterialTheme.typography.labelLarge)
                    Text(currentPhoto.mood, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                }
                if (!currentPhoto.objects.isNullOrEmpty()) {
                    Text("Objects", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        currentPhoto.objects.split(",").filter { it.isNotBlank() }.forEach { obj ->
                            AssistChip(onClick = {}, label = { Text(obj.trim()) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (!currentPhoto.colors.isNullOrEmpty()) {
                    Text("Colors", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        currentPhoto.colors.split(",").filter { it.isNotBlank() }.forEach { color ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color.Gray)
                                )
                                Text(color.trim(), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (!currentPhoto.description.isNullOrEmpty()) {
                    Text("Description", style = MaterialTheme.typography.labelLarge)
                    Text(currentPhoto.description, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                }
                if (currentPhoto.processedAt != null) {
                    Text("Processed", style = MaterialTheme.typography.labelLarge)
                    val dateFormat = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
                    Text(
                        dateFormat.format(Date(currentPhoto.processedAt)),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    ) { innerPadding ->
        AsyncImage(
            model = currentPhoto.uri,
            contentDescription = currentPhoto.description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        )
    }
}
