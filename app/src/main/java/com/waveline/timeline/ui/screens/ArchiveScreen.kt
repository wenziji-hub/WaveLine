package com.waveline.timeline.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.ui.components.CategoryIconMapper
import com.waveline.timeline.ui.theme.LocalWaveLineColors

@Composable
fun ArchiveScreen(
    completedTasks: List<TaskWithDetails>,
    archivedTasks: List<TaskWithDetails>,
    onOpenTaskDetail: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onArchiveTask: (Long) -> Unit,
    onRestoreTask: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearArchived: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    var selectedSegment by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val rawList = if (selectedSegment == 0) completedTasks else archivedTasks
    val filteredList = remember(rawList, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) rawList
        else rawList.filter {
            it.task.title.contains(q, ignoreCase = true) ||
                it.task.notes.contains(q, ignoreCase = true) ||
                (it.category?.name?.contains(q, ignoreCase = true) == true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(waveColors.canvasBackgroundTop)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "时间归档",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                if (selectedSegment == 1 && archivedTasks.isNotEmpty()) {
                    TextButton(onClick = { showClearConfirm = true }) {
                        Text("清空归档", color = waveColors.overdueColor)
                    }
                }
            }

            // Segmented switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SegmentTabButton(
                    selected = selectedSegment == 0,
                    label = "已完成 (${completedTasks.size})",
                    onClick = { selectedSegment = 0 },
                    modifier = Modifier.weight(1f)
                )
                SegmentTabButton(
                    selected = selectedSegment == 1,
                    label = "已归档 (${archivedTasks.size})",
                    onClick = { selectedSegment = 1 },
                    modifier = Modifier.weight(1f)
                )
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("搜索标题、备注或分类...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清除搜索")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (selectedSegment == 0) Icons.Rounded.CheckCircle else Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = if (selectedSegment == 0) "暂无已完成事项" else "归档箱是空的",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (selectedSegment == 0) {
                            "在波浪时间线上勾选完成的节点会汇总到这里。"
                        } else {
                            "在事项详情页点击「归档」可将旧记录移出曲线并安全留存。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredList, key = { it.task.id }) { item ->
                    ArchiveTaskCard(
                        item = item,
                        isArchivedView = selectedSegment == 1,
                        onClick = { onOpenTaskDetail(item.task.id) },
                        onReopenCompleted = { onToggleComplete(item.task.id, true) },
                        onArchive = { onArchiveTask(item.task.id) },
                        onRestore = { onRestoreTask(item.task.id) },
                        onDelete = { onDeleteTask(item.task.id) }
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空所有归档记录？") },
            text = { Text("此操作会永久删除已归档的全部 ${archivedTasks.size} 条记录，不可恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearArchived()
                        showClearConfirm = false
                    }
                ) {
                    Text("确认清空", color = waveColors.overdueColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun SegmentTabButton(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
        ),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 9.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun ArchiveTaskCard(
    item: TaskWithDetails,
    isArchivedView: Boolean,
    onClick: () -> Unit,
    onReopenCompleted: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val task = item.task
    val category = item.category
    val categoryColor = category?.colorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.primary

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = waveColors.cardSurface,
        border = BorderStroke(1.dp, waveColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (category != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = categoryColor.copy(alpha = 0.16f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = CategoryIconMapper.iconForKey(category.iconKey),
                                    contentDescription = null,
                                    tint = categoryColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = categoryColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (item.totalSubtaskCount > 0) {
                        Text(
                            text = "子步骤 ${item.completedSubtaskCount}/${item.totalSubtaskCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                task.completedAtMillis?.let { doneAt ->
                    Text(
                        text = "完成于 ${UrgencyCalculator.formatFullDateTime(doneAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = waveColors.startNodeColor
                    )
                }
            }

            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (task.notes.isNotBlank()) {
                Text(
                    text = task.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Original time metadata
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                task.startTimeMillis?.let { start ->
                    Text(
                        text = "开始 ${UrgencyCalculator.formatFullDateTime(start)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = waveColors.startNodeColor
                    )
                }
                task.deadlineMillis?.let { ddl ->
                    Text(
                        text = "截止 ${UrgencyCalculator.formatFullDateTime(ddl)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = waveColors.deadlineNodeColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isArchivedView) {
                    OutlinedButton(
                        onClick = onRestore,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Unarchive, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("恢复至时间线", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onDelete,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, waveColors.overdueColor.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "删除",
                            tint = waveColors.overdueColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onReopenCompleted,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("恢复待办", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onArchive,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("移入归档", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
