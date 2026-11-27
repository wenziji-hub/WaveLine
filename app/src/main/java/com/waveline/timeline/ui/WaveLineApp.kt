package com.waveline.timeline.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.notification.NotificationHelper
import com.waveline.timeline.ui.components.CategoryEditorDialog
import com.waveline.timeline.ui.components.TaskDetailSheet
import com.waveline.timeline.ui.components.TaskEditorSheet
import com.waveline.timeline.ui.components.UpdateDialog
import com.waveline.timeline.ui.screens.ArchiveScreen
import com.waveline.timeline.ui.screens.CategoriesScreen
import com.waveline.timeline.ui.screens.SettingsScreen
import com.waveline.timeline.ui.screens.TimelineScreen
import com.waveline.timeline.ui.state.AppTab
import com.waveline.timeline.ui.state.WaveLineViewModel
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import com.waveline.timeline.update.UpdateUiState

@Composable
fun WaveLineApp(
    viewModel: WaveLineViewModel
) {
    val context = LocalContext.current
    val waveColors = LocalWaveLineColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val timelineUiState by viewModel.timelineUiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val completedTasks by viewModel.completedTasks.collectAsStateWithLifecycle()
    val archivedTasks by viewModel.archivedTasks.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val detailTaskId by viewModel.detailTaskId.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val hasUpdateBadge = updateState is UpdateUiState.Available || updateState is UpdateUiState.ReadyToInstall

    var showTaskEditor by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskWithDetails?>(null) }
    var showCategoryEditor by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* User decision reflected live on SettingsScreen */ }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Automatically check for newly published GitHub Releases when the user resumes the app
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppResumed()
    }

    val activeDetailTask = remember(detailTaskId, timelineUiState.allTimelineTasks, archivedTasks) {
        val targetId = detailTaskId ?: return@remember null
        timelineUiState.allTimelineTasks.firstOrNull { it.task.id == targetId }
            ?: archivedTasks.firstOrNull { it.task.id == targetId }
    }

    // Strict Non-Overlapping Column: Main Content strictly fills weight(1f), Compact Island Dock sits cleanly below!
    // ZERO cards or waves ever bleed or get covered behind the navigation dock!
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(waveColors.canvasBackgroundBottom)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "main_tab_transition",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { tab ->
                when (tab) {
                    AppTab.TIMELINE -> {
                        TimelineScreen(
                            uiState = timelineUiState,
                            scrollToNowSignal = viewModel.scrollToNowSignal,
                            onSelectCategory = viewModel::selectCategoryFilter,
                            onToggleIsolateCategory = viewModel::setFilterIsolate,
                            onSelectCurveStyle = viewModel::setCurveStyle,
                            onToggleLayoutMode = viewModel::setLayoutMode,
                            onSelectTimeScale = viewModel::setTimeScale,
                            onToggleShowCompleted = viewModel::setShowCompleted,
                            onScrollToNow = viewModel::requestScrollToNow,
                            onOpenTaskDetail = viewModel::openTaskDetail,
                            onToggleFocusTask = viewModel::setFocusedTask,
                            onClearFocusTask = { viewModel.setFocusedTask(null) },
                            onToggleTaskComplete = viewModel::toggleTaskCompleted,
                            onAddNewTask = {
                                editingTask = null
                                showTaskEditor = true
                            }
                        )
                    }

                    AppTab.CATEGORIES -> {
                        CategoriesScreen(
                            categories = categories,
                            timelineTasks = timelineUiState.allTimelineTasks,
                            nowMillis = timelineUiState.nowMillis,
                            onCategoryClick = viewModel::jumpToCategoryOnTimeline,
                            onCreateCategory = {
                                editingCategory = null
                                showCategoryEditor = true
                            },
                            onEditCategory = { category ->
                                editingCategory = category
                                showCategoryEditor = true
                            },
                            onDeleteCategory = viewModel::deleteCategory
                        )
                    }

                    AppTab.ARCHIVE -> {
                        ArchiveScreen(
                            completedTasks = completedTasks,
                            archivedTasks = archivedTasks,
                            onOpenTaskDetail = viewModel::openTaskDetail,
                            onToggleComplete = viewModel::toggleTaskCompleted,
                            onArchiveTask = viewModel::archiveTask,
                            onRestoreTask = viewModel::restoreArchivedTask,
                            onDeleteTask = viewModel::deleteTask,
                            onClearArchived = viewModel::clearArchivedTasks
                        )
                    }

                    AppTab.SETTINGS -> {
                        SettingsScreen(
                            preferences = preferences,
                            reminderScheduler = viewModel.reminderScheduler,
                            updateState = updateState,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onSelectPalette = viewModel::setPalette,
                            onSelectCurveStyle = viewModel::setCurveStyle,
                            onSelectLayoutMode = viewModel::setLayoutMode,
                            onToggleShowCompleted = viewModel::setShowCompleted,
                            onSelectDefaultStartReminder = viewModel::setDefaultStartReminder,
                            onSelectDefaultDeadlineReminder = viewModel::setDefaultDeadlineReminder,
                            onSaveGithubRepo = viewModel::setGithubRepo,
                            onToggleAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                            onSaveUpdateMirror = viewModel::setUpdateMirrorPrefix,
                            onCheckUpdatesNow = { viewModel.checkForUpdates(manual = true) },
                            onOpenAvailableUpdate = viewModel::reopenAvailableUpdateDialog,
                            onResetDemoData = viewModel::resetDemoData,
                            onShowMessage = viewModel::showMessage
                        )
                    }
                }
            }

            // Compact Centered High-Contrast Floating Island Dock (replaces stretched old Android bottom bar!)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(waveColors.canvasBackgroundBottom)
                    .navigationBarsPadding()
                    .padding(top = 6.dp, bottom = 10.dp, start = 16.dp, end = 16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = waveColors.dockSurface,
                    border = BorderStroke(1.dp, waveColors.dockBorder),
                    shadowElevation = 12.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                    ) {
                        AppTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            val icon = when (tab) {
                                AppTab.TIMELINE -> Icons.Rounded.Timeline
                                AppTab.CATEGORIES -> Icons.Rounded.Category
                                AppTab.ARCHIVE -> Icons.Rounded.Inventory2
                                AppTab.SETTINGS -> Icons.Rounded.Palette
                            }
                            ObsidianIslandTab(
                                selected = isSelected,
                                icon = icon,
                                label = tab.label,
                                showBadgeDot = tab == AppTab.SETTINGS && hasUpdateBadge,
                                onClick = { viewModel.selectTab(tab) }
                            )
                        }

                        // Subtle divider + integrated quick-add button nested right inside the island!
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .width(1.dp)
                                .height(20.dp)
                                .background(waveColors.dockBorder)
                        )

                        Surface(
                            onClick = {
                                if (selectedTab == AppTab.CATEGORIES) {
                                    editingCategory = null
                                    showCategoryEditor = true
                                } else {
                                    editingTask = null
                                    showTaskEditor = true
                                }
                            },
                            shape = CircleShape,
                            color = waveColors.dockActionBg,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = if (selectedTab == AppTab.CATEGORIES) "新建分类" else "记录时间节点",
                                    tint = waveColors.dockActionFg,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Snackbar hovers cleanly above the compact dock
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 70.dp, start = 16.dp, end = 16.dp)
        )
    }

    // Detail Bottom Sheet
    activeDetailTask?.let { detailItem ->
        TaskDetailSheet(
            taskWithDetails = detailItem,
            nowMillis = timelineUiState.nowMillis,
            onDismiss = viewModel::closeTaskDetail,
            onEdit = {
                editingTask = detailItem
                viewModel.closeTaskDetail()
                showTaskEditor = true
            },
            onFocusOnWave = {
                viewModel.selectTab(AppTab.TIMELINE)
                viewModel.setFocusedTask(detailItem.task.id)
                viewModel.closeTaskDetail()
            },
            onToggleComplete = {
                viewModel.toggleTaskCompleted(detailItem.task.id, detailItem.task.isCompleted)
            },
            onArchiveToggle = {
                if (detailItem.task.isArchived) {
                    viewModel.restoreArchivedTask(detailItem.task.id)
                    viewModel.closeTaskDetail()
                } else {
                    viewModel.archiveTask(detailItem.task.id)
                }
            },
            onDelete = { viewModel.deleteTask(detailItem.task.id) },
            onToggleSubtask = viewModel::toggleSubtask,
            onAddSubtask = { title -> viewModel.addSubtask(detailItem.task.id, title) },
            onDeleteSubtask = viewModel::deleteSubtask
        )
    }

    // Add / Edit Task Modal Bottom Sheet
    if (showTaskEditor) {
        TaskEditorSheet(
            editingTask = editingTask,
            categories = categories,
            defaultStartReminderMinutes = preferences.defaultStartReminderMinutes,
            defaultDeadlineReminderMinutes = preferences.defaultDeadlineReminderMinutes,
            onDismiss = {
                showTaskEditor = false
                editingTask = null
            },
            onRequestCreateCategory = {
                editingCategory = null
                showCategoryEditor = true
            },
            onSave = { taskId, title, notes, categoryId, startMillis, deadlineMillis, startRem, deadlineRem, subtasks ->
                if ((startRem != null || deadlineRem != null) &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !NotificationHelper.hasNotificationPermission(context)
                ) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }

                viewModel.saveTask(
                    taskId = taskId,
                    title = title,
                    notes = notes,
                    categoryId = categoryId,
                    startTimeMillis = startMillis,
                    deadlineMillis = deadlineMillis,
                    startReminderMinutes = startRem,
                    deadlineReminderMinutes = deadlineRem,
                    subtasks = subtasks,
                    onSuccess = {
                        showTaskEditor = false
                        editingTask = null
                    }
                )
            }
        )
    }

    // Category Create / Edit Dialog
    if (showCategoryEditor) {
        CategoryEditorDialog(
            editingCategory = editingCategory,
            onDismiss = {
                showCategoryEditor = false
                editingCategory = null
            },
            onSave = { categoryId, name, colorHex, iconKey ->
                viewModel.saveCategory(
                    categoryId = categoryId,
                    name = name,
                    colorHex = colorHex,
                    iconKey = iconKey,
                    onSuccess = {
                        showCategoryEditor = false
                        editingCategory = null
                    }
                )
            }
        )
    }

    // GitHub Remote Update Dialog (Mandatory / Optional / Downloading / Ready to Install / Error)
    UpdateDialog(
        updateState = updateState,
        currentMirrorPrefix = preferences.updateMirrorPrefix,
        onSelectMirror = viewModel::setUpdateMirrorPrefix,
        onStartDownload = viewModel::startDownloadUpdate,
        onCancelDownload = viewModel::cancelDownloadUpdate,
        onDismiss = viewModel::dismissUpdateDialog,
        onIgnoreVersion = viewModel::ignoreUpdateVersion,
        onShowMessage = viewModel::showMessage
    )
}

@Composable
private fun ObsidianIslandTab(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    showBadgeDot: Boolean = false,
    onClick: () -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val pillBg by animateColorAsState(
        targetValue = if (selected) waveColors.dockActiveBg else Color.Transparent,
        animationSpec = tween(220),
        label = "island_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) waveColors.dockActiveFg else waveColors.dockInactiveFg,
        animationSpec = tween(220),
        label = "island_fg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "island_scale"
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = pillBg,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = if (selected) 12.dp else 10.dp, vertical = 9.dp)
        ) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = fgColor,
                    modifier = Modifier
                        .size(19.dp)
                        .scale(iconScale)
                )
                if (showBadgeDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(waveColors.deadlineNodeColor)
                    )
                }
            }
            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally(spring(dampingRatio = Spring.DampingRatioLowBouncy)) + fadeIn(),
                exit = shrinkHorizontally() + fadeOut()
            ) {
                Row {
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = fgColor
                    )
                }
            }
        }
    }
}
