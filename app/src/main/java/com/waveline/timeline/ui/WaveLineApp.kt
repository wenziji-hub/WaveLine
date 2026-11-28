package com.waveline.timeline.ui

import android.Manifest
import android.content.res.Configuration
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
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
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val waveColors = LocalWaveLineColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val timelineUiState by viewModel.timelineUiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val completedTasks by viewModel.completedTasks.collectAsStateWithLifecycle()
    val archivedTasks by viewModel.archivedTasks.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val detailTaskId by viewModel.detailTaskId.collectAsStateWithLifecycle()
    val newTaskDraft by viewModel.newTaskDraft.collectAsStateWithLifecycle()
    val editTaskDraft by viewModel.editTaskDraft.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val pendingJumpRequest by viewModel.pendingJumpRequest.collectAsStateWithLifecycle()
    val hasUpdateBadge = updateState is UpdateUiState.Available || updateState is UpdateUiState.ReadyToInstall
    val hasPendingNewDraft = newTaskDraft != null && selectedTab != AppTab.CATEGORIES

    var showTaskEditor by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskWithDetails?>(null) }
    var showCategoryEditor by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var dismissTimelinePanelsSignal by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* User decision reflected live on SettingsScreen */ }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppResumed()
    }

    val activeDetailTask = remember(detailTaskId, timelineUiState.allTimelineTasks, archivedTasks) {
        val targetId = detailTaskId ?: return@remember null
        timelineUiState.allTimelineTasks.firstOrNull { it.task.id == targetId }
            ?: archivedTasks.firstOrNull { it.task.id == targetId }
    }

    val onQuickAdd: () -> Unit = {
        dismissTimelinePanelsSignal++
        if (selectedTab == AppTab.CATEGORIES) {
            editingCategory = null
            showCategoryEditor = true
        } else {
            editingTask = null
            showTaskEditor = true
        }
    }

    // Root Surface ensures LocalContentColor is ALWAYS properly themed in both Light & Dark Mode!
    Surface(
        color = waveColors.canvasBackgroundBottom,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val tabContent: @Composable (Modifier) -> Unit = { contentMod ->
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                    label = "main_tab_transition",
                    modifier = contentMod
                ) { tab ->
                    when (tab) {
                        AppTab.TIMELINE -> {
                            TimelineScreen(
                                uiState = timelineUiState,
                                isDeviceLandscape = isLandscape,
                                dismissPanelsSignal = dismissTimelinePanelsSignal,
                                scrollToNowSignal = viewModel.scrollToNowSignal,
                                scrollToXSignal = viewModel.scrollToXSignal,
                                pendingJumpRequest = pendingJumpRequest,
                                onConsumeJumpRequest = viewModel::consumeJumpRequest,
                                onSelectCategory = viewModel::selectCategoryFilter,
                                onToggleIsolateCategory = viewModel::setFilterIsolate,
                                onSelectCurveStyle = viewModel::setCurveStyle,
                                onSelectOrientationMode = viewModel::setOrientationMode,
                                onToggleSpatial3D = viewModel::toggleSpatial3DMode,
                                onToggleLayoutMode = viewModel::setLayoutMode,
                                onSelectTimeScale = viewModel::setTimeScale,
                                onToggleShowCompleted = viewModel::setShowCompleted,
                                onToggleProximityPopOut = viewModel::setProximityPopOutCards,
                                onToggle3DGyroParallax = viewModel::setEnable3DGyroParallax,
                                onToggle3DFloatingArches = viewModel::setShow3DFloatingArches,
                                onScrollToNow = viewModel::requestScrollToNow,
                                onJumpToNode = viewModel::requestJumpToNode,
                                onJumpToTask = { taskId, nodeType ->
                                    viewModel.requestJumpToTask(taskId = taskId, nodeType = nodeType, focusTask = false, popCard = true)
                                },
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
                                onSelectOrientationMode = viewModel::setOrientationMode,
                                onSelectLayoutMode = viewModel::setLayoutMode,
                                onToggleShowCompleted = viewModel::setShowCompleted,
                                onToggleProximityPopOut = viewModel::setProximityPopOutCards,
                                onToggle3DFloatingArches = viewModel::setShow3DFloatingArches,
                                onToggle3DGyroParallax = viewModel::setEnable3DGyroParallax,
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
            }

            if (isLandscape) {
                // LANDSCAPE ADAPTIVE LAYOUT: Vertical Obsidian Floating Rail on LEFT -> frees +70dp vertical wave height!
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(waveColors.canvasBackgroundTop)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    dismissTimelinePanelsSignal++
                                }
                            }
                            .padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = waveColors.dockSurface,
                            border = BorderStroke(1.dp, waveColors.dockBorder),
                            shadowElevation = 10.dp
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 6.dp)
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val icon = tabIcon(tab)
                                    LandscapeRailTab(
                                        selected = selectedTab == tab,
                                        icon = icon,
                                        label = tab.label,
                                        showBadgeDot = tab == AppTab.SETTINGS && hasUpdateBadge,
                                        onClick = {
                                            dismissTimelinePanelsSignal++
                                            viewModel.selectTab(tab)
                                        }
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .width(20.dp)
                                        .height(1.dp)
                                        .background(waveColors.dockBorder)
                                )
                                Box(modifier = Modifier.size(36.dp)) {
                                    Surface(
                                        onClick = onQuickAdd,
                                        shape = CircleShape,
                                        color = waveColors.dockActionBg,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = "快速添加",
                                                tint = waveColors.dockActionFg,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    if (hasPendingNewDraft) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(waveColors.dockSurface)
                                                .padding(1.5.dp)
                                                .clip(CircleShape)
                                                .background(waveColors.soonColor)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    tabContent(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .navigationBarsPadding()
                    )
                }
            } else {
                // PORTRAIT LAYOUT: Non-overlapping Column with centered Obsidian Floating Island Dock below
                Column(modifier = Modifier.fillMaxSize()) {
                    tabContent(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(waveColors.canvasBackgroundBottom)
                            .navigationBarsPadding()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    dismissTimelinePanelsSignal++
                                }
                            }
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
                                    val icon = tabIcon(tab)
                                    ObsidianIslandTab(
                                        selected = selectedTab == tab,
                                        icon = icon,
                                        label = tab.label,
                                        showBadgeDot = tab == AppTab.SETTINGS && hasUpdateBadge,
                                        onClick = {
                                            dismissTimelinePanelsSignal++
                                            viewModel.selectTab(tab)
                                        }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .width(1.dp)
                                        .height(20.dp)
                                        .background(waveColors.dockBorder)
                                )

                                Box(modifier = Modifier.size(38.dp)) {
                                    Surface(
                                        onClick = onQuickAdd,
                                        shape = CircleShape,
                                        color = waveColors.dockActionBg,
                                        modifier = Modifier.fillMaxSize()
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
                                    if (hasPendingNewDraft) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(waveColors.dockSurface)
                                                .padding(1.5.dp)
                                                .clip(CircleShape)
                                                .background(waveColors.soonColor)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Snackbar positioned cleanly
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (isLandscape) 12.dp else 70.dp, start = 16.dp, end = 16.dp)
            )
        }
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
                viewModel.closeTaskDetail()
                viewModel.requestJumpToTask(
                    taskId = detailItem.task.id,
                    nodeType = null,
                    focusTask = true,
                    popCard = true
                )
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

    // Add / Edit Task Modal Bottom Sheet (with auto-persisted draft cache)
    if (showTaskEditor) {
        val currentEditing = editingTask
        val matchingDraft = if (currentEditing == null) {
            newTaskDraft
        } else {
            editTaskDraft?.takeIf { it.editingTaskId == currentEditing.task.id }
        }
        TaskEditorSheet(
            editingTask = currentEditing,
            initialDraft = matchingDraft,
            categories = categories,
            defaultStartReminderMinutes = preferences.defaultStartReminderMinutes,
            defaultDeadlineReminderMinutes = preferences.defaultDeadlineReminderMinutes,
            onDraftChanged = viewModel::cacheTaskDraft,
            onClearDraft = { viewModel.clearTaskDraft(currentEditing?.task?.id) },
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

    // GitHub Remote Update Dialog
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

private fun tabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.TIMELINE -> Icons.Rounded.Timeline
    AppTab.CATEGORIES -> Icons.Rounded.Category
    AppTab.ARCHIVE -> Icons.Rounded.Inventory2
    AppTab.SETTINGS -> Icons.Rounded.Palette
}

@Composable
private fun LandscapeRailTab(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    showBadgeDot: Boolean,
    onClick: () -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val pillBg by animateColorAsState(
        targetValue = if (selected) waveColors.dockActiveBg else Color.Transparent,
        animationSpec = tween(220),
        label = "rail_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) waveColors.dockActiveFg else waveColors.dockInactiveFg,
        animationSpec = tween(220),
        label = "rail_fg"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "rail_scale"
    )

    Surface(
        shape = CircleShape,
        color = pillBg,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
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
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(waveColors.deadlineNodeColor)
                    )
                }
            }
        }
    }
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
