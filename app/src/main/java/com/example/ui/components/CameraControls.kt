package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CameraFlashMode
import com.example.model.CameraMode
import com.example.model.MiniMapSource
import com.example.storage.VideoThumbnailFetcher
import com.example.ui.GeoLensUiState
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrecisionAmber
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelemetryTextStyle
import java.util.Locale
import kotlin.math.abs

fun formatDurationMmSs(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val mins = safe / 60L
    val secs = safe % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

@Composable
fun TopCameraControlsBar(
    uiState: GeoLensUiState,
    zoomRatio: Float,
    uiRotationDegrees: Float,
    onCycleFlashMode: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleGridLines: () -> Unit,
    onToggleMiniMapSource: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isOnlineSatellite = uiState.overlayConfig.miniMapSource == MiniMapSource.GOOGLE_LIVE_SATELLITE
    val mapAccentColor = if (isOnlineSatellite) SignalEmerald else PrecisionAmber
    val iconRotation by animateFloatAsState(
        targetValue = uiRotationDegrees,
        animationSpec = tween(durationMillis = 220),
        label = "topIconRotation",
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = Color(0x99141619),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            ) {
                IconButton(
                    onClick = onCycleFlashMode,
                    enabled = !uiState.isRecording,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("flash_button"),
                ) {
                    Icon(
                        imageVector = when (uiState.flashMode) {
                            CameraFlashMode.AUTO -> Icons.Rounded.FlashAuto
                            CameraFlashMode.ON -> Icons.Rounded.FlashOn
                            CameraFlashMode.OFF -> Icons.Rounded.FlashOff
                        },
                        contentDescription = stringResource(R.string.cd_flash_button),
                        tint = if (uiState.flashMode == CameraFlashMode.ON) PrecisionAmber else Color.White,
                        modifier = Modifier.rotate(iconRotation),
                    )
                }
            }

            Surface(
                color = Color(0x99141619),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, PrecisionAmber.copy(alpha = 0.5f)),
                modifier = Modifier
                    .clickable(enabled = !uiState.isRecording, onClick = onCycleAspectRatio)
                    .minimumInteractiveComponentSize()
                    .semantics { contentDescription = "Aspect ratio ${uiState.overlayConfig.aspectRatio.label}" }
                    .testTag("aspect_ratio_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = uiState.overlayConfig.aspectRatio.label,
                        style = TelemetryTextStyle.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.isRecording) PrecisionAmber.copy(alpha = 0.45f) else PrecisionAmber,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .rotate(iconRotation),
                    )
                }
            }

            Surface(
                color = Color(0x99141619),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            ) {
                IconButton(
                    onClick = onToggleGridLines,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("grid_button"),
                ) {
                    Icon(
                        imageVector = if (uiState.overlayConfig.showGridLines) {
                            Icons.Rounded.GridOn
                        } else {
                            Icons.Rounded.GridOff
                        },
                        contentDescription = stringResource(R.string.cd_grid_button),
                        tint = if (uiState.overlayConfig.showGridLines) PrecisionAmber else Color.White,
                        modifier = Modifier.rotate(iconRotation),
                    )
                }
            }
        }

        // Online / Offline Satellite Map toggle pill in its original single-row top bar position
        Surface(
            color = Color(0xB3141619),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, mapAccentColor.copy(alpha = 0.7f)),
            modifier = Modifier
                .clickable(onClick = onToggleMiniMapSource)
                .minimumInteractiveComponentSize()
                .semantics {
                    contentDescription = if (isOnlineSatellite) {
                        "Online satellite map active, tap to switch to offline"
                    } else {
                        "Offline satellite map active, tap to switch to online"
                    }
                }
                .testTag("map_mode_toggle_chip"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (isOnlineSatellite) Icons.Rounded.Public else Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = mapAccentColor,
                    modifier = Modifier
                        .size(14.dp)
                        .rotate(iconRotation),
                )
                Text(
                    text = buildString {
                        append(if (isOnlineSatellite) "Online Map" else "Offline Map")
                        if (zoomRatio > 1.05f) {
                            append(" • ${String.format(Locale.US, "%.1fx", zoomRatio)}")
                        }
                    },
                    style = TelemetryTextStyle.copy(fontSize = 11.sp, color = Color.White),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        Surface(
            color = Color(0x99141619),
            shape = CircleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        ) {
            IconButton(
                onClick = onOpenSettings,
                enabled = !uiState.isRecording,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("header_settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.cd_settings_button),
                    tint = if (uiState.isRecording) Color.White.copy(alpha = 0.4f) else Color.White,
                    modifier = Modifier.rotate(iconRotation),
                )
            }
        }
    }
}

@Composable
fun RecordingTimerPill(
    durationSeconds: Long,
    isAudioMuted: Boolean,
    uiRotationDegrees: Float,
    modifier: Modifier = Modifier,
) {
    val pulseTransition = rememberInfiniteTransition(label = "recPulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "recDotAlpha",
    )
    val rotation by animateFloatAsState(
        targetValue = uiRotationDegrees,
        animationSpec = tween(durationMillis = 220),
        label = "recRotation",
    )

    Surface(
        color = Color(0xD9141619),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.85f)),
        modifier = modifier
            .rotate(rotation)
            .testTag("recording_timer_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(SignalCrimson),
            )
            Text(
                text = "REC  ${formatDurationMmSs(durationSeconds)}",
                style = TelemetryTextStyle.copy(
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            if (isAudioMuted) {
                Icon(
                    imageVector = Icons.Rounded.MicOff,
                    contentDescription = stringResource(R.string.video_muted_hint),
                    tint = PrecisionAmber,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
fun CameraModeSwitcher(
    currentMode: CameraMode,
    enabled: Boolean,
    onModeSelected: (CameraMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color(0x99141619),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier.testTag("camera_mode_switcher"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CameraMode.entries.forEach { mode ->
                val selected = mode == currentMode
                val bgColor by animateColorAsState(
                    targetValue = if (selected) {
                        if (mode == CameraMode.VIDEO) SignalCrimson else PrecisionAmber
                    } else {
                        Color.Transparent
                    },
                    label = "modeChipBg",
                )
                val textColor = when {
                    selected && mode == CameraMode.VIDEO -> Color.White
                    selected -> ObsidianVoid
                    enabled -> Color.White.copy(alpha = 0.85f)
                    else -> Color.White.copy(alpha = 0.4f)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(bgColor)
                        .clickable(enabled = enabled) { onModeSelected(mode) }
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                        .testTag(if (mode == CameraMode.PHOTO) "mode_photo_button" else "mode_video_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        color = textColor,
                    )
                }
            }
        }
    }
}

@Composable
fun CameraShutterBar(
    cameraMode: CameraMode,
    canCapture: Boolean,
    isCapturing: Boolean,
    isRecording: Boolean,
    lastCapturedUri: String?,
    lastCapturedIsVideo: Boolean,
    uiRotationDegrees: Float,
    onOpenGallery: () -> Unit,
    onShutterClick: () -> Unit,
    onFlipCamera: () -> Unit,
    canSwitchCamera: Boolean = true,
) {
    val context = LocalContext.current
    val shutterScale by animateFloatAsState(
        targetValue = if (isCapturing) 0.88f else 1f,
        label = "shutterScale",
    )
    val iconRotation by animateFloatAsState(
        targetValue = uiRotationDegrees,
        animationSpec = tween(durationMillis = 220),
        label = "bottomIconRotation",
    )
    val innerSize by animateDpAsState(
        targetValue = if (cameraMode == CameraMode.VIDEO && isRecording) 26.dp else 56.dp,
        label = "shutterInnerSize",
    )
    val innerCorner by animateDpAsState(
        targetValue = if (cameraMode == CameraMode.VIDEO && isRecording) 8.dp else 28.dp,
        label = "shutterInnerCorner",
    )
    val innerColor = when {
        !canCapture -> Color.White.copy(alpha = 0.35f)
        cameraMode == CameraMode.VIDEO -> SignalCrimson
        else -> Color.White
    }
    val shutterDesc = when {
        cameraMode == CameraMode.VIDEO && isRecording -> stringResource(R.string.cd_stop_video)
        cameraMode == CameraMode.VIDEO -> stringResource(R.string.cd_record_video)
        else -> stringResource(R.string.cd_shutter_button)
    }

    var videoThumb by remember(lastCapturedUri, lastCapturedIsVideo) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(lastCapturedUri, lastCapturedIsVideo) {
        if (lastCapturedIsVideo && lastCapturedUri != null) {
            videoThumb = VideoThumbnailFetcher.loadThumbnail(context, android.net.Uri.parse(lastCapturedUri), 180)
        } else {
            videoThumb = null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .padding(horizontal = 28.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = Color(0xB3141619),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.4f)),
            modifier = Modifier
                .size(52.dp)
                .rotate(iconRotation)
                .clickable(enabled = !isRecording, onClick = onOpenGallery)
                .testTag("gallery_button"),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                if (lastCapturedUri != null && lastCapturedIsVideo && videoThumb != null) {
                    Image(
                        bitmap = videoThumb!!.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_gallery_button),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(22.dp)
                            .background(Color(0x99000000), CircleShape),
                    )
                } else if (lastCapturedUri != null && !lastCapturedIsVideo) {
                    AsyncImage(
                        model = lastCapturedUri,
                        contentDescription = stringResource(R.string.cd_gallery_button),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = stringResource(R.string.cd_gallery_button),
                        tint = Color.White,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(76.dp)
                .scale(shutterScale)
                .clip(CircleShape)
                .border(4.dp, Color.White, CircleShape)
                .clickable(enabled = canCapture && !isCapturing, onClick = onShutterClick)
                .semantics { contentDescription = shutterDesc }
                .testTag("shutter_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .clip(RoundedCornerShape(innerCorner))
                    .background(innerColor),
                contentAlignment = Alignment.Center,
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = ObsidianVoid,
                        strokeWidth = 3.dp,
                    )
                }
            }
        }

        Surface(
            color = Color(0xB3141619),
            shape = CircleShape,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier.size(52.dp),
        ) {
            IconButton(
                onClick = onFlipCamera,
                enabled = canSwitchCamera,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("flip_camera_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FlipCameraAndroid,
                    contentDescription = stringResource(R.string.cd_switch_camera),
                    tint = if (canSwitchCamera) Color.White else Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.rotate(iconRotation),
                )
            }
        }
    }
}

/**
 * Places WatermarkPreviewCard upright along whichever edge is currently the physical BOTTOM
 * of the phone — so rotating the phone sideways (even with Android auto-rotate turned OFF)
 * keeps the live GPS tag readable and aligned exactly like the captured photo/video.
 */
@Composable
fun RotatedWatermarkOverlay(
    uiState: GeoLensUiState,
    relativeUiRotationDegrees: Float,
    modifier: Modifier = Modifier,
) {
    val isSideways = abs(relativeUiRotationDegrees) > 45f && abs(relativeUiRotationDegrees) < 135f
    val isUpsideDown = abs(relativeUiRotationDegrees) >= 135f
    val isLeftBottom = relativeUiRotationDegrees > 45f && relativeUiRotationDegrees < 135f

    val alignment = when {
        isLeftBottom -> Alignment.CenterStart
        isSideways -> Alignment.CenterEnd
        isUpsideDown -> Alignment.TopCenter
        else -> Alignment.BottomCenter
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (!isSideways) {
            Box(
                modifier = Modifier
                    .align(alignment)
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .graphicsLayer { rotationZ = if (isUpsideDown) 180f else 0f },
            ) {
                WatermarkPreviewCard(
                    locationFix = uiState.locationFix,
                    compassState = uiState.compassState,
                    addressState = uiState.addressState,
                    overlayConfig = uiState.overlayConfig,
                    currentTimeMillis = uiState.currentTimeMillis,
                    modifier = Modifier.testTag("watermark_preview_card"),
                )
            }
        } else {
            val targetCardWidth = (maxHeight - 28.dp).coerceIn(240.dp, 560.dp)
            Box(
                modifier = Modifier
                    .align(alignment)
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .rotatedLayout(relativeUiRotationDegrees),
            ) {
                WatermarkPreviewCard(
                    locationFix = uiState.locationFix,
                    compassState = uiState.compassState,
                    addressState = uiState.addressState,
                    overlayConfig = uiState.overlayConfig,
                    currentTimeMillis = uiState.currentTimeMillis,
                    modifier = Modifier
                        .width(targetCardWidth)
                        .testTag("watermark_preview_card"),
                )
            }
        }
    }
}

private fun Modifier.rotatedLayout(rotationDegrees: Float): Modifier = this
    .layout { measurable, constraints ->
        val swappedConstraints = Constraints(
            minWidth = constraints.minHeight,
            maxWidth = constraints.maxHeight,
            minHeight = constraints.minWidth,
            maxHeight = constraints.maxWidth,
        )
        val placeable = measurable.measure(swappedConstraints)
        layout(placeable.height, placeable.width) {
            placeable.placeRelative(
                x = (placeable.height - placeable.width) / 2,
                y = (placeable.width - placeable.height) / 2,
            )
        }
    }
    .graphicsLayer { rotationZ = rotationDegrees }

@Composable
fun CameraPermissionOverlayPrompt(
    cameraGranted: Boolean,
    hasLocationPermission: Boolean,
    legacyStorageGranted: Boolean,
    cameraError: String?,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color(0xE014171D),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, PrecisionAmber.copy(alpha = 0.5f)),
        modifier = modifier.testTag("permission_rationale_card"),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = null,
                tint = PrecisionAmber,
                modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (cameraError != null) "Camera Unavailable" else stringResource(R.string.permission_banner_title),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(6.dp))
            val missingParts = buildList {
                if (!cameraGranted) add("Camera")
                if (!hasLocationPermission) add("Location")
                if (!legacyStorageGranted) add("Storage")
            }
            Text(
                text = cameraError ?: buildString {
                    append(stringResource(R.string.permission_banner_body))
                    if (missingParts.isNotEmpty()) {
                        append(" (Needs: ${missingParts.joinToString(", ")})")
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFCBD5E1),
            )
            if (cameraError == null) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrecisionAmber,
                        contentColor = ObsidianVoid,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("grant_permissions_button"),
                ) {
                    Text(stringResource(R.string.permission_grant_action))
                }
            }
        }
    }
}
