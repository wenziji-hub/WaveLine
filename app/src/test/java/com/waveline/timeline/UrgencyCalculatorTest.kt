package com.waveline.timeline

import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UrgencyCalculatorTest {
    private val now = 1_760_000_000_000L
    private val minute = 60_000L
    private val hour = 60 * minute

    @Test
    fun evaluateTaskUrgency_detectsOverdueCriticalInProgressAndCompleted() {
        val overdue = TimelineTaskEntity(title = "A", deadlineMillis = now - 5 * minute)
        val critical = TimelineTaskEntity(title = "B", deadlineMillis = now + 90 * minute)
        val inProgress = TimelineTaskEntity(
            title = "C",
            startTimeMillis = now - 1 * hour,
            deadlineMillis = now + 4 * hour
        )
        val completed = TimelineTaskEntity(
            title = "D",
            deadlineMillis = now - 2 * hour,
            isCompleted = true
        )

        assertEquals(TaskUrgency.OVERDUE, UrgencyCalculator.evaluateTaskUrgency(overdue, now))
        assertEquals(TaskUrgency.CRITICAL, UrgencyCalculator.evaluateTaskUrgency(critical, now))
        assertEquals(TaskUrgency.IN_PROGRESS, UrgencyCalculator.evaluateTaskUrgency(inProgress, now))
        assertEquals(TaskUrgency.COMPLETED, UrgencyCalculator.evaluateTaskUrgency(completed, now))
    }

    @Test
    fun formatCountdown_distinguishesStartVsDeadlineSemantics() {
        val futureStart = UrgencyCalculator.formatCountdown(
            targetMillis = now + 90 * minute,
            nowMillis = now,
            nodeType = TimelineNodeType.START,
            isCompleted = false
        )
        val futureDeadline = UrgencyCalculator.formatCountdown(
            targetMillis = now + 90 * minute,
            nowMillis = now,
            nodeType = TimelineNodeType.DEADLINE,
            isCompleted = false
        )
        val overdueDeadline = UrgencyCalculator.formatCountdown(
            targetMillis = now - 45 * minute,
            nowMillis = now,
            nodeType = TimelineNodeType.DEADLINE,
            isCompleted = false
        )

        assertEquals("1小时30分后开始", futureStart)
        assertEquals("1小时30分后截止", futureDeadline)
        assertTrue(overdueDeadline.startsWith("已逾期"))
    }
}
