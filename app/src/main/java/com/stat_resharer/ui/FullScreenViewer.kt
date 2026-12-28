package com.stat_resharer.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.stat_resharer.data.MediaSource
import com.stat_resharer.data.MediaType
import com.stat_resharer.data.StatusItem
import com.stat_resharer.data.StatusMediaUtils
import com.stat_resharer.share.ShareTarget
import com.stat_resharer.ui.components.AppIcons
import kotlin.math.abs

@Composable
fun FullScreenViewer(
    items: List<StatusItem>,
    initialIndex: Int,
    showExpiryBadges: Boolean = true,
    isInPipMode: Boolean = false,
    onEnterPip: (() -> Unit)? = null,
    onClose: () -> Unit,
    onShare: (StatusItem, ShareTarget) -> Unit,
    onSave: (StatusItem) -> Unit,
    onDelete: (StatusItem) -> Unit,
    onOpenExternal: (StatusItem) -> Unit,
    onConvertToMp3: ((StatusItem) -> Unit)? = null
) {
    if (items.isEmpty()) {
        onClose()
        return
    }

    BackHandler(onBack = onClose)

    val safeIndex = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeIndex, pageCount = { items.size })
    val currentItem = items[pagerState.currentPage]
    var isMuted by remember { mutableStateOf(false) }
    var showChrome by remember { mutableStateOf(true) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }

    // Swipe-down to dismiss state
    var rawDismissY by remember { mutableFloatStateOf(0f) }
    val dismissOffsetY by animateFloatAsState(targetValue = rawDismissY, label = "dismissY")
    val backdropAlpha = (1f - (dismissOffsetY / 500f)).coerceIn(0.25f, 1f)

    LaunchedEffect(pagerState.currentPage) {
        isCurrentPageZoomed = false
    }

    val expiry = remember(currentItem.id, currentItem.isSaved, currentItem.lastModified, showExpiryBadges) {
        if (showExpiryBadges) {
            StatusMediaUtils.computeExpiry(
                source = currentItem.source,
                isSaved = currentItem.isSaved,
                lastModifiedMs = currentItem.lastModified
            )
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha))
            .pointerInput(isCurrentPageZoomed) {
                if (!isCurrentPageZoomed) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (rawDismissY > 180f) {
                                onClose()
                            } else {
                                rawDismissY = 0f
                            }
                        },
                        onDragCancel = { rawDismissY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            val next = rawDismissY + dragAmount
                            if (next >= 0f) {
                                rawDismissY = next
                            }
                        }
                    )
                }
            }
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = dismissOffsetY
                    val dragScale = (1f - (dismissOffsetY / 1800f)).coerceIn(0.85f, 1f)
                    scaleX = dragScale
                    scaleY = dragScale
                },
            userScrollEnabled = !isCurrentPageZoomed,
            beyondViewportPageCount = 1
        ) { page ->
            val item = items[page]
            val isActive = pagerState.settledPage == page
            if (item.type == MediaType.VIDEO) {
                VideoPlayerPage(
                    item = item,
                    isActive = isActive,
                    isMuted = isMuted,
                    isInPipMode = isInPipMode
                )
            } else {
                ZoomableImagePage(
                    item = item,
                    onTap = { showChrome = !showChrome },
                    onZoomStateChanged = { zoomed ->
                        if (pagerState.currentPage == page) {
                            isCurrentPageZoomed = zoomed
                        }
                    }
                )
            }
        }

        // Top bar overlay
        AnimatedVisibility(
            visible = showChrome && !isInPipMode && dismissOffsetY < 40f,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = if (currentItem.isInbound) "Shared Media" else currentItem.source.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${items.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                        when {
                            expiry != null -> {
                                Text(
                                    text = "• ${expiry.detailedLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (expiry.isUrgent) Color(0xFFFFB74D) else Color.White.copy(alpha = 0.85f)
                                )
                            }

                            currentItem.isSaved -> {
                                Text(
                                    text = "• Saved",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF81C784)
                                )
                            }
                        }
                    }
                }

                if (currentItem.type == MediaType.VIDEO) {
                    if (onEnterPip != null) {
                        IconButton(onClick = onEnterPip) {
                            Icon(
                                imageVector = AppIcons.PictureInPicture,
                                contentDescription = "Picture-in-Picture",
                                tint = Color.White
                            )
                        }
                    }
                    IconButton(onClick = { isMuted = !isMuted }) {
                        Icon(
                            imageVector = if (isMuted) AppIcons.VolumeOff else AppIcons.VolumeOn,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = { onOpenExternal(currentItem) }) {
                        Icon(
                            imageVector = AppIcons.OpenExternal,
                            contentDescription = "Open in external player",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        // Bottom dedicated reshare bar (icon-only)
        AnimatedVisibility(
            visible = showChrome && !isInPipMode && dismissOffsetY < 40f,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ViewerActionButton(
                        icon = AppIcons.WhatsApp,
                        label = "WhatsApp",
                        tint = Color(0xFF25D366),
                        onClick = { onShare(currentItem, ShareTarget.WHATSAPP) }
                    )
                    ViewerActionButton(
                        icon = AppIcons.Telegram,
                        label = "Telegram",
                        tint = Color(0xFF2AABEE),
                        onClick = { onShare(currentItem, ShareTarget.TELEGRAM) }
                    )
                    ViewerActionButton(
                        icon = AppIcons.Instagram,
                        label = "IG Story",
                        tint = Color(0xFFE1306C),
                        onClick = { onShare(currentItem, ShareTarget.INSTAGRAM_STORIES) }
                    )
                    ViewerActionButton(
                        icon = AppIcons.Snapchat,
                        label = "Snap",
                        tint = Color(0xFFFFFC00),
                        onClick = { onShare(currentItem, ShareTarget.SNAPCHAT) }
                    )
                    ViewerActionButton(
                        icon = Icons.Filled.Share,
                        label = "More",
                        tint = Color.White,
                        onClick = { onShare(currentItem, ShareTarget.SYSTEM) }
                    )
                    if (currentItem.type == MediaType.VIDEO && onConvertToMp3 != null) {
                        ViewerActionButton(
                            icon = AppIcons.Mp3,
                            label = "MP3",
                            tint = Color.White,
                            onClick = { onConvertToMp3(currentItem) }
                        )
                    }
                    if (currentItem.source == MediaSource.SAVED && !currentItem.isInbound) {
                        ViewerActionButton(
                            icon = Icons.Filled.Delete,
                            label = "Delete",
                            tint = Color(0xFFFF6B6B),
                            onClick = { onDelete(currentItem) }
                        )
                    } else {
                        ViewerActionButton(
                            icon = if (currentItem.isSaved) Icons.Filled.Check else AppIcons.Download,
                            label = if (currentItem.isSaved) "Saved" else "Save",
                            tint = if (currentItem.isSaved) Color(0xFF4CAF50) else Color.White,
                            onClick = { onSave(currentItem) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImagePage(
    item: StatusItem,
    onTap: () -> Unit,
    onZoomStateChanged: (Boolean) -> Unit
) {
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale) {
        onZoomStateChanged(scale > 1.01f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.01f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(item.id) {
                // Only consume touch events when pinching (2+ fingers) or panning while zoomed in,
                // so unzoomed single-finger swipes pass straight through to HorizontalPager & swipe-down dismiss.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pressedCount > 1 || scale > 1.01f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1.01f) {
                                offset + panChange
                            } else {
                                Offset.Zero
                            }
                            if (pressedCount > 1 || abs(panChange.x) > 0f || abs(panChange.y) > 0f) {
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) {
                                        change.consume()
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerPage(
    item: StatusItem,
    isActive: Boolean,
    isMuted: Boolean,
    isInPipMode: Boolean
) {
    val context = LocalContext.current
    val exoPlayer = remember(item.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(item.uri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
    }

    LaunchedEffect(isActive) {
        exoPlayer.playWhenReady = isActive
        if (!isActive) {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = if (isInPipMode) 0.dp else 92.dp),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = !isInPipMode
                    controllerShowTimeoutMs = 2500
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                view.useController = !isInPipMode
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun ViewerActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}
