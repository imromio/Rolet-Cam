package com.example.storage

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.example.location.CoordinateFormatter
import com.example.location.PlusCodeEncoder
import com.example.model.AddressState
import com.example.model.CompassState
import com.example.model.LocationFix
import com.example.model.OverlayConfig
import com.example.model.WatermarkStyle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Thread-safe snapshot of live GPS & overlay configuration read by CameraX OverlayEffect
 * without allocating or blocking the video encoding thread.
 */
data class LiveOverlaySnapshot(
    val locationFix: LocationFix? = null,
    val compassState: CompassState = CompassState(),
    val addressState: AddressState = AddressState.Idle,
    val overlayConfig: OverlayConfig = OverlayConfig(),
    val liveSatelliteTile: Bitmap? = null,
)

/**
 * Reusable Canvas renderer for the Rolet Cam GPS geotag card and satellite mini-map.
 * Used for both still photo stamping (PhotoOverlayProcessor) and real-time video frame
 * compositing (CameraX OverlayEffect). Pre-allocates Paint/Path/RectF objects to avoid
 * per-frame GC churn during video recording.
 */
class GeotagOverlayRenderer {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val mapBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val canopyDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(37, 66, 49) }
    private val canopyLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(47, 83, 61) }
    private val riverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(19, 44, 64) }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 0, 0, 0) }
    private val roofPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val roadShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 0, 0, 0) }
    private val roadOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(145, 203, 213, 225) }
    private val pinHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 239, 68, 68) }
    private val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(239, 68, 68) }
    private val pinCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val tileBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.argb(80, 255, 255, 255)
    }
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 0, 0, 0) }

    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(203, 213, 225)
    }
    private val coordPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
    }
    private val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(226, 232, 240)
    }
    private val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(148, 163, 184)
        typeface = Typeface.MONOSPACE
    }
    private val mapLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val mapRect = RectF()
    private val infoRect = RectF()
    private val tempRect = RectF()
    private val shadowRect = RectF()
    private val pillRect = RectF()
    private val clipPath = Path()
    private val riverPath = Path()
    private val conePath = Path()

    private var lastGradientKey: Int = 0

    // Cached roof colors matching original design
    private val roofColors = intArrayOf(
        Color.rgb(71, 85, 105),
        Color.rgb(107, 76, 62),
        Color.rgb(82, 96, 113),
        Color.rgb(100, 116, 139),
        Color.rgb(91, 67, 57),
        Color.rgb(71, 85, 105),
    )

    fun drawOverlayCard(
        canvas: Canvas,
        width: Float,
        height: Float,
        locationFix: LocationFix?,
        compassState: CompassState,
        addressState: AddressState,
        overlayConfig: OverlayConfig,
        timestampMillis: Long,
        liveSatelliteTile: Bitmap?,
        useLiveClockForVideo: Boolean = false,
    ) {
        if (width <= 1f || height <= 1f) return
        val minDim = min(width, height)

        val outerMargin = minDim * 0.028f
        val gap = minDim * 0.016f
        val cornerRadius = minDim * 0.024f
        val showMap = overlayConfig.showMiniMap && overlayConfig.watermarkStyle != WatermarkStyle.MINIMAL_STRIP
        val cardHeight = max(minDim * 0.165f, minDim * 0.13f).coerceAtMost(height * 0.30f).coerceAtLeast(88f)
        val mapSize = if (showMap) cardHeight else 0f

        val cardBottom = height - outerMargin
        val cardTop = cardBottom - cardHeight
        val mapLeft = outerMargin
        val infoLeft = if (showMap) mapLeft + mapSize + gap else outerMargin
        val infoRight = width - outerMargin

        if (showMap) {
            mapRect.set(mapLeft, cardTop, mapLeft + mapSize, cardBottom)
            drawSatelliteMapTile(
                canvas = canvas,
                rect = mapRect,
                cornerRadius = cornerRadius,
                latitude = locationFix?.latitude,
                longitude = locationFix?.longitude,
                locality = (addressState as? AddressState.Resolved)?.locality,
                liveSatelliteTile = liveSatelliteTile,
            )
        }

        infoRect.set(infoLeft, cardTop, infoRight, cardBottom)
        bgPaint.color = when (overlayConfig.watermarkStyle) {
            WatermarkStyle.TACTICAL_CARD -> Color.argb(204, 20, 22, 25)
            WatermarkStyle.MINIMAL_STRIP -> Color.argb(175, 0, 0, 0)
            WatermarkStyle.SURVEY_BADGE -> Color.argb(228, 17, 24, 39)
        }
        borderPaint.strokeWidth = max(1.5f, minDim * 0.0022f)
        borderPaint.color = if (overlayConfig.watermarkStyle == WatermarkStyle.SURVEY_BADGE) {
            Color.argb(150, 16, 185, 129)
        } else {
            Color.argb(55, 255, 255, 255)
        }
        canvas.drawRoundRect(infoRect, cornerRadius, cornerRadius, bgPaint)
        canvas.drawRoundRect(infoRect, cornerRadius, cornerRadius, borderPaint)

        val padX = cardHeight * 0.13f
        val textMaxWidth = (infoRect.width() - padX * 2f).coerceAtLeast(60f)

        titlePaint.textSize = cardHeight * 0.175f
        subPaint.textSize = cardHeight * 0.118f
        coordPaint.color = if (overlayConfig.watermarkStyle == WatermarkStyle.SURVEY_BADGE) {
            Color.rgb(245, 158, 11)
        } else {
            Color.WHITE
        }
        coordPaint.textSize = cardHeight * 0.132f
        timePaint.textSize = cardHeight * 0.12f
        footerPaint.textSize = cardHeight * 0.105f

        val plusCode = locationFix?.let { PlusCodeEncoder.encode(it.latitude, it.longitude) }
        val headlineAddress = when (addressState) {
            is AddressState.Resolved -> addressState.shortLine
            is AddressState.Resolving -> "Resolving location…"
            is AddressState.OfflineFallback, AddressState.Idle ->
                if (locationFix != null) "Offline GPS Location" else "No GPS Signal"
        }
        val subAddress = when (addressState) {
            is AddressState.Resolved ->
                if (plusCode != null) "$plusCode, ${addressState.fullAddress}" else addressState.fullAddress
            else ->
                plusCode?.let { "$it • Offline GPS Coordinates" } ?: "Rolet Cam Offline Capture"
        }

        var cursorY = infoRect.top + cardHeight * 0.24f
        val x = infoRect.left + padX

        if (overlayConfig.showAddress) {
            val titleText = TextUtils.ellipsize(headlineAddress, titlePaint, textMaxWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(titleText, x, cursorY, titlePaint)
            cursorY += cardHeight * 0.155f

            val subText = TextUtils.ellipsize(subAddress, subPaint, textMaxWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(subText, x, cursorY, subPaint)
            cursorY += cardHeight * 0.17f
        }

        if (overlayConfig.showCoordinates) {
            val coordText = if (locationFix != null) {
                CoordinateFormatter.formatCoordinates(
                    locationFix.latitude,
                    locationFix.longitude,
                    overlayConfig.coordinateFormat,
                )
            } else {
                "Lat --.------°   Long --.------°"
            }
            val clippedCoord = TextUtils.ellipsize(coordText, coordPaint, textMaxWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(clippedCoord, x, cursorY, coordPaint)
            cursorY += cardHeight * 0.16f
        }

        if (overlayConfig.showTimestamp) {
            val timeText = if (useLiveClockForVideo) {
                CoordinateFormatter.formatVideoTimestamp(timestampMillis)
            } else {
                CoordinateFormatter.formatTimestamp(locationFix?.timestampMillis ?: timestampMillis)
            }
            val clippedTime = TextUtils.ellipsize(timeText, timePaint, textMaxWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(clippedTime, x, cursorY, timePaint)
        }

        val footerY = infoRect.bottom - cardHeight * 0.10f
        val metaParts = buildList {
            if (overlayConfig.showAccuracy) {
                add(
                    locationFix?.accuracyMeters?.let {
                        CoordinateFormatter.formatAccuracy(it, overlayConfig.unitSystem)
                    } ?: "±-- m"
                )
            }
            if (overlayConfig.showElevation && locationFix?.altitudeMeters != null) {
                add(CoordinateFormatter.formatAltitude(locationFix.altitudeMeters, overlayConfig.unitSystem))
            }
            if (overlayConfig.showCompass) {
                add(CoordinateFormatter.formatAzimuth(compassState.azimuthDegrees))
            }
            if (overlayConfig.customNote.isNotBlank()) {
                add(overlayConfig.customNote)
            }
        }
        val badgeText = "Captured by Rolet Cam"
        val badgeWidth = footerPaint.measureText(badgeText)
        canvas.drawText(badgeText, infoRect.right - padX - badgeWidth, footerY, footerPaint)

        if (metaParts.isNotEmpty()) {
            val metaMaxWidth = (textMaxWidth - badgeWidth - padX * 0.6f).coerceAtLeast(40f)
            val metaText = TextUtils.ellipsize(
                metaParts.joinToString(" • "),
                footerPaint,
                metaMaxWidth,
                TextUtils.TruncateAt.END,
            ).toString()
            canvas.drawText(metaText, x, footerY, footerPaint)
        }
    }

    private fun drawSatelliteMapTile(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        latitude: Double?,
        longitude: Double?,
        locality: String?,
        liveSatelliteTile: Bitmap?,
    ) {
        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        val w = rect.width()
        val h = rect.height()

        if (liveSatelliteTile != null && !liveSatelliteTile.isRecycled) {
            canvas.drawBitmap(liveSatelliteTile, null, rect, bitmapPaint)
        } else {
            val gradKey = (rect.left.toInt() * 31 + rect.top.toInt()) * 31 + rect.right.toInt()
            if (mapBgPaint.shader == null || lastGradientKey != gradKey) {
                mapBgPaint.shader = LinearGradient(
                    rect.left,
                    rect.top,
                    rect.right,
                    rect.bottom,
                    intArrayOf(
                        Color.rgb(27, 46, 36),
                        Color.rgb(20, 35, 28),
                        Color.rgb(33, 53, 43),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
                lastGradientKey = gradKey
            }
            canvas.drawRect(rect, mapBgPaint)

            val latShift = ((abs((latitude ?: 22.57) * 1000.0) % 10.0) / 10.0).toFloat()
            val lonShift = ((abs((longitude ?: 88.36) * 1000.0) % 10.0) / 10.0).toFloat()

            tempRect.set(rect.left + w * (0.04f + lonShift * 0.06f), rect.top + h * 0.56f, rect.left + w * 0.38f, rect.top + h * 0.84f)
            canvas.drawOval(tempRect, canopyDarkPaint)
            tempRect.set(rect.left + w * 0.58f, rect.top + h * (0.05f + latShift * 0.05f), rect.left + w * 0.94f, rect.top + h * 0.31f)
            canvas.drawOval(tempRect, canopyLightPaint)

            riverPath.reset()
            riverPath.moveTo(rect.left, rect.top + h * 0.84f)
            riverPath.cubicTo(
                rect.left + w * 0.3f,
                rect.top + h * 0.74f,
                rect.left + w * 0.65f,
                rect.top + h * 0.90f,
                rect.right,
                rect.top + h * 0.78f,
            )
            riverPath.lineTo(rect.right, rect.bottom)
            riverPath.lineTo(rect.left, rect.bottom)
            riverPath.close()
            canvas.drawPath(riverPath, riverPaint)

            drawRoof(canvas, rect.left + w * 0.14f, rect.top + h * 0.14f, rect.left + w * 0.30f, rect.top + h * 0.25f, roofColors[0])
            drawRoof(canvas, rect.left + w * 0.38f, rect.top + h * 0.12f, rect.left + w * 0.56f, rect.top + h * 0.22f, roofColors[1])
            drawRoof(canvas, rect.left + w * 0.68f, rect.top + h * 0.18f, rect.left + w * 0.86f, rect.top + h * 0.30f, roofColors[2])
            drawRoof(canvas, rect.left + w * 0.12f, rect.top + h * 0.36f, rect.left + w * 0.27f, rect.top + h * 0.50f, roofColors[3])
            drawRoof(canvas, rect.left + w * 0.40f, rect.top + h * 0.34f, rect.left + w * 0.59f, rect.top + h * 0.49f, roofColors[4])
            drawRoof(canvas, rect.left + w * 0.70f, rect.top + h * 0.42f, rect.left + w * 0.88f, rect.top + h * 0.56f, roofColors[5])

            roadShadowPaint.strokeWidth = max(3f, w * 0.036f)
            roadOverlayPaint.strokeWidth = max(1.5f, w * 0.018f)
            drawRoad(canvas, rect.left, rect.top + h * 0.28f, rect.right, rect.top + h * 0.25f)
            drawRoad(canvas, rect.left, rect.top + h * 0.56f, rect.right, rect.top + h * 0.60f)
            drawRoad(canvas, rect.left + w * 0.32f, rect.top, rect.left + w * 0.29f, rect.bottom)
            drawRoad(canvas, rect.left + w * 0.64f, rect.top, rect.left + w * 0.67f, rect.bottom)
        }

        val cx = rect.centerX()
        val cy = rect.centerY()
        val pinRadius = w * 0.125f
        val headY = cy - pinRadius * 0.7f
        canvas.drawCircle(cx, cy, w * 0.22f, pinHaloPaint)

        conePath.reset()
        conePath.moveTo(cx, cy + pinRadius * 0.55f)
        conePath.lineTo(cx - pinRadius * 0.85f, headY + pinRadius * 0.35f)
        conePath.lineTo(cx + pinRadius * 0.85f, headY + pinRadius * 0.35f)
        conePath.close()
        canvas.drawPath(conePath, pinPaint)
        canvas.drawCircle(cx, headY, pinRadius, pinPaint)
        canvas.drawCircle(cx, headY, pinRadius * 0.42f, pinCenterPaint)

        tileBorderPaint.strokeWidth = max(2f, w * 0.012f)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, tileBorderPaint)

        if (!locality.isNullOrBlank()) {
            mapLabelPaint.textSize = h * 0.11f
            val label = TextUtils.ellipsize(locality, mapLabelPaint, w * 0.84f, TextUtils.TruncateAt.END).toString()
            val tw = mapLabelPaint.measureText(label)
            val pillPadX = max(6f, w * 0.045f)
            val pillRadius = max(6f, h * 0.035f)
            pillRect.set(cx - tw / 2f - pillPadX, rect.bottom - h * 0.22f, cx + tw / 2f + pillPadX, rect.bottom - h * 0.05f)
            canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillBgPaint)
            canvas.drawText(label, cx - tw / 2f, pillRect.bottom - h * 0.045f, mapLabelPaint)
        }

        canvas.restore()
    }

    private fun drawRoof(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, color: Int) {
        tempRect.set(left, top, right, bottom)
        shadowRect.set(tempRect)
        shadowRect.offset(2.5f, 2.5f)
        canvas.drawRoundRect(shadowRect, 4f, 4f, shadowPaint)
        roofPaint.color = color
        canvas.drawRoundRect(tempRect, 4f, 4f, roofPaint)
    }

    private fun drawRoad(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        canvas.drawLine(x1, y1, x2, y2, roadShadowPaint)
        canvas.drawLine(x1, y1, x2, y2, roadOverlayPaint)
    }
}
