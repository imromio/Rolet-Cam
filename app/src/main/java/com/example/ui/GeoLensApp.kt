package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.RoletCamSplashOverlay
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.OverlaySettingsScreen
import kotlinx.coroutines.delay

const val ROUTE_CAMERA = "camera"
const val ROUTE_GALLERY = "gallery"
const val ROUTE_OVERLAY_SETTINGS = "overlay_settings"
const val GOOGLE_PHOTOS_PACKAGE = "com.google.android.apps.photos"

internal fun buildExternalMediaViewIntent(
    uri: Uri?,
    isVideo: Boolean,
    mimeTypeOverride: String? = null,
    targetPackage: String? = null,
): Intent {
    return if (uri != null) {
        val mimeType = mimeTypeOverride?.takeIf { it.isNotBlank() }
            ?: if (isVideo) "video/mp4" else "image/jpeg"
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (targetPackage != null) {
                setPackage(targetPackage)
            }
        }
    } else {
        val fallbackUri = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val fallbackMime = if (isVideo) "video/*" else "image/*"
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(fallbackUri, fallbackMime)
            if (targetPackage != null) {
                setPackage(targetPackage)
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

internal fun openInGooglePhotosOrDefault(
    context: Context,
    uri: Uri?,
    isVideo: Boolean,
    mimeTypeOverride: String? = null,
): Boolean {
    val isNonActivityContext = context.findActivity() == null
    fun launch(intent: Intent): Boolean {
        if (isNonActivityContext) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
        }.isSuccess
    }

    if (uri != null) {
        val resolvedMime = mimeTypeOverride?.takeIf { it.isNotBlank() }
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: if (isVideo) "video/mp4" else "image/jpeg"

        if (launch(buildExternalMediaViewIntent(uri, isVideo, resolvedMime, GOOGLE_PHOTOS_PACKAGE))) {
            return true
        }
        return launch(buildExternalMediaViewIntent(uri, isVideo, resolvedMime, null))
    }

    val photosLaunchIntent = runCatching {
        context.packageManager.getLaunchIntentForPackage(GOOGLE_PHOTOS_PACKAGE)
    }.getOrNull()
    if (photosLaunchIntent != null && launch(photosLaunchIntent)) {
        return true
    }
    if (launch(buildExternalMediaViewIntent(null, isVideo, null, GOOGLE_PHOTOS_PACKAGE))) {
        return true
    }
    if (launch(buildExternalMediaViewIntent(null, isVideo, null, null))) {
        return true
    }
    val fallbackUri = if (isVideo) {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
    return launch(Intent(Intent.ACTION_VIEW, fallbackUri))
}

@Composable
fun GeoLensApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.markPermissionsRequested()
        viewModel.refreshPermissionStatus(context)
    }

    var audioPermissionDeniedEvent by remember { mutableIntStateOf(0) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshPermissionStatus(context)
        if (!granted) {
            audioPermissionDeniedEvent++
        }
    }

    val requestAudioPermission = {
        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val requestCorePermissions = {
        val perms = buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onAppForegrounded(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissionStatus(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppBackgrounded()
    }

    val openLocationSettings = {
        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }

    val openInDefaultGallery: (Uri?, Boolean, String?) -> Unit = { uri, isVideo, mimeType ->
        openInGooglePhotosOrDefault(
            context = context,
            uri = uri,
            isVideo = isVideo,
            mimeTypeOverride = mimeType,
        )
    }

    var showStartupSplash by remember { mutableStateOf(true) }
    var isCameraReady by remember { mutableStateOf(false) }
    var minSplashElapsed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(950L)
        minSplashElapsed = true
    }

    LaunchedEffect(Unit) {
        delay(3200L)
        showStartupSplash = false
    }

    LaunchedEffect(minSplashElapsed, isCameraReady) {
        if (minSplashElapsed && isCameraReady) {
            showStartupSplash = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = ROUTE_CAMERA,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(ROUTE_CAMERA) {
                CameraScreen(
                    uiState = uiState,
                    onRequestPermissions = requestCorePermissions,
                    onRequestAudioPermission = requestAudioPermission,
                    audioPermissionDeniedEvent = audioPermissionDeniedEvent,
                    onOpenLocationSettings = openLocationSettings,
                    onCycleFlashMode = viewModel::cycleFlashMode,
                    onCycleAspectRatio = viewModel::cycleAspectRatio,
                    onToggleGridLines = viewModel::toggleGridLines,
                    onToggleMiniMapSource = viewModel::toggleMiniMapSource,
                    onCameraModeChange = viewModel::setCameraMode,
                    onToggleCameraLens = viewModel::toggleFrontBackCamera,
                    onOpenSettings = { navController.navigate(ROUTE_OVERLAY_SETTINGS) },
                    onOpenGallery = {
                        val targetUri = uiState.lastCapturedUri
                        val targetMime = uiState.capturedPhotos.firstOrNull { it.uri == targetUri }?.mimeType
                        openInDefaultGallery(targetUri, uiState.lastCapturedIsVideo, targetMime)
                    },
                    onOpenInDefaultGallery = { uri ->
                        val targetItem = uiState.capturedPhotos.firstOrNull { it.uri == uri }
                        openInDefaultGallery(
                            uri,
                            targetItem?.isVideo ?: uiState.lastCapturedIsVideo,
                            targetItem?.mimeType,
                        )
                    },
                    onPhotoCaptured = { file, fullAspect ->
                        viewModel.onRawPhotoCaptured(file, fullAspect)
                    },
                    onCreateVideoOutputOptions = viewModel::createVideoOutputOptions,
                    onRecordingStarted = viewModel::onRecordingStarted,
                    onRecordingTick = viewModel::onRecordingTick,
                    onRecordingSaved = viewModel::onRecordingSaved,
                    onRecordingFailed = viewModel::onRecordingFailed,
                    onCaptureFailed = viewModel::onCaptureFailed,
                    onClearCaptureMessage = viewModel::clearCaptureMessage,
                    onCameraReadyChanged = { ready -> isCameraReady = ready },
                )
            }

            composable(ROUTE_GALLERY) {
                GalleryScreen(
                    photos = uiState.capturedPhotos,
                    onBack = { navController.popBackStack() },
                    onOpenInDefaultGallery = { uri, isVideo ->
                        val targetMime = uiState.capturedPhotos.firstOrNull { it.uri == uri }?.mimeType
                        openInDefaultGallery(uri, isVideo, targetMime)
                    },
                    onLoadExif = { uri -> viewModel.loadExifSummary(uri) },
                    onDeletePhoto = viewModel::deletePhoto,
                )
            }

            composable(ROUTE_OVERLAY_SETTINGS) {
                OverlaySettingsScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onCoordinateFormatChange = viewModel::setCoordinateFormat,
                    onUnitSystemChange = viewModel::setUnitSystem,
                    onWatermarkStyleChange = viewModel::setWatermarkStyle,
                    onAspectRatioChange = viewModel::setAspectRatio,
                    onMiniMapSourceChange = viewModel::setMiniMapSource,
                    onToggleChange = { addr, coord, elev, comp, time, acc, map, grid, raw ->
                        viewModel.updateOverlayToggle(
                            showAddress = addr,
                            showCoordinates = coord,
                            showElevation = elev,
                            showCompass = comp,
                            showTimestamp = time,
                            showAccuracy = acc,
                            showMiniMap = map,
                            showGridLines = grid,
                            saveOriginalCopy = raw,
                        )
                    },
                    onCustomNoteChange = viewModel::setCustomNote,
                )
            }
        }

        AnimatedVisibility(
            visible = showStartupSplash,
            enter = fadeIn(),
            exit = fadeOut(animationSpec = tween(durationMillis = 420)),
        ) {
            RoletCamSplashOverlay()
        }
    }
}
