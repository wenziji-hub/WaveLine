package com.waveline.timeline.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskTimeMode
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.domain.model.TaskEditorDraft
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private enum class EditingTimeTarget { START, DEADLINE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    editingTask: TaskWithDetails?,
    initialDraft: TaskEditorDraft? = null,
    categories: List<CategoryEntity>,
    defaultStartReminderMinutes: Int?,
    defaultDeadlineReminderMinutes: Int?,
    onDraftChanged: (TaskEditorDraft) -> Unit = {},
    onClearDraft: () -> Unit = {},
    onDismiss: () -> Unit,
    onRequestCreateCategory: () -> Unit,
    onSave: (
        taskId: Long?,
        title: String,
        notes: String,
        categoryId: Long?,
        startTimeMillis: Long?,
        deadlineMillis: Long?,
        startReminderMinutes: Int?,
        deadlineReminderMinutes: Int?,
        subtasks: List<Pair<String, Boolean>>
    ) -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zoneId = ZoneId.systemDefault()
    val editorKey = editingTask?.task?.id ?: -1L

    fun computeRoundedNowMillis(): Long {
        val dt = LocalDateTime.now(zoneId).withSecond(0).withNano(0)
        val roundedMin = ((dt.minute / 15) + 1) * 15
        return dt.withMinute(0).plusMinutes(roundedMin.toLong()).atZone(zoneId).toInstant().toEpochMilli()
    }

    fun buildBaselineDraft(baseNowMillis: Long): TaskEditorDraft {
        val defaultStart = editingTask?.task?.startTimeMillis ?: baseNowMillis
        val defaultDeadline = editingTask?.task?.deadlineMillis ?: (defaultStart + 2 * 3_600_000L)
        return TaskEditorDraft(
            editingTaskId = editingTask?.task?.id,
            title = editingTask?.task?.title.orEmpty(),
            notes = editingTask?.task?.notes.orEmpty(),
            categoryId = editingTask?.task?.categoryId ?: categories.firstOrNull()?.id,
            timeMode = editingTask?.timeMode ?: TaskTimeMode.SPAN_BOTH,
            startTimeMillis = defaultStart,
            deadlineMillis = defaultDeadline,
            startReminderMinutes = if (editingTask != null) editingTask.task.startReminderMinutesBefore else defaultStartReminderMinutes,
            deadlineReminderMinutes = if (editingTask != null) editingTask.task.deadlineReminderMinutesBefore else defaultDeadlineReminderMinutes,
            subtasks = editingTask?.sortedSubtasks?.map { it.title to it.isDone } ?: emptyList(),
            newSubtaskInput = ""
        )
    }

    // Snapshot initial draft ONCE on sheet open so live caching never resets active typing/selections
    val restoredAtOpen = remember(editorKey) { initialDraft }
    var baselineDraft by remember(editorKey) { mutableStateOf(buildBaselineDraft(computeRoundedNowMillis())) }
    val seedDraft = remember(editorKey) {
        if (restoredAtOpen != null) {
            val validCatId = restoredAtOpen.categoryId?.takeIf { id -> categories.any { it.id == id } }
                ?: if (restoredAtOpen.categoryId == null) null else categories.firstOrNull()?.id
            restoredAtOpen.copy(categoryId = validCatId)
        } else {
            baselineDraft
        }
    }

    var title by remember(editorKey) { mutableStateOf(seedDraft.title) }
    var notes by remember(editorKey) { mutableStateOf(seedDraft.notes) }
    var selectedCategoryId by remember(editorKey) { mutableStateOf(seedDraft.categoryId) }
    var timeMode by remember(editorKey) { mutableStateOf(seedDraft.timeMode) }
    var startTimeMillis by remember(editorKey) { mutableStateOf(seedDraft.startTimeMillis) }
    var deadlineMillis by remember(editorKey) { mutableStateOf(seedDraft.deadlineMillis) }
    var startReminder by remember(editorKey) { mutableStateOf(seedDraft.startReminderMinutes) }
    var deadlineReminder by remember(editorKey) { mutableStateOf(seedDraft.deadlineReminderMinutes) }
    val subtasks = remember(editorKey) {
        mutableStateListOf<Pair<String, Boolean>>().apply { addAll(seedDraft.subtasks) }
    }
    var newSubtaskInput by remember(editorKey) { mutableStateOf(seedDraft.newSubtaskInput) }

    var hasCachedDraft by remember(editorKey) { mutableStateOf(restoredAtOpen != null) }
    var wasRestoredFromCache by remember(editorKey) { mutableStateOf(restoredAtOpen != null) }
    var suppressDraftOnExit by remember(editorKey) { mutableStateOf(false) }

    var activeDateTarget by remember { mutableStateOf<EditingTimeTarget?>(null) }
    var activeTimeTarget by remember { mutableStateOf<EditingTimeTarget?>(null) }

    val currentSubtasksSnapshot = subtasks.toList()
    val currentDraft = TaskEditorDraft(
        editingTaskId = editingTask?.task?.id,
        title = title,
        notes = notes,
        categoryId = selectedCategoryId,
        timeMode = timeMode,
        startTimeMillis = startTimeMillis,
        deadlineMillis = deadlineMillis,
        startReminderMinutes = startReminder,
        deadlineReminderMinutes = deadlineReminder,
        subtasks = currentSubtasksSnapshot,
        newSubtaskInput = newSubtaskInput
    )
    val isModifiedFromBaseline = !currentDraft.hasSameFormContent(baselineDraft)
    val showDraftBar = hasCachedDraft || isModifiedFromBaseline

    // Live auto-cache on EVERY form edit so accidental swipe-down, back press, or process kill never loses input!
    val latestCurrentDraft by rememberUpdatedState(currentDraft)
    val latestShouldPersist by rememberUpdatedState(!suppressDraftOnExit && (hasCachedDraft || isModifiedFromBaseline))
    val latestOnDraftChanged by rememberUpdatedState(onDraftChanged)

    LaunchedEffect(currentDraft) {
        if (!suppressDraftOnExit && (hasCachedDraft || isModifiedFromBaseline)) {
            hasCachedDraft = true
            latestOnDraftChanged(currentDraft.copy(updatedAtMillis = System.currentTimeMillis()))
        }
    }

    DisposableEffect(editorKey) {
        onDispose {
            if (latestShouldPersist) {
                latestOnDraftChanged(latestCurrentDraft.copy(updatedAtMillis = System.currentTimeMillis()))
            }
        }
    }

    fun resetToFreshBaseline() {
        val fresh = buildBaselineDraft(computeRoundedNowMillis())
        baselineDraft = fresh
        title = fresh.title
        notes = fresh.notes
        selectedCategoryId = fresh.categoryId
        timeMode = fresh.timeMode
        startTimeMillis = fresh.startTimeMillis
        deadlineMillis = fresh.deadlineMillis
        startReminder = fresh.startReminderMinutes
        deadlineReminder = fresh.deadlineReminderMinutes
        subtasks.clear()
        subtasks.addAll(fresh.subtasks)
        newSubtaskInput = ""
        hasCachedDraft = false
        wasRestoredFromCache = false
        onClearDraft()
    }

    val effectiveStart = if (timeMode != TaskTimeMode.DEADLINE_ONLY) startTimeMillis else null
    val effectiveDeadline = if (timeMode != TaskTimeMode.START_ONLY) deadlineMillis else null
    val hasInvalidRange = effectiveStart != null && effectiveDeadline != null && effectiveDeadline < effectiveStart
    val canSave = title.trim().isNotEmpty() && !hasInvalidRange

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (editingTask == null) "记录时间节点" else "编辑时间节点",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭")
                }
            }

            // Sleek Auto-Cache Draft Indicator + 1-Tap Reset Bar
            if (showDraftBar) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = when {
                                    editingTask == null && wasRestoredFromCache -> "已恢复上次未完成设置"
                                    editingTask == null -> "已自动缓存设置，误滑退出不丢失"
                                    wasRestoredFromCache -> "已恢复上次未保存修改"
                                    else -> "修改已自动缓存，误滑退出不丢失"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(onClick = { resetToFreshBaseline() }) {
                            Text(
                                text = if (editingTask == null) "清空重填" else "还原原值",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Title Field
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("要做的事情 *") },
                placeholder = { Text("例如：提交需求评审、晚间慢跑、准备答辩") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Time Node Type Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "时间节点类型",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeModeOptionCard(
                        selected = timeMode == TaskTimeMode.START_ONLY,
                        title = "仅开始",
                        subtitle = "圆形节点",
                        accentColor = waveColors.startNodeColor,
                        isDiamond = false,
                        isSpan = false,
                        onClick = { timeMode = TaskTimeMode.START_ONLY },
                        modifier = Modifier.weight(1f)
                    )
                    TimeModeOptionCard(
                        selected = timeMode == TaskTimeMode.SPAN_BOTH,
                        title = "起止弧线",
                        subtitle = "双点连接",
                        accentColor = MaterialTheme.colorScheme.primary,
                        isDiamond = false,
                        isSpan = true,
                        onClick = {
                            timeMode = TaskTimeMode.SPAN_BOTH
                            if (deadlineMillis < startTimeMillis) {
                                deadlineMillis = startTimeMillis + 2 * 3_600_000L
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    TimeModeOptionCard(
                        selected = timeMode == TaskTimeMode.DEADLINE_ONLY,
                        title = "仅截止",
                        subtitle = "菱形 DDL",
                        accentColor = waveColors.deadlineNodeColor,
                        isDiamond = true,
                        isSpan = false,
                        onClick = { timeMode = TaskTimeMode.DEADLINE_ONLY },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Start Time Card
            if (timeMode != TaskTimeMode.DEADLINE_ONLY) {
                TimeEditorCard(
                    title = "开始时间",
                    accentColor = waveColors.startNodeColor,
                    isDiamond = false,
                    timestampMillis = startTimeMillis,
                    reminderMinutes = startReminder,
                    onPickDate = { activeDateTarget = EditingTimeTarget.START },
                    onPickTime = { activeTimeTarget = EditingTimeTarget.START },
                    onQuickAdjust = { deltaMillis ->
                        startTimeMillis = System.currentTimeMillis() + deltaMillis
                        if (timeMode == TaskTimeMode.SPAN_BOTH && deadlineMillis < startTimeMillis) {
                            deadlineMillis = startTimeMillis + 2 * 3_600_000L
                        }
                    },
                    onReminderSelected = { startReminder = it }
                )
            }

            // Deadline Time Card
            if (timeMode != TaskTimeMode.START_ONLY) {
                TimeEditorCard(
                    title = "截止时间 (DDL)",
                    accentColor = waveColors.deadlineNodeColor,
                    isDiamond = true,
                    timestampMillis = deadlineMillis,
                    reminderMinutes = deadlineReminder,
                    onPickDate = { activeDateTarget = EditingTimeTarget.DEADLINE },
                    onPickTime = { activeTimeTarget = EditingTimeTarget.DEADLINE },
                    onQuickAdjust = { deltaMillis ->
                        val base = if (timeMode == TaskTimeMode.SPAN_BOTH) startTimeMillis else System.currentTimeMillis()
                        deadlineMillis = base + deltaMillis
                    },
                    onReminderSelected = { deadlineReminder = it }
                )
            }

            // Validation helper if deadline < start
            if (hasInvalidRange) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = waveColors.overdueColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, waveColors.overdueColor.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "截止时间不能早于开始时间",
                            style = MaterialTheme.typography.bodySmall,
                            color = waveColors.overdueColor,
                            fontWeight = FontWeight.Medium
                        )
                        TextButton(onClick = { deadlineMillis = startTimeMillis + 3_600_000L }) {
                            Text("设为+1小时")
                        }
                    }
                }
            } else if (timeMode == TaskTimeMode.SPAN_BOTH) {
                val spanText = UrgencyCalculator.formatSpanDuration(startTimeMillis, deadlineMillis)
                Text(
                    text = "持续跨度：$spanText（将在波浪曲线上绘制专属彩色连接弧）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Category Selection
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "所属分类",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { category ->
                        val catColor = Color(category.colorHex)
                        val selected = selectedCategoryId == category.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedCategoryId = if (selected) null else category.id
                            },
                            label = { Text(category.name) },
                            leadingIcon = {
                                Icon(
                                    imageVector = CategoryIconMapper.iconForKey(category.iconKey),
                                    contentDescription = null,
                                    tint = if (selected) catColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = catColor.copy(alpha = 0.18f),
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                selectedBorderColor = catColor
                            )
                        )
                    }
                    OutlinedButton(
                        onClick = onRequestCreateCategory,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("新建分类")
                    }
                }
            }

            // Subtasks Checklist Editor
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "子步骤清单（可选）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                subtasks.forEachIndexed { index, (subTitle, done) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = done,
                            onCheckedChange = { checked -> subtasks[index] = subTitle to checked }
                        )
                        Text(
                            text = subTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { subtasks.removeAt(index) }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "移除子步骤",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newSubtaskInput,
                        onValueChange = { newSubtaskInput = it },
                        placeholder = { Text("输入子步骤并点右侧添加") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable {
                                val trimmed = newSubtaskInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    subtasks.add(trimmed to false)
                                    newSubtaskInput = ""
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "添加子步骤",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("备注与详情") },
                placeholder = { Text("记录关键要点、地点或参考资料...") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Save Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        suppressDraftOnExit = true
                        onSave(
                            editingTask?.task?.id,
                            title,
                            notes,
                            selectedCategoryId,
                            effectiveStart,
                            effectiveDeadline,
                            if (effectiveStart != null) startReminder else null,
                            if (effectiveDeadline != null) deadlineReminder else null,
                            subtasks.toList()
                        )
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.6f)
                ) {
                    Text(if (editingTask == null) "加入曲线时间线" else "保存修改")
                }
            }
        }
    }

    // Native Material 3 DatePickerDialog (UTC-safe local date conversion!)
    activeDateTarget?.let { target ->
        val currentMillis = if (target == EditingTimeTarget.START) startTimeMillis else deadlineMillis
        val currentZoned = Instant.ofEpochMilli(currentMillis).atZone(zoneId)
        val initialUtcDateMillis = currentZoned.toLocalDate()
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcDateMillis)

        DatePickerDialog(
            onDismissRequest = { activeDateTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedUtc = datePickerState.selectedDateMillis
                        if (selectedUtc != null) {
                            val pickedDate: LocalDate = Instant.ofEpochMilli(selectedUtc)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val combinedMillis = LocalDateTime.of(pickedDate, currentZoned.toLocalTime())
                                .atZone(zoneId)
                                .toInstant()
                                .toEpochMilli()
                            if (target == EditingTimeTarget.START) {
                                startTimeMillis = combinedMillis
                            } else {
                                deadlineMillis = combinedMillis
                            }
                        }
                        activeDateTarget = null
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDateTarget = null }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Native Material 3 TimePicker Dialog
    activeTimeTarget?.let { target ->
        val currentMillis = if (target == EditingTimeTarget.START) startTimeMillis else deadlineMillis
        val currentZoned = Instant.ofEpochMilli(currentMillis).atZone(zoneId)
        val timePickerState = rememberTimePickerState(
            initialHour = currentZoned.hour,
            initialMinute = currentZoned.minute,
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { activeTimeTarget = null },
            title = {
                Text(if (target == EditingTimeTarget.START) "选择开始时刻" else "选择截止时刻")
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updatedTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        val combinedMillis = LocalDateTime.of(currentZoned.toLocalDate(), updatedTime)
                            .atZone(zoneId)
                            .toInstant()
                            .toEpochMilli()
                        if (target == EditingTimeTarget.START) {
                            startTimeMillis = combinedMillis
                        } else {
                            deadlineMillis = combinedMillis
                        }
                        activeTimeTarget = null
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTimeTarget = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun TimeModeOptionCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    accentColor: Color,
    isDiamond: Boolean,
    isSpan: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Canvas(modifier = Modifier.height(14.dp).width(34.dp)) {
                val cy = size.height / 2f
                when {
                    isSpan -> {
                        drawLine(
                            color = accentColor,
                            start = androidx.compose.ui.geometry.Offset(6.dp.toPx(), cy),
                            end = androidx.compose.ui.geometry.Offset(size.width - 6.dp.toPx(), cy),
                            strokeWidth = 2.6.dp.toPx()
                        )
                        drawCircle(
                            color = waveColors.startNodeColor,
                            radius = 4.5.dp.toPx(),
                            center = androidx.compose.ui.geometry.Offset(6.dp.toPx(), cy)
                        )
                        val rx = size.width - 6.dp.toPx()
                        val d = 5.dp.toPx()
                        drawPath(
                            path = Path().apply {
                                moveTo(rx, cy - d)
                                lineTo(rx + d, cy)
                                lineTo(rx, cy + d)
                                lineTo(rx - d, cy)
                                close()
                            },
                            color = waveColors.deadlineNodeColor
                        )
                    }
                    isDiamond -> {
                        val cx = size.width / 2f
                        val d = 5.5.dp.toPx()
                        drawPath(
                            path = Path().apply {
                                moveTo(cx, cy - d)
                                lineTo(cx + d, cy)
                                lineTo(cx, cy + d)
                                lineTo(cx - d, cy)
                                close()
                            },
                            color = accentColor
                        )
                    }
                    else -> {
                        drawCircle(
                            color = accentColor,
                            radius = 5.dp.toPx(),
                            center = androidx.compose.ui.geometry.Offset(size.width / 2f, cy)
                        )
                    }
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TimeEditorCard(
    title: String,
    accentColor: Color,
    isDiamond: Boolean,
    timestampMillis: Long,
    reminderMinutes: Int?,
    onPickDate: () -> Unit,
    onPickTime: () -> Unit,
    onQuickAdjust: (Long) -> Unit,
    onReminderSelected: (Int?) -> Unit
) {
    val zoneId = ZoneId.systemDefault()
    val zoned = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
    val dateLabel = "${zoned.year}/${zoned.monthValue.toString().padStart(2, '0')}/${zoned.dayOfMonth.toString().padStart(2, '0')}"
    val timeLabel = "${zoned.hour.toString().padStart(2, '0')}:${zoned.minute.toString().padStart(2, '0')}"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = accentColor.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    if (isDiamond) {
                        val half = size.minDimension / 2f
                        drawPath(
                            path = Path().apply {
                                moveTo(center.x, center.y - half)
                                lineTo(center.x + half, center.y)
                                lineTo(center.x, center.y + half)
                                lineTo(center.x - half, center.y)
                                close()
                            },
                            color = accentColor
                        )
                    } else {
                        drawCircle(color = accentColor)
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }

            // Date + Time buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onPickDate,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(1.25f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CalendarMonth,
                            contentDescription = "选择日期",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(text = dateLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }

                Surface(
                    onClick = onPickTime,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Schedule,
                            contentDescription = "选择时刻",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(text = timeLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // Quick offset shortcuts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val quickPresets = listOf(
                    "+30分" to 30 * 60_000L,
                    "+1小时" to 3_600_000L,
                    "+3小时" to 3 * 3_600_000L,
                    "+1天" to 24 * 3_600_000L
                )
                quickPresets.forEach { (label, delta) ->
                    Surface(
                        onClick = { onQuickAdjust(delta) },
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Reminder selector strip
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "推送提醒：${UrgencyCalculator.formatReminderLead(reminderMinutes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UrgencyCalculator.reminderPresetOptions.forEach { (mins, label) ->
                        val selected = reminderMinutes == mins
                        FilterChip(
                            selected = selected,
                            onClick = { onReminderSelected(mins) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.16f),
                                selectedLabelColor = accentColor
                            )
                        )
                    }
                }
            }
        }
    }
}
