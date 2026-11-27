package com.waveline.timeline.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.waveline.timeline.data.local.entity.SubtaskEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Transaction
    @Query("SELECT * FROM timeline_tasks WHERE isArchived = 0 ORDER BY COALESCE(startTimeMillis, deadlineMillis) ASC")
    fun observeTimelineTasks(): Flow<List<TaskWithDetails>>

    @Transaction
    @Query("SELECT * FROM timeline_tasks WHERE isCompleted = 1 AND isArchived = 0 ORDER BY completedAtMillis DESC, updatedAtMillis DESC")
    fun observeCompletedTasks(): Flow<List<TaskWithDetails>>

    @Transaction
    @Query("SELECT * FROM timeline_tasks WHERE isArchived = 1 ORDER BY updatedAtMillis DESC")
    fun observeArchivedTasks(): Flow<List<TaskWithDetails>>

    @Transaction
    @Query("SELECT * FROM timeline_tasks WHERE id = :taskId LIMIT 1")
    fun observeTaskById(taskId: Long): Flow<TaskWithDetails?>

    @Transaction
    @Query("SELECT * FROM timeline_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: Long): TaskWithDetails?

    @Transaction
    @Query("SELECT * FROM timeline_tasks WHERE isCompleted = 0 AND isArchived = 0")
    suspend fun getActiveTasksForReminders(): List<TaskWithDetails>

    @Query("SELECT COUNT(*) FROM timeline_tasks")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TimelineTaskEntity): Long

    @Update
    suspend fun updateTask(task: TimelineTaskEntity)

    @Query("UPDATE timeline_tasks SET isCompleted = :completed, completedAtMillis = :completedAt, updatedAtMillis = :now WHERE id = :taskId")
    suspend fun setCompleted(taskId: Long, completed: Boolean, completedAt: Long?, now: Long)

    @Query("UPDATE timeline_tasks SET isArchived = :archived, updatedAtMillis = :now WHERE id = :taskId")
    suspend fun setArchived(taskId: Long, archived: Boolean, now: Long)

    @Query("DELETE FROM timeline_tasks WHERE id = :taskId")
    suspend fun deleteTaskById(taskId: Long)

    @Query("DELETE FROM timeline_tasks WHERE isArchived = 1")
    suspend fun clearArchivedTasks()

    @Query("DELETE FROM timeline_tasks")
    suspend fun clearAllTasks()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtasks(subtasks: List<SubtaskEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtask(subtask: SubtaskEntity): Long

    @Query("UPDATE subtasks SET isDone = :isDone WHERE id = :subtaskId")
    suspend fun setSubtaskDone(subtaskId: Long, isDone: Boolean)

    @Query("DELETE FROM subtasks WHERE id = :subtaskId")
    suspend fun deleteSubtaskById(subtaskId: Long)

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    suspend fun deleteSubtasksForTask(taskId: Long)

    @Transaction
    suspend fun replaceSubtasks(taskId: Long, titles: List<Pair<String, Boolean>>) {
        deleteSubtasksForTask(taskId)
        val entities = titles.mapIndexedNotNull { index, (rawTitle, done) ->
            val trimmed = rawTitle.trim()
            if (trimmed.isEmpty()) null
            else SubtaskEntity(
                taskId = taskId,
                title = trimmed,
                isDone = done,
                sortOrder = index
            )
        }
        if (entities.isNotEmpty()) {
            insertSubtasks(entities)
        }
    }
}
