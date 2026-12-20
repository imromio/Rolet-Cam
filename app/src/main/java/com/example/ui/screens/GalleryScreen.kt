package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size as CoilSize
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt
import com.example.location.CoordinateFormatter
import com.example.model.CapturedPhoto
import com.example.model.CoordinateFormat
import com.example.model.ExifSummary
import com.example.storage.VideoThumbnailFetcher
import com.example.ui.components.formatDurationMmSs
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrecisionAmber
import com.example.ui.theme.SlateContainer
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TelemetryTextStyle
import java.util.Locale

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    photos: List<CapturedPhoto>,
    onBack: () -> Unit,
    onOpenInDefaultGallery: (Uri?, Boolean) -> Unit,
    onLoadExif: suspend (Uri) -> ExifSummary?,
    onDeletePhoto: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedPhoto by remember { mutableStateOf<CapturedPhoto?>(null) }
    var exifSummary by remember { mutableStateOf<ExifSummary?>(null) }
    var showExifSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedPhoto != null) {
        selectedPhoto = null
        showExifSheet = false
    }

    LaunchedEffect(selectedPhoto) {
        val current = selectedPhoto
        exifSummary = if (current != null && !current.isVideo) {
            onLoadExif(current.uri)
        } else {
            null
        }
    }

    if (selectedPhoto != null) {
        val current = selectedPhoto!!
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (current.isVideo) {
                InlineVideoPlayerView(
                    videoUri = current.uri,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("gallery_video_player"),
                )
            } else {
                ZoomablePhotoView(
                    imageUri = current.uri,
                    contentDescription = current.displayName,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("gallery_zoomable_photo"),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(color = Color(0xA6141619), shape = RoundedCornerShape(999.dp)) {
                    IconButton(
                        onClick = { selectedPhoto = null },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back_button),
                            tint = Color.White,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = Color(0xA6141619), shape = RoundedCornerShape(999.dp)) {
                        IconButton(
                            onClick = { onOpenInDefaultGallery(current.uri, current.isVideo) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_default_gallery_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = stringResource(R.string.open_in_gallery),
                                tint = Color.White,
                            )
                        }
                    }

                    if (!current.isVideo) {
                        Surface(color = Color(0xA6141619), shape = RoundedCornerShape(999.dp)) {
                            IconButton(
                                onClick = { showExifSheet = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("exif_info_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = stringResource(R.string.cd_photo_info),
                                    tint = PrecisionAmber,
                                )
                            }
                        }
                    }

                    Surface(color = Color(0xA6141619), shape = RoundedCornerShape(999.dp)) {
                        IconButton(
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = current.mimeType
                                    putExtra(Intent.EXTRA_STREAM, current.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                val title = if (current.isVideo) "Share Rolet Cam Video" else "Share Rolet Cam Photo"
                                context.startActivity(Intent.createChooser(shareIntent, title))
                            },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.cd_share_photo),
                                tint = Color.White,
                            )
                        }
                    }

                    Surface(color = Color(0xA6141619), shape = RoundedCornerShape(999.dp)) {
                        IconButton(
                            onClick = {
                                onDeletePhoto(current.uri)
                                selectedPhoto = null
                            },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_photo),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }

        if (showExifSheet && !current.isVideo) {
            ModalBottomSheet(
                onDismissRequest = { showExifSheet = false },
                containerColor = SlateSurface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Embedded EXIF Metadata",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                    )
                    Text(
                        text = current.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val summary = exifSummary
                    if (summary != null) {
                        val coords = if (summary.latitude != null && summary.longitude != null) {
                            CoordinateFormatter.formatCoordinates(
                                summary.latitude,
                                summary.longitude,
                                CoordinateFormat.DECIMAL_DEGREES,
                            )
                        } else {
                            "No GPS EXIF coordinates"
                        }
                        ExifRow("GPS Coordinates", coords)
                        ExifRow("Date / Time", summary.dateTimeOriginal ?: "--")
                        ExifRow(
                            "Altitude",
                            summary.altitudeMeters?.let { String.format(Locale.US, "%.1f m", it) } ?: "--",
                        )
                        ExifRow("Dimensions", "${summary.width} × ${summary.height} px")
                        summary.description?.let { ExifRow("Location Tag", it) }
                    } else {
                        Text("Reading EXIF headers…", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = ObsidianVoid,
        topBar = {
            TopAppBar(
                title = { Text("Camera Media (${photos.size})") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back_button),
                        )
                    }
                },
                actions = {
                    val first = photos.firstOrNull()
                    TextButton(
                        onClick = { onOpenInDefaultGallery(first?.uri, first?.isVideo == true) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = PrecisionAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.open_in_gallery), color = PrecisionAmber)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SlateSurface,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
    ) { padding ->
        if (photos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                        tint = PrecisionAmber,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No geotagged photos or videos yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Captured media saves directly to DCIM/Camera.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                items(photos, key = { "${it.mediaType}_${it.id}" }) { item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SlateOutline.copy(alpha = 0.5f)),
                        color = SlateContainer,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedPhoto = item }
                            .testTag(if (item.isVideo) "gallery_video_item_${item.id}" else "gallery_photo_item_${item.id}"),
                    ) {
                        if (item.isVideo) {
                            GalleryVideoGridTile(item = item)
                        } else {
                            AsyncImage(
                                model = item.uri,
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhotoView(
    imageUri: Uri,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    var scale by remember(imageUri) { mutableFloatStateOf(MIN_ZOOM) }
    var offset by remember(imageUri) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(rawOffset: Offset, currentScale: Float): Offset {
        if (currentScale <= MIN_ZOOM || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val maxX = ((currentScale - 1f) * containerSize.width) / 2f
        val maxY = ((currentScale - 1f) * containerSize.height) / 2f
        return Offset(
            x = rawOffset.x.coerceIn(-maxX, maxX),
            y = rawOffset.y.coerceIn(-maxY, maxY),
        )
    }

    val context = LocalContext.current
    var decodeTarget by remember(imageUri) { mutableStateOf<CoilSize?>(null) }

    LaunchedEffect(imageUri) {
        decodeTarget = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(imageUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
                val longest = max(opts.outWidth, opts.outHeight)
                val maxEdge = 4096
                if (longest <= 0 || longest <= maxEdge) {
                    CoilSize.ORIGINAL
                } else {
                    val ratio = maxEdge.toFloat() / longest.toFloat()
                    CoilSize(
                        width = (opts.outWidth * ratio).roundToInt().coerceAtLeast(1),
                        height = (opts.outHeight * ratio).roundToInt().coerceAtLeast(1),
                    )
                }
            }.getOrDefault(CoilSize(4096, 4096))
        }
    }

    val imageRequest = remember(imageUri, decodeTarget) {
        ImageRequest.Builder(context)
            .data(imageUri)
            .size(decodeTarget ?: CoilSize(4096, 4096))
            .scale(Scale.FIT)
            .precision(Precision.EXACT)
            .allowRgb565(false)
            .crossfade(false)
            .build()
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(imageUri) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        if (scale > MIN_ZOOM + 0.05f) {
                            scale = MIN_ZOOM
                            offset = Offset.Zero
                        } else {
                            val targetScale = DOUBLE_TAP_ZOOM
                            val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                            val shifted = (center - tapOffset) * (targetScale - 1f)
                            scale = targetScale
                            offset = clampOffset(shifted, targetScale)
                        }
                    },
                )
            }
            .pointerInput(imageUri) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    val ratio = if (scale > 0f) newScale / scale else 1f
                    val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                    val unshifted = (offset + center - centroid) * ratio + centroid - center + pan
                    scale = newScale
                    offset = clampOffset(unshifted, newScale)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )

        AnimatedVisibility(
            visible = scale > 1.05f,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
        ) {
            Surface(
                color = Color(0xCC141619),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, PrecisionAmber.copy(alpha = 0.7f)),
                modifier = Modifier
                    .clickable {
                        scale = MIN_ZOOM
                        offset = Offset.Zero
                    }
                    .minimumInteractiveComponentSize()
                    .testTag("gallery_zoom_reset_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomIn,
                        contentDescription = stringResource(R.string.cd_reset_zoom),
                        tint = PrecisionAmber,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.1f", scale)}× • Reset",
                        style = TelemetryTextStyle.copy(color = Color.White, fontSize = 12.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryVideoGridTile(item: CapturedPhoto) {
    val context = LocalContext.current
    var thumb by remember(item.uri) { mutableStateOf<Bitmap?>(VideoThumbnailFetcher.getCached(item.uri)) }

    LaunchedEffect(item.uri) {
        if (thumb == null) {
            thumb = VideoThumbnailFetcher.loadThumbnail(context, item.uri, 480)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (thumb != null) {
            Image(
                bitmap = thumb!!.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SlateContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = item.displayName,
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(32.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(34.dp)
                .background(Color(0x99000000), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.cd_play_video),
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }

        if (item.durationMillis > 0L) {
            Surface(
                color = Color(0xB3000000),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp),
            ) {
                Text(
                    text = formatDurationMmSs(item.durationMillis / 1000L),
                    style = TelemetryTextStyle.copy(color = Color.White, fontSize = 10.sp),
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun InlineVideoPlayerView(
    videoUri: Uri,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    DisposableEffect(videoUri) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    val videoView = VideoView(ctx).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            Gravity.CENTER,
                        )
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(videoUri)
                        setOnPreparedListener { mp ->
                            mp.isLooping = false
                            start()
                        }
                        videoViewRef = this
                    }
                    addView(videoView)
                }
            },
            update = { _ -> },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun ExifRow(label: String, value: String) {
    Surface(
        color = SlateContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, style = TelemetryTextStyle.copy(color = Color.White))
        }
    }
}
