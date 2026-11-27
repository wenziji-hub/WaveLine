package com.waveline.timeline.data.repository

import com.waveline.timeline.data.local.dao.CategoryDao
import com.waveline.timeline.data.local.dao.TaskDao
import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.SubtaskEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.data.preferences.UserPreferencesRepository
import com.waveline.timeline.notification.ReminderScheduler
import kotlinx.coroutines.flow.Flow

class WaveLineRepository(
    private val categoryDao: CategoryDao,
    private val taskDao: TaskDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val reminderScheduler: ReminderScheduler
) {
    val categoriesFlow: Flow<List<CategoryEntity>> = categoryDao.observeAll()
    val timelineTasksFlow: Flow<List<TaskWithDetails>> = taskDao.observeTimelineTasks()
    val completedTasksFlow: Flow<List<TaskWithDetails>> = taskDao.observeCompletedTasks()
    val archivedTasksFlow: Flow<List<TaskWithDetails>> = taskDao.observeArchivedTasks()

    fun observeTaskById(taskId: Long): Flow<TaskWithDetails?> = taskDao.observeTaskById(taskId)

    suspend fun ensureSeedDataIfFirstLaunch() {
        val alreadySeeded = preferencesRepository.hasSeededOnce()
        val hasCategories = categoryDao.count() > 0
        if (!alreadySeeded && !hasCategories) {
            seedDemoWorkspace()
            preferencesRepository.markSeeded()
        }
    }

    suspend fun resetDemoData() {
        val existingTasks = taskDao.getActiveTasksForReminders()
        existingTasks.forEach { reminderScheduler.cancelReminders(it.task.id) }
        taskDao.clearAllTasks()
        categoryDao.getAll().forEach { categoryDao.delete(it) }
        seedDemoWorkspace()
        preferencesRepository.markSeeded()
    }

    private suspend fun seedDemoWorkspace() {
        val now = System.currentTimeMillis()
        val hour = 3_600_000L
        val minute = 60_000L

        val defaultCategories = listOf(
            CategoryEntity(name = "工作", colorHex = 0xFF38BDF8L, iconKey = "work", sortOrder = 0, createdAtMillis = now),
            CategoryEntity(name = "学习", colorHex = 0xFFA78BFAL, iconKey = "school", sortOrder = 1, createdAtMillis = now),
            CategoryEntity(name = "生活", colorHex = 0xFFFB923CL, iconKey = "home", sortOrder = 2, createdAtMillis = now),
            CategoryEntity(name = "健康", colorHex = 0xFF34D399L, iconKey = "fitness", sortOrder = 3, createdAtMillis = now),
            CategoryEntity(name = "创作", colorHex = 0xFFF472B6L, iconKey = "palette", sortOrder = 4, createdAtMillis = now)
        )
        val ids = categoryDao.insertAll(defaultCategories)
        val workId = ids.getOrNull(0)
        val studyId = ids.getOrNull(1)
        val lifeId = ids.getOrNull(2)
        val healthId = ids.getOrNull(3)
        val createId = ids.getOrNull(4)

        // 1. Both Start & Deadline (Currently IN PROGRESS -> glowing live colored arc along the wave)
        saveTask(
            taskId = null,
            title = "曲流时间线交互打磨",
            notes = "重点验证横向波浪曲线在波峰与波谷上的卡片排布，以及跨时段彩色连接弧。",
            categoryId = createId,
            startTimeMillis = now - 90 * minute,
            deadlineMillis = now + 3 * hour + 30 * minute,
            startReminderMinutes = 15,
            deadlineReminderMinutes = 30,
            subtasks = listOf(
                "确认开始节点与截止节点视觉形状" to true,
                "调优波浪路径发光渐变" to true,
                "测试暗黑模式四套配色" to false
            )
        )

        // 2. Deadline ONLY (Urgent DDL -> diamond node with pulsing halo!)
        saveTask(
            taskId = null,
            title = "提交产品需求评审文档",
            notes = "导出最终版 PDF 并同步到项目群，确认接口字段无遗漏。",
            categoryId = workId,
            startTimeMillis = null,
            deadlineMillis = now + 2 * hour + 10 * minute,
            startReminderMinutes = null,
            deadlineReminderMinutes = 30,
            subtasks = listOf(
                "核对时间节点边界条件" to true,
                "上传评审附件" to false
            )
        )

        // 3. Start ONLY (Round circle start node)
        saveTask(
            taskId = null,
            title = "傍晚 5 公里慢跑",
            notes = "带好心率表，跑后拉伸 10 分钟。",
            categoryId = healthId,
            startTimeMillis = now + 5 * hour,
            deadlineMillis = null,
            startReminderMinutes = 15,
            deadlineReminderMinutes = null,
            subtasks = emptyList()
        )

        // 4. Both Start & Deadline (Upcoming span tomorrow)
        saveTask(
            taskId = null,
            title = "Kotlin Compose Canvas 深度研读",
            notes = "系统整理 Path 贝塞尔采样与自定义触摸命中算法。",
            categoryId = studyId,
            startTimeMillis = now + 18 * hour,
            deadlineMillis = now + 24 * hour,
            startReminderMinutes = 15,
            deadlineReminderMinutes = 60,
            subtasks = listOf(
                "阅读 Compose DrawScope 源码" to false,
                "整理手势冲突处理笔记" to false
            )
        )

        // 5. Deadline ONLY (Later life errand)
        saveTask(
            taskId = null,
            title = "缴纳本月水电与宽带费用",
            notes = "可在支付宝生活缴费中一键续费。",
            categoryId = lifeId,
            startTimeMillis = null,
            deadlineMillis = now + 32 * hour,
            startReminderMinutes = null,
            deadlineReminderMinutes = 60,
            subtasks = emptyList()
        )

        // 6. Long-span multi-week project (demonstrates Long-Horizon tracking strip + Portal Bridges!)
        saveTask(
            taskId = null,
            title = "季度个人作品集重塑",
            notes = "跨度超过一周的长期目标：自动归入顶部「长周期追踪条」与星门传送弧，不挤占日常星桥空间。",
            categoryId = createId,
            startTimeMillis = now - 2 * 24 * hour,
            deadlineMillis = now + 10 * 24 * hour,
            startReminderMinutes = null,
            deadlineReminderMinutes = 1440,
            subtasks = listOf(
                "梳理核心项目案例结构" to true,
                "录制交互演示视频" to false,
                "上线个人展示站点" to false
            )
        )

        // 7. Start ONLY (Completed historical node before now)
        val pastId = saveTask(
            taskId = null,
            title = "晨间灵感速记与日程规划",
            notes = "整理今日核心 3 件事并排入波浪曲线。",
            categoryId = workId,
            startTimeMillis = now - 4 * hour,
            deadlineMillis = null,
            startReminderMinutes = null,
            deadlineReminderMinutes = null,
            subtasks = listOf("列出今日优先级" to true)
        )
        setTaskCompleted(pastId, true)
    }

    suspend fun saveCategory(
        categoryId: Long?,
        name: String,
        colorHex: Long,
        iconKey: String
    ): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "分类名称不能为空" }
        val existing = categoryId?.let { categoryDao.getById(it) }
        return if (existing != null) {
            categoryDao.update(
                existing.copy(
                    name = trimmed,
                    colorHex = colorHex,
                    iconKey = iconKey
                )
            )
            existing.id
        } else {
            val order = categoryDao.count()
            categoryDao.insert(
                CategoryEntity(
                    name = trimmed,
                    colorHex = colorHex,
                    iconKey = iconKey,
                    sortOrder = order
                )
            )
        }
    }

    suspend fun deleteCategory(categoryId: Long) {
        categoryDao.deleteById(categoryId)
    }

    suspend fun saveTask(
        taskId: Long?,
        title: String,
        notes: String,
        categoryId: Long?,
        startTimeMillis: Long?,
        deadlineMillis: Long?,
        startReminderMinutes: Int?,
        deadlineReminderMinutes: Int?,
        subtasks: List<Pair<String, Boolean>>
    ): Long {
        val trimmedTitle = title.trim()
        require(trimmedTitle.isNotEmpty()) { "事项标题不能为空" }
        require(startTimeMillis != null || deadlineMillis != null) {
            "请至少设置开始时间或截止时间"
        }
        if (startTimeMillis != null && deadlineMillis != null) {
            require(deadlineMillis >= startTimeMillis) {
                "截止时间不能早于开始时间"
            }
        }

        val now = System.currentTimeMillis()
        val existing = taskId?.let { taskDao.getTaskById(it)?.task }
        val savedId = if (existing != null) {
            taskDao.updateTask(
                existing.copy(
                    title = trimmedTitle,
                    notes = notes.trim(),
                    categoryId = categoryId,
                    startTimeMillis = startTimeMillis,
                    deadlineMillis = deadlineMillis,
                    startReminderMinutesBefore = if (startTimeMillis != null) startReminderMinutes else null,
                    deadlineReminderMinutesBefore = if (deadlineMillis != null) deadlineReminderMinutes else null,
                    updatedAtMillis = now
                )
            )
            existing.id
        } else {
            taskDao.insertTask(
                TimelineTaskEntity(
                    title = trimmedTitle,
                    notes = notes.trim(),
                    categoryId = categoryId,
                    startTimeMillis = startTimeMillis,
                    deadlineMillis = deadlineMillis,
                    startReminderMinutesBefore = if (startTimeMillis != null) startReminderMinutes else null,
                    deadlineReminderMinutesBefore = if (deadlineMillis != null) deadlineReminderMinutes else null,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
        }

        taskDao.replaceSubtasks(savedId, subtasks)
        taskDao.getTaskById(savedId)?.let { reminderScheduler.syncReminders(it) }
        return savedId
    }

    suspend fun setTaskCompleted(taskId: Long, completed: Boolean) {
        val now = System.currentTimeMillis()
        taskDao.setCompleted(
            taskId = taskId,
            completed = completed,
            completedAt = if (completed) now else null,
            now = now
        )
        if (completed) {
            reminderScheduler.cancelReminders(taskId)
        } else {
            taskDao.getTaskById(taskId)?.let { reminderScheduler.syncReminders(it) }
        }
    }

    suspend fun setTaskArchived(taskId: Long, archived: Boolean) {
        val now = System.currentTimeMillis()
        taskDao.setArchived(taskId = taskId, archived = archived, now = now)
        if (archived) {
            reminderScheduler.cancelReminders(taskId)
        } else {
            taskDao.getTaskById(taskId)?.let { reminderScheduler.syncReminders(it) }
        }
    }

    suspend fun deleteTask(taskId: Long) {
        reminderScheduler.cancelReminders(taskId)
        taskDao.deleteTaskById(taskId)
    }

    suspend fun clearArchivedTasks() {
        taskDao.clearArchivedTasks()
    }

    suspend fun toggleSubtaskDone(subtaskId: Long, isDone: Boolean) {
        taskDao.setSubtaskDone(subtaskId, isDone)
    }

    suspend fun addSubtask(taskId: Long, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        val existingCount = taskDao.getTaskById(taskId)?.subtasks?.size ?: 0
        taskDao.insertSubtask(
            SubtaskEntity(
                taskId = taskId,
                title = trimmed,
                isDone = false,
                sortOrder = existingCount
            )
        )
    }

    suspend fun deleteSubtask(subtaskId: Long) {
        taskDao.deleteSubtaskById(subtaskId)
    }

    suspend fun rescheduleAllActiveReminders() {
        taskDao.getActiveTasksForReminders().forEach { reminderScheduler.syncReminders(it) }
    }
}
