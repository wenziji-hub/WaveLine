package com.waveline.timeline.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.domain.layout.OffscreenDirection
import com.waveline.timeline.domain.layout.OffscreenPairedEndpoint
import com.waveline.timeline.domain.layout.TimelineNavigationEngine
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@Immutable
data class MiniMapMarkerDot(
    val normalizedPos: Float,
    val colorArgb: Long,
    val isUrgent: Boolean,
    val isCompleted: Boolean,
    val previewTitle: String,
    val previewTime: String
)

/**
 * Interactive panoramic Mini-Map Scrubber:
 * - Vertical & 3D: slim translucent glass pill along the right edge
 * - Horizontal: slim translucent glass pill along the bottom edge
 * Tap anywhere or press-drag to scrub across the entire timeline with live preview bubble.
 */
@Composable
fun TimelineMiniMapScrubber(
    isVertical: Boolean,
    markers: List<MiniMapMarkerDot>,
    nowNormalizedPos: Float,
    viewportStartNormProvider: () -> Float,
    viewportEndNormProvider: () -> Float,
    onScrubToNormalized: (Float) -> Unit,
    onScrubStateChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val haptic = LocalHapticFeedback.current
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubNorm by remember { mutableFloatStateOf(0.5f) }
    val latestOnScrub by rememberUpdatedState(onScrubToNormalized)
    val latestOnScrubState by rememberUpdatedState(onScrubStateChanged)

    val nearestPreview = remember(scrubNorm, markers, isScrubbing) {
        if (!isScrubbing || markers.isEmpty()) null
        else markers.minByOrNull { abs(it.normalizedPos - scrubNorm) }
    }

    Box(modifier = modifier) {
        if (isVertical) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(
                    visible = isScrubbing && nearestPreview != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.92f),
                    exit = fadeOut() + scaleOut(targetScale = 0.92f)
                ) {
                    nearestPreview?.let { dot ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = waveColors.cardSurface.copy(alpha = 0.96f),
                            border = BorderStroke(1.dp, Color(dot.colorArgb).copy(alpha = 0.65f)),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(dot.colorArgb))
                                )
                                Text(
                                    text = dot.previewTime,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = dot.previewTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Slim touch-friendly right-edge glass scrubber track (24dp touch target, 12dp visual pill)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(24.dp)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                isScrubbing = true
                                latestOnScrubState(true)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val pad = 10.dp.toPx()
                                val span = (size.height - pad * 2f).coerceAtLeast(1f)
                                val n0 = ((down.position.y - pad) / span).coerceIn(0f, 1f)
                                scrubNorm = n0
                                latestOnScrub(n0)
                                try {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull() ?: break
                                        if (!ch.pressed) {
                                            ch.consume()
                                            break
                                        }
                                        ch.consume()
                                        val nf = ((ch.position.y - pad) / span).coerceIn(0f, 1f)
                                        scrubNorm = nf
                                        latestOnScrub(nf)
                                    }
                                } finally {
                                    isScrubbing = false
                                    latestOnScrubState(false)
                                }
                            }
                        }
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(12.dp)
                            .fillMaxHeight()
                    ) {
                        val corner = CornerRadius(size.width * 0.5f, size.width * 0.5f)
                        drawRoundRect(
                            color = waveColors.cardSurface.copy(alpha = if (isScrubbing) 0.88f else 0.62f),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = waveColors.cardBorder.copy(alpha = if (isScrubbing) 0.90f else 0.55f),
                            cornerRadius = corner,
                            style = Stroke(width = 0.8.dp.toPx())
                        )

                        val pad = 8.dp.toPx()
                        val trackH = (size.height - pad * 2f).coerceAtLeast(1f)
                        val cx = size.width * 0.5f

                        // Translucent viewport window indicator (read in DrawScope -> 0 parent recompositions!)
                        val vStart = viewportStartNormProvider().coerceIn(0f, 1f)
                        val vEnd = viewportEndNormProvider().coerceIn(vStart, 1f)
                        val thumbTop = pad + vStart * trackH
                        val thumbH = ((vEnd - vStart) * trackH).coerceAtLeast(18.dp.toPx())
                            .coerceAtMost(size.height - pad - thumbTop)
                        drawRoundRect(
                            color = waveColors.waveBaseStart.copy(alpha = if (isScrubbing) 0.34f else 0.22f),
                            topLeft = Offset(1.5.dp.toPx(), thumbTop),
                            size = Size(size.width - 3.dp.toPx(), thumbH.coerceAtLeast(8.dp.toPx())),
                            cornerRadius = CornerRadius(size.width * 0.5f, size.width * 0.5f)
                        )

                        // Task category dots
                        markers.forEach { dot ->
                            val y = pad + dot.normalizedPos.coerceIn(0f, 1f) * trackH
                            val r = if (dot.isUrgent) 2.6.dp.toPx() else 2.0.dp.toPx()
                            drawCircle(
                                color = Color(dot.colorArgb).copy(alpha = if (dot.isCompleted) 0.38f else 0.92f),
                                radius = r,
                                center = Offset(cx, y)
                            )
                        }

                        // Glowing NOW marker
                        val nowY = pad + nowNormalizedPos.coerceIn(0f, 1f) * trackH
                        drawCircle(
                            color = waveColors.nowBeaconColor.copy(alpha = 0.38f),
                            radius = 5.2.dp.toPx(),
                            center = Offset(cx, nowY)
                        )
                        drawCircle(
                            color = waveColors.nowBeaconColor,
                            radius = 3.2.dp.toPx(),
                            center = Offset(cx, nowY)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 1.3.dp.toPx(),
                            center = Offset(cx, nowY)
                        )
                    }
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedVisibility(
                    visible = isScrubbing && nearestPreview != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.92f),
                    exit = fadeOut() + scaleOut(targetScale = 0.92f)
                ) {
                    nearestPreview?.let { dot ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = waveColors.cardSurface.copy(alpha = 0.96f),
                            border = BorderStroke(1.dp, Color(dot.colorArgb).copy(alpha = 0.65f)),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(dot.colorArgb))
                                )
                                Text(
                                    text = dot.previewTime,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = dot.previewTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(22.dp)
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                isScrubbing = true
                                latestOnScrubState(true)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val pad = 10.dp.toPx()
                                val span = (size.width - pad * 2f).coerceAtLeast(1f)
                                val n0 = ((down.position.x - pad) / span).coerceIn(0f, 1f)
                                scrubNorm = n0
                                latestOnScrub(n0)
                                try {
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull() ?: break
                                        if (!ch.pressed) {
                                            ch.consume()
                                            break
                                        }
                                        ch.consume()
                                        val nf = ((ch.position.x - pad) / span).coerceIn(0f, 1f)
                                        scrubNorm = nf
                                        latestOnScrub(nf)
                                    }
                                } finally {
                                    isScrubbing = false
                                    latestOnScrubState(false)
                                }
                            }
                        }
                ) {
                    Canvas(
                        modifier = Modifier
                            .height(11.dp)
                            .fillMaxWidth()
                    ) {
                        val corner = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                        drawRoundRect(
                            color = waveColors.cardSurface.copy(alpha = if (isScrubbing) 0.88f else 0.62f),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = waveColors.cardBorder.copy(alpha = if (isScrubbing) 0.90f else 0.55f),
                            cornerRadius = corner,
                            style = Stroke(width = 0.8.dp.toPx())
                        )

                        val pad = 8.dp.toPx()
                        val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
                        val cy = size.height * 0.5f

                        val vStart = viewportStartNormProvider().coerceIn(0f, 1f)
                        val vEnd = viewportEndNormProvider().coerceIn(vStart, 1f)
                        val thumbLeft = pad + vStart * trackW
                        val thumbW = ((vEnd - vStart) * trackW).coerceAtLeast(18.dp.toPx())
                            .coerceAtMost(size.width - pad - thumbLeft)
                        drawRoundRect(
                            color = waveColors.waveBaseStart.copy(alpha = if (isScrubbing) 0.34f else 0.22f),
                            topLeft = Offset(thumbLeft, 1.5.dp.toPx()),
                            size = Size(thumbW.coerceAtLeast(8.dp.toPx()), size.height - 3.dp.toPx()),
                            cornerRadius = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                        )

                        markers.forEach { dot ->
                            val x = pad + dot.normalizedPos.coerceIn(0f, 1f) * trackW
                            val r = if (dot.isUrgent) 2.5.dp.toPx() else 1.9.dp.toPx()
                            drawCircle(
                                color = Color(dot.colorArgb).copy(alpha = if (dot.isCompleted) 0.38f else 0.92f),
                                radius = r,
                                center = Offset(x, cy)
                            )
                        }

                        val nowX = pad + nowNormalizedPos.coerceIn(0f, 1f) * trackW
                        drawCircle(
                            color = waveColors.nowBeaconColor.copy(alpha = 0.38f),
                            radius = 5.dp.toPx(),
                            center = Offset(nowX, cy)
                        )
                        drawCircle(
                            color = waveColors.nowBeaconColor,
                            radius = 3.dp.toPx(),
                            center = Offset(nowX, cy)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 1.2.dp.toPx(),
                            center = Offset(nowX, cy)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact one-hand stepper pill bar (`‹ 上一要点` | optional angle-lock | `下一要点 ›`).
 */
@Composable
fun TimelineQuickStepperHud(
    canStepPrev: Boolean,
    canStepNext: Boolean,
    onStepPrev: () -> Unit,
    onStepNext: () -> Unit,
    modifier: Modifier = Modifier,
    showAngleLock: Boolean = false,
    isAngleLocked: Boolean = false,
    onToggleAngleLock: (() -> Unit)? = null
) {
    val waveColors = LocalWaveLineColors.current
    val isDarkHud = waveColors.canvasBackgroundTop.red * 0.3f + waveColors.canvasBackgroundTop.green * 0.59f + waveColors.canvasBackgroundTop.blue * 0.11f < 0.45f
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = (if (isDarkHud) Color(0xC21A2332) else Color(0xE0FFFFFF)),
        border = BorderStroke(
            0.75.dp,
            if (isDarkHud) Color.White.copy(alpha = 0.16f) else waveColors.cardBorder.copy(alpha = 0.70f)
        ),
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = canStepPrev, onClick = onStepPrev)
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "上一要点",
                    tint = if (canStepPrev) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "上一要点",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = if (canStepPrev) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                )
            }

            if (showAngleLock && onToggleAngleLock != null) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(14.dp)
                        .background(waveColors.cardBorder.copy(alpha = 0.7f))
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isAngleLocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable(onClick = onToggleAngleLock)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = if (isAngleLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (isAngleLocked) "已锁定视角" else "锁定视角",
                        tint = if (isAngleLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (isAngleLocked) "已锁角" else "锁角",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = if (isAngleLocked) FontWeight.Bold else FontWeight.Medium,
                        color = if (isAngleLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(14.dp)
                    .background(waveColors.cardBorder.copy(alpha = 0.7f))
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = canStepNext, onClick = onStepNext)
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "下一要点",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = if (canStepNext) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "下一要点",
                    tint = if (canStepNext) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

/**
 * Floating directional shortcut capsule when a focused/popped paired task's opposite endpoint is off-screen.
 */
@Composable
fun OffscreenPairedEndpointPill(
    endpoint: OffscreenPairedEndpoint,
    isVertical: Boolean,
    onJump: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val accent = if (endpoint.targetNodeType == TimelineNodeType.START) {
        waveColors.startNodeColor
    } else {
        waveColors.deadlineNodeColor
    }
    val typeText = if (endpoint.targetNodeType == TimelineNodeType.START) "起点" else "截止"
    val icon = when {
        isVertical && endpoint.direction == OffscreenDirection.BEFORE -> Icons.Rounded.ArrowUpward
        isVertical -> Icons.Rounded.ArrowDownward
        endpoint.direction == OffscreenDirection.BEFORE -> Icons.AutoMirrored.Rounded.ArrowBack
        else -> Icons.AutoMirrored.Rounded.ArrowForward
    }

    Surface(
        onClick = onJump,
        shape = RoundedCornerShape(999.dp),
        color = waveColors.cardSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
        shadowElevation = 5.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            if (endpoint.direction == OffscreenDirection.BEFORE) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
            }
            Text(
                text = "$typeText ${endpoint.clockLabel}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.Bold,
                color = accent
            )
            if (endpoint.direction == OffscreenDirection.AFTER) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
            }
        }
    }
}

/**
 * Lightweight top-edge whisper indicator shown ONLY during high-speed fling (>= 900dp/s)
 * so fast scrolling stays 120fps without card strobe.
 */
@Composable
fun VelocityGlidePreviewPill(
    visible: Boolean,
    dateText: String,
    taskTitle: String?,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = waveColors.dockSurface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, waveColors.dockBorder),
            shadowElevation = 6.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.Bold,
                    color = waveColors.dockActionBg
                )
                if (!taskTitle.isNullOrBlank()) {
                    Text(
                        text = "· $taskTitle",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = waveColors.dockActiveFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private data class LocatorGroup(
    val title: String,
    val accentArgb: Long,
    val tasks: List<TaskWithDetails>
)

/**
 * Top-Bar Target Locator Sheet: grouped + real-time searchable task directory with direct
 * jump to task primary node OR explicit Start / Deadline buttons (auto-clears conflicting filters!).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineLocatorSheet(
    tasks: List<TaskWithDetails>,
    nowMillis: Long,
    onDismiss: () -> Unit,
    onJumpToNow: () -> Unit,
    onJumpToTask: (taskId: Long, nodeType: TimelineNodeType?) -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    val zoneId = remember { ZoneId.systemDefault() }
    val today = remember(nowMillis) { Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate() }
    val timeFmt = remember { DateTimeFormatter.ofPattern("M/d HH:mm", Locale.CHINA) }

    val filtered = remember(tasks, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.CHINA)
        if (q.isEmpty()) tasks
        else tasks.filter { item ->
            item.task.title.lowercase(Locale.CHINA).contains(q) ||
                item.task.notes.lowercase(Locale.CHINA).contains(q) ||
                (item.category?.name?.lowercase(Locale.CHINA)?.contains(q) == true)
        }
    }

    val groups = remember(filtered, nowMillis, today) {
        val urgent = mutableListOf<TaskWithDetails>()
        val inProgress = mutableListOf<TaskWithDetails>()
        val todayList = mutableListOf<TaskWithDetails>()
        val futureList = mutableListOf<TaskWithDetails>()
        val completedList = mutableListOf<TaskWithDetails>()

        filtered.forEach { item ->
            val t = item.task
            if (t.isCompleted) {
                completedList.add(item)
                return@forEach
            }
            val u = UrgencyCalculator.evaluateTaskUrgency(t, nowMillis)
            val anchorTs = t.startTimeMillis ?: t.deadlineMillis ?: nowMillis
            val anchorDate = Instant.ofEpochMilli(anchorTs).atZone(zoneId).toLocalDate()
            when {
                u == TaskUrgency.OVERDUE || u == TaskUrgency.CRITICAL -> urgent.add(item)
                u == TaskUrgency.IN_PROGRESS -> inProgress.add(item)
                anchorDate == today -> todayList.add(item)
                else -> futureList.add(item)
            }
        }
        fun sortByAnchor(list: MutableList<TaskWithDetails>) {
            list.sortBy { it.task.startTimeMillis ?: it.task.deadlineMillis ?: Long.MAX_VALUE }
        }
        sortByAnchor(urgent)
        sortByAnchor(inProgress)
        sortByAnchor(todayList)
        sortByAnchor(futureList)
        sortByAnchor(completedList)

        buildList {
            if (urgent.isNotEmpty()) add(LocatorGroup("逾期 / 紧急 (${urgent.size})", 0xFFE11D48L, urgent))
            if (inProgress.isNotEmpty()) add(LocatorGroup("进行中 (${inProgress.size})", 0xFF0284C7L, inProgress))
            if (todayList.isNotEmpty()) add(LocatorGroup("今日待办 (${todayList.size})", 0xFF10B981L, todayList))
            if (futureList.isNotEmpty()) add(LocatorGroup("后续计划 (${futureList.size})", 0xFF6366F1L, futureList))
            if (completedList.isNotEmpty()) add(LocatorGroup("已完成 (${completedList.size})", 0xFF94A3B8L, completedList))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = waveColors.cardSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "快速定位时间要点",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "共 ${tasks.size} 项 · 点按直达时间轴并弹出卡片",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    onClick = {
                        onDismiss()
                        onJumpToNow()
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = waveColors.nowBeaconColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MyLocation,
                            contentDescription = null,
                            tint = waveColors.nowBeaconColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "回到此刻",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = waveColors.nowBeaconColor
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("搜索任务标题、分类或备注...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清除", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (groups.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) "时间线上暂无任务要点" else "未找到匹配「$searchQuery」的任务",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groups.forEach { group ->
                        item(key = "hdr_${group.title}") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(group.accentArgb))
                                )
                                Text(
                                    text = group.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(group.accentArgb)
                                )
                            }
                        }
                        items(group.tasks, key = { "loc_${it.task.id}" }) { item ->
                            val task = item.task
                            val cat = item.category
                            val catColor = cat?.colorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                            val startMs = task.startTimeMillis
                            val endMs = task.deadlineMillis
                            val isPaired = startMs != null && endMs != null
                            val timeSummary = when {
                                startMs != null && endMs != null -> {
                                    val s = Instant.ofEpochMilli(startMs).atZone(zoneId).format(timeFmt)
                                    val e = Instant.ofEpochMilli(endMs).atZone(zoneId).format(timeFmt)
                                    "$s → $e"
                                }
                                startMs != null -> "开始 ${Instant.ofEpochMilli(startMs).atZone(zoneId).format(timeFmt)}"
                                endMs != null -> "截止 ${Instant.ofEpochMilli(endMs).atZone(zoneId).format(timeFmt)}"
                                else -> ""
                            }

                            Surface(
                                onClick = {
                                    onDismiss()
                                    onJumpToTask(task.id, null)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                border = BorderStroke(0.8.dp, waveColors.cardBorder.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(catColor)
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = timeSummary,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                            if (cat != null) {
                                                Text(
                                                    text = cat.name,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = catColor,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    if (isPaired) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Surface(
                                                onClick = {
                                                    onDismiss()
                                                    onJumpToTask(task.id, TimelineNodeType.START)
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                                color = waveColors.startNodeColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = "起点",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = waveColors.startNodeColor,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                            Surface(
                                                onClick = {
                                                    onDismiss()
                                                    onJumpToTask(task.id, TimelineNodeType.DEADLINE)
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                                color = waveColors.deadlineNodeColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = "截止",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = waveColors.deadlineNodeColor,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        val isStartOnly = startMs != null
                                        val badgeColor = if (isStartOnly) waveColors.startNodeColor else waveColors.deadlineNodeColor
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = badgeColor.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = if (isStartOnly) "定位" else "DDL",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
