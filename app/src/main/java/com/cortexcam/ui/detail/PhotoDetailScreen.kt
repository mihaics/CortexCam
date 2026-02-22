package com.cortexcam.ui.detail

import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.cortexcam.data.PhotoStatus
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
    val context = LocalContext.current

    val scaffoldState = rememberBottomSheetScaffoldState(
        bottomSheetState = rememberStandardBottomSheetState(initialValue = SheetValue.PartiallyExpanded)
    )

    BottomSheetScaffold(
        scaffoldState = scaffoldState,
        sheetPeekHeight = 160.dp,
        sheetDragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .size(width = 32.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
        },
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
                    IconButton(onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            val text = buildString {
                                currentPhoto.label?.let { append("$it\n") }
                                currentPhoto.description?.let { append(it) }
                            }
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share photo info"))
                    }) {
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
                when (currentPhoto.status) {
                    PhotoStatus.DISCOVERED -> {
                        Text(
                            "Not analyzed yet",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.analyzePhoto() }) {
                                Text("Analyze")
                            }
                            OutlinedButton(onClick = { viewModel.analyzeWithCloud() }) {
                                Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cloud")
                            }
                        }
                        Spacer(Modifier.height(32.dp))
                    }
                    PhotoStatus.PENDING, PhotoStatus.PROCESSING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            Text("Analyzing...", style = MaterialTheme.typography.bodyLarge)
                        }
                        Spacer(Modifier.height(32.dp))
                    }
                    PhotoStatus.FAILED -> {
                        Text(
                            "Analysis failed",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { viewModel.reanalyze() }) {
                            Text("Retry")
                        }
                        Spacer(Modifier.height(32.dp))
                    }
                    PhotoStatus.DONE -> {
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
                                currentPhoto.colors.split(",").filter { it.isNotBlank() }.forEach { colorName ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(parseColor(colorName.trim()))
                                        )
                                        Text(colorName.trim(), style = MaterialTheme.typography.labelSmall)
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

private fun parseColor(name: String): Color {
    val lower = name.lowercase()
    return when {
        lower.contains("red") -> Color(0xFFE53935)
        lower.contains("pink") -> Color(0xFFEC407A)
        lower.contains("purple") -> Color(0xFFAB47BC)
        lower.contains("violet") -> Color(0xFF7E57C2)
        lower.contains("indigo") -> Color(0xFF5C6BC0)
        lower.contains("blue") -> Color(0xFF42A5F5)
        lower.contains("cyan") -> Color(0xFF26C6DA)
        lower.contains("teal") -> Color(0xFF26A69A)
        lower.contains("green") -> Color(0xFF66BB6A)
        lower.contains("lime") -> Color(0xFFCDDC39)
        lower.contains("yellow") -> Color(0xFFFFEE58)
        lower.contains("amber") -> Color(0xFFFFCA28)
        lower.contains("orange") -> Color(0xFFFFA726)
        lower.contains("brown") -> Color(0xFF8D6E63)
        lower.contains("grey") || lower.contains("gray") -> Color(0xFF9E9E9E)
        lower.contains("black") -> Color(0xFF424242)
        lower.contains("white") -> Color(0xFFEEEEEE)
        lower.contains("beige") || lower.contains("cream") -> Color(0xFFF5F5DC)
        lower.contains("gold") -> Color(0xFFFFD700)
        lower.contains("silver") -> Color(0xFFC0C0C0)
        lower.contains("navy") -> Color(0xFF1A237E)
        lower.contains("maroon") -> Color(0xFF880E4F)
        lower.contains("olive") -> Color(0xFF827717)
        lower.contains("coral") -> Color(0xFFFF7043)
        lower.contains("salmon") -> Color(0xFFFF8A65)
        lower.contains("turquoise") -> Color(0xFF4DD0E1)
        lower.contains("tan") -> Color(0xFFD2B48C)
        lower.contains("khaki") -> Color(0xFFF0E68C)
        else -> Color(0xFF9E9E9E)
    }
}
