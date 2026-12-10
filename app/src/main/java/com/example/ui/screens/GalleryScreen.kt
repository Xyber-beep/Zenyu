package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaType
import com.example.data.ZenyuMediaItem
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayInsetBox
import com.example.ui.components.ClaySurface
import com.example.ui.components.ZenyuIcon
import com.example.ui.theme.ZenyuAmber
import com.example.ui.theme.ZenyuBackground
import com.example.ui.theme.ZenyuDanger
import com.example.ui.theme.ZenyuDeepOlive
import com.example.ui.theme.ZenyuMint
import com.example.ui.theme.ZenyuPrimary
import com.example.ui.theme.ZenyuSecondaryText
import com.example.ui.theme.ZenyuSurface
import com.example.ui.theme.ZenyuText
import com.example.ui.theme.ZenyuViewfinderBackdrop
import com.example.ui.theme.ZenyuWhite
import com.example.viewmodel.ZenyuViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class GalleryFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
}

@Composable
fun GalleryScreen(
    viewModel: ZenyuViewModel,
    onOpenCamera: () -> Unit,
) {
    val items by viewModel.galleryItems.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoadingGallery.collectAsStateWithLifecycle()
    val selectedDetail by viewModel.selectedMediaDetail.collectAsStateWithLifecycle()

    var filter by remember { mutableStateOf(GalleryFilter.ALL) }

    LaunchedEffect(Unit) {
        viewModel.refreshGallery()
    }

    if (selectedDetail != null) {
        MediaDetailView(
            item = selectedDetail!!,
            viewModel = viewModel,
            onBack = { viewModel.closeMediaDetail() },
        )
        return
    }

    val filteredItems = remember(items, filter) {
        when (filter) {
            GalleryFilter.ALL -> items
            GalleryFilter.PHOTOS -> items.filter { it.mediaType == MediaType.PHOTO }
            GalleryFilter.VIDEOS -> items.filter { it.mediaType == MediaType.VIDEO }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenyuBackground)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("gallery_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ZenyuIcon(size = 38.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Studio Gallery",
                        style = MaterialTheme.typography.headlineMedium,
                        color = ZenyuText,
                    )
                    Text(
                        text = "${items.size} captured items",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZenyuSecondaryText,
                    )
                }
            }

            ClayButton(
                onClick = { viewModel.refreshGallery() },
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("refresh_gallery_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh gallery",
                    tint = ZenyuDeepOlive,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Filter Chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GalleryFilter.entries.forEach { option ->
                val selected = filter == option
                ClayButton(
                    onClick = { filter = option },
                    cornerRadius = 16.dp,
                    containerColor = if (selected) ZenyuPrimary else ZenyuSurface,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("gallery_filter_${option.name.lowercase()}"),
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) ZenyuWhite else ZenyuText,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when {
            isLoading && items.isEmpty() -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ZenyuPrimary)
                }
            }

            filteredItems.isEmpty() -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ClaySurface(
                        cornerRadius = 28.dp,
                        contentPadding = PaddingValues(24.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ZenyuIcon(size = 64.dp)
                            Text(
                                text = "No Media Captured Yet",
                                style = MaterialTheme.typography.titleLarge,
                                color = ZenyuText,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Photos and Horizon-Locked videos you record with ZENYU appear here with full metadata and playback.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ZenyuSecondaryText,
                                textAlign = TextAlign.Center,
                            )
                            ClayButton(
                                onClick = onOpenCamera,
                                containerColor = ZenyuPrimary,
                                modifier = Modifier.testTag("empty_gallery_open_camera"),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = null,
                                        tint = ZenyuWhite,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Open Camera Studio",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ZenyuWhite,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        MediaGridCard(
                            item = item,
                            viewModel = viewModel,
                            onClick = { viewModel.openMediaDetail(item) },
                        )
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(R.string.author_credit_footer),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ZenyuSecondaryText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaGridCard(
    item: ZenyuMediaItem,
    viewModel: ZenyuViewModel,
    onClick: () -> Unit,
) {
    val videoThumb by produceState<Bitmap?>(initialValue = null, item.uri, item.mediaType) {
        if (item.mediaType == MediaType.VIDEO) {
            value = viewModel.mediaRepository.loadVideoThumbnail(item.uri)
        }
    }

    ClaySurface(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("gallery_item_${item.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ZenyuViewfinderBackdrop),
            ) {
                if (item.mediaType == MediaType.PHOTO) {
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    if (videoThumb != null) {
                        Image(
                            bitmap = videoThumb!!.asImageBitmap(),
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = "Video",
                            tint = ZenyuMint,
                            modifier = Modifier
                                .size(36.dp)
                                .align(Alignment.Center),
                        )
                    }

                    // Play badge
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ZenyuText.copy(alpha = 0.65f))
                            .border(1.dp, ZenyuWhite.copy(alpha = 0.8f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play video",
                            tint = ZenyuWhite,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    // Duration tag
                    if (item.durationMs > 0) {
                        Text(
                            text = formatGalleryDuration(item.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = ZenyuWhite,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ZenyuText.copy(alpha = 0.75f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (item.mediaType == MediaType.VIDEO) "VIDEO" else "PHOTO",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.mediaType == MediaType.VIDEO) ZenyuAmber else ZenyuPrimary,
                )
                Text(
                    text = formatDateShort(item.dateAddedSec),
                    style = MaterialTheme.typography.labelSmall,
                    color = ZenyuSecondaryText,
                )
            }
        }
    }
}

@Composable
private fun MediaDetailView(
    item: ZenyuMediaItem,
    viewModel: ZenyuViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            if (item.mediaType == MediaType.VIDEO) "video/mp4" else "image/jpeg"
        )
    ) { destUri ->
        if (destUri != null) {
            viewModel.exportMediaCopy(item.uri, destUri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenyuBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("media_detail_view"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClayButton(
                onClick = onBack,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("detail_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to gallery",
                    tint = ZenyuDeepOlive,
                )
            }

            Text(
                text = item.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = ZenyuText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            )
        }

        // Media Viewport (ExoPlayer for Video, AsyncImage for Photo)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 12f)
                .clip(RoundedCornerShape(26.dp))
                .background(ZenyuViewfinderBackdrop),
            contentAlignment = Alignment.Center,
        ) {
            if (item.mediaType == MediaType.PHOTO) {
                AsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val exoPlayer = remember(item.uri) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(item.uri))
                        prepare()
                        playWhenReady = true
                    }
                }
                DisposableEffect(exoPlayer) {
                    onDispose {
                        exoPlayer.release()
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Action Buttons (Save Copy, Share, Delete)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ClayButton(
                onClick = { exportLauncher.launch(item.displayName) },
                containerColor = ZenyuPrimary,
                modifier = Modifier
                    .weight(1f)
                    .testTag("export_media_button"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = ZenyuWhite,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Copy", style = MaterialTheme.typography.labelLarge, color = ZenyuWhite)
                }
            }

            ClayButton(
                onClick = {
                    val mime = if (item.mediaType == MediaType.VIDEO) "video/mp4" else "image/jpeg"
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, item.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share via ZENYU"))
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("share_media_button"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = ZenyuDeepOlive,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", style = MaterialTheme.typography.labelLarge, color = ZenyuDeepOlive)
                }
            }

            ClayButton(
                onClick = { showDeleteConfirm = true },
                containerColor = ZenyuDanger.copy(alpha = 0.16f),
                contentPadding = PaddingValues(12.dp),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_media_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete media",
                    tint = ZenyuDanger,
                )
            }
        }

        // File Details Card
        ClaySurface(
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "File Details",
                    style = MaterialTheme.typography.titleMedium,
                    color = ZenyuText,
                )
                DetailRow("Filename", item.displayName)
                DetailRow("Captured", formatDateFull(item.dateAddedSec))
                DetailRow(
                    "Resolution",
                    if (item.width > 0 && item.height > 0) "${item.width} × ${item.height}" else "Standard",
                )
                if (item.mediaType == MediaType.VIDEO) {
                    DetailRow("Frame Rate", item.fps?.let { "$it FPS" } ?: "30 FPS")
                    DetailRow("Duration", formatGalleryDuration(item.durationMs))
                }
                DetailRow("File Size", Formatter.formatShortFileSize(context, item.sizeBytes))
            }
        }

        Text(
            text = stringResource(R.string.author_credit_footer),
            style = MaterialTheme.typography.bodyMedium,
            color = ZenyuSecondaryText,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(vertical = 8.dp),
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = ZenyuSurface,
            title = { Text("Delete Capture?", color = ZenyuText) },
            text = {
                Text(
                    "Permanently remove ${item.displayName} from device storage?",
                    color = ZenyuSecondaryText,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteMedia(item)
                    }
                ) {
                    Text("Delete", color = ZenyuDanger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = ZenyuDeepOlive)
                }
            },
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    ClayInsetBox(
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = ZenyuSecondaryText)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = ZenyuText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatGalleryDuration(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    val m = sec / 60L
    val s = sec % 60L
    return String.format(Locale.US, "%02d:%02d", m, s)
}

private fun formatDateShort(epochSec: Long): String {
    val sdf = SimpleDateFormat("MMM d", Locale.US)
    return sdf.format(Date(epochSec * 1000L))
}

private fun formatDateFull(epochSec: Long): String {
    val sdf = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.US)
    return sdf.format(Date(epochSec * 1000L))
}
