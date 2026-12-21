package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.camera.core.DynamicRange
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
import androidx.camera.video.AudioStats
import androidx.camera.video.ExperimentalPersistentRecording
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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

internal fun hasRecordAudioPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
}

internal fun canStartVideoRecordingWithAudio(
    hasRecordAudioPermission: Boolean,
    hasVideoCapture: Boolean,
    hasOutputFactory: Boolean,
): Boolean = hasRecordAudioPermission && hasVideoCapture && hasOutputFactory

private class ActiveCameraSession(
    val provider: ProcessCameraProvider,
    val preview: Preview,
    val cameraMode: CameraMode,
    val imageCapture: ImageCapture? = null,
    val videoCapture: VideoCapture<Recorder>? = null,
    val overlayEffect: OverlayEffect? = null,
    val overlayThread: HandlerThread? = null,
    var boundSelector: CameraSelector? = null,
    var boundUseFront: Boolean = false,
)

private fun buildVideoQualityCandidates(
    provider: ProcessCameraProvider,
    hasBack: Boolean,
    hasFront: Boolean,
): List<QualitySelector> {
    val preferredOrder = listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD)
    val backQualities = if (hasBack) {
        runCatching {
            Recorder.getVideoCapabilities(provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA))
                .getSupportedQualities(DynamicRange.SDR)
        }.getOrDefault(emptyList())
    } else {
        emptyList()
    }
    val frontQualities = if (hasFront) {
        runCatching {
            Recorder.getVideoCapabilities(provider.getCameraInfo(CameraSelector.DEFAULT_FRONT_CAMERA))
                .getSupportedQualities(DynamicRange.SDR)
        }.getOrDefault(emptyList())
    } else {
        emptyList()
    }

    // Prefer the highest quality supported by BOTH back and front cameras so mid-recording
    // lens switches keep the exact same encoder resolution with zero mismatch or dropped frames.
    val commonQualities = if (hasBack && hasFront && backQualities.isNotEmpty() && frontQualities.isNotEmpty()) {
        preferredOrder.filter { it in backQualities && it in frontQualities }
    } else {
        emptyList()
    }

    return buildList {
        if (commonQualities.isNotEmpty()) {
            val highestCommon = commonQualities.first()
            add(
                QualitySelector.fromOrderedList(
                    commonQualities,
                    FallbackStrategy.lowerQualityOrHigherThan(highestCommon),
                ),
            )
        }
        add(
            QualitySelector.fromOrderedList(
                preferredOrder,
                FallbackStrategy.higherQualityOrLowerThan(Quality.FHD),
            ),
        )
        add(QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD)))
        add(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)))
    }
}

private fun bindSessionToSelector(
    session: ActiveCameraSession,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    selector: CameraSelector,
): Camera {
    session.provider.unbindAll()
    return if (session.cameraMode == CameraMode.PHOTO) {
        session.provider.bindToLifecycle(
            lifecycleOwner,
            selector,
            session.preview,
            requireNotNull(session.imageCapture),
        )
    } else {
        val vidCapture = requireNotNull(session.videoCapture)
        val effect = session.overlayEffect
        if (effect != null) {
            val useCaseGroup = UseCaseGroup.Builder()
                .addUseCase(session.preview)
                .addUseCase(vidCapture)
                .addEffect(effect)
                .build()
            session.provider.bindToLifecycle(lifecycleOwner, selector, useCaseGroup)
        } else {
            session.provider.bindToLifecycle(lifecycleOwner, selector, session.preview, vidCapture)
        }
    }
}

@OptIn(ExperimentalPersistentRecording::class)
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
    audioPermissionDeniedEvent: Int = 0,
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
    var activeSession by remember { mutableStateOf<ActiveCameraSession?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isCameraStreaming by remember { mutableStateOf(false) }
    var isSwitchingCamera by remember { mutableStateOf(false) }
    var canSwitchCamera by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var requestedAudioPromptOnce by remember { mutableStateOf(false) }
    var pendingStartVideoAfterAudioGrant by remember { mutableStateOf(false) }
    var audioPermissionMessage by remember { mutableStateOf<String?>(null) }
    var activeAudioState by remember { mutableIntStateOf(AudioStats.AUDIO_STATE_ACTIVE) }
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
    DisposableEffect(lifecycleOwner) {
        val stopOnBackgroundObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && activeRecording != null) {
                runCatching { activeRecording?.stop() }
                activeRecording = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(stopOnBackgroundObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(stopOnBackgroundObserver)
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

    // Create and keep CameraX use cases (including VideoCapture + OverlayEffect) alive across
    // front/back camera toggles so persistent video recording continues uninterrupted.
    if (perms.cameraGranted) {
        DisposableEffect(lifecycleOwner, aspectRatioMode, cameraMode) {
            isCameraStreaming = false
            var disposed = false
            val providerFuture = ProcessCameraProvider.getInstance(context)
            val executor = ContextCompat.getMainExecutor(context)
            var createdSession: ActiveCameraSession? = null

            providerFuture.addListener(
                {
                    if (disposed) return@addListener
                    runCatching {
                        val provider = providerFuture.get()
                        val hasBack = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                        val hasFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                        canSwitchCamera = hasBack && hasFront

                        val targetUseFront = latestUiState.useFrontCamera && hasFront
                        val selector = if (targetUseFront) {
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

                        val camera: Camera
                        val session: ActiveCameraSession
                        if (cameraMode == CameraMode.PHOTO) {
                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                .setJpegQuality(98)
                                .setResolutionSelector(resolutionSelector)
                                .setTargetRotation(initialRotation)
                                .setFlashMode(
                                    when (latestUiState.flashMode) {
                                        CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
                                        CameraFlashMode.ON -> ImageCapture.FLASH_MODE_ON
                                        CameraFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
                                    },
                                )
                                .build()
                            imageCapture = capture
                            videoCapture = null
                            camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                            session = ActiveCameraSession(
                                provider = provider,
                                preview = preview,
                                cameraMode = CameraMode.PHOTO,
                                imageCapture = capture,
                                boundSelector = selector,
                                boundUseFront = targetUseFront,
                            )
                        } else {
                            imageCapture = null
                            val thread = HandlerThread("RoletCamVideoOverlay").apply { start() }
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

                            val qualityCandidates = buildVideoQualityCandidates(
                                provider = provider,
                                hasBack = hasBack,
                                hasFront = hasFront,
                            )

                            var boundVideoCamera: Camera? = null
                            var chosenVidCapture: VideoCapture<Recorder>? = null
                            var chosenEffect: OverlayEffect? = null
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
                                    chosenEffect = candidateEffect
                                    break
                                } catch (effectErr: Throwable) {
                                    lastEffectError = effectErr
                                    Log.w("RoletCamOverlay", "Video OverlayEffect bind failed for quality tier, retrying lower", effectErr)
                                    candidateEffect.close()
                                }
                            }

                            if (boundVideoCamera != null && chosenVidCapture != null) {
                                videoCapture = chosenVidCapture
                                camera = boundVideoCamera
                                session = ActiveCameraSession(
                                    provider = provider,
                                    preview = preview,
                                    cameraMode = CameraMode.VIDEO,
                                    videoCapture = chosenVidCapture,
                                    overlayEffect = chosenEffect,
                                    overlayThread = thread,
                                    boundSelector = selector,
                                    boundUseFront = targetUseFront,
                                )
                            } else {
                                Log.w("RoletCamOverlay", "All OverlayEffect tiers failed; binding plain VideoCapture", lastEffectError)
                                val fallbackRecorder = Recorder.Builder()
                                    .setQualitySelector(qualityCandidates.first())
                                    .build()
                                val fallbackVidCapture = VideoCapture.Builder(fallbackRecorder)
                                    .setTargetRotation(initialRotation)
                                    .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
                                    .build()
                                videoCapture = fallbackVidCapture
                                provider.unbindAll()
                                camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, fallbackVidCapture)
                                session = ActiveCameraSession(
                                    provider = provider,
                                    preview = preview,
                                    cameraMode = CameraMode.VIDEO,
                                    videoCapture = fallbackVidCapture,
                                    overlayEffect = null,
                                    overlayThread = thread,
                                    boundSelector = selector,
                                    boundUseFront = targetUseFront,
                                )
                            }
                        }

                        if (disposed) {
                            runCatching { session.overlayEffect?.close() }
                            runCatching { session.overlayThread?.quitSafely() }
                            runCatching { session.provider.unbindAll() }
                            return@addListener
                        }

                        createdSession = session
                        activeSession = session
                        boundCamera = camera
                        zoomRatio = camera.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                        cameraError = null
                    }.onFailure { err ->
                        if (!disposed) {
                            cameraError = err.localizedMessage ?: "Camera preview unavailable on this device"
                        }
                    }
                },
                executor,
            )

            onDispose {
                disposed = true
                activeSession = null
                canSwitchCamera = false
                runCatching { activeRecording?.stop() }
                activeRecording = null
                runCatching { createdSession?.overlayEffect?.close() }
                runCatching { createdSession?.overlayThread?.quitSafely() }
                runCatching { createdSession?.provider?.unbindAll() }
            }
        }

        // Rebind the active camera selector cleanly without tearing down VideoCapture, Recorder,
        // OverlayEffect, or any active persistent video recording.
        LaunchedEffect(uiState.useFrontCamera, activeSession) {
            val session = activeSession ?: return@LaunchedEffect
            val hasBack = session.provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            val hasFront = session.provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            val targetUseFront = uiState.useFrontCamera && hasFront
            val targetSelector = if (targetUseFront) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else if (hasBack) {
                CameraSelector.DEFAULT_BACK_CAMERA
            } else {
                return@LaunchedEffect
            }

            if (session.boundSelector == targetSelector) return@LaunchedEffect

            val previousSelector = session.boundSelector
            val previousUseFront = session.boundUseFront
            isSwitchingCamera = true
            focusTapOffset = null
            try {
                val camera = bindSessionToSelector(session, lifecycleOwner, targetSelector)
                session.boundSelector = targetSelector
                session.boundUseFront = targetUseFront
                boundCamera = camera
                zoomRatio = camera.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                cameraError = null
                if (activeRecording != null) {
                    if (hasRecordAudioPermission(context) && activeAudioState == AudioStats.AUDIO_STATE_MUTED) {
                        runCatching { activeRecording?.mute(false) }
                    }
                    Log.i(
                        "RoletCamAudio",
                        "Camera switched seamlessly during active recording (useFront=$targetUseFront, audioState=$activeAudioState)",
                    )
                }
            } catch (err: Throwable) {
                Log.w("RoletCamSwitch", "Failed to switch camera lens; restoring previous camera", err)
                if (previousSelector != null) {
                    runCatching {
                        val restored = bindSessionToSelector(session, lifecycleOwner, previousSelector)
                        session.boundSelector = previousSelector
                        session.boundUseFront = previousUseFront
                        boundCamera = restored
                        zoomRatio = restored.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                    }.onFailure { restoreErr ->
                        cameraError = restoreErr.localizedMessage ?: "Camera preview unavailable after switch"
                    }
                } else {
                    cameraError = err.localizedMessage ?: "Unable to switch camera"
                }
            } finally {
                isSwitchingCamera = false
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
        val startVideoRecordingWithAudio: () -> Unit = start@{
            val vidCapture = videoCapture
            val optionsFactory = onCreateVideoOutputOptions
            val audioGranted = hasRecordAudioPermission(context)
            if (!audioGranted) {
                pendingStartVideoAfterAudioGrant = true
                audioPermissionMessage = null
                onRequestAudioPermission()
                return@start
            }
            if (!canStartVideoRecordingWithAudio(audioGranted, vidCapture != null, optionsFactory != null)) {
                return@start
            }
            val safeVidCapture = vidCapture ?: return@start
            val safeOptionsFactory = optionsFactory ?: return@start
            safeVidCapture.targetRotation = deviceOrientation.targetSurfaceRotation
            val hadGps = latestUiState.locationFix != null
            val outputOptions = safeOptionsFactory(System.currentTimeMillis())
            activeAudioState = AudioStats.AUDIO_STATE_ACTIVE
            audioPermissionMessage = null
            // Prepare with audio explicitly unmuted AND persistent so switching lenses
            // never tears down or silences the Recorder's active microphone feed.
            val pending = safeVidCapture.output
                .prepareRecording(context, outputOptions)
                .withAudioEnabled(false)
                .asPersistentRecording()
            runCatching { shutterSound.play(MediaActionSound.START_VIDEO_RECORDING) }
            activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        activeAudioState = event.recordingStats.audioStats.audioState
                        if (activeAudioState == AudioStats.AUDIO_STATE_MUTED) {
                            runCatching { activeRecording?.mute(false) }
                        }
                        onRecordingStarted()
                    }
                    is VideoRecordEvent.Status -> {
                        val nextAudioState = event.recordingStats.audioStats.audioState
                        if (nextAudioState != activeAudioState) {
                            Log.i("RoletCamAudio", "Recording audioState changed: $activeAudioState -> $nextAudioState")
                            activeAudioState = nextAudioState
                        }
                        if (nextAudioState == AudioStats.AUDIO_STATE_MUTED && hasRecordAudioPermission(context)) {
                            runCatching { activeRecording?.mute(false) }
                        }
                        val seconds = event.recordingStats.recordedDurationNanos / 1_000_000_000L
                        onRecordingTick(seconds)
                    }
                    is VideoRecordEvent.Finalize -> {
                        activeRecording = null
                        activeAudioState = AudioStats.AUDIO_STATE_ACTIVE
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

        // Automatically resume the pending recording start the moment RECORD_AUDIO is granted
        LaunchedEffect(perms.recordAudioGranted, pendingStartVideoAfterAudioGrant) {
            if (pendingStartVideoAfterAudioGrant &&
                perms.recordAudioGranted &&
                hasRecordAudioPermission(context) &&
                activeRecording == null &&
                cameraMode == CameraMode.VIDEO
            ) {
                pendingStartVideoAfterAudioGrant = false
                startVideoRecordingWithAudio()
            }
        }

        // Show clear feedback if the user denies RECORD_AUDIO when trying to start video recording
        LaunchedEffect(audioPermissionDeniedEvent) {
            if (audioPermissionDeniedEvent > 0 && pendingStartVideoAfterAudioGrant) {
                pendingStartVideoAfterAudioGrant = false
                audioPermissionMessage = context.getString(R.string.video_audio_permission_required)
            }
        }

        LaunchedEffect(audioPermissionMessage) {
            if (audioPermissionMessage != null) {
                delay(4200L)
                audioPermissionMessage = null
            }
        }

        val toggleVideoRecordingAction = {
            val currentRecording = activeRecording
            if (currentRecording != null) {
                runCatching { shutterSound.play(MediaActionSound.STOP_VIDEO_RECORDING) }
                currentRecording.stop()
                activeRecording = null
                activeAudioState = AudioStats.AUDIO_STATE_ACTIVE
            } else {
                startVideoRecordingWithAudio()
            }
        }

        val handleModeSwitch: (CameraMode) -> Unit = { newMode ->
            if (!uiState.isRecording && newMode != cameraMode) {
                onCameraModeChange(newMode)
                if (newMode == CameraMode.VIDEO && !hasRecordAudioPermission(context) && !requestedAudioPromptOnce) {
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
                isAudioMuted = !perms.recordAudioGranted ||
                    activeAudioState == AudioStats.AUDIO_STATE_DISABLED ||
                    activeAudioState == AudioStats.AUDIO_STATE_MUTED ||
                    activeAudioState == AudioStats.AUDIO_STATE_SOURCE_SILENCED ||
                    activeAudioState == AudioStats.AUDIO_STATE_SOURCE_ERROR ||
                    activeAudioState == AudioStats.AUDIO_STATE_ENCODER_ERROR,
                uiRotationDegrees = relativeUiRotation,
            )
        }

        // Microphone permission required pill when video recording was blocked awaiting RECORD_AUDIO
        AnimatedVisibility(
            visible = audioPermissionMessage != null && !uiState.isRecording,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp),
        ) {
            Surface(
                color = Color(0xE6141619),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, PrecisionAmber.copy(alpha = 0.85f)),
                modifier = Modifier.testTag("audio_permission_required_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = audioPermissionMessage.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                    Surface(
                        color = PrecisionAmber,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clickable {
                                audioPermissionMessage = null
                                pendingStartVideoAfterAudioGrant = true
                                onRequestAudioPermission()
                            }
                            .testTag("allow_mic_pill_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.action_allow_mic),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            color = ObsidianVoid,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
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
                    canSwitchCamera = perms.cameraGranted && cameraError == null && canSwitchCamera && !isSwitchingCamera,
                    onFlipCamera = {
                        if (!isSwitchingCamera && canSwitchCamera) {
                            onToggleCameraLens()
                        }
                    },
                )
            }
        }
    }
}
