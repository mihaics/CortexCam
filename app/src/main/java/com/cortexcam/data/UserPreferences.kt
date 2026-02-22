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
