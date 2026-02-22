# CortexCam Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Build an Android app that automatically analyzes photos with Gemini Nano and writes AI metadata to EXIF, IPTC, and filenames, with a full gallery UI for browsing and searching by AI labels.

**Architecture:** Single-activity Compose app with a background processing pipeline. ContentObserver detects new photos, WorkManager queues AI analysis via ML Kit GenAI Prompt API, and a metadata writer persists results to EXIF UserComment (via ExifInterface), IPTC Keywords (via Ashampoo Kim), and filename (via MediaStore). Room DB indexes all AI labels for the gallery's search/filter UI.

**Tech Stack:** Kotlin, Gradle (version catalog), Jetpack Compose + Material 3, Room, WorkManager, ML Kit GenAI (Prompt API + Image Description API), androidx.exifinterface, Ashampoo Kim, Coil 3, Compose Navigation.

**Risk Note:** The Samsung S24 Ultra may not be in the official ML Kit GenAI supported device list (S25 series is confirmed). The app must gracefully handle `FeatureStatus.UNAVAILABLE` from `checkStatus()`. Verify on the actual device early (Task 5).

---

## Task 1: Project Scaffolding — Gradle & Version Catalog

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts` (root)
- Create: `app/build.gradle.kts`
- Create: `gradle/libs.versions.toml`
- Create: `gradle.properties`
- Create: `app/proguard-rules.pro`

**Step 1: Create `settings.gradle.kts`**

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolution {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "CortexCam"
include(":app")
```

**Step 2: Create `gradle/libs.versions.toml`**

```toml
[versions]
agp = "8.7.3"
kotlin = "2.1.0"
ksp = "2.1.0-1.0.29"
coreKtx = "1.15.0"
appcompat = "1.7.0"
activityCompose = "1.9.3"
composeBom = "2024.12.01"
lifecycle = "2.8.7"
navigationCompose = "2.8.5"
room = "2.6.1"
work = "2.10.0"
exifinterface = "1.3.7"
coil = "3.0.4"
kim = "0.20.1"
mlkitGenaiPrompt = "1.0.0-beta1"
mlkitGenaiImageDescription = "1.0.0-beta1"
junit = "4.13.2"
junitExt = "1.2.1"
espresso = "3.6.1"
coroutinesPlayServices = "1.9.0"

[libraries]
core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
appcompat = { group = "androidx.appcompat", name = "appcompat", version.ref = "appcompat" }
activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
compose-ui = { group = "androidx.compose.ui", name = "ui" }
compose-ui-graphics = { group = "androidx.compose.ui", name = "ui-graphics" }
compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
compose-ui-test-manifest = { group = "androidx.compose.ui", name = "ui-test-manifest" }
compose-ui-test-junit4 = { group = "androidx.compose.ui", name = "ui-test-junit4" }
compose-material3 = { group = "androidx.compose.material3", name = "material3" }
compose-material-icons = { group = "androidx.compose.material", name = "material-icons-extended" }
lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycle" }
lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycle" }
lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycle" }
navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version.ref = "navigationCompose" }
room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }
room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
work-runtime-ktx = { group = "androidx.work", name = "work-runtime-ktx", version.ref = "work" }
exifinterface = { group = "androidx.exifinterface", name = "exifinterface", version.ref = "exifinterface" }
coil-compose = { group = "io.coil-kt.coil3", name = "coil-compose", version.ref = "coil" }
coil-network-okhttp = { group = "io.coil-kt.coil3", name = "coil-network-okhttp", version.ref = "coil" }
kim = { group = "com.ashampoo", name = "kim", version.ref = "kim" }
mlkit-genai-prompt = { group = "com.google.mlkit", name = "genai-prompt", version.ref = "mlkitGenaiPrompt" }
mlkit-genai-image-description = { group = "com.google.mlkit", name = "genai-image-description", version.ref = "mlkitGenaiImageDescription" }
coroutines-play-services = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-play-services", version.ref = "coroutinesPlayServices" }
junit = { group = "junit", name = "junit", version.ref = "junit" }
junit-ext = { group = "androidx.test.ext", name = "junit", version.ref = "junitExt" }
espresso-core = { group = "androidx.test.espresso", name = "espresso-core", version.ref = "espresso" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
```

**Step 3: Create root `build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
```

**Step 4: Create `app/build.gradle.kts`**

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.cortexcam"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cortexcam"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.core.ktx)
    implementation(libs.appcompat)
    implementation(libs.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.work.runtime.ktx)
    implementation(libs.exifinterface)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kim)
    implementation(libs.mlkit.genai.prompt)
    implementation(libs.mlkit.genai.image.description)
    implementation(libs.coroutines.play.services)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.junit)
    androidTestImplementation(libs.junit.ext)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
}
```

**Step 5: Create `gradle.properties`**

```properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
```

**Step 6: Create `app/proguard-rules.pro`**

```proguard
# Keep Ashampoo Kim metadata classes
-keep class com.ashampoo.kim.** { *; }

# Keep ML Kit GenAI classes
-keep class com.google.mlkit.genai.** { *; }
```

**Step 7: Verify build compiles**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 8: Commit**

```bash
git add -A
git commit -m "feat: scaffold Android project with Gradle version catalog"
```

---

## Task 2: Android Manifest & Application Class

**Files:**
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/cortexcam/CortexCamApplication.kt`
- Create: `app/src/main/java/com/cortexcam/MainActivity.kt`
- Create: `app/src/main/res/values/strings.xml`
- Create: `app/src/main/res/values/themes.xml`

**Step 1: Create `AndroidManifest.xml`**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <application
        android:name=".CortexCamApplication"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.CortexCam">

        <uses-library
            android:name="com.google.android.aicore"
            android:required="false" />

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:theme="@style/Theme.CortexCam">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

    </application>

</manifest>
```

**Step 2: Create `CortexCamApplication.kt`**

```kotlin
package com.cortexcam

import android.app.Application

class CortexCamApplication : Application()
```

**Step 3: Create `MainActivity.kt`**

```kotlin
package com.cortexcam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import com.cortexcam.ui.theme.CortexCamTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CortexCamTheme {
                Text("CortexCam")
            }
        }
    }
}
```

**Step 4: Create `app/src/main/res/values/strings.xml`**

```xml
<resources>
    <string name="app_name">CortexCam</string>
</resources>
```

**Step 5: Create theme files**

Create `app/src/main/java/com/cortexcam/ui/theme/Theme.kt`:

```kotlin
package com.cortexcam.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
fun CortexCamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
```

Create `app/src/main/res/values/themes.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.CortexCam" parent="android:Theme.Material.Light.NoActionBar" />
</resources>
```

**Step 6: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 7: Commit**

```bash
git add -A
git commit -m "feat: add manifest, application class, and main activity shell"
```

---

## Task 3: Room Database — Entity, DAO, Database

**Files:**
- Create: `app/src/main/java/com/cortexcam/data/PhotoEntity.kt`
- Create: `app/src/main/java/com/cortexcam/data/PhotoDao.kt`
- Create: `app/src/main/java/com/cortexcam/data/PhotoStatus.kt`
- Create: `app/src/main/java/com/cortexcam/data/CortexCamDatabase.kt`
- Test: `app/src/test/java/com/cortexcam/data/PhotoEntityTest.kt`

**Step 1: Create `PhotoStatus.kt`**

```kotlin
package com.cortexcam.data

enum class PhotoStatus {
    PENDING,
    PROCESSING,
    DONE,
    FAILED
}
```

**Step 2: Create `PhotoEntity.kt`**

```kotlin
package com.cortexcam.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "photos",
    indices = [
        Index(value = ["mediaStoreId"], unique = true),
        Index(value = ["status"]),
        Index(value = ["scene"]),
        Index(value = ["label"]),
        Index(value = ["mood"]),
        Index(value = ["dateTaken"])
    ]
)
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val mediaStoreId: Long,
    val uri: String,
    val displayName: String,
    val dateTaken: Long,
    val label: String? = null,
    val scene: String? = null,
    val mood: String? = null,
    val objects: String? = null,
    val colors: String? = null,
    val description: String? = null,
    val status: PhotoStatus = PhotoStatus.PENDING,
    val retryCount: Int = 0,
    val processedAt: Long? = null,
    val rawAiResponse: String? = null
)
```

**Step 3: Create `PhotoDao.kt`**

```kotlin
package com.cortexcam.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(photo: PhotoEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(photos: List<PhotoEntity>): List<Long>

    @Update
    suspend fun update(photo: PhotoEntity)

    @Query("SELECT * FROM photos ORDER BY dateTaken DESC")
    fun getAllPhotos(): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE id = :id")
    suspend fun getById(id: Long): PhotoEntity?

    @Query("SELECT * FROM photos WHERE mediaStoreId = :mediaStoreId")
    suspend fun getByMediaStoreId(mediaStoreId: Long): PhotoEntity?

    @Query("""
        SELECT * FROM photos
        WHERE status = :status
        ORDER BY dateTaken DESC
    """)
    fun getByStatus(status: PhotoStatus): Flow<List<PhotoEntity>>

    @Query("""
        SELECT * FROM photos
        WHERE status = :status AND retryCount < :maxRetries
        ORDER BY dateTaken ASC
        LIMIT :limit
    """)
    suspend fun getPendingBatch(
        status: PhotoStatus = PhotoStatus.PENDING,
        maxRetries: Int = 3,
        limit: Int = 20
    ): List<PhotoEntity>

    @Query("""
        SELECT * FROM photos
        WHERE status = 'FAILED' AND retryCount < :maxRetries
        ORDER BY dateTaken ASC
        LIMIT :limit
    """)
    suspend fun getFailedForRetry(maxRetries: Int = 3, limit: Int = 20): List<PhotoEntity>

    @Query("""
        SELECT * FROM photos
        WHERE (label LIKE '%' || :query || '%'
            OR scene LIKE '%' || :query || '%'
            OR mood LIKE '%' || :query || '%'
            OR objects LIKE '%' || :query || '%'
            OR description LIKE '%' || :query || '%')
        ORDER BY dateTaken DESC
    """)
    fun search(query: String): Flow<List<PhotoEntity>>

    @Query("""
        SELECT * FROM photos
        WHERE (:scene IS NULL OR scene = :scene)
          AND (:mood IS NULL OR mood = :mood)
          AND (:minDate IS NULL OR dateTaken >= :minDate)
          AND (:maxDate IS NULL OR dateTaken <= :maxDate)
        ORDER BY dateTaken DESC
    """)
    fun filter(
        scene: String? = null,
        mood: String? = null,
        minDate: Long? = null,
        maxDate: Long? = null
    ): Flow<List<PhotoEntity>>

    @Query("SELECT DISTINCT scene FROM photos WHERE scene IS NOT NULL ORDER BY scene")
    fun getAllScenes(): Flow<List<String>>

    @Query("SELECT DISTINCT mood FROM photos WHERE mood IS NOT NULL ORDER BY mood")
    fun getAllMoods(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM photos")
    fun getTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE status = 'DONE'")
    fun getProcessedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE status = 'PENDING' OR status = 'PROCESSING'")
    fun getQueueCount(): Flow<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM photos WHERE mediaStoreId = :mediaStoreId)")
    suspend fun existsByMediaStoreId(mediaStoreId: Long): Boolean
}
```

**Step 4: Create `CortexCamDatabase.kt`**

```kotlin
package com.cortexcam.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [PhotoEntity::class], version = 1, exportSchema = false)
abstract class CortexCamDatabase : RoomDatabase() {
    abstract fun photoDao(): PhotoDao

    companion object {
        @Volatile
        private var INSTANCE: CortexCamDatabase? = null

        fun getDatabase(context: Context): CortexCamDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CortexCamDatabase::class.java,
                    "cortexcam_database"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
```

**Step 5: Write unit test for PhotoEntity**

Create `app/src/test/java/com/cortexcam/data/PhotoEntityTest.kt`:

```kotlin
package com.cortexcam.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoEntityTest {

    @Test
    fun `new photo entity has correct defaults`() {
        val photo = PhotoEntity(
            mediaStoreId = 42,
            uri = "content://media/external/images/media/42",
            displayName = "photo.jpg",
            dateTaken = 1708617600000
        )
        assertEquals(PhotoStatus.PENDING, photo.status)
        assertEquals(0, photo.retryCount)
        assertNull(photo.label)
        assertNull(photo.scene)
        assertNull(photo.processedAt)
    }
}
```

**Step 6: Run test**

Run: `./gradlew test`
Expected: PASS

**Step 7: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 8: Commit**

```bash
git add -A
git commit -m "feat: add Room database with PhotoEntity, PhotoDao, and database singleton"
```

---

## Task 4: MediaStore Repository — Query & Observe Photos

**Files:**
- Create: `app/src/main/java/com/cortexcam/data/MediaStoreRepository.kt`
- Create: `app/src/main/java/com/cortexcam/data/MediaImage.kt`

**Step 1: Create `MediaImage.kt`**

```kotlin
package com.cortexcam.data

import android.net.Uri

data class MediaImage(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val dateAdded: Long,
    val mimeType: String,
    val size: Long
)
```

**Step 2: Create `MediaStoreRepository.kt`**

```kotlin
package com.cortexcam.data

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

class MediaStoreRepository(private val contentResolver: ContentResolver) {

    fun observeMediaChanges(): Flow<Uri?> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(uri)
            }
        }
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    suspend fun queryAllImages(minDateAdded: Long? = null): List<MediaImage> =
        withContext(Dispatchers.IO) {
            val images = mutableListOf<MediaImage>()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.SIZE
            )
            val selection = if (minDateAdded != null) {
                "${MediaStore.Images.Media.DATE_ADDED} >= ?"
            } else null
            val selectionArgs = if (minDateAdded != null) {
                arrayOf((minDateAdded / 1000).toString())
            } else null

            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    images.add(
                        MediaImage(
                            id = id,
                            uri = ContentUris.withAppendedId(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                id
                            ),
                            displayName = cursor.getString(nameCol),
                            dateAdded = cursor.getLong(dateCol) * 1000,
                            mimeType = cursor.getString(mimeCol) ?: "image/jpeg",
                            size = cursor.getLong(sizeCol)
                        )
                    )
                }
            }
            images
        }

    suspend fun getImageById(mediaStoreId: Long): MediaImage? =
        withContext(Dispatchers.IO) {
            val uri = ContentUris.withAppendedId(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                mediaStoreId
            )
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.SIZE
            )
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    MediaImage(
                        id = mediaStoreId,
                        uri = uri,
                        displayName = cursor.getString(
                            cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                        ),
                        dateAdded = cursor.getLong(
                            cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                        ) * 1000,
                        mimeType = cursor.getString(
                            cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                        ) ?: "image/jpeg",
                        size = cursor.getLong(
                            cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                        )
                    )
                } else null
            }
        }
}
```

**Step 3: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add -A
git commit -m "feat: add MediaStoreRepository with ContentObserver and image queries"
```

---

## Task 5: AI Analyzer — ML Kit GenAI Integration

**Files:**
- Create: `app/src/main/java/com/cortexcam/ai/AiAnalyzer.kt`
- Create: `app/src/main/java/com/cortexcam/ai/AiResult.kt`
- Test: `app/src/test/java/com/cortexcam/ai/AiResultTest.kt`

**Step 1: Create `AiResult.kt`**

```kotlin
package com.cortexcam.ai

import org.json.JSONArray
import org.json.JSONObject

data class AiResult(
    val label: String,
    val scene: String,
    val mood: String,
    val objects: List<String>,
    val colors: List<String>,
    val description: String
) {
    fun toJson(): String = JSONObject().apply {
        put("label", label)
        put("scene", scene)
        put("mood", mood)
        put("objects", JSONArray(objects))
        put("colors", JSONArray(colors))
        put("description", description)
    }.toString()

    fun toKeywords(): Set<String> = buildSet {
        add(label)
        add(scene)
        add(mood)
        addAll(objects)
    }

    companion object {
        fun fromJson(json: String): AiResult {
            val obj = JSONObject(json)
            return AiResult(
                label = obj.optString("label", "Unknown"),
                scene = obj.optString("scene", "Unknown"),
                mood = obj.optString("mood", "Unknown"),
                objects = obj.optJSONArray("objects")?.let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }
                } ?: emptyList(),
                colors = obj.optJSONArray("colors")?.let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }
                } ?: emptyList(),
                description = obj.optString("description", "")
            )
        }
    }
}
```

**Step 2: Write test for AiResult JSON parsing**

Create `app/src/test/java/com/cortexcam/ai/AiResultTest.kt`:

```kotlin
package com.cortexcam.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AiResultTest {

    @Test
    fun `fromJson parses valid JSON correctly`() {
        val json = """
            {
                "label": "Golden Retriever",
                "scene": "Beach",
                "mood": "Happy",
                "objects": ["dog", "ball", "sand"],
                "colors": ["golden", "blue"],
                "description": "A dog on a beach."
            }
        """.trimIndent()
        val result = AiResult.fromJson(json)
        assertEquals("Golden Retriever", result.label)
        assertEquals("Beach", result.scene)
        assertEquals("Happy", result.mood)
        assertEquals(listOf("dog", "ball", "sand"), result.objects)
        assertEquals(listOf("golden", "blue"), result.colors)
        assertEquals("A dog on a beach.", result.description)
    }

    @Test
    fun `fromJson handles missing fields with defaults`() {
        val result = AiResult.fromJson("{}")
        assertEquals("Unknown", result.label)
        assertEquals("Unknown", result.scene)
        assertEquals(emptyList<String>(), result.objects)
    }

    @Test
    fun `toJson round-trips correctly`() {
        val original = AiResult("Cat", "Indoor", "Calm", listOf("cat"), listOf("gray"), "A cat.")
        val roundTripped = AiResult.fromJson(original.toJson())
        assertEquals(original, roundTripped)
    }

    @Test
    fun `toKeywords includes label scene mood and objects`() {
        val result = AiResult("Dog", "Park", "Playful", listOf("ball", "grass"), listOf("green"), "A dog.")
        val keywords = result.toKeywords()
        assertEquals(setOf("Dog", "Park", "Playful", "ball", "grass"), keywords)
    }
}
```

**Step 3: Run test**

Run: `./gradlew test`
Expected: PASS

**Step 4: Create `AiAnalyzer.kt`**

```kotlin
package com.cortexcam.ai

import android.graphics.Bitmap
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.imagedescription.ImageDescription
import com.google.mlkit.genai.imagedescription.ImageDescriberOptions
import com.google.mlkit.genai.imagedescription.ImageDescriptionRequest
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.tasks.await

class AiAnalyzer(private val contextProvider: () -> android.content.Context) {

    private val generativeModel: GenerativeModel by lazy { Generation.getClient() }

    companion object {
        private const val ANALYSIS_PROMPT = """Analyze this photo. Return ONLY a valid JSON object with exactly these fields:
- "label": primary subject (string, 1-3 words)
- "scene": scene type (string, 1-2 words)
- "mood": emotional tone (string, 1 word)
- "objects": detected objects (string array, max 10 items)
- "colors": dominant colors (string array, max 5 items)
- "description": one-sentence description (string)
Do not include any text outside the JSON object."""
    }

    suspend fun checkAvailability(): FeatureStatus {
        return generativeModel.checkStatus()
    }

    suspend fun downloadModelIfNeeded() {
        val status = generativeModel.checkStatus()
        if (status == FeatureStatus.DOWNLOADABLE) {
            generativeModel.download().collect { /* wait for completion */ }
        }
    }

    suspend fun analyze(bitmap: Bitmap): AiResult {
        val response = generativeModel.generateContent(
            generateContentRequest(ImagePart(bitmap), TextPart(ANALYSIS_PROMPT)) {
                temperature = 0.2f
                topK = 10
                candidateCount = 1
                maxOutputTokens = 256
            }
        )
        val text = response.candidates[0].text.trim()
        val jsonText = extractJson(text)
        return AiResult.fromJson(jsonText)
    }

    suspend fun describeFallback(bitmap: Bitmap): String {
        val context = contextProvider()
        val options = ImageDescriberOptions.builder(context).build()
        val describer = ImageDescription.getClient(options)
        return try {
            val status = describer.checkFeatureStatus().await()
            if (status != FeatureStatus.AVAILABLE) {
                throw IllegalStateException("Image description not available (status=$status)")
            }
            val request = ImageDescriptionRequest.builder(bitmap).build()
            val result = describer.runInference(request).await()
            result.description
        } finally {
            describer.close()
        }
    }

    fun close() {
        generativeModel.close()
    }

    private fun extractJson(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}
```

**Step 5: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 6: Commit**

```bash
git add -A
git commit -m "feat: add AI analyzer with ML Kit Prompt API and Image Description fallback"
```

---

## Task 6: Metadata Writer — EXIF, IPTC, Filename

**Files:**
- Create: `app/src/main/java/com/cortexcam/metadata/MetadataWriter.kt`
- Test: `app/src/test/java/com/cortexcam/metadata/FilenameGeneratorTest.kt`

**Step 1: Create test for filename generation logic**

Create `app/src/test/java/com/cortexcam/metadata/FilenameGeneratorTest.kt`:

```kotlin
package com.cortexcam.metadata

import org.junit.Assert.assertEquals
import org.junit.Test

class FilenameGeneratorTest {

    @Test
    fun `generates AI prefixed filename`() {
        val result = MetadataWriter.generateAiFilename("20260222_143052.jpg", "Beach", "GoldenRetriever")
        assertEquals("Beach_GoldenRetriever_20260222_143052.jpg", result)
    }

    @Test
    fun `skips if already prefixed`() {
        val result = MetadataWriter.generateAiFilename("Beach_GoldenRetriever_20260222_143052.jpg", "Beach", "GoldenRetriever")
        assertEquals("Beach_GoldenRetriever_20260222_143052.jpg", result)
    }

    @Test
    fun `sanitizes special characters in label`() {
        val result = MetadataWriter.generateAiFilename("photo.jpg", "Beach/Park", "Dog & Cat")
        assertEquals("BeachPark_DogCat_photo.jpg", result)
    }

    @Test
    fun `truncates long names`() {
        val longScene = "A".repeat(50)
        val longLabel = "B".repeat(50)
        val result = MetadataWriter.generateAiFilename("photo.jpg", longScene, longLabel)
        // Should not exceed 255 chars total
        assert(result.length <= 255)
    }
}
```

**Step 2: Run test (should fail — no implementation yet)**

Run: `./gradlew test`
Expected: FAIL (class not found)

**Step 3: Create `MetadataWriter.kt`**

```kotlin
package com.cortexcam.metadata

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.ashampoo.kim.Kim
import com.ashampoo.kim.model.MetadataUpdate
import com.cortexcam.ai.AiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class MetadataWriter(private val context: Context) {

    suspend fun writeAll(
        uri: Uri,
        result: AiResult,
        writeExif: Boolean = true,
        writeIptc: Boolean = true,
        writeFilename: Boolean = true
    ) = withContext(Dispatchers.IO) {
        if (writeExif) writeExifUserComment(uri, result.toJson())
        if (writeIptc) writeIptcKeywords(uri, result.toKeywords())
        if (writeFilename) renameWithAiPrefix(uri, result.scene, result.label)
    }

    private fun writeExifUserComment(uri: Uri, jsonComment: String) {
        context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
            val exif = ExifInterface(pfd.fileDescriptor)
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, jsonComment)
            exif.saveAttributes()
        }
    }

    private fun writeIptcKeywords(uri: Uri, keywords: Set<String>) {
        val originalBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return
        val updatedBytes = Kim.update(
            bytes = originalBytes,
            update = MetadataUpdate.Keywords(keywords)
        )
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(updatedBytes)
        }
    }

    private fun renameWithAiPrefix(uri: Uri, scene: String, label: String) {
        val cursor = context.contentResolver.query(
            uri,
            arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
            null, null, null
        ) ?: return
        val currentName = cursor.use {
            if (it.moveToFirst()) it.getString(0) else return
        }
        val newName = generateAiFilename(currentName, scene, label)
        if (newName == currentName) return
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, newName)
        }
        context.contentResolver.update(uri, values, null, null)
    }

    companion object {
        private val SANITIZE_REGEX = Regex("[^a-zA-Z0-9_]")

        fun generateAiFilename(currentName: String, scene: String, label: String): String {
            val sanitizedScene = scene.replace(SANITIZE_REGEX, "")
            val sanitizedLabel = label.replace(SANITIZE_REGEX, "").replace(" ", "")
            val prefix = "${sanitizedScene}_${sanitizedLabel}_"
            if (currentName.startsWith(prefix)) return currentName
            val newName = "$prefix$currentName"
            return if (newName.length > 255) {
                val ext = currentName.substringAfterLast('.', "")
                val maxBase = 255 - ext.length - 1
                newName.take(maxBase) + "." + ext
            } else {
                newName
            }
        }
    }
}
```

**Step 4: Run tests**

Run: `./gradlew test`
Expected: PASS

**Step 5: Commit**

```bash
git add -A
git commit -m "feat: add MetadataWriter for EXIF UserComment, IPTC Keywords, and filename"
```

---

## Task 7: Background Processing — WorkManager + ContentObserver Wiring

**Files:**
- Create: `app/src/main/java/com/cortexcam/worker/PhotoProcessingWorker.kt`
- Create: `app/src/main/java/com/cortexcam/worker/BackfillWorker.kt`
- Create: `app/src/main/java/com/cortexcam/worker/PhotoSyncManager.kt`

**Step 1: Create `PhotoProcessingWorker.kt`**

```kotlin
package com.cortexcam.worker

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cortexcam.ai.AiAnalyzer
import com.cortexcam.ai.AiResult
import com.cortexcam.data.CortexCamDatabase
import com.cortexcam.data.PhotoStatus
import com.cortexcam.metadata.MetadataWriter

class PhotoProcessingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "PhotoProcessingWorker"
        const val KEY_PHOTO_ID = "photo_id"
        private const val MAX_IMAGE_DIMENSION = 1024
    }

    override suspend fun doWork(): Result {
        val photoId = inputData.getLong(KEY_PHOTO_ID, -1)
        if (photoId == -1L) return Result.failure()

        val db = CortexCamDatabase.getDatabase(applicationContext)
        val dao = db.photoDao()
        val photo = dao.getById(photoId) ?: return Result.failure()

        dao.update(photo.copy(status = PhotoStatus.PROCESSING))

        val analyzer = AiAnalyzer { applicationContext }
        val writer = MetadataWriter(applicationContext)

        return try {
            val uri = Uri.parse(photo.uri)
            val bitmap = loadScaledBitmap(uri) ?: return Result.failure()

            val aiResult = try {
                analyzer.analyze(bitmap)
            } catch (e: Exception) {
                Log.w(TAG, "Prompt API failed, trying fallback", e)
                val desc = analyzer.describeFallback(bitmap)
                AiResult(
                    label = "Photo",
                    scene = "Unknown",
                    mood = "Neutral",
                    objects = emptyList(),
                    colors = emptyList(),
                    description = desc
                )
            }

            try {
                writer.writeAll(uri, aiResult)
            } catch (e: Exception) {
                Log.w(TAG, "Metadata write partially failed", e)
            }

            dao.update(
                photo.copy(
                    label = aiResult.label,
                    scene = aiResult.scene,
                    mood = aiResult.mood,
                    objects = aiResult.objects.joinToString(","),
                    colors = aiResult.colors.joinToString(","),
                    description = aiResult.description,
                    status = PhotoStatus.DONE,
                    processedAt = System.currentTimeMillis(),
                    rawAiResponse = aiResult.toJson()
                )
            )
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Processing failed for photo $photoId", e)
            dao.update(
                photo.copy(
                    status = PhotoStatus.FAILED,
                    retryCount = photo.retryCount + 1
                )
            )
            if (photo.retryCount < 2) Result.retry() else Result.failure()
        } finally {
            analyzer.close()
        }
    }

    private fun loadScaledBitmap(uri: Uri): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        applicationContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
        val width = options.outWidth
        val height = options.outHeight
        var sampleSize = 1
        while (width / sampleSize > MAX_IMAGE_DIMENSION || height / sampleSize > MAX_IMAGE_DIMENSION) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return applicationContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOptions)
        }
    }
}
```

**Step 2: Create `BackfillWorker.kt`**

```kotlin
package com.cortexcam.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cortexcam.data.CortexCamDatabase
import com.cortexcam.data.MediaStoreRepository
import com.cortexcam.data.PhotoEntity
import com.cortexcam.data.PhotoStatus

class BackfillWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "BackfillWorker"
        const val KEY_MIN_DATE = "min_date"
    }

    override suspend fun doWork(): Result {
        val minDate = inputData.getLong(KEY_MIN_DATE, 0L).takeIf { it > 0 }
        val repo = MediaStoreRepository(applicationContext.contentResolver)
        val db = CortexCamDatabase.getDatabase(applicationContext)
        val dao = db.photoDao()

        val images = repo.queryAllImages(minDate)
        Log.d(TAG, "Found ${images.size} images to backfill")

        var inserted = 0
        for (image in images) {
            if (!dao.existsByMediaStoreId(image.id)) {
                val entity = PhotoEntity(
                    mediaStoreId = image.id,
                    uri = image.uri.toString(),
                    displayName = image.displayName,
                    dateTaken = image.dateAdded
                )
                val id = dao.insert(entity)
                if (id > 0) {
                    inserted++
                    val workRequest = OneTimeWorkRequestBuilder<PhotoProcessingWorker>()
                        .setInputData(workDataOf(PhotoProcessingWorker.KEY_PHOTO_ID to id))
                        .addTag("photo_processing")
                        .build()
                    WorkManager.getInstance(applicationContext).enqueue(workRequest)
                }
            }
        }
        Log.d(TAG, "Inserted $inserted new photos for processing")
        return Result.success()
    }
}
```

**Step 3: Create `PhotoSyncManager.kt`**

```kotlin
package com.cortexcam.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

class PhotoSyncManager(private val context: Context) {

    fun enqueueProcessing(photoDbId: Long) {
        val workRequest = OneTimeWorkRequestBuilder<PhotoProcessingWorker>()
            .setInputData(workDataOf(PhotoProcessingWorker.KEY_PHOTO_ID to photoDbId))
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiresStorageNotLow(true)
                    .build()
            )
            .addTag("photo_processing")
            .build()
        WorkManager.getInstance(context).enqueue(workRequest)
    }

    fun enqueueBackfill(minDate: Long? = null) {
        val workRequest = OneTimeWorkRequestBuilder<BackfillWorker>()
            .setInputData(
                workDataOf(BackfillWorker.KEY_MIN_DATE to (minDate ?: 0L))
            )
            .addTag("backfill")
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("backfill", ExistingWorkPolicy.KEEP, workRequest)
    }
}
```

**Step 4: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 5: Commit**

```bash
git add -A
git commit -m "feat: add WorkManager workers for photo processing and backfill"
```

---

## Task 8: Photo Repository — Bridges MediaStore, Room, and Sync

**Files:**
- Create: `app/src/main/java/com/cortexcam/data/PhotoRepository.kt`

**Step 1: Create `PhotoRepository.kt`**

```kotlin
package com.cortexcam.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.cortexcam.worker.PhotoSyncManager
import kotlinx.coroutines.flow.Flow

class PhotoRepository(private val context: Context) {

    private val db = CortexCamDatabase.getDatabase(context)
    private val dao = db.photoDao()
    private val mediaStore = MediaStoreRepository(context.contentResolver)
    private val syncManager = PhotoSyncManager(context)

    fun observeMediaChanges(): Flow<Uri?> = mediaStore.observeMediaChanges()

    fun getAllPhotos(): Flow<List<PhotoEntity>> = dao.getAllPhotos()

    fun search(query: String): Flow<List<PhotoEntity>> = dao.search(query)

    fun filter(
        scene: String? = null,
        mood: String? = null,
        minDate: Long? = null,
        maxDate: Long? = null
    ): Flow<List<PhotoEntity>> = dao.filter(scene, mood, minDate, maxDate)

    fun getAllScenes(): Flow<List<String>> = dao.getAllScenes()
    fun getAllMoods(): Flow<List<String>> = dao.getAllMoods()
    fun getTotalCount(): Flow<Int> = dao.getTotalCount()
    fun getProcessedCount(): Flow<Int> = dao.getProcessedCount()
    fun getQueueCount(): Flow<Int> = dao.getQueueCount()

    suspend fun getPhotoById(id: Long): PhotoEntity? = dao.getById(id)

    suspend fun handleNewMedia(changeUri: Uri?) {
        val images = mediaStore.queryAllImages()
        for (image in images) {
            if (!dao.existsByMediaStoreId(image.id)) {
                val entity = PhotoEntity(
                    mediaStoreId = image.id,
                    uri = image.uri.toString(),
                    displayName = image.displayName,
                    dateTaken = image.dateAdded
                )
                val id = dao.insert(entity)
                if (id > 0) {
                    syncManager.enqueueProcessing(id)
                }
            }
        }
    }

    suspend fun reanalyze(photoId: Long) {
        val photo = dao.getById(photoId) ?: return
        dao.update(photo.copy(status = PhotoStatus.PENDING, retryCount = 0))
        syncManager.enqueueProcessing(photoId)
    }

    fun startBackfill(minDate: Long? = null) {
        syncManager.enqueueBackfill(minDate)
    }
}
```

**Step 2: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add -A
git commit -m "feat: add PhotoRepository bridging MediaStore, Room, and WorkManager"
```

---

## Task 9: Settings & Preferences with DataStore

**Files:**
- Create: `app/src/main/java/com/cortexcam/data/UserPreferences.kt`

**Step 1: Create `UserPreferences.kt`**

```kotlin
package com.cortexcam.data

import android.content.Context
import android.content.SharedPreferences

class UserPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("cortexcam_prefs", Context.MODE_PRIVATE)

    var backfillMode: BackfillMode
        get() = BackfillMode.valueOf(prefs.getString("backfill_mode", BackfillMode.NEW_ONLY.name)!!)
        set(value) = prefs.edit().putString("backfill_mode", value.name).apply()

    var backfillMinDate: Long
        get() = prefs.getLong("backfill_min_date", 0L)
        set(value) = prefs.edit().putLong("backfill_min_date", value).apply()

    var writeExif: Boolean
        get() = prefs.getBoolean("write_exif", true)
        set(value) = prefs.edit().putBoolean("write_exif", value).apply()

    var writeIptc: Boolean
        get() = prefs.getBoolean("write_iptc", true)
        set(value) = prefs.edit().putBoolean("write_iptc", value).apply()

    var writeFilename: Boolean
        get() = prefs.getBoolean("write_filename", true)
        set(value) = prefs.edit().putBoolean("write_filename", value).apply()

    var backfillCompleted: Boolean
        get() = prefs.getBoolean("backfill_completed", false)
        set(value) = prefs.edit().putBoolean("backfill_completed", value).apply()

    enum class BackfillMode {
        ALL, SINCE_DATE, NEW_ONLY
    }
}
```

**Step 2: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add -A
git commit -m "feat: add UserPreferences for backfill and metadata settings"
```

---

## Task 10: Gallery ViewModel

**Files:**
- Create: `app/src/main/java/com/cortexcam/ui/gallery/GalleryViewModel.kt`

**Step 1: Create `GalleryViewModel.kt`**

```kotlin
package com.cortexcam.ui.gallery

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cortexcam.data.PhotoEntity
import com.cortexcam.data.PhotoRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GalleryFilters(
    val searchQuery: String = "",
    val scene: String? = null,
    val mood: String? = null,
    val minDate: Long? = null,
    val maxDate: Long? = null,
    val sortOrder: SortOrder = SortOrder.DATE_DESC
)

enum class SortOrder {
    DATE_DESC, DATE_ASC, SCENE_AZ, LABEL_AZ
}

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PhotoRepository(application)

    private val _filters = MutableStateFlow(GalleryFilters())
    val filters: StateFlow<GalleryFilters> = _filters.asStateFlow()

    val photos: StateFlow<List<PhotoEntity>> = _filters
        .flatMapLatest { f ->
            if (f.searchQuery.isNotBlank()) {
                repository.search(f.searchQuery)
            } else {
                repository.filter(f.scene, f.mood, f.minDate, f.maxDate)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scenes: StateFlow<List<String>> = repository.getAllScenes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val moods: StateFlow<List<String>> = repository.getAllMoods()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalCount: StateFlow<Int> = repository.getTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val processedCount: StateFlow<Int> = repository.getProcessedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        viewModelScope.launch {
            repository.observeMediaChanges().collect { uri ->
                repository.handleNewMedia(uri)
            }
        }
    }

    fun updateSearch(query: String) {
        _filters.value = _filters.value.copy(searchQuery = query)
    }

    fun updateSceneFilter(scene: String?) {
        _filters.value = _filters.value.copy(scene = scene)
    }

    fun updateMoodFilter(mood: String?) {
        _filters.value = _filters.value.copy(mood = mood)
    }

    fun updateDateRange(min: Long?, max: Long?) {
        _filters.value = _filters.value.copy(minDate = min, maxDate = max)
    }

    fun clearFilters() {
        _filters.value = GalleryFilters()
    }

    fun reanalyze(photoId: Long) {
        viewModelScope.launch { repository.reanalyze(photoId) }
    }
}
```

**Step 2: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add -A
git commit -m "feat: add GalleryViewModel with search, filter, and sort support"
```

---

## Task 11: Gallery UI — Main Screen (Compose)

**Files:**
- Create: `app/src/main/java/com/cortexcam/ui/gallery/GalleryScreen.kt`
- Create: `app/src/main/java/com/cortexcam/ui/gallery/PhotoGridItem.kt`
- Create: `app/src/main/java/com/cortexcam/ui/gallery/FilterSheet.kt`

**Step 1: Create `PhotoGridItem.kt`**

```kotlin
package com.cortexcam.ui.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.cortexcam.data.PhotoEntity
import com.cortexcam.data.PhotoStatus

@Composable
fun PhotoGridItem(
    photo: PhotoEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = photo.uri,
            contentDescription = photo.description ?: photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (photo.status == PhotoStatus.PENDING || photo.status == PhotoStatus.PROCESSING) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(24.dp)
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
                strokeWidth = 2.dp
            )
        }

        if (photo.label != null) {
            Text(
                text = photo.label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(
                        Color.Black.copy(alpha = 0.6f),
                        RoundedCornerShape(4.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
```

**Step 2: Create `FilterSheet.kt`**

```kotlin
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
```

**Step 3: Create `GalleryScreen.kt`**

```kotlin
package com.cortexcam.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SearchBar
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    onPhotoClick: (Long) -> Unit,
    viewModel: GalleryViewModel = viewModel()
) {
    val photos by viewModel.photos.collectAsState()
    val filters by viewModel.filters.collectAsState()
    val scenes by viewModel.scenes.collectAsState()
    val moods by viewModel.moods.collectAsState()
    var showFilters by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SearchBar(
            query = filters.searchQuery,
            onQueryChange = { viewModel.updateSearch(it) },
            onSearch = { searchActive = false },
            active = searchActive,
            onActiveChange = { searchActive = it },
            placeholder = { Text("Search photos...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            trailingIcon = {
                IconButton(onClick = { showFilters = true }) {
                    Icon(Icons.Default.FilterList, contentDescription = "Filter")
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {}

        if (photos.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No photos found")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(photos, key = { it.id }) { photo ->
                    PhotoGridItem(
                        photo = photo,
                        onClick = { onPhotoClick(photo.id) },
                        modifier = Modifier.aspectRatio(1f)
                    )
                }
            }
        }
    }

    if (showFilters) {
        ModalBottomSheet(
            onDismissRequest = { showFilters = false },
            sheetState = rememberModalBottomSheetState()
        ) {
            FilterSheet(
                scenes = scenes,
                moods = moods,
                selectedScene = filters.scene,
                selectedMood = filters.mood,
                onSceneSelected = { viewModel.updateSceneFilter(it) },
                onMoodSelected = { viewModel.updateMoodFilter(it) },
                onClearAll = { viewModel.clearFilters(); showFilters = false }
            )
        }
    }
}
```

**Step 4: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 5: Commit**

```bash
git add -A
git commit -m "feat: add Gallery screen with photo grid, search bar, and filter sheet"
```

---

## Task 12: Photo Detail Screen (Compose)

**Files:**
- Create: `app/src/main/java/com/cortexcam/ui/detail/PhotoDetailScreen.kt`
- Create: `app/src/main/java/com/cortexcam/ui/detail/PhotoDetailViewModel.kt`

**Step 1: Create `PhotoDetailViewModel.kt`**

```kotlin
package com.cortexcam.ui.detail

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cortexcam.data.PhotoEntity
import com.cortexcam.data.PhotoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PhotoDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PhotoRepository(application)
    private val _photo = MutableStateFlow<PhotoEntity?>(null)
    val photo: StateFlow<PhotoEntity?> = _photo.asStateFlow()

    fun loadPhoto(photoId: Long) {
        viewModelScope.launch {
            _photo.value = repository.getPhotoById(photoId)
        }
    }

    fun reanalyze() {
        val id = _photo.value?.id ?: return
        viewModelScope.launch {
            repository.reanalyze(id)
            _photo.value = repository.getPhotoById(id)
        }
    }
}
```

**Step 2: Create `PhotoDetailScreen.kt`**

```kotlin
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
                            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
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
```

**Step 3: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add -A
git commit -m "feat: add Photo Detail screen with bottom sheet metadata display"
```

---

## Task 13: Settings Screen (Compose)

**Files:**
- Create: `app/src/main/java/com/cortexcam/ui/settings/SettingsScreen.kt`
- Create: `app/src/main/java/com/cortexcam/ui/settings/SettingsViewModel.kt`

**Step 1: Create `SettingsViewModel.kt`**

```kotlin
package com.cortexcam.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.cortexcam.data.PhotoRepository
import com.cortexcam.data.UserPreferences
import kotlinx.coroutines.flow.Flow

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    val preferences = UserPreferences(application)
    private val repository = PhotoRepository(application)

    val totalCount: Flow<Int> = repository.getTotalCount()
    val processedCount: Flow<Int> = repository.getProcessedCount()
    val queueCount: Flow<Int> = repository.getQueueCount()

    fun startBackfill() {
        val minDate = when (preferences.backfillMode) {
            UserPreferences.BackfillMode.ALL -> null
            UserPreferences.BackfillMode.SINCE_DATE -> preferences.backfillMinDate
            UserPreferences.BackfillMode.NEW_ONLY -> System.currentTimeMillis()
        }
        repository.startBackfill(minDate)
        preferences.backfillCompleted = true
    }
}
```

**Step 2: Create `SettingsScreen.kt`**

```kotlin
package com.cortexcam.ui.settings

import androidx.compose.foundation.layout.Column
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
                    if (queue > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text("$queue in queue", style = MaterialTheme.typography.bodySmall)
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

            // Metadata Toggles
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

            // About
            Text("About", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text("CortexCam v1.0", style = MaterialTheme.typography.bodyMedium)
            Text("On-device AI: Gemini Nano via ML Kit GenAI", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SettingsToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
```

**Step 3: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add -A
git commit -m "feat: add Settings screen with backfill config, metadata toggles, and status"
```

---

## Task 14: Navigation & Permission Handling — Wire Everything Together

**Files:**
- Modify: `app/src/main/java/com/cortexcam/MainActivity.kt`
- Create: `app/src/main/java/com/cortexcam/ui/navigation/CortexCamNavHost.kt`
- Create: `app/src/main/java/com/cortexcam/ui/navigation/Screen.kt`
- Create: `app/src/main/java/com/cortexcam/ui/permissions/PermissionScreen.kt`

**Step 1: Create `Screen.kt`**

```kotlin
package com.cortexcam.ui.navigation

sealed class Screen(val route: String) {
    data object Gallery : Screen("gallery")
    data object Settings : Screen("settings")
    data object PhotoDetail : Screen("photo/{photoId}") {
        fun createRoute(photoId: Long) = "photo/$photoId"
    }
}
```

**Step 2: Create `PermissionScreen.kt`**

```kotlin
package com.cortexcam.ui.permissions

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi

@Composable
fun PermissionScreen(onPermissionsGranted: () -> Unit, onRequestPermissions: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("CortexCam", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(16.dp))
        Text(
            "CortexCam needs access to your photos to analyze them with AI and write metadata.",
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequestPermissions) {
            Text("Grant Photo Access")
        }
    }
}
```

**Step 3: Create `CortexCamNavHost.kt`**

```kotlin
package com.cortexcam.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cortexcam.ui.detail.PhotoDetailScreen
import com.cortexcam.ui.gallery.GalleryScreen
import com.cortexcam.ui.settings.SettingsScreen

@Composable
fun CortexCamNavHost(navController: NavHostController = rememberNavController()) {
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route

    Scaffold(
        bottomBar = {
            if (currentRoute != Screen.PhotoDetail.route) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Screen.Gallery.route,
                        onClick = {
                            navController.navigate(Screen.Gallery.route) {
                                popUpTo(Screen.Gallery.route) { inclusive = true }
                            }
                        },
                        icon = { Icon(Icons.Default.Photo, "Gallery") },
                        label = { Text("Gallery") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Screen.Settings.route,
                        onClick = {
                            navController.navigate(Screen.Settings.route) {
                                popUpTo(Screen.Gallery.route)
                            }
                        },
                        icon = { Icon(Icons.Default.Settings, "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Gallery.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Gallery.route) {
                GalleryScreen(
                    onPhotoClick = { photoId ->
                        navController.navigate(Screen.PhotoDetail.createRoute(photoId))
                    }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen()
            }
            composable(
                route = Screen.PhotoDetail.route,
                arguments = listOf(navArgument("photoId") { type = NavType.LongType })
            ) { backStackEntry ->
                val photoId = backStackEntry.arguments?.getLong("photoId") ?: return@composable
                PhotoDetailScreen(
                    photoId = photoId,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
```

**Step 4: Update `MainActivity.kt`**

```kotlin
package com.cortexcam

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.cortexcam.ui.navigation.CortexCamNavHost
import com.cortexcam.ui.permissions.PermissionScreen
import com.cortexcam.ui.theme.CortexCamTheme

class MainActivity : ComponentActivity() {

    private val hasPermission = mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPermission.value = permissions.values.all { it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        hasPermission.value = checkPermissions()

        setContent {
            CortexCamTheme {
                if (hasPermission.value) {
                    CortexCamNavHost()
                } else {
                    PermissionScreen(
                        onPermissionsGranted = {},
                        onRequestPermissions = { requestPermissions() }
                    )
                }
            }
        }
    }

    private fun checkPermissions(): Boolean {
        val imagePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, imagePermission) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.READ_MEDIA_IMAGES)
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }
}
```

**Step 5: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 6: Commit**

```bash
git add -A
git commit -m "feat: wire navigation, permissions, and all screens in MainActivity"
```

---

## Task 15: Final Integration — Verify Full Build & Run Tests

**Step 1: Run all unit tests**

Run: `./gradlew test`
Expected: All tests PASS

**Step 2: Run full debug build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 3: Run lint check**

Run: `./gradlew lint`
Expected: No errors (warnings OK)

**Step 4: Commit any fixes**

```bash
git add -A
git commit -m "chore: fix lint warnings and finalize v1.0 build"
```

---

## Summary

| Task | Component | Files |
|------|-----------|-------|
| 1 | Gradle scaffolding | settings.gradle.kts, build.gradle.kts, libs.versions.toml |
| 2 | Manifest & Application | AndroidManifest.xml, CortexCamApplication, MainActivity shell |
| 3 | Room Database | PhotoEntity, PhotoDao, CortexCamDatabase, PhotoStatus |
| 4 | MediaStore Repository | MediaStoreRepository, MediaImage |
| 5 | AI Analyzer | AiAnalyzer, AiResult + tests |
| 6 | Metadata Writer | MetadataWriter + filename tests |
| 7 | Background Workers | PhotoProcessingWorker, BackfillWorker, PhotoSyncManager |
| 8 | Photo Repository | PhotoRepository (bridge layer) |
| 9 | User Preferences | UserPreferences |
| 10 | Gallery ViewModel | GalleryViewModel, GalleryFilters |
| 11 | Gallery Screen | GalleryScreen, PhotoGridItem, FilterSheet |
| 12 | Photo Detail | PhotoDetailScreen, PhotoDetailViewModel |
| 13 | Settings Screen | SettingsScreen, SettingsViewModel |
| 14 | Navigation & Permissions | CortexCamNavHost, Screen, PermissionScreen, MainActivity |
| 15 | Final Integration | Full build + test verification |
