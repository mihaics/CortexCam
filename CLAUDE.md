# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Test Commands

```bash
./gradlew assembleDebug          # Build debug APK
./gradlew assembleRelease        # Build release APK (ProGuard enabled)
./gradlew test                   # Run unit tests
./gradlew connectedAndroidTest   # Run instrumented tests (requires device/emulator)
./gradlew app:testDebugUnitTest  # Run unit tests for debug variant only
```

The Gemini API key is read from `gradle.properties` as `GEMINI_API_KEY` and exposed via `BuildConfig.GEMINI_API_KEY`.

## Architecture

Single-module Android app (`app/`) using MVVM with Repository pattern. Kotlin, Jetpack Compose, no DI framework (manual dependency wiring).

### Layers

- **UI**: Single-activity (`MainActivity`) with Compose Navigation. Three screens: Gallery, Settings, PhotoDetail. ViewModels in `ui/` subdirectories.
- **Data**: Room database (`CortexCamDatabase`, v2) with `PhotoEntity`/`PhotoDao`. `PhotoRepository` bridges MediaStore, Room, and WorkManager. `UserPreferences` wraps SharedPreferences.
- **Workers**: WorkManager-based background processing. `BatchProcessingWorker` is the core engine, `BackfillWorker` handles historical photos, `ModelDownloadWorker` fetches the Gemma 3n model.
- **AI**: Three-tier on-device fallback chain plus optional cloud. `MediaPipeAnalyzer` (LiteRT-LM Gemma 3n, reuses engine across batch) → `AiAnalyzer` (ML Kit GenAI Prompt API) → ML Kit Image Description. Cloud via `GeminiCloudAnalyzer` (Gemini REST API).
- **Metadata**: `MetadataWriter` writes EXIF UserComment (full JSON), IPTC Keywords, and prepends scene/label to filenames. Uses ExifInterface for EXIF and Kim library for IPTC/XMP.

### Key Data Flow

1. `MediaStoreRepository` observes `MediaStore.Images` via ContentObserver, discovers new photos
2. Photos are inserted into Room as `DISCOVERED`, then set to `PENDING` when enqueued
3. `BatchProcessingWorker` processes in chunks of 100, loading bitmaps at max 1024px
4. AI results are stored back in Room; `MetadataWriter` writes EXIF/IPTC to the actual files
5. Cloud API has rate limiting: 13s between calls, 60s backoff on HTTP 429

### Navigation Routes

- `gallery` (start destination) → `settings` → `photo/{photoId}`
- Bottom nav bar is hidden on PhotoDetail screen

## Key Dependencies

| Library | Purpose |
|---------|---------|
| Room 2.8.4 + KSP | Local database (schema v2, indices on mediaStoreId/status/scene/label/mood/dateTaken) |
| WorkManager 2.11.1 | Background photo processing with constraints |
| Coil 3 | Image loading in Compose |
| Kim 0.26.2 | IPTC/XMP metadata writing |
| LiteRT-LM 0.9.0-alpha04 | On-device Gemma 3n inference (GPU backend) |
| ML Kit GenAI | On-device prompt API and image description fallback |

Dependency versions are centralized in `gradle/libs.versions.toml`.

## Build Configuration

- Compile/Target SDK 36, Min SDK 28, arm64-v8a only
- Kotlin/Java 17, Compose enabled
- ProGuard keeps: `com.ashampoo.kim.**`, `com.google.mlkit.genai.**`, `com.google.ai.edge.litertlm.**`

## Photo Processing States

`PhotoStatus` enum: `DISCOVERED` → `PENDING` → `PROCESSING` → `DONE` or `FAILED`

DB migration v1→v2 converts `PENDING` to `DISCOVERED` for unprocessed photos.
