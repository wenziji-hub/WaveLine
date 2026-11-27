package com.waveline.timeline.domain.model

import com.waveline.timeline.data.local.entity.TaskTimeMode

/**
 * Lossless persisted draft snapshot for the "设置时间节点" (TaskEditorSheet) modal.
 * Protects all user selections against accidental swipe-down dismissal, back navigation,
 * orientation changes, or full app process termination.
 */
data class TaskEditorDraft(
    val editingTaskId: Long? = null,
    val title: String = "",
    val notes: String = "",
    val categoryId: Long? = null,
    val timeMode: TaskTimeMode = TaskTimeMode.SPAN_BOTH,
    val startTimeMillis: Long = 0L,
    val deadlineMillis: Long = 0L,
    val startReminderMinutes: Int? = null,
    val deadlineReminderMinutes: Int? = null,
    val subtasks: List<Pair<String, Boolean>> = emptyList(),
    val newSubtaskInput: String = "",
    val updatedAtMillis: Long = 0L
) {
    /** Compares all user-editable form fields, ignoring [updatedAtMillis]. */
    fun hasSameFormContent(other: TaskEditorDraft): Boolean {
        return editingTaskId == other.editingTaskId &&
            title == other.title &&
            notes == other.notes &&
            categoryId == other.categoryId &&
            timeMode == other.timeMode &&
            startTimeMillis == other.startTimeMillis &&
            deadlineMillis == other.deadlineMillis &&
            startReminderMinutes == other.startReminderMinutes &&
            deadlineReminderMinutes == other.deadlineReminderMinutes &&
            subtasks == other.subtasks &&
            newSubtaskInput == other.newSubtaskInput
    }

    /**
     * Pure-Kotlin length-prefixed encoding: 100% lossless for any Unicode, Chinese, emoji,
     * newline, or punctuation character, with zero Android JSON dependency for JVM unit tests.
     */
    fun encode(): String {
        val sb = StringBuilder(256)
        fun appendToken(value: String) {
            sb.append(value.length).append(':').append(value)
        }
        appendToken(WIRE_VERSION)
        appendToken(editingTaskId?.toString().orEmpty())
        appendToken(title)
        appendToken(notes)
        appendToken(categoryId?.toString().orEmpty())
        appendToken(timeMode.name)
        appendToken(startTimeMillis.toString())
        appendToken(deadlineMillis.toString())
        appendToken(startReminderMinutes?.toString().orEmpty())
        appendToken(deadlineReminderMinutes?.toString().orEmpty())
        appendToken(newSubtaskInput)
        appendToken(updatedAtMillis.toString())
        appendToken(subtasks.size.toString())
        for ((subTitle, done) in subtasks) {
            appendToken(subTitle)
            appendToken(if (done) "1" else "0")
        }
        return sb.toString()
    }

    companion object {
        private const val WIRE_VERSION = "v1"

        fun decode(raw: String?): TaskEditorDraft? {
            if (raw.isNullOrEmpty()) return null
            return runCatching {
                var cursor = 0
                fun nextToken(): String {
                    val colonIdx = raw.indexOf(':', cursor)
                    require(colonIdx > cursor) { "Missing token length delimiter" }
                    val len = raw.substring(cursor, colonIdx).toInt()
                    require(len >= 0) { "Negative token length" }
                    val start = colonIdx + 1
                    val end = start + len
                    require(end <= raw.length) { "Truncated token" }
                    cursor = end
                    return raw.substring(start, end)
                }

                val version = nextToken()
                if (version != WIRE_VERSION) return null
                val editingTaskId = nextToken().takeIf { it.isNotEmpty() }?.toLong()
                val title = nextToken()
                val notes = nextToken()
                val categoryId = nextToken().takeIf { it.isNotEmpty() }?.toLong()
                val timeMode = runCatching { TaskTimeMode.valueOf(nextToken()) }.getOrDefault(TaskTimeMode.SPAN_BOTH)
                val startTimeMillis = nextToken().toLong()
                val deadlineMillis = nextToken().toLong()
                val startReminderMinutes = nextToken().takeIf { it.isNotEmpty() }?.toInt()
                val deadlineReminderMinutes = nextToken().takeIf { it.isNotEmpty() }?.toInt()
                val newSubtaskInput = nextToken()
                val updatedAtMillis = nextToken().toLong()
                val subtaskCount = nextToken().toInt().coerceIn(0, 500)
                val subtasks = ArrayList<Pair<String, Boolean>>(subtaskCount)
                repeat(subtaskCount) {
                    val st = nextToken()
                    val done = nextToken() == "1"
                    subtasks.add(st to done)
                }
                TaskEditorDraft(
                    editingTaskId = editingTaskId,
                    title = title,
                    notes = notes,
                    categoryId = categoryId,
                    timeMode = timeMode,
                    startTimeMillis = startTimeMillis,
                    deadlineMillis = deadlineMillis,
                    startReminderMinutes = startReminderMinutes,
                    deadlineReminderMinutes = deadlineReminderMinutes,
                    subtasks = subtasks,
                    newSubtaskInput = newSubtaskInput,
                    updatedAtMillis = updatedAtMillis
                )
            }.getOrNull()
        }
    }
}
