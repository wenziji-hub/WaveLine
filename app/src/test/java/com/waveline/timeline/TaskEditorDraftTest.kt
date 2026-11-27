package com.waveline.timeline

import com.waveline.timeline.data.local.entity.TaskTimeMode
import com.waveline.timeline.domain.model.TaskEditorDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskEditorDraftTest {

    @Test
    fun encodeDecode_roundTripsComplexUnicodeSpecialCharsAndSubtasks() {
        val original = TaskEditorDraft(
            editingTaskId = null,
            title = "准备答辩: PPT|终版 🚀",
            notes = "第一行：核对数据\n第二行:\"引用\" & 10:30:00",
            categoryId = null, // Explicit user deselection
            timeMode = TaskTimeMode.SPAN_BOTH,
            startTimeMillis = 1_795_800_000_000L,
            deadlineMillis = 1_795_814_400_000L,
            startReminderMinutes = 15,
            deadlineReminderMinutes = null,
            subtasks = listOf(
                "整理大纲:1" to true,
                "演练计时\n含QA" to false,
                "" to false
            ),
            newSubtaskInput = "未点添加的半截子步骤:abc",
            updatedAtMillis = 1_795_799_123_456L
        )

        val encoded = original.encode()
        val decoded = TaskEditorDraft.decode(encoded)

        assertEquals(original, decoded)
    }

    @Test
    fun encodeDecode_preservesEditTaskIdAndDeadlineOnlyMode() {
        val original = TaskEditorDraft(
            editingTaskId = 42L,
            title = "缴纳本月水电",
            notes = "",
            categoryId = 3L,
            timeMode = TaskTimeMode.DEADLINE_ONLY,
            startTimeMillis = 1_795_800_000_000L,
            deadlineMillis = 1_795_886_400_000L,
            startReminderMinutes = null,
            deadlineReminderMinutes = 60,
            subtasks = emptyList(),
            newSubtaskInput = "",
            updatedAtMillis = 1_795_799_999_000L
        )

        assertEquals(original, TaskEditorDraft.decode(original.encode()))
    }

    @Test
    fun hasSameFormContent_ignoresUpdatedAt_andDetectsEveryFieldChange() {
        val base = TaskEditorDraft(
            editingTaskId = null,
            title = "晚间慢跑",
            notes = "公园 5km",
            categoryId = 2L,
            timeMode = TaskTimeMode.START_ONLY,
            startTimeMillis = 1_795_800_000_000L,
            deadlineMillis = 1_795_807_200_000L,
            startReminderMinutes = 10,
            deadlineReminderMinutes = 30,
            subtasks = listOf("热身" to false),
            newSubtaskInput = "",
            updatedAtMillis = 100L
        )

        assertTrue(base.hasSameFormContent(base.copy(updatedAtMillis = 999_999L)))
        assertFalse(base.hasSameFormContent(base.copy(title = "晚间快走")))
        assertFalse(base.hasSameFormContent(base.copy(timeMode = TaskTimeMode.SPAN_BOTH)))
        assertFalse(base.hasSameFormContent(base.copy(startTimeMillis = base.startTimeMillis + 60_000L)))
        assertFalse(base.hasSameFormContent(base.copy(categoryId = null)))
        assertFalse(base.hasSameFormContent(base.copy(startReminderMinutes = null)))
        assertFalse(base.hasSameFormContent(base.copy(subtasks = listOf("热身" to true))))
        assertFalse(base.hasSameFormContent(base.copy(newSubtaskInput = "拉伸")))
    }

    @Test
    fun decode_handlesNullCorruptTruncatedAndUnknownVersionGracefully() {
        assertNull(TaskEditorDraft.decode(null))
        assertNull(TaskEditorDraft.decode(""))
        assertNull(TaskEditorDraft.decode("corrupt-payload"))
        assertNull(TaskEditorDraft.decode("2:v20:"))
        assertNull(TaskEditorDraft.decode("2:v1999:truncated"))
    }
}
