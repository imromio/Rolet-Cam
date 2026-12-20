package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.location.CoordinateFormatter
import com.example.location.PlusCodeEncoder
import com.example.model.AddressState
import com.example.model.CoordinateFormat
import com.example.model.FixQuality
import com.example.model.LocationFix
import com.example.model.MiniMapSource
import com.example.model.OverlayConfig
import com.example.model.PermissionStatus
import com.example.ui.GeoLensUiState
import com.example.ui.components.RoletCamSplashOverlay
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.OverlaySettingsScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Rolet Cam", appName)
    }

    @Test
    fun `camera screen shows online offline map toggle, shutter controls, Captured by Rolet Cam badge, and single permission button`() {
        val sampleFix = LocationFix(
            latitude = 22.572600,
            longitude = 88.363900,
            altitudeMeters = 11.0,
            accuracyMeters = 5.0f,
            speedMetersPerSecond = 0f,
            bearingDegrees = 45f,
            timestampMillis = 1700000000000L,
            provider = "gps",
            fixQuality = FixQuality.HIGH_PRECISION,
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                CameraScreen(
                    uiState = GeoLensUiState(
                        permissionStatus = PermissionStatus(
                            cameraGranted = false,
                            fineLocationGranted = true,
                            coarseLocationGranted = true,
                            hasRequestedPermissions = true,
                        ),
                        locationFix = sampleFix,
                        addressState = AddressState.Resolved(
                            shortLine = "College Square, Kolkata, West Bengal",
                            fullAddress = "College Square, Kolkata, West Bengal, 700073",
                            locality = "Kolkata",
                            country = "India",
                        ),
                    ),
                    onRequestPermissions = {},
                    onOpenLocationSettings = {},
                    onCycleFlashMode = {},
                    onCycleAspectRatio = {},
                    onToggleGridLines = {},
                    onToggleMiniMapSource = {},
                    onToggleCameraLens = {},
                    onOpenSettings = {},
                    onOpenGallery = {},
                    onOpenInDefaultGallery = {},
                    onPhotoCaptured = { _, _ -> },
                    onCaptureFailed = {},
                    onClearCaptureMessage = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("aspect_ratio_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("map_mode_toggle_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gps_status_chip").assertDoesNotExist()
        composeTestRule.onNodeWithText("Offline Map").assertIsDisplayed()
        composeTestRule.onNodeWithTag("permission_rationale_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("grant_permissions_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_app_settings_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("watermark_preview_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Captured by Rolet Cam").assertIsDisplayed()
        composeTestRule.onNodeWithTag("shutter_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gallery_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("flip_camera_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Lat 22.572600°   Long 88.363900°").assertIsDisplayed()

        assertEquals("7MJCH9F7+2H", PlusCodeEncoder.encode(22.572600, 88.363900))
        assertEquals(
            "22.572600° N",
            CoordinateFormatter.formatLatitude(sampleFix.latitude, CoordinateFormat.DECIMAL_DEGREES),
        )
    }

    @Test
    fun `startup splash overlay renders Rolet Cam brand logo and loading state`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                RoletCamSplashOverlay()
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("startup_splash_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithText("Rolet Cam").assertIsDisplayed()
        composeTestRule.onNodeWithText("Loading camera & GPS…").assertIsDisplayed()
    }

    @Test
    fun `settings screen allows switching between offline and google live satellite mini-map via radio buttons`() {
        var selectedSource = MiniMapSource.OFFLINE_SATELLITE
        composeTestRule.setContent {
            MyApplicationTheme {
                OverlaySettingsScreen(
                    uiState = GeoLensUiState(
                        overlayConfig = OverlayConfig(miniMapSource = selectedSource),
                    ),
                    onBack = {},
                    onCoordinateFormatChange = {},
                    onUnitSystemChange = {},
                    onWatermarkStyleChange = {},
                    onAspectRatioChange = {},
                    onMiniMapSourceChange = { selectedSource = it },
                    onToggleChange = { _, _, _, _, _, _, _, _, _ -> },
                    onCustomNoteChange = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("minimap_radio_OFFLINE_SATELLITE").performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithTag("minimap_radio_GOOGLE_LIVE_SATELLITE").performScrollTo().performClick()
        assertEquals(MiniMapSource.GOOGLE_LIVE_SATELLITE, selectedSource)
    }

    @Test
    fun `camera mode switcher toggles between photo and video and shows recording timer`() {
        var selectedMode = com.example.model.CameraMode.PHOTO
        composeTestRule.setContent {
            MyApplicationTheme {
                CameraScreen(
                    uiState = GeoLensUiState(
                        cameraMode = selectedMode,
                        isRecording = false,
                        permissionStatus = PermissionStatus(cameraGranted = false, fineLocationGranted = true),
                    ),
                    onRequestPermissions = {},
                    onOpenLocationSettings = {},
                    onCycleFlashMode = {},
                    onCycleAspectRatio = {},
                    onToggleGridLines = {},
                    onToggleMiniMapSource = {},
                    onCameraModeChange = { selectedMode = it },
                    onToggleCameraLens = {},
                    onOpenSettings = {},
                    onOpenGallery = {},
                    onOpenInDefaultGallery = {},
                    onPhotoCaptured = { _, _ -> },
                    onCaptureFailed = {},
                    onClearCaptureMessage = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("camera_mode_switcher").assertIsDisplayed()
        val aspectBounds = composeTestRule.onNodeWithTag("aspect_ratio_button").fetchSemanticsNode().boundsInRoot
        val mapChipBounds = composeTestRule.onNodeWithTag("map_mode_toggle_chip").fetchSemanticsNode().boundsInRoot
        val watermarkBounds = composeTestRule.onNodeWithTag("watermark_preview_card").fetchSemanticsNode().boundsInRoot
        val modeBounds = composeTestRule.onNodeWithTag("camera_mode_switcher").fetchSemanticsNode().boundsInRoot
        val shutterBounds = composeTestRule.onNodeWithTag("shutter_button").fetchSemanticsNode().boundsInRoot
        // Online/Offline map toggle sits in the top bar aligned with aspect ratio
        org.junit.Assert.assertTrue(
            "Online/Offline map chip should align vertically with top bar aspect ratio button",
            kotlin.math.abs(mapChipBounds.center.y - aspectBounds.center.y) < 30f,
        )
        // Mode switch sits strictly BELOW GPS watermark card and ABOVE shutter button with no overlap
        org.junit.Assert.assertTrue(
            "Mode switch (${modeBounds.top}) should be below GPS watermark (${watermarkBounds.bottom})",
            modeBounds.top >= watermarkBounds.bottom - 1f,
        )
        org.junit.Assert.assertTrue(
            "Mode switch (${modeBounds.bottom}) should be above shutter button (${shutterBounds.top})",
            modeBounds.bottom <= shutterBounds.top + 1f,
        )
        composeTestRule.onNodeWithTag("mode_video_button").performClick()
        assertEquals(com.example.model.CameraMode.VIDEO, selectedMode)
        assertEquals("01:05", com.example.ui.components.formatDurationMmSs(65L))
        val videoTs = CoordinateFormatter.formatVideoTimestamp(1700000005000L)
        org.junit.Assert.assertTrue(
            "Video timestamp should include hh:mm:ss seconds: $videoTs",
            Regex("\\d{2}:\\d{2}:\\d{2}").containsMatchIn(videoTs),
        )
    }

    @Test
    fun `device orientation mapping computes exact surface rotation and relative ui angle`() {
        assertEquals(
            android.view.Surface.ROTATION_0,
            com.example.ui.components.sensorDegreesToSurfaceRotation(0, android.view.Surface.ROTATION_0),
        )
        assertEquals(
            android.view.Surface.ROTATION_270,
            com.example.ui.components.sensorDegreesToSurfaceRotation(90, android.view.Surface.ROTATION_0),
        )
        assertEquals(
            android.view.Surface.ROTATION_180,
            com.example.ui.components.sensorDegreesToSurfaceRotation(180, android.view.Surface.ROTATION_0),
        )
        assertEquals(
            android.view.Surface.ROTATION_90,
            com.example.ui.components.sensorDegreesToSurfaceRotation(270, android.view.Surface.ROTATION_0),
        )
        // Hysteresis keeps ROTATION_0 near 48 degrees
        assertEquals(
            android.view.Surface.ROTATION_0,
            com.example.ui.components.sensorDegreesToSurfaceRotation(48, android.view.Surface.ROTATION_0),
        )
        // Auto-rotate OFF (display locked at 0): right side up -> +90f, left side up -> -90f
        assertEquals(
            90f,
            com.example.ui.components.computeRelativeUiRotation(
                targetSurfaceRotation = android.view.Surface.ROTATION_90,
                displaySurfaceRotation = android.view.Surface.ROTATION_0,
            ),
            0.01f,
        )
        assertEquals(
            -90f,
            com.example.ui.components.computeRelativeUiRotation(
                targetSurfaceRotation = android.view.Surface.ROTATION_270,
                displaySurfaceRotation = android.view.Surface.ROTATION_0,
            ),
            0.01f,
        )
        // Auto-rotate ON (display matches sensor): relative UI rotation is 0f
        assertEquals(
            0f,
            com.example.ui.components.computeRelativeUiRotation(
                targetSurfaceRotation = android.view.Surface.ROTATION_90,
                displaySurfaceRotation = android.view.Surface.ROTATION_90,
            ),
            0.01f,
        )
    }

    @Test
    fun `gallery screen renders mixed photo and video items with duration badge`() {
        val sampleItems = listOf(
            com.example.model.CapturedPhoto(
                id = 1L,
                uri = android.net.Uri.parse("content://media/external/images/media/1"),
                displayName = "IMG_GEOLENS_20261220_100000.jpg",
                dateTakenMillis = 1700000002000L,
                sizeBytes = 102400L,
                mediaType = com.example.model.MediaType.PHOTO,
                mimeType = "image/jpeg",
            ),
            com.example.model.CapturedPhoto(
                id = 2L,
                uri = android.net.Uri.parse("content://media/external/video/media/2"),
                displayName = "VID_ROLET_20261220_100010.mp4",
                dateTakenMillis = 1700000003000L,
                sizeBytes = 2048000L,
                mediaType = com.example.model.MediaType.VIDEO,
                mimeType = "video/mp4",
                durationMillis = 12_000L,
            ),
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                com.example.ui.screens.GalleryScreen(
                    photos = sampleItems,
                    onBack = {},
                    onOpenInDefaultGallery = { _, _ -> },
                    onLoadExif = { null },
                    onDeletePhoto = {},
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Camera Media (2)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gallery_photo_item_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gallery_video_item_2").assertIsDisplayed()
        composeTestRule.onNodeWithText("00:12").assertIsDisplayed()
    }

    @Test
    fun `external media view intent uses ACTION_VIEW with proper MIME type and read grant for photos and videos`() {
        val photoUri = android.net.Uri.parse("content://media/external/images/media/101")
        val photoIntent = com.example.ui.buildExternalMediaViewIntent(
            uri = photoUri,
            isVideo = false,
            targetPackage = com.example.ui.GOOGLE_PHOTOS_PACKAGE,
        )
        assertEquals(android.content.Intent.ACTION_VIEW, photoIntent.action)
        assertEquals(photoUri, photoIntent.data)
        assertEquals("image/jpeg", photoIntent.type)
        assertEquals(com.example.ui.GOOGLE_PHOTOS_PACKAGE, photoIntent.`package`)
        org.junit.Assert.assertTrue(
            (photoIntent.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0,
        )

        val videoUri = android.net.Uri.parse("content://media/external/video/media/202")
        val videoIntent = com.example.ui.buildExternalMediaViewIntent(
            uri = videoUri,
            isVideo = true,
            targetPackage = null,
        )
        assertEquals(android.content.Intent.ACTION_VIEW, videoIntent.action)
        assertEquals(videoUri, videoIntent.data)
        assertEquals("video/mp4", videoIntent.type)
        org.junit.Assert.assertNull(videoIntent.`package`)
        org.junit.Assert.assertTrue(
            (videoIntent.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0,
        )

        val fallbackPhotoIntent = com.example.ui.buildExternalMediaViewIntent(
            uri = null,
            isVideo = false,
        )
        assertEquals(android.content.Intent.ACTION_VIEW, fallbackPhotoIntent.action)
        assertEquals(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, fallbackPhotoIntent.data)
        assertEquals("image/*", fallbackPhotoIntent.type)

        val fallbackVideoIntent = com.example.ui.buildExternalMediaViewIntent(
            uri = null,
            isVideo = true,
        )
        assertEquals(android.content.Intent.ACTION_VIEW, fallbackVideoIntent.action)
        assertEquals(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, fallbackVideoIntent.data)
        assertEquals("video/*", fallbackVideoIntent.type)
    }

    @Test
    fun `camera shutter bar keeps flip camera button enabled during active video recording`() {
        var flipTappedCount = 0
        composeTestRule.setContent {
            MyApplicationTheme {
                com.example.ui.components.CameraShutterBar(
                    cameraMode = com.example.model.CameraMode.VIDEO,
                    canCapture = true,
                    isCapturing = false,
                    isRecording = true,
                    lastCapturedUri = null,
                    lastCapturedIsVideo = false,
                    uiRotationDegrees = 0f,
                    onOpenGallery = {},
                    onShutterClick = {},
                    onFlipCamera = { flipTappedCount++ },
                    canSwitchCamera = true,
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("flip_camera_button").assertIsDisplayed().performClick()
        assertEquals(1, flipTappedCount)
    }

    @Test
    fun `video recording gate requires explicit RECORD_AUDIO permission before starting`() {
        org.junit.Assert.assertFalse(
            com.example.ui.screens.canStartVideoRecordingWithAudio(
                hasRecordAudioPermission = false,
                hasVideoCapture = true,
                hasOutputFactory = true,
            ),
        )
        org.junit.Assert.assertFalse(
            com.example.ui.screens.canStartVideoRecordingWithAudio(
                hasRecordAudioPermission = true,
                hasVideoCapture = false,
                hasOutputFactory = true,
            ),
        )
        org.junit.Assert.assertTrue(
            com.example.ui.screens.canStartVideoRecordingWithAudio(
                hasRecordAudioPermission = true,
                hasVideoCapture = true,
                hasOutputFactory = true,
            ),
        )
    }
}
