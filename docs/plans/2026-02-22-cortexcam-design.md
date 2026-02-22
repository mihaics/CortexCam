# CortexCam Design Document

**Date:** 2026-02-22
**Target Device:** Samsung S24 Ultra (Snapdragon 8 Gen 3, 12GB RAM)
**Platform:** Android 14+ (API 34+)
**Language:** Kotlin + Gradle

## Overview

CortexCam is a background Android service that automatically analyzes every photo on the device using Gemini Nano (on-device AI) and writes structured metadata back into the image files. It also provides a full gallery UI for browsing, searching, and filtering photos by AI-generated labels.

## Architecture

### Core Components

```
┌──────────────────────────────────────────────────┐
│                   CortexCam App                   │
├──────────────────────────────────────────────────┤
│                                                    │
│  ┌─────────────┐    ┌──────────────────────────┐  │
│  │ Gallery UI  │    │   Settings Screen         │  │
│  │ (Compose)   │    │  - Backfill mode          │  │
│  │ - Browse    │    │  - Date range             │  │
│  │ - Search    │    │  - Metadata options        │  │
│  │ - Filter    │    │  - Processing status       │  │
│  │ - AI labels │    │                            │  │
│  └──────┬──────┘    └──────────────────────────┘  │
│         │                                          │
│  ┌──────┴──────────────────────────────────────┐  │
│  │         Local Room Database                  │  │
│  │  (photos, AI labels, processing state)       │  │
│  └──────┬──────────────────────────────────────┘  │
│         │                                          │
│  ┌──────┴──────────────────────────────────────┐  │
│  │         Background Processing Layer          │  │
│  │                                              │  │
│  │  ContentObserver ──► WorkManager             │  │
│  │  (new photos)       (battery-aware queue)    │  │
│  │                          │                   │  │
│  │                    ┌─────┴─────┐             │  │
│  │                    │  AICore   │             │  │
│  │                    │  ML Kit   │             │  │
│  │                    │  Prompt   │             │  │
│  │                    │  API      │             │  │
│  │                    └─────┬─────┘             │  │
│  │                          │                   │  │
│  │                    ┌─────┴─────┐             │  │
│  │                    │ Metadata  │             │  │
│  │                    │ Writer    │             │  │
│  │                    │ EXIF/IPTC │             │  │
│  │                    │ /Filename │             │  │
│  │                    └───────────┘             │  │
│  └──────────────────────────────────────────────┘  │
└──────────────────────────────────────────────────┘
```

### Key Technology Decisions

| Component | Choice | Rationale |
|---|---|---|
| UI Framework | Jetpack Compose + Material 3 | Modern Android UI, declarative, first-class Kotlin |
| AI Engine | ML Kit GenAI Prompt API (multimodal) | Official Google API for Gemini Nano, supports image+text, on-device only |
| AI Fallback | ML Kit Image Description API | Pre-built image description if Prompt API fails |
| Background | WorkManager | Battery-aware, survives process death, respects Doze |
| Photo Trigger | ContentObserver on MediaStore | System-level, works with any camera app |
| Local DB | Room | Jetpack standard, compile-time SQL verification |
| EXIF Writing | androidx.exifinterface | Official Android library for EXIF tags |
| IPTC Writing | Kim (Ashampoo) | Kotlin Multiplatform library for IPTC/XMP metadata |
| Navigation | Compose Navigation | Single-activity architecture |

## AI Processing Pipeline

### Trigger Flow

1. `PhotoContentObserver` registers on `MediaStore.Images.Media.EXTERNAL_CONTENT_URI`
2. On change: extracts new image URI
3. Enqueues `PhotoProcessingWorker` via WorkManager with constraints:
   - `NetworkType.NOT_REQUIRED` (fully offline)
   - `BatteryNotLow`
   - `StorageNotLow`
4. Worker loads bitmap (downscaled to ~1024px for inference efficiency)
5. Calls ML Kit Prompt API with image + prompt
6. Parses JSON response, writes to Room DB
7. Writes metadata to file (EXIF, IPTC, filename)

### AI Prompt

```
Analyze this photo. Return ONLY a JSON object with these fields:
- "label": primary subject (string)
- "scene": scene type (string)
- "mood": emotional tone (string)
- "objects": list of detected objects (string array, max 10)
- "colors": dominant colors (string array, max 5)
- "description": one-sentence natural language description
```

### Example AI Output

```json
{
  "label": "Golden Retriever",
  "scene": "Beach",
  "mood": "Happy",
  "objects": ["dog", "ball", "sand", "waves", "leash"],
  "colors": ["golden", "blue", "beige"],
  "description": "A golden retriever plays with a red ball on a sandy beach at sunset."
}
```

### Backfill Logic

- On first launch, user selects: "All photos", "Since date", or "New only"
- Backfill creates batched WorkManager tasks (20 photos per batch)
- Each batch is a separate Worker, chained sequentially
- Progress tracked in Room DB (processed/total count)

### Error Handling

- AI model not downloaded: `checkFeatureStatus()` returns `DOWNLOADABLE` → trigger download, re-queue worker
- Inference failure: mark photo as `FAILED` in DB, retry up to 3 times with exponential backoff
- EXIF/IPTC write failure: retry on next processing cycle

## Metadata Strategy

All three metadata targets are written for maximum discoverability:

### 1. EXIF UserComment (structured data)

- Full minified JSON blob from the AI response
- Up to 64KB capacity
- Readable by advanced photo managers (Lightroom, ExifTool)

### 2. IPTC Keywords (OS search)

- Mapped from: `label`, `scene`, `mood`, + all items in `objects` array
- Makes photos searchable in Windows Explorer, macOS Finder, and compatible gallery apps

### 3. Filename (quick identification)

- Prepend `{Scene}_{Label}_` to original filename
- Example: `Beach_GoldenRetriever_20260222_143052.jpg`
- Only applied once (skip if filename already has AI prefix)

## Gallery UI

### Screen 1: Main Gallery

- 3-column photo grid with AI label chips on thumbnails
- Processing indicator overlay on unprocessed photos
- **Search bar:** queries Room DB across all AI fields (label, scene, objects, description)
- **Filter panel** (bottom sheet):
  - Scene type: chips populated from DB
  - Mood: chips
  - Objects: searchable multi-select
  - Date range: start/end pickers
- **Sort options:** Date (newest/oldest), Scene A-Z, Label A-Z
- Active filters shown as dismissible chips below search bar
- Pull-to-refresh for manual re-scan

### Screen 2: Photo Detail

- Full-screen viewer with pinch-to-zoom
- Bottom sheet with all AI metadata:
  - Primary label, scene, mood
  - Objects as chips
  - Dominant colors as swatches
  - Natural language description
  - Processing timestamp
- "Re-analyze" button (re-queues for AI processing)
- Share button

### Screen 3: Settings

- **Backfill configuration:** All / Date range / New only
- **Processing status:** X of Y photos processed, current queue size
- **Metadata toggles:** Enable/disable each target (EXIF, IPTC, Filename)
- **About:** Model info, app version

### Navigation

Single-activity with Compose Navigation. Bottom bar: Gallery | Settings.

## Dependencies (Gradle)

```kotlin
// ML Kit GenAI
implementation("com.google.mlkit:genai-prompt:1.0.0-beta1")
implementation("com.google.mlkit:genai-image-description:1.0.0-beta1")

// Jetpack
implementation("androidx.room:room-runtime:2.6.1")
implementation("androidx.room:room-ktx:2.6.1")
ksp("androidx.room:room-compiler:2.6.1")
implementation("androidx.work:work-runtime-ktx:2.9.0")
implementation("androidx.exifinterface:exifinterface:1.3.7")
implementation("androidx.navigation:navigation-compose:2.7.7")
implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")

// Compose + Material 3
implementation(platform("androidx.compose:compose-bom:2024.02.00"))
implementation("androidx.compose.material3:material3")
implementation("androidx.compose.ui:ui")
implementation("androidx.activity:activity-compose:1.8.2")

// Image loading
implementation("io.coil-kt:coil-compose:2.6.0")

// IPTC metadata
implementation("com.ashampoo:kim:0.18.2")
```

## Permissions

```xml
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

Note: On Android 14+, `READ_MEDIA_IMAGES` replaces `READ_EXTERNAL_STORAGE`. For writing metadata back to files, the app uses `MediaStore.createWriteRequest()` to get scoped write access per-file.

## Database Schema (Room)

### PhotoEntity

| Column | Type | Description |
|---|---|---|
| id | Long (PK) | Auto-generated |
| mediaStoreId | Long | MediaStore row ID |
| uri | String | Content URI |
| filePath | String | Absolute file path |
| dateTaken | Long | Photo timestamp |
| label | String? | AI primary label |
| scene | String? | AI scene type |
| mood | String? | AI mood |
| objects | String? | JSON array of objects |
| colors | String? | JSON array of colors |
| description | String? | AI description |
| status | String | PENDING / PROCESSING / DONE / FAILED |
| retryCount | Int | Number of failed attempts |
| processedAt | Long? | When AI processing completed |
| rawAiResponse | String? | Full JSON from AI |

## Non-Goals (YAGNI)

- Cloud sync or backup
- Photo editing
- Video analysis
- Multi-language AI prompts (English only per ML Kit constraint)
- Widget or quick settings tile
- Batch export of metadata
