package com.example.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.example.location.CoordinateFormatter
import com.example.model.AddressState
import com.example.model.CameraAspectRatio
import com.example.model.CompassState
import com.example.model.LocationFix
import com.example.model.MiniMapSource
import com.example.model.OverlayConfig
import com.example.model.WatermarkStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class PhotoOverlayProcessor(
    private val context: Context,
    private val mediaStoreRepository: MediaStorePhotoRepository,
) {
    private val overlayRenderer = GeotagOverlayRenderer()

    suspend fun processAndSavePhoto(
        sourceJpegFile: File,
        locationFix: LocationFix?,
        compassState: CompassState,
        addressState: AddressState,
        overlayConfig: OverlayConfig,
        captureTimestampMillis: Long,
        fullScreenAspectRatio: Float? = null,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val stampedTemp = File(context.cacheDir, "stamped_${captureTimestampMillis}.jpg")
        try {
            if (!sourceJpegFile.exists() || sourceJpegFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Captured image file is empty"))
            }

            val oriented = decodeHighResWithFallback(sourceJpegFile)
                ?: return@withContext Result.failure(IllegalStateException("Unable to decode captured JPEG"))

            val targetAspect = when (overlayConfig.aspectRatio) {
                CameraAspectRatio.FOUR_THREE -> 3f / 4f
                CameraAspectRatio.SIXTEEN_NINE -> 9f / 16f
                CameraAspectRatio.FULL -> fullScreenAspectRatio
            }

            val workingBitmap = if (targetAspect != null) {
                cropToAspectRatio(oriented, targetAspect)
            } else {
                oriented
            }

            val showMap = overlayConfig.showMiniMap && overlayConfig.watermarkStyle != WatermarkStyle.MINIMAL_STRIP
            val liveSatelliteTile = if (
                showMap &&
                overlayConfig.miniMapSource == MiniMapSource.GOOGLE_LIVE_SATELLITE &&
                locationFix != null
            ) {
                SatelliteTileFetcher.fetchCenteredSatelliteBitmap(
                    latitude = locationFix.latitude,
                    longitude = locationFix.longitude,
                )
            } else {
                null
            }

            val canvas = Canvas(workingBitmap)
            overlayRenderer.drawOverlayCard(
                canvas = canvas,
                width = workingBitmap.width.toFloat(),
                height = workingBitmap.height.toFloat(),
                locationFix = locationFix,
                compassState = compassState,
                addressState = addressState,
                overlayConfig = overlayConfig,
                timestampMillis = captureTimestampMillis,
                liveSatelliteTile = liveSatelliteTile,
                useLiveClockForVideo = false,
            )

            FileOutputStream(stampedTemp).use { out ->
                workingBitmap.compress(Bitmap.CompressFormat.JPEG, 98, out)
            }
            workingBitmap.recycle()

            writeExifMetadata(
                file = stampedTemp,
                locationFix = locationFix,
                addressState = addressState,
                captureTimestampMillis = captureTimestampMillis,
            )

            val fileStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(captureTimestampMillis))
            val savedUri = mediaStoreRepository.saveJpegToMediaStore(
                jpegFile = stampedTemp,
                displayName = "IMG_GEOLENS_${fileStamp}_${captureTimestampMillis % 1000}.jpg",
                dateTakenMillis = captureTimestampMillis,
            ).getOrThrow()

            if (overlayConfig.saveOriginalCopy) {
                val originalCopy = File(context.cacheDir, "raw_${captureTimestampMillis}.jpg")
                try {
                    sourceJpegFile.copyTo(originalCopy, overwrite = true)
                    writeExifMetadata(
                        file = originalCopy,
                        locationFix = locationFix,
                        addressState = addressState,
                        captureTimestampMillis = captureTimestampMillis,
                    )
                    mediaStoreRepository.saveJpegToMediaStore(
                        jpegFile = originalCopy,
                        displayName = "IMG_GEOLENS_RAW_${fileStamp}_${captureTimestampMillis % 1000}.jpg",
                        dateTakenMillis = captureTimestampMillis,
                    )
                } finally {
                    originalCopy.delete()
                }
            }

            Result.success(savedUri)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            stampedTemp.delete()
            sourceJpegFile.delete()
        }
    }

    private fun decodeHighResWithFallback(file: File): Bitmap? {
        val targets = intArrayOf(4608, 4096, 3072, 2048)
        for (targetMax in targets) {
            try {
                val decoded = decodeOrientedSampledBitmap(file, maxDimension = targetMax)
                if (decoded != null) return decoded
            } catch (_: OutOfMemoryError) {
                System.gc()
            }
        }
        return null
    }

    private fun decodeOrientedSampledBitmap(file: File, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = 1
        val longest = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while (longest / sampleSize > maxDimension) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

        val exif = ExifInterface(file.absolutePath)
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return raw
        }

        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) {
            raw.recycle()
        }
        if (!rotated.isMutable) {
            val mutable = rotated.copy(Bitmap.Config.ARGB_8888, true)
            rotated.recycle()
            return mutable
        }
        return rotated
    }

    private fun cropToAspectRatio(source: Bitmap, portraitTargetRatio: Float): Bitmap {
        val isLandscape = source.width > source.height
        val targetRatio = if (isLandscape) 1f / portraitTargetRatio else portraitTargetRatio
        val currentRatio = source.width.toFloat() / source.height.toFloat()

        if (abs(currentRatio - targetRatio) < 0.015f) {
            return source
        }

        val cropWidth: Int
        val cropHeight: Int
        if (currentRatio > targetRatio) {
            cropHeight = source.height
            cropWidth = (cropHeight * targetRatio).roundToInt().coerceIn(1, source.width)
        } else {
            cropWidth = source.width
            cropHeight = (cropWidth / targetRatio).roundToInt().coerceIn(1, source.height)
        }

        val offsetX = ((source.width - cropWidth) / 2).coerceAtLeast(0)
        val offsetY = ((source.height - cropHeight) / 2).coerceAtLeast(0)

        val cropped = Bitmap.createBitmap(source, offsetX, offsetY, cropWidth, cropHeight)
        if (cropped !== source) {
            source.recycle()
        }
        return if (cropped.isMutable) {
            cropped
        } else {
            val mutable = cropped.copy(Bitmap.Config.ARGB_8888, true)
            cropped.recycle()
            mutable
        }
    }

    private fun writeExifMetadata(
        file: File,
        locationFix: LocationFix?,
        addressState: AddressState,
        captureTimestampMillis: Long,
    ) {
        val exif = ExifInterface(file.absolutePath)
        val exifTime = CoordinateFormatter.formatExifDateTime(captureTimestampMillis)
        exif.setAttribute(ExifInterface.TAG_DATETIME, exifTime)
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifTime)
        exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, exifTime)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())

        if (locationFix != null) {
            exif.setAttribute(
                ExifInterface.TAG_GPS_LATITUDE,
                CoordinateFormatter.toExifDmsRational(locationFix.latitude),
            )
            exif.setAttribute(
                ExifInterface.TAG_GPS_LATITUDE_REF,
                if (locationFix.latitude >= 0.0) "N" else "S",
            )
            exif.setAttribute(
                ExifInterface.TAG_GPS_LONGITUDE,
                CoordinateFormatter.toExifDmsRational(locationFix.longitude),
            )
            exif.setAttribute(
                ExifInterface.TAG_GPS_LONGITUDE_REF,
                if (locationFix.longitude >= 0.0) "E" else "W",
            )
            exif.setAttribute(
                ExifInterface.TAG_GPS_DATESTAMP,
                CoordinateFormatter.formatExifGpsDateStamp(locationFix.timestampMillis),
            )
            exif.setAttribute(
                ExifInterface.TAG_GPS_TIMESTAMP,
                CoordinateFormatter.formatExifGpsTimeStamp(locationFix.timestampMillis),
            )
            locationFix.altitudeMeters?.let { alt ->
                val altMilli = (abs(alt) * 100.0).toInt()
                exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, "$altMilli/100")
                exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, if (alt >= 0.0) "0" else "1")
            }
        }

        val desc = when (addressState) {
            is AddressState.Resolved -> addressState.fullAddress
            else -> locationFix?.let {
                "GPS ${it.latitude}, ${it.longitude}"
            }
        }
        if (!desc.isNullOrBlank()) {
            exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, desc)
        }
        exif.saveAttributes()
    }
}
