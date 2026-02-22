package com.cortexcam.data

import android.content.Context
import android.content.SharedPreferences

class UserPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("cortexcam_prefs", Context.MODE_PRIVATE)

    var backfillMode: BackfillMode
        get() = try {
            BackfillMode.valueOf(prefs.getString("backfill_mode", BackfillMode.NEW_ONLY.name)!!)
        } catch (_: IllegalArgumentException) {
            BackfillMode.NEW_ONLY
        }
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

    var modelDownloadUrl: String
        get() = prefs.getString("model_download_url", DEFAULT_MODEL_URL)!!
        set(value) = prefs.edit().putString("model_download_url", value).apply()

    companion object {
        const val DEFAULT_MODEL_URL = "https://huggingface.co/litert-community/Gemma3n-E2B-it/resolve/main/gemma3n_e2b_it_multi_gpu_q8_ekv8.task"
    }

    enum class BackfillMode {
        ALL, NEW_ONLY
    }
}
