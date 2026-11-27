package com.waveline.timeline.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimultaneousClusterSheet(
    column: TimeColumnLayout,
    nowMillis: Long,
    focusedTaskId: Long?,
    onDismiss: () -> Unit,
    onOpenTaskDetail: (Long) -> Unit,
    onFocusTask: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val timeLabel = remember(column.timestampMillis, nowMillis) {
        UrgencyCalculator.formatNodeTimeLabel(column.timestampMillis, nowMillis)
    }
    val clockOnly = remember(column.timestampMillis) {
        Instant.ofEpochMilli(column.timestampMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = clockOnly,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "同一时刻 · 共 ${column.nodes.size} 个时间节点",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$timeLabel · 同步发生，点任意事项查看详情或聚焦星桥",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                column.nodes.forEach { node ->
                    val task = node.taskWithDetails.task
                    val category = node.taskWithDetails.category
                    val catColor = category?.colorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                    val isStart = node.nodeType == TimelineNodeType.START
                    val typeAccent = if (isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
                    val isFocused = focusedTaskId == task.id
                    val countdown = UrgencyCalculator.formatCountdown(
                        targetMillis = node.timestampMillis,
                        nowMillis = nowMillis,
                        nodeType = node.nodeType,
                        isCompleted = task.isCompleted
                    )
                    val urgencyColor = when (node.urgency) {
                        TaskUrgency.COMPLETED -> waveColors.completedMutedColor
                        TaskUrgency.OVERDUE -> waveColors.overdueColor
                        TaskUrgency.CRITICAL -> waveColors.deadlineNodeColor
                        TaskUrgency.IN_PROGRESS -> waveColors.inProgressColor
                        TaskUrgency.SOON -> waveColors.soonColor
                        TaskUrgency.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Surface(
                        onClick = {
                            onDismiss()
                            onOpenTaskDetail(task.id)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isFocused) {
                            catColor.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                        },
                        border = BorderStroke(
                            width = if (isFocused) 1.4.dp else 1.dp,
                            color = if (isFocused) catColor else waveColors.cardBorder.copy(alpha = 0.7f)
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            // Semantic Check Circle
                            Surface(
                                onClick = { onToggleComplete(task.id, task.isCompleted) },
                                shape = CircleShape,
                                color = if (task.isCompleted) waveColors.startNodeColor else Color.Transparent,
                                border = BorderStroke(
                                    1.4.dp,
                                    if (task.isCompleted) waveColors.startNodeColor else catColor.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier.size(22.dp)
                            ) {
                                if (task.isCompleted) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "已完成",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Canvas(modifier = Modifier.size(6.5.dp)) {
                                        if (isStart) {
                                            drawCircle(color = typeAccent)
                                        } else {
                                            val half = size.minDimension / 2f
                                            drawPath(
                                                path = Path().apply {
                                                    moveTo(center.x, center.y - half)
                                                    lineTo(center.x + half, center.y)
                                                    lineTo(center.x, center.y + half)
                                                    lineTo(center.x - half, center.y)
                                                    close()
                                                },
                                                color = typeAccent
                                            )
                                        }
                                    }
                                    Text(
                                        text = node.nodeType.shortLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = typeAccent
                                    )
                                    if (node.isPaired) {
                                        Icon(
                                            imageVector = Icons.Rounded.Link,
                                            contentDescription = "起止相连",
                                            tint = catColor,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                    if (category != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(catColor)
                                        )
                                        Text(
                                            text = category.name,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                )

                                Text(
                                    text = countdown,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = urgencyColor,
                                    maxLines = 1
                                )
                            }

                            if (node.isPaired) {
                                Surface(
                                    onClick = {
                                        onFocusTask(task.id)
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isFocused) catColor else catColor.copy(alpha = 0.14f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CenterFocusStrong,
                                            contentDescription = "聚焦星桥",
                                            tint = if (isFocused) Color.White else catColor,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (isFocused) "已聚焦" else "聚焦",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = if (isFocused) Color.White else catColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
