package com.cortexcam.metadata

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PhotoExifData(
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val lens: String? = null,
    val focalLength: String? = null,
    val aperture: String? = null,
    val shutterSpeed: String? = null,
    val iso: String? = null,
    val exposureCompensation: String? = null,
    val whiteBalance: String? = null,
    val flash: String? = null,
    val imageWidth: String? = null,
    val imageHeight: String? = null,
    val dateTime: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitude: String? = null,
    val software: String? = null,
)

class MetadataReader(private val context: Context) {

    companion object {
        private const val TAG = "MetadataReader"
    }

    suspend fun readExif(uri: Uri): PhotoExifData = withContext(Dispatchers.IO) {
        Log.d(TAG, "Reading EXIF from: $uri")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                Log.d(TAG, "ExifInterface created, make=${exif.getAttribute(ExifInterface.TAG_MAKE)}, model=${exif.getAttribute(ExifInterface.TAG_MODEL)}")
                PhotoExifData(
                    cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE),
                    cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL),
                    lens = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)
                        ?: exif.getAttribute(ExifInterface.TAG_LENS_MAKE),
                    focalLength = formatFocalLength(exif),
                    aperture = formatAperture(exif),
                    shutterSpeed = formatShutterSpeed(exif),
                    iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY),
                    exposureCompensation = formatExposureComp(exif),
                    whiteBalance = formatWhiteBalance(exif),
                    flash = formatFlash(exif),
                    imageWidth = exif.getAttribute(ExifInterface.TAG_IMAGE_WIDTH)
                        ?: exif.getAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION),
                    imageHeight = exif.getAttribute(ExifInterface.TAG_IMAGE_LENGTH)
                        ?: exif.getAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION),
                    dateTime = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME),
                    latitude = exif.latLong?.get(0),
                    longitude = exif.latLong?.get(1),
                    altitude = exif.getAttribute(ExifInterface.TAG_GPS_ALTITUDE)?.let {
                        formatRational(it)
                    },
                    software = exif.getAttribute(ExifInterface.TAG_SOFTWARE),
                )
            } ?: run {
                Log.w(TAG, "Could not open input stream for: $uri")
                PhotoExifData()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read EXIF from: $uri", e)
            PhotoExifData()
        }
    }

    private fun formatFocalLength(exif: ExifInterface): String? {
        val raw = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH) ?: return null
        return formatRational(raw)?.let { "${it}mm" }
    }

    private fun formatAperture(exif: ExifInterface): String? {
        val raw = exif.getAttribute(ExifInterface.TAG_F_NUMBER)
            ?: exif.getAttribute(ExifInterface.TAG_APERTURE_VALUE)
            ?: return null
        return formatRational(raw)?.let { "f/$it" }
    }

    private fun formatShutterSpeed(exif: ExifInterface): String? {
        val raw = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME) ?: return null
        val value = raw.toDoubleOrNull() ?: return raw
        return if (value < 1.0) {
            "1/${(1.0 / value).toInt()}s"
        } else {
            "${value}s"
        }
    }

    private fun formatExposureComp(exif: ExifInterface): String? {
        val raw = exif.getAttribute(ExifInterface.TAG_EXPOSURE_BIAS_VALUE) ?: return null
        return formatRational(raw)?.let { "${it} EV" }
    }

    private fun formatWhiteBalance(exif: ExifInterface): String? {
        val wb = exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)
        return when (wb) {
            ExifInterface.WHITE_BALANCE_AUTO.toInt() -> "Auto"
            ExifInterface.WHITE_BALANCE_MANUAL.toInt() -> "Manual"
            else -> null
        }
    }

    private fun formatFlash(exif: ExifInterface): String? {
        val flash = exif.getAttributeInt(ExifInterface.TAG_FLASH, -1)
        if (flash < 0) return null
        return if (flash and 0x01 == 1) "Fired" else "No flash"
    }

    private fun formatRational(rational: String): String? {
        val parts = rational.split("/")
        if (parts.size != 2) return rational
        val num = parts[0].toDoubleOrNull() ?: return rational
        val den = parts[1].toDoubleOrNull() ?: return rational
        if (den == 0.0) return rational
        val result = num / den
        return if (result == result.toLong().toDouble()) {
            result.toLong().toString()
        } else {
            String.format("%.1f", result)
        }
    }
}
