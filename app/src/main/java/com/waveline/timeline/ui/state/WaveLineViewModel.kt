package com.waveline.timeline.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.waveline.timeline.BuildConfig
import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.preferences.UserPreferencesRepository
import com.waveline.timeline.data.repository.WaveLineRepository
import com.waveline.timeline.di.AppContainer
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.AppThemePalette
import com.waveline.timeline.domain.model.TaskEditorDraft
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.ThemeMode
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.TimelineOrientationMode
import com.waveline.timeline.domain.model.TimelineStats
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.UserPreferences
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveTimelineLayout
import com.waveline.timeline.notification.ReminderScheduler
import com.waveline.timeline.update.GitHubUpdateManager
import com.waveline.timeline.update.RemoteReleaseInfo
import com.waveline.timeline.update.UpdateUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    TIMELINE("时间线"),
    CATEGORIES("分类"),
    ARCHIVE("归档"),
    SETTINGS("外观")
}

data class TimelineUiState(
    val layout: WaveTimelineLayout = WaveLayoutEngine.buildLayout(
        tasks = emptyList(),
        nowMillis = System.currentTimeMillis(),
        layoutMode = TimelineLayoutMode.PEAK_TROUGH,
        timeScale = TimeScale.DAY,
        selectedCategoryId = null,
        isolateCategory = false,
        showCompleted = true
    ),
    val allTimelineTasks: List<TaskWithDetails> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val selectedCategoryId: Long? = null,
    val focusedTaskId: Long? = null,
    val nowMillis: Long = System.currentTimeMillis(),
    val stats: TimelineStats = TimelineStats(),
    val preferences: UserPreferences = UserPreferences()
)

class WaveLineViewModel(
    private val repository: WaveLineRepository,
    private val preferencesRepository: UserPreferencesRepository,
    val reminderScheduler: ReminderScheduler,
    private val updateManager: GitHubUpdateManager
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(AppTab.TIMELINE)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _selectedCategoryId = MutableStateFlow<Long?>(null)
    val selectedCategoryId: StateFlow<Long?> = _selectedCategoryId.asStateFlow()

    private val _focusedTaskId = MutableStateFlow<Long?>(null)
    val focusedTaskId: StateFlow<Long?> = _focusedTaskId.asStateFlow()

    private val _detailTaskId = MutableStateFlow<Long?>(null)
    val detailTaskId: StateFlow<Long?> = _detailTaskId.asStateFlow()

    private val _newTaskDraft = MutableStateFlow<TaskEditorDraft?>(null)
    val newTaskDraft: StateFlow<TaskEditorDraft?> = _newTaskDraft.asStateFlow()

    private val _editTaskDraft = MutableStateFlow<TaskEditorDraft?>(null)
    val editTaskDraft: StateFlow<TaskEditorDraft?> = _editTaskDraft.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private var downloadJob: Job? = null
    private var lastAutoCheckAtMillis: Long = 0L

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _scrollToNowSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val scrollToNowSignal: SharedFlow<Unit> = _scrollToNowSignal.asSharedFlow()

    private val _scrollToXSignal = MutableSharedFlow<Float>(extraBufferCapacity = 4)
    val scrollToXSignal: SharedFlow<Float> = _scrollToXSignal.asSharedFlow()

    private val nowTickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(15_000L)
        }
    }

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = UserPreferences()
    )

    val categories: StateFlow<List<CategoryEntity>> = repository.categoriesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    val completedTasks: StateFlow<List<TaskWithDetails>> = repository.completedTasksFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    val archivedTasks: StateFlow<List<TaskWithDetails>> = repository.archivedTasksFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    private val filterBundleFlow = combine(
        _selectedCategoryId,
        _focusedTaskId,
        nowTickerFlow
    ) { categoryId, focusedId, now ->
        Triple(categoryId, focusedId, now)
    }

    val timelineUiState: StateFlow<TimelineUiState> = combine(
        repository.timelineTasksFlow,
        categories,
        preferences,
        filterBundleFlow
    ) { tasks, categoryList, prefs, (selectedCatId, focusedId, nowMillis) ->
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = nowMillis,
            layoutMode = prefs.layoutMode,
            timeScale = prefs.timeScale,
            selectedCategoryId = selectedCatId,
            isolateCategory = prefs.filterIsolateCategory,
            showCompleted = prefs.showCompletedOnTimeline,
            focusedTaskId = focusedId
        )

        val activeTasks = tasks.filter { !it.task.isCompleted }
        val urgencies = activeTasks.map { UrgencyCalculator.evaluateTaskUrgency(it.task, nowMillis) }
        val stats = TimelineStats(
            activeCount = activeTasks.size,
            inProgressCount = urgencies.count { it == TaskUrgency.IN_PROGRESS },
            urgentCount = urgencies.count { it == TaskUrgency.CRITICAL },
            overdueCount = urgencies.count { it == TaskUrgency.OVERDUE }
        )

        TimelineUiState(
            layout = layout,
            allTimelineTasks = tasks,
            categories = categoryList,
            selectedCategoryId = selectedCatId,
            focusedTaskId = focusedId,
            nowMillis = nowMillis,
            stats = stats,
            preferences = prefs
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = TimelineUiState()
        )

    init {
        viewModelScope.launch {
            preferencesRepository.migrateDefaultCurveToOrganicHillsOnce()
            repository.ensureSeedDataIfFirstLaunch()
        }
        viewModelScope.launch {
            val savedNew = preferencesRepository.newTaskDraftFlow.first()
            if (_newTaskDraft.value == null && savedNew != null) {
                _newTaskDraft.value = savedNew
            }
            val savedEdit = preferencesRepository.editTaskDraftFlow.first()
            if (_editTaskDraft.value == null && savedEdit != null) {
                _editTaskDraft.value = savedEdit
            }
        }
        viewModelScope.launch {
            delay(350L)
            checkForUpdates(manual = false)
        }
    }

    fun onAppResumed() {
        val current = _updateState.value
        if (current is UpdateUiState.Downloading ||
            current is UpdateUiState.ReadyToInstall ||
            current is UpdateUiState.Checking
        ) {
            return
        }
        if (current is UpdateUiState.Available && current.release.isMandatory) {
            if (!current.showDialog) {
                _updateState.value = current.copy(showDialog = true)
            }
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastAutoCheckAtMillis >= 3 * 60_000L) {
            checkForUpdates(manual = false)
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectCategoryFilter(categoryId: Long?) {
        _selectedCategoryId.value = if (_selectedCategoryId.value == categoryId) null else categoryId
    }

    fun jumpToCategoryOnTimeline(categoryId: Long) {
        _selectedCategoryId.value = categoryId
        _selectedTab.value = AppTab.TIMELINE
    }

    fun setFocusedTask(taskId: Long?) {
        _focusedTaskId.value = if (_focusedTaskId.value == taskId) null else taskId
    }

    fun openTaskDetail(taskId: Long) {
        _detailTaskId.value = taskId
    }

    fun closeTaskDetail() {
        _detailTaskId.value = null
    }

    fun openTaskFromDeepLink(taskId: Long) {
        _selectedTab.value = AppTab.TIMELINE
        _focusedTaskId.value = taskId
        _detailTaskId.value = taskId
    }

    fun requestScrollToNow() {
        _scrollToNowSignal.tryEmit(Unit)
    }

    fun requestJumpToNode(xDp: Float, focusTaskId: Long? = null) {
        if (focusTaskId != null) {
            _focusedTaskId.value = focusTaskId
        }
        _scrollToXSignal.tryEmit(xDp)
    }

    fun cacheTaskDraft(draft: TaskEditorDraft) {
        if (draft.editingTaskId == null) {
            _newTaskDraft.value = draft
            viewModelScope.launch { preferencesRepository.saveNewTaskDraft(draft) }
        } else {
            _editTaskDraft.value = draft
            viewModelScope.launch { preferencesRepository.saveEditTaskDraft(draft) }
        }
    }

    fun clearTaskDraft(editingTaskId: Long?) {
        if (editingTaskId == null) {
            _newTaskDraft.value = null
            viewModelScope.launch { preferencesRepository.saveNewTaskDraft(null) }
        } else if (_editTaskDraft.value?.editingTaskId == editingTaskId) {
            _editTaskDraft.value = null
            viewModelScope.launch { preferencesRepository.saveEditTaskDraft(null) }
        }
    }

    fun saveTask(
        taskId: Long?,
        title: String,
        notes: String,
        categoryId: Long?,
        startTimeMillis: Long?,
        deadlineMillis: Long?,
        startReminderMinutes: Int?,
        deadlineReminderMinutes: Int?,
        subtasks: List<Pair<String, Boolean>>,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                repository.saveTask(
                    taskId = taskId,
                    title = title,
                    notes = notes,
                    categoryId = categoryId,
                    startTimeMillis = startTimeMillis,
                    deadlineMillis = deadlineMillis,
                    startReminderMinutes = startReminderMinutes,
                    deadlineReminderMinutes = deadlineReminderMinutes,
                    subtasks = subtasks
                )
            }.onSuccess {
                clearTaskDraft(taskId)
                _snackbarMessages.tryEmit(if (taskId == null) "已添加到波浪时间线" else "已更新节点信息")
                onSuccess()
            }.onFailure { error ->
                _snackbarMessages.tryEmit(error.message ?: "保存失败，请检查时间设置")
            }
        }
    }

    fun toggleTaskCompleted(taskId: Long, currentlyCompleted: Boolean) {
        viewModelScope.launch {
            repository.setTaskCompleted(taskId, !currentlyCompleted)
            _snackbarMessages.tryEmit(if (!currentlyCompleted) "已完成该事项" else "已恢复为待办")
        }
    }

    fun archiveTask(taskId: Long) {
        viewModelScope.launch {
            repository.setTaskArchived(taskId, true)
            if (_detailTaskId.value == taskId) _detailTaskId.value = null
            if (_focusedTaskId.value == taskId) _focusedTaskId.value = null
            _snackbarMessages.tryEmit("已归档，可在「归档」页随时找回")
        }
    }

    fun restoreArchivedTask(taskId: Long) {
        viewModelScope.launch {
            repository.setTaskArchived(taskId, false)
            _snackbarMessages.tryEmit("已恢复到波浪时间线")
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
            clearTaskDraft(taskId)
            if (_detailTaskId.value == taskId) _detailTaskId.value = null
            if (_focusedTaskId.value == taskId) _focusedTaskId.value = null
            _snackbarMessages.tryEmit("已永久删除该事项")
        }
    }

    fun clearArchivedTasks() {
        viewModelScope.launch {
            repository.clearArchivedTasks()
            _snackbarMessages.tryEmit("已清空所有归档记录")
        }
    }

    fun toggleSubtask(subtaskId: Long, currentlyDone: Boolean) {
        viewModelScope.launch {
            repository.toggleSubtaskDone(subtaskId, !currentlyDone)
        }
    }

    fun addSubtask(taskId: Long, title: String) {
        viewModelScope.launch {
            repository.addSubtask(taskId, title)
        }
    }

    fun deleteSubtask(subtaskId: Long) {
        viewModelScope.launch {
            repository.deleteSubtask(subtaskId)
        }
    }

    fun saveCategory(
        categoryId: Long?,
        name: String,
        colorHex: Long,
        iconKey: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                repository.saveCategory(categoryId, name, colorHex, iconKey)
            }.onSuccess {
                _snackbarMessages.tryEmit(if (categoryId == null) "已创建分类「$name」" else "已更新分类")
                onSuccess()
            }.onFailure { error ->
                _snackbarMessages.tryEmit(error.message ?: "保存分类失败")
            }
        }
    }

    fun deleteCategory(categoryId: Long) {
        viewModelScope.launch {
            if (_selectedCategoryId.value == categoryId) {
                _selectedCategoryId.value = null
            }
            repository.deleteCategory(categoryId)
            _snackbarMessages.tryEmit("已删除分类（原事项保留为未分类）")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setPalette(palette: AppThemePalette) {
        viewModelScope.launch { preferencesRepository.setPalette(palette) }
    }

    fun setCurveStyle(style: WaveCurveStyle) {
        viewModelScope.launch { preferencesRepository.setCurveStyle(style) }
    }

    fun setOrientationMode(mode: TimelineOrientationMode) {
        viewModelScope.launch { preferencesRepository.setOrientationMode(mode) }
    }

    fun setLayoutMode(mode: TimelineLayoutMode) {
        viewModelScope.launch { preferencesRepository.setLayoutMode(mode) }
    }

    fun setTimeScale(scale: TimeScale) {
        viewModelScope.launch { preferencesRepository.setTimeScale(scale) }
    }

    fun setShowCompleted(show: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowCompletedOnTimeline(show) }
    }

    fun setFilterIsolate(isolate: Boolean) {
        viewModelScope.launch { preferencesRepository.setFilterIsolateCategory(isolate) }
    }

    fun setDefaultStartReminder(minutes: Int?) {
        viewModelScope.launch { preferencesRepository.setDefaultStartReminder(minutes) }
    }

    fun setDefaultDeadlineReminder(minutes: Int?) {
        viewModelScope.launch { preferencesRepository.setDefaultDeadlineReminder(minutes) }
    }

    fun setGithubRepo(repo: String) {
        viewModelScope.launch {
            preferencesRepository.setGithubRepo(repo)
            _snackbarMessages.tryEmit("已保存更新仓库设置")
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoCheckUpdates(enabled) }
    }

    fun setUpdateMirrorPrefix(prefix: String) {
        viewModelScope.launch { preferencesRepository.setUpdateMirrorPrefix(prefix) }
    }

    fun checkForUpdates(manual: Boolean) {
        if (_updateState.value is UpdateUiState.Downloading) return
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            if (!manual && !prefs.autoCheckUpdates) return@launch
            lastAutoCheckAtMillis = System.currentTimeMillis()
            if (manual) {
                _updateState.value = UpdateUiState.Checking
            }
            when (val result = updateManager.checkLatestRelease(prefs.githubRepo, BuildConfig.VERSION_NAME)) {
                is GitHubUpdateManager.CheckResult.NewVersion -> {
                    val release = result.release
                    // Mandatory updates ALWAYS push the update window automatically and cannot be skipped
                    val shouldPopDialog = manual || release.isMandatory || release.tagName != prefs.ignoredUpdateTag
                    _updateState.value = UpdateUiState.Available(
                        release = release,
                        showDialog = shouldPopDialog
                    )
                }
                is GitHubUpdateManager.CheckResult.AlreadyLatest -> {
                    _updateState.value = UpdateUiState.UpToDate(System.currentTimeMillis())
                    if (manual) {
                        _snackbarMessages.tryEmit("当前已是最新版本 (v${BuildConfig.VERSION_NAME})")
                    }
                }
                is GitHubUpdateManager.CheckResult.Failure -> {
                    if (manual) {
                        _updateState.value = UpdateUiState.Error(
                            message = result.message,
                            fallbackUrl = result.fallbackUrl,
                            showDialog = true,
                            pendingRelease = null
                        )
                    } else if (_updateState.value is UpdateUiState.Checking) {
                        _updateState.value = UpdateUiState.Idle
                    }
                }
            }
        }
    }

    fun reopenAvailableUpdateDialog() {
        val current = _updateState.value
        if (current is UpdateUiState.Available) {
            _updateState.value = current.copy(showDialog = true)
        } else {
            checkForUpdates(manual = true)
        }
    }

    fun startDownloadUpdate(release: RemoteReleaseInfo) {
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            _updateState.value = UpdateUiState.Downloading(
                release = release,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes
            )
            val result = updateManager.downloadApk(
                release = release,
                mirrorPrefix = prefs.updateMirrorPrefix,
                onProgress = { downloaded, total ->
                    _updateState.value = UpdateUiState.Downloading(
                        release = release,
                        downloadedBytes = downloaded,
                        totalBytes = total
                    )
                }
            )
            result.onSuccess { apkFile ->
                _updateState.value = UpdateUiState.ReadyToInstall(
                    release = release,
                    apkFilePath = apkFile.absolutePath
                )
            }.onFailure { err ->
                if (err is CancellationException) {
                    _updateState.value = UpdateUiState.Available(
                        release = release,
                        showDialog = release.isMandatory
                    )
                } else {
                    _updateState.value = UpdateUiState.Error(
                        message = err.message ?: "下载更新失败，请切换加速线路重试或用浏览器下载",
                        fallbackUrl = release.htmlUrl,
                        showDialog = true,
                        pendingRelease = release
                    )
                }
            }
        }
    }

    fun cancelDownloadUpdate() {
        downloadJob?.cancel()
        downloadJob = null
        val current = _updateState.value
        if (current is UpdateUiState.Downloading) {
            _updateState.value = UpdateUiState.Available(
                release = current.release,
                showDialog = current.release.isMandatory
            )
            _snackbarMessages.tryEmit("已取消下载")
        }
    }

    fun dismissUpdateDialog() {
        when (val current = _updateState.value) {
            is UpdateUiState.Available -> {
                if (!current.release.isMandatory) {
                    _updateState.value = current.copy(showDialog = false)
                }
            }
            is UpdateUiState.Error -> {
                val pending = current.pendingRelease
                if (pending != null && pending.isMandatory) {
                    _updateState.value = UpdateUiState.Available(release = pending, showDialog = true)
                } else {
                    _updateState.value = current.copy(showDialog = false)
                }
            }
            is UpdateUiState.ReadyToInstall -> {
                if (!current.release.isMandatory) {
                    _updateState.value = UpdateUiState.Available(
                        release = current.release,
                        showDialog = false
                    )
                }
            }
            else -> Unit
        }
    }

    fun ignoreUpdateVersion(tagName: String) {
        viewModelScope.launch {
            preferencesRepository.setIgnoredUpdateTag(tagName)
            dismissUpdateDialog()
            _snackbarMessages.tryEmit("已跳过 $tagName，可在「外观」页随时手动检查")
        }
    }

    fun resetDemoData() {
        viewModelScope.launch {
            _selectedCategoryId.value = null
            _focusedTaskId.value = null
            _detailTaskId.value = null
            repository.resetDemoData()
            _snackbarMessages.tryEmit("已重置示例时间线数据")
            requestScrollToNow()
        }
    }

    fun showMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WaveLineViewModel(
                        repository = container.repository,
                        preferencesRepository = container.preferencesRepository,
                        reminderScheduler = container.reminderScheduler,
                        updateManager = container.updateManager
                    ) as T
                }
            }
        }
    }
}
