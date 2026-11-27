package com.waveline.timeline.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

enum class TaskTimeMode {
    START_ONLY,
    DEADLINE_ONLY,
    SPAN_BOTH
}

data class TaskWithDetails(
    @Embedded
    val task: TimelineTaskEntity,
    @Relation(
        parentColumn = "categoryId",
        entityColumn = "id"
    )
    val category: CategoryEntity?,
    @Relation(
        parentColumn = "id",
        entityColumn = "taskId"
    )
    val subtasks: List<SubtaskEntity> = emptyList()
) {
    val sortedSubtasks: List<SubtaskEntity>
        get() = subtasks.sortedBy { it.sortOrder }

    val timeMode: TaskTimeMode
        get() = when {
            task.startTimeMillis != null && task.deadlineMillis != null -> TaskTimeMode.SPAN_BOTH
            task.startTimeMillis != null -> TaskTimeMode.START_ONLY
            else -> TaskTimeMode.DEADLINE_ONLY
        }

    val completedSubtaskCount: Int
        get() = subtasks.count { it.isDone }

    val totalSubtaskCount: Int
        get() = subtasks.size
}
