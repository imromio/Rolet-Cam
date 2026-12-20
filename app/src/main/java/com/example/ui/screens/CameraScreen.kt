package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.PorterDuff
import android.media.MediaActionSound
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.effects.OverlayEffect
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.CameraAspectRatio
import com.example.model.CameraFlashMode
import com.example.model.CameraMode
import com.example.model.MiniMapSource
import com.example.storage.GeotagOverlayRenderer
import com.example.storage.LiveOverlaySnapshot
import com.example.storage.SatelliteTileFetcher
import com.example.ui.GeoLensUiState
import com.example.ui.components.CameraModeSwitcher
import com.example.ui.components.CameraPermissionOverlayPrompt
import com.example.ui.components.CameraShutterBar
import com.example.ui.components.RecordingTimerPill
import com.example.ui.components.RotatedWatermarkOverlay
import com.example.ui.components.TopCameraControlsBar
import com.example.ui.components.WatermarkPreviewCard
import com.example.ui.components.computeRelativeUiRotation
import com.example.ui.components.rememberDeviceOrientationState
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrecisionAmber
import com.example.ui.theme.SignalCrimson
import com.example.ui.theme.SignalEmerald
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    uiState: GeoLensUiState,
    onRequestPermissions: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onCycleFlashMode: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleGridLines: () -> Unit,
    onToggleMiniMapSource: () -> Unit,
    onToggleCameraLens: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenInDefaultGallery: (Uri?) -> Unit,
    onPhotoCaptured: (File, Float?) -> Unit,
    onCaptureFailed: (String) -> Unit,
    onClearCaptureMessage: () -> Unit,
    modifier: Modifier = Modifier,
    onRequestAudioPermission: () -> Unit = {},
    onCameraModeChange: (CameraMode) -> Unit = {},
    onCreateVideoOutputOptions: ((Long) -> MediaStoreOutputOptions)? = null,
    onRecordingStarted: () -> Unit = {},
    onRecordingTick: (Long) -> Unit = {},
    onRecordingSaved: (Uri?, Boolean) -> Unit = { _, _ -> },
    onRecordingFailed: (String) -> Unit = {},
    onCameraReadyChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val perms = uiState.permissionStatus
    val aspectRatioMode = uiState.overlayConfig.aspectRatio
    val cameraMode = uiState.cameraMode

    val deviceOrientation = rememberDeviceOrientationState(context)

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isCameraStreaming by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var requestedAudioPromptOnce by remember { mutableStateOf(false) }
    var cachedVideoSatelliteTile by remember { mutableStateOf<Bitmap?>(null) }

    val overlaySnapshotRef = remember { AtomicReference(LiveOverlaySnapshot()) }
    val overlayRenderer = remember { GeotagOverlayRenderer() }
    val latestUiState by rememberUpdatedState(uiState)
    val latestOnRecordingSaved by rememberUpdatedState(onRecordingSaved)
    val latestOnRecordingFailed by rememberUpdatedState(onRecordingFailed)

    // Preload Google live satellite tile off the main/GL threads for video OverlayEffect
    LaunchedEffect(
        uiState.overlayConfig.miniMapSource,
        uiState.locationFix?.latitude,
        uiState.locationFix?.longitude,
    ) {
        val fix = uiState.locationFix
        cachedVideoSatelliteTile = if (
            uiState.overlayConfig.miniMapSource == MiniMapSource.GOOGLE_LIVE_SATELLITE &&
            fix != null
        ) {
            SatelliteTileFetcher.fetchCenteredSatelliteBitmap(
                latitude = fix.latitude,
                longitude = fix.longitude,
            )
        } else {
            null
        }
    }

    // Keep OverlayEffect snapshot continuously fresh
    LaunchedEffect(
        uiState.locationFix,
        uiState.compassState,
        uiState.addressState,
        uiState.overlayConfig,
        cachedVideoSatelliteTile,
    ) {
        overlaySnapshotRef.set(
            LiveOverlaySnapshot(
                locationFix = uiState.locationFix,
                compassState = uiState.compassState,
                addressState = uiState.addressState,
                overlayConfig = uiState.overlayConfig,
                liveSatelliteTile = cachedVideoSatelliteTile,
            ),
        )
    }

    LaunchedEffect(isCameraStreaming, perms.cameraGranted, cameraError) {
        onCameraReadyChanged(isCameraStreaming || !perms.cameraGranted || cameraError != null)
    }

    val shutterSound = remember {
        MediaActionSound().apply {
            runCatching { load(MediaActionSound.SHUTTER_CLICK) }
            runCatching { load(MediaActionSound.START_VIDEO_RECORDING) }
            runCatching { load(MediaActionSound.STOP_VIDEO_RECORDING) }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            runCatching { shutterSound.release() }
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    val displayRotation = previewView.display?.rotation ?: Surface.ROTATION_0
    val relativeUiRotation = computeRelativeUiRotation(
        targetSurfaceRotation = deviceOrientation.targetSurfaceRotation,
        displaySurfaceRotation = displayRotation,
    )

    // Dynamically update CameraX targetRotation whenever the user rotates the physical phone
    LaunchedEffect(deviceOrientation.targetSurfaceRotation, imageCapture, videoCapture, uiState.isRecording) {
        imageCapture?.targetRotation = deviceOrientation.targetSurfaceRotation
        if (!uiState.isRecording) {
            videoCapture?.targetRotation = deviceOrientation.targetSurfaceRotation
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val observer = Observer<PreviewView.StreamState> { state ->
            isCameraStreaming = (state == PreviewView.StreamState.STREAMING)
        }
        previewView.previewStreamState.observe(lifecycleOwner, observer)
        onDispose {
            previewView.previewStreamState.removeObserver(observer)
        }
    }

    LaunchedEffect(uiState.flashMode, imageCapture) {
        imageCapture?.flashMode = when (uiState.flashMode) {
            CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
            CameraFlashMode.ON -> ImageCapture.FLASH_MODE_ON
            CameraFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
        }
    }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(900L)
            focusTapOffset = null
        }
    }

    LaunchedEffect(showShutterFlash) {
        if (showShutterFlash) {
            delay(130L)
            showShutterFlash = false
        }
    }

    LaunchedEffect(uiState.captureStatusMessage) {
        if (uiState.captureStatusMessage != null) {
            delay(3600L)
            onClearCaptureMessage()
        }
    }

    if (perms.cameraGranted) {
        DisposableEffect(lifecycleOwner, uiState.useFrontCamera, aspectRatioMode, cameraMode) {
            isCameraStreaming = false
            val providerFuture = ProcessCameraProvider.getInstance(context)
            val executor = ContextCompat.getMainExecutor(context)
            var activeProvider: ProcessCameraProvider? = null
            var overlayEffect: OverlayEffect? = null
            var overlayThread: HandlerThread? = null

            providerFuture.addListener(
                {
                    runCatching {
                        val provider = providerFuture.get()
                        activeProvider = provider
                        val selector = if (uiState.useFrontCamera && provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }

                        val aspectStrategy = when (aspectRatioMode) {
                            CameraAspectRatio.FOUR_THREE -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                            CameraAspectRatio.SIXTEEN_NINE,
                            CameraAspectRatio.FULL -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                        }
                        val resolutionSelector = ResolutionSelector.Builder()
                            .setAspectRatioStrategy(aspectStrategy)
                            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                            .build()

                        val initialRotation = deviceOrientation.targetSurfaceRotation

                        val preview = Preview.Builder()
                            .setResolutionSelector(resolutionSelector)
                            .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                            .build()
                            .also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                        provider.unbindAll()

                        val camera = if (cameraMode == CameraMode.PHOTO) {
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                .setJpegQuality(98)
                                .setResolutionSelector(resolutionSelector)
                                .setTargetRotation(initialRotation)
                                .setFlashMode(
                                    when (uiState.flashMode) {
                                        CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
                                        CameraFlashMode.ON -> ImageCapture.FLASH_MODE_ON
                                        CameraFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
                                    },
                                )
                                .build()
                            imageCapture = capture
                            videoCapture = null
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                        } else {
                            imageCapture = null
                            val thread = HandlerThread("RoletCamVideoOverlay").apply { start() }
                            overlayThread = thread
                            val handler = Handler(thread.looper)

                            fun createVideoOverlayEffect(): OverlayEffect = OverlayEffect(
                                CameraEffect.VIDEO_CAPTURE,
                                3,
                                handler,
                            ) { err ->
                                Log.w("RoletCamOverlay", "OverlayEffect error", err)
                            }.apply {
                                setOnDrawListener { frame ->
                                    val canvas = frame.overlayCanvas
                                    canvas.drawColor(AndroidColor.TRANSPARENT, PorterDuff.Mode.CLEAR)
                                    val bufW = frame.size.width.toFloat().coerceAtLeast(1f)
                                    val bufH = frame.size.height.toFloat().coerceAtLeast(1f)
                                    val crop = frame.cropRect
                                    val hasValidCrop = crop.width() > 0 && crop.height() > 0
                                    val visibleW = if (hasValidCrop) crop.width().toFloat() else bufW
                                    val visibleH = if (hasValidCrop) crop.height().toFloat() else bufH
                                    val centerX = if (hasValidCrop) crop.exactCenterX() else bufW / 2f
                                    val centerY = if (hasValidCrop) crop.exactCenterY() else bufH / 2f

                                    val rot = ((frame.rotationDegrees % 360) + 360) % 360
                                    val swapDims = rot == 90 || rot == 270
                                    val dispW = if (swapDims) visibleH else visibleW
                                    val dispH = if (swapDims) visibleW else visibleH
                                    val snapshot = overlaySnapshotRef.get()

                                    // Fall back immediately to cached live satellite tile if ready
                                    val satelliteTile = snapshot.liveSatelliteTile ?: run {
                                        val fix = snapshot.locationFix
                                        if (fix != null &&
                                            snapshot.overlayConfig.miniMapSource == MiniMapSource.GOOGLE_LIVE_SATELLITE
                                        ) {
                                            SatelliteTileFetcher.getCachedCenteredBitmap(fix.latitude, fix.longitude)
                                        } else {
                                            null
                                        }
                                    }

                                    canvas.save()
                                    // Map viewer upright visible region into the encoded video buffer so the
                                    // permanent GPS geotag card sits upright at the bottom in portrait & landscape
                                    canvas.translate(centerX, centerY)
                                    canvas.rotate(-rot.toFloat())
                                    if (frame.isMirroring) {
                                        canvas.scale(-1f, 1f)
                                    }
                                    canvas.translate(-dispW / 2f, -dispH / 2f)

                                    overlayRenderer.drawOverlayCard(
                                        canvas = canvas,
                                        width = dispW,
                                        height = dispH,
                                        locationFix = snapshot.locationFix,
                                        compassState = snapshot.compassState,
                                        addressState = snapshot.addressState,
                                        overlayConfig = snapshot.overlayConfig,
                                        timestampMillis = System.currentTimeMillis(),
                                        liveSatelliteTile = satelliteTile,
                                        useLiveClockForVideo = true,
                                    )
                                    canvas.restore()
                                    true
                                }
                            }

                            // Prefer 4K UHD -> 1080p FHD -> 720p HD while keeping the permanent GPS OverlayEffect attached
                            val qualityCandidates = listOf(
                                QualitySelector.fromOrderedList(
                                    listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD),
                                    FallbackStrategy.higherQualityOrLowerThan(Quality.FHD),
                                ),
                                QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD)),
                                QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)),
                            )

                            var boundVideoCamera: Camera? = null
                            var chosenVidCapture: VideoCapture<Recorder>? = null
                            var lastEffectError: Throwable? = null

                            for (qualitySelector in qualityCandidates) {
                                val candidateRecorder = Recorder.Builder()
                                    .setQualitySelector(qualitySelector)
                                    .build()
                                val candidateVidCapture = VideoCapture.Builder(candidateRecorder)
                                    .setTargetRotation(initialRotation)
                                    .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
                                    .build()
                                val candidateEffect = createVideoOverlayEffect()
                                val useCaseGroup = UseCaseGroup.Builder()
                                    .addUseCase(preview)
                                    .addUseCase(candidateVidCapture)
                                    .addEffect(candidateEffect)
                                    .build()
                                try {
                                    provider.unbindAll()
                                    boundVideoCamera = provider.bindToLifecycle(lifecycleOwner, selector, useCaseGroup)
                                    chosenVidCapture = candidateVidCapture
                                    overlayEffect = candidateEffect
                                    break
                                } catch (effectErr: Throwable) {
                                    lastEffectError = effectErr
                                    Log.w("RoletCamOverlay", "Video OverlayEffect bind failed for quality tier, retrying lower", effectErr)
                                    candidateEffect.close()
                                }
                            }

                            if (boundVideoCamera != null && chosenVidCapture != null) {
                                videoCapture = chosenVidCapture
                                boundVideoCamera
                            } else {
                                Log.w("RoletCamOverlay", "All OverlayEffect tiers failed; binding plain VideoCapture", lastEffectError)
                                val fallbackRecorder = Recorder.Builder()
                                    .setQualitySelector(
                                        QualitySelector.fromOrderedList(
                                            listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD),
                                            FallbackStrategy.higherQualityOrLowerThan(Quality.FHD),
                                        ),
                                    )
                                    .build()
                                val fallbackVidCapture = VideoCapture.Builder(fallbackRecorder)
                                    .setTargetRotation(initialRotation)
                                    .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
                                    .build()
                                videoCapture = fallbackVidCapture
                                provider.unbindAll()
                                provider.bindToLifecycle(lifecycleOwner, selector, preview, fallbackVidCapture)
                            }
                        }

                        boundCamera = camera
                        zoomRatio = camera.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                        cameraError = null
                    }.onFailure { err ->
                        cameraError = err.localizedMessage ?: "Camera preview unavailable on this device"
                    }
                },
                executor,
            )

            onDispose {
                runCatching { activeRecording?.stop() }
                runCatching { overlayEffect?.close() }
                runCatching { overlayThread?.quitSafely() }
                activeProvider?.unbindAll()
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val density = LocalDensity.current
        var bottomControlsHeightDp by remember { mutableStateOf(168.dp) }
        val isLandscapeWindow = maxWidth > maxHeight
        val screenPortraitRatio = if (isLandscapeWindow) {
            (maxHeight / maxWidth).coerceIn(0.35f, 0.85f)
        } else {
            (maxWidth / maxHeight).coerceIn(0.35f, 0.85f)
        }

        val takePhotoAction = {
            val captureUseCase = imageCapture
            if (captureUseCase != null && !uiState.isCapturing) {
                captureUseCase.targetRotation = deviceOrientation.targetSurfaceRotation
                showShutterFlash = true
                runCatching { shutterSound.play(MediaActionSound.SHUTTER_CLICK) }
                val tempFile = File(context.cacheDir, "capture_${System.currentTimeMillis()}.jpg")
                val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                captureUseCase.takePicture(
                    outputOptions,
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                            onPhotoCaptured(tempFile, screenPortraitRatio)
                        }

                        override fun onError(exception: ImageCaptureException) {
                            tempFile.delete()
                            onCaptureFailed("Capture failed: ${exception.message ?: "Unknown error"}")
                        }
                    },
                )
            }
        }

        @SuppressLint("MissingPermission")
        val toggleVideoRecordingAction = {
            val currentRecording = activeRecording
            if (currentRecording != null) {
                runCatching { shutterSound.play(MediaActionSound.STOP_VIDEO_RECORDING) }
                currentRecording.stop()
                activeRecording = null
            } else {
                val vidCapture = videoCapture
                val optionsFactory = onCreateVideoOutputOptions
                if (vidCapture != null && optionsFactory != null) {
                    vidCapture.targetRotation = deviceOrientation.targetSurfaceRotation
                    val hadGps = latestUiState.locationFix != null
                    val outputOptions = optionsFactory(System.currentTimeMillis())
                    runCatching { shutterSound.play(MediaActionSound.START_VIDEO_RECORDING) }
                    var pending = vidCapture.output.prepareRecording(context, outputOptions)
                    if (perms.recordAudioGranted) {
                        pending = pending.withAudioEnabled()
                    }
                    activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                        when (event) {
                            is VideoRecordEvent.Start -> {
                                onRecordingStarted()
                            }
                            is VideoRecordEvent.Status -> {
                                val seconds = event.recordingStats.recordedDurationNanos / 1_000_000_000L
                                onRecordingTick(seconds)
                            }
                            is VideoRecordEvent.Finalize -> {
                                activeRecording = null
                                if (!event.hasError()) {
                                    latestOnRecordingSaved(event.outputResults.outputUri, hadGps)
                                } else {
                                    latestOnRecordingFailed(
                                        "Video error: ${event.cause?.localizedMessage ?: "Recording stopped"}",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val handleModeSwitch: (CameraMode) -> Unit = { newMode ->
            if (!uiState.isRecording && newMode != cameraMode) {
                onCameraModeChange(newMode)
                if (newMode == CameraMode.VIDEO && !perms.recordAudioGranted && !requestedAudioPromptOnce) {
                    requestedAudioPromptOnce = true
                    onRequestAudioPermission()
                }
            }
        }

        // Camera viewfinder content shared across aspect ratios
        val renderCameraFrameContent: @Composable (Modifier) -> Unit = { frameMod ->
            Box(modifier = frameMod.clipToBounds()) {
                if (perms.cameraGranted && cameraError == null) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(boundCamera) {
                                detectTapGestures { offset ->
                                    focusTapOffset = offset
                                    val camera = boundCamera ?: return@detectTapGestures
                                    val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                                    val action = FocusMeteringAction.Builder(point)
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    camera.cameraControl.startFocusAndMetering(action)
                                }
                            }
                            .pointerInput(boundCamera) {
                                detectTransformGestures { _, _, zoomChange, _ ->
                                    val camera = boundCamera ?: return@detectTransformGestures
                                    val zoomState = camera.cameraInfo.zoomState.value ?: return@detectTransformGestures
                                    val targetZoom = (zoomRatio * zoomChange).coerceIn(
                                        zoomState.minZoomRatio,
                                        zoomState.maxZoomRatio,
                                    )
                                    zoomRatio = targetZoom
                                    camera.cameraControl.setZoomRatio(targetZoom)
                                }
                            },
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ObsidianVoid),
                    )
                }

                if (uiState.overlayConfig.showGridLines) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val lineColor = Color.White.copy(alpha = 0.22f)
                        val thirdW = size.width / 3f
                        val thirdH = size.height / 3f
                        drawLine(lineColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1.2f)
                        drawLine(lineColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 1.2f)
                        drawLine(lineColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1.2f)
                        drawLine(lineColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 1.2f)
                    }
                }

                focusTapOffset?.let { tap ->
                    val reticleRadiusPx = with(LocalDensity.current) { 28.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (tap.x - reticleRadiusPx).roundToInt(),
                                    (tap.y - reticleRadiusPx).roundToInt(),
                                )
                            }
                            .size(56.dp)
                            .border(2.dp, PrecisionAmber, CircleShape),
                    )
                }

                AnimatedVisibility(
                    visible = perms.cameraGranted && cameraError == null && !isCameraStreaming,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Surface(
                        color = Color(0xCC141619),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier.testTag("camera_loading_indicator"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                color = PrecisionAmber,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = stringResource(R.string.camera_loading),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                }

                // Inside 4:3 or 16:9 frame: keep live Geotag card upright at bottom edge of viewfinder
                if (aspectRatioMode != CameraAspectRatio.FULL) {
                    RotatedWatermarkOverlay(
                        uiState = uiState,
                        relativeUiRotationDegrees = relativeUiRotation,
                    )
                }
            }
        }

        if (aspectRatioMode == CameraAspectRatio.FULL) {
            renderCameraFrameContent(Modifier.fillMaxSize())
        } else {
            // Keep 4:3 / 16:9 frame strictly between top bar and bottom black bar so nothing overlaps
            Column(modifier = Modifier.fillMaxSize()) {
                Spacer(
                    modifier = Modifier
                        .statusBarsPadding()
                        .height(64.dp),
                )
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val targetRatio = when (aspectRatioMode) {
                        CameraAspectRatio.FOUR_THREE -> if (isLandscapeWindow) 4f / 3f else 3f / 4f
                        CameraAspectRatio.SIXTEEN_NINE -> if (isLandscapeWindow) 16f / 9f else 9f / 16f
                        CameraAspectRatio.FULL -> 1f
                    }
                    val fitByWidth = maxHeight <= 0.dp || (maxWidth / maxHeight) <= targetRatio
                    val frameMod = if (fitByWidth) {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(targetRatio)
                            .align(Alignment.Center)
                    } else {
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(targetRatio)
                            .align(Alignment.Center)
                    }
                    renderCameraFrameContent(frameMod)
                }
                Spacer(modifier = Modifier.height(bottomControlsHeightDp))
            }
        }

        // Brief shutter flash effect (photo mode)
        AnimatedVisibility(
            visible = showShutterFlash,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.55f)),
            )
        }

        // Floating single-row top camera controls bar (with Online/Offline Map toggle)
        TopCameraControlsBar(
            uiState = uiState,
            zoomRatio = zoomRatio,
            uiRotationDegrees = relativeUiRotation,
            onCycleFlashMode = onCycleFlashMode,
            onCycleAspectRatio = onCycleAspectRatio,
            onToggleGridLines = onToggleGridLines,
            onToggleMiniMapSource = onToggleMiniMapSource,
            onOpenSettings = onOpenSettings,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )

        // Active video recording timer pill right below the single-row top bar
        AnimatedVisibility(
            visible = uiState.isRecording,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp),
        ) {
            RecordingTimerPill(
                durationSeconds = uiState.recordingDurationSeconds,
                isAudioMuted = !perms.recordAudioGranted,
                uiRotationDegrees = relativeUiRotation,
            )
        }

        // Centered permission / camera error prompt (single Enable Camera & GPS button)
        if (!perms.cameraGranted || !perms.legacyStorageGranted || cameraError != null) {
            CameraPermissionOverlayPrompt(
                cameraGranted = perms.cameraGranted,
                hasLocationPermission = perms.hasAnyLocationPermission,
                legacyStorageGranted = perms.legacyStorageGranted,
                cameraError = cameraError,
                onRequestPermissions = onRequestPermissions,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
            )
        }

        // Capture feedback pill with one-tap "Open" in Default Gallery
        AnimatedVisibility(
            visible = uiState.captureStatusMessage != null && !uiState.isRecording,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp),
        ) {
            Surface(
                color = Color(0xE0141619),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.75f)),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = uiState.captureStatusMessage.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                    if (uiState.lastCapturedUri != null) {
                        Surface(
                            color = PrecisionAmber,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .clickable { onOpenInDefaultGallery(uiState.lastCapturedUri) }
                                .testTag("open_saved_photo_pill"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = stringResource(R.string.open_in_gallery),
                                    tint = ObsidianVoid,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Open",
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                    color = ObsidianVoid,
                                )
                            }
                        }
                    }
                }
            }
        }

        // For Full-screen mode when rotated sideways/upside-down, draw RotatedWatermarkOverlay above the bottom black bar
        val isFullAndRotated = aspectRatioMode == CameraAspectRatio.FULL && kotlin.math.abs(relativeUiRotation) > 45f
        if (isFullAndRotated) {
            RotatedWatermarkOverlay(
                uiState = uiState,
                relativeUiRotationDegrees = relativeUiRotation,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 64.dp, bottom = bottomControlsHeightDp + 6.dp),
            )
        }

        // Bottom stack: GPS watermark (Full mode portrait) sits strictly ABOVE the black bar containing Mode Switch + Shutter Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (perms.hasAnyLocationPermission && !perms.locationServiceEnabled) {
                Surface(
                    color = Color(0xCC7F1D1D),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, SignalCrimson),
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .clickable(onClick = onOpenLocationSettings)
                        .testTag("location_disabled_pill"),
                ) {
                    Text(
                        text = "Device GPS is off • Tap to enable",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            if (aspectRatioMode == CameraAspectRatio.FULL && !isFullAndRotated) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp),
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
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Dedicated solid black bottom bar so Photo/Video switch & shutter never overlap the GPS tag
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .onSizeChanged { size ->
                        val measuredDp = with(density) { size.height.toDp() }
                        if (measuredDp > 0.dp) {
                            bottomControlsHeightDp = measuredDp
                        }
                    }
                    .navigationBarsPadding()
                    .padding(top = 10.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CameraModeSwitcher(
                    currentMode = cameraMode,
                    enabled = !uiState.isRecording && !uiState.isCapturing,
                    onModeSelected = handleModeSwitch,
                )

                CameraShutterBar(
                    cameraMode = cameraMode,
                    canCapture = perms.cameraGranted && perms.legacyStorageGranted && cameraError == null &&
                        (if (cameraMode == CameraMode.PHOTO) imageCapture != null else videoCapture != null),
                    isCapturing = uiState.isCapturing,
                    isRecording = uiState.isRecording,
                    lastCapturedUri = uiState.lastCapturedUri?.toString(),
                    lastCapturedIsVideo = uiState.lastCapturedIsVideo,
                    uiRotationDegrees = relativeUiRotation,
                    onOpenGallery = onOpenGallery,
                    onShutterClick = {
                        if (cameraMode == CameraMode.PHOTO) {
                            takePhotoAction()
                        } else {
                            toggleVideoRecordingAction()
                        }
                    },
                    onFlipCamera = onToggleCameraLens,
                )
            }
        }
    }
}
