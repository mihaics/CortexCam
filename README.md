# CortexCam

An Android app that automatically analyzes your photos using on-device AI and writes rich metadata (labels, scenes, moods, objects, colors) back into the image files as EXIF and IPTC tags. Search and filter your entire photo library by what's actually in the pictures.

## Features

- **On-device AI analysis** — privacy-first processing using a three-tier fallback chain:
  1. MediaPipe + Gemma 3n (LiteRT-LM, GPU-accelerated)
  2. ML Kit GenAI Prompt API
  3. ML Kit Image Description
- **Optional cloud analysis** — Gemini Cloud API for higher accuracy when desired
- **Automatic metadata writing** — EXIF UserComment (full JSON), IPTC Keywords, and filename prefixing (`Scene_Label_original.jpg`)
- **Searchable gallery** — full-text search across AI-generated labels, scenes, descriptions, and objects
- **Filtering** — filter by scene type or mood
- **Background processing** — WorkManager-based batch processing that respects battery and network constraints
- **Backfill support** — process existing photos (all, new only, or by date range)
- **Auto-discovery** — ContentObserver watches MediaStore for new photos

## Requirements

- Android 9+ (API 28)
- arm64 device
- For on-device Gemma 3n: 6+ GB RAM and downloaded model via ModelManager

## Setup

1. Clone the repository:
   ```bash
   git clone https://github.com/anthropics/CortexCam.git
   cd CortexCam
   ```

2. Add your Gemini API key to `gradle.properties` (optional, for cloud analysis):
   ```properties
   GEMINI_API_KEY=your_api_key_here
   ```

3. Build and install:
   ```bash
   ./gradlew assembleDebug
   adb install app/build/outputs/apk/debug/app-debug.apk
   ```

## Building

```bash
./gradlew assembleDebug          # Debug build
./gradlew assembleRelease        # Release build (ProGuard enabled)
./gradlew test                   # Unit tests
./gradlew connectedAndroidTest   # Instrumented tests
```

## Architecture

Single-module Kotlin app using MVVM with Jetpack Compose, Room, and WorkManager. No DI framework — dependencies are wired manually.

```
app/src/main/java/com/cortexcam/
├── ai/                  # AI analyzers (MediaPipe, ML Kit, Gemini Cloud)
├── data/                # Room database, entities, repositories
├── metadata/            # EXIF/IPTC reading and writing
├── worker/              # WorkManager workers for batch processing
├── ui/
│   ├── gallery/         # Photo grid with search and filters
│   ├── settings/        # Backfill config and metadata toggles
│   └── detail/          # Full-screen photo viewer with metadata sheet
├── MainActivity.kt      # Single activity, permissions, navigation
└── CortexCamApplication.kt
```

### Data Flow

1. `MediaStoreRepository` observes the device photo library via ContentObserver
2. New photos are discovered and stored in Room database
3. `BatchProcessingWorker` loads images, runs AI analysis, stores results
4. `MetadataWriter` embeds AI results into the actual image files (EXIF + IPTC)
5. Gallery UI reads from Room with full-text search and filtering

### AI Fallback Chain

The app tries on-device analysis first for privacy and speed, falling back through progressively simpler models:

```
MediaPipe (Gemma 3n) → ML Kit GenAI Prompt → ML Kit Image Description → (optional) Gemini Cloud
```

Each analyzer extracts: **label**, **scene**, **mood**, **objects**, **colors**, and **description**.

## Tech Stack

| Category | Library |
|----------|---------|
| UI | Jetpack Compose + Material 3 |
| Navigation | Compose Navigation |
| Database | Room 2.8 + KSP |
| Background | WorkManager |
| Images | Coil 3 |
| On-device AI | LiteRT-LM (Gemma 3n), ML Kit GenAI |
| Cloud AI | Gemini REST API |
| Metadata | ExifInterface, Kim (IPTC/XMP) |

## License

This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.
