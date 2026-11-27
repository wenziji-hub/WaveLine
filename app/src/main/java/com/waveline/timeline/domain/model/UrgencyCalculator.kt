package com.waveline.timeline.domain.model

import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object UrgencyCalculator {
    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 60 * MINUTE_MS
    private const val DAY_MS = 24 * HOUR_MS

    val reminderPresetOptions: List<Pair<Int?, String>> = listOf(
        null to "不提醒",
        0 to "准点提醒",
        5 to "提前 5 分钟",
        15 to "提前 15 分钟",
        30 to "提前 30 分钟",
        60 to "提前 1 小时",
        1440 to "提前 1 天"
    )

    fun evaluateTaskUrgency(task: TimelineTaskEntity, nowMillis: Long): TaskUrgency {
        if (task.isCompleted) return TaskUrgency.COMPLETED

        val start = task.startTimeMillis
        val deadline = task.deadlineMillis

        if (deadline != null) {
            val remaining = deadline - nowMillis
            if (remaining < 0L) return TaskUrgency.OVERDUE
            if (remaining <= 2 * HOUR_MS) return TaskUrgency.CRITICAL
            if (start != null && nowMillis >= start) return TaskUrgency.IN_PROGRESS
            if (remaining <= 6 * HOUR_MS) return TaskUrgency.CRITICAL
            if (remaining <= 24 * HOUR_MS) return TaskUrgency.SOON
            return TaskUrgency.UPCOMING
        }

        if (start != null) {
            val untilStart = start - nowMillis
            if (untilStart < 0L) return TaskUrgency.IN_PROGRESS
            if (untilStart <= 2 * HOUR_MS) return TaskUrgency.CRITICAL
            if (untilStart <= 24 * HOUR_MS) return TaskUrgency.SOON
            return TaskUrgency.UPCOMING
        }

        return TaskUrgency.UPCOMING
    }

    fun evaluateNodeUrgency(
        task: TimelineTaskEntity,
        nodeType: TimelineNodeType,
        nowMillis: Long
    ): TaskUrgency {
        if (task.isCompleted) return TaskUrgency.COMPLETED

        return when (nodeType) {
            TimelineNodeType.DEADLINE -> {
                val deadline = task.deadlineMillis ?: return TaskUrgency.UPCOMING
                val remaining = deadline - nowMillis
                when {
                    remaining < 0L -> TaskUrgency.OVERDUE
                    remaining <= 6 * HOUR_MS -> TaskUrgency.CRITICAL
                    task.startTimeMillis != null && nowMillis >= task.startTimeMillis -> TaskUrgency.IN_PROGRESS
                    remaining <= 24 * HOUR_MS -> TaskUrgency.SOON
                    else -> TaskUrgency.UPCOMING
                }
            }
            TimelineNodeType.START -> {
                val start = task.startTimeMillis ?: return TaskUrgency.UPCOMING
                val untilStart = start - nowMillis
                when {
                    untilStart < 0L -> {
                        val deadline = task.deadlineMillis
                        if (deadline != null && nowMillis > deadline) TaskUrgency.OVERDUE
                        else TaskUrgency.IN_PROGRESS
                    }
                    untilStart <= 2 * HOUR_MS -> TaskUrgency.CRITICAL
                    untilStart <= 24 * HOUR_MS -> TaskUrgency.SOON
                    else -> TaskUrgency.UPCOMING
                }
            }
        }
    }

    fun computeSpanProgress(
        startMillis: Long,
        deadlineMillis: Long,
        nowMillis: Long,
        isCompleted: Boolean
    ): Float {
        if (isCompleted) return 1f
        val total = (deadlineMillis - startMillis).coerceAtLeast(1L)
        if (nowMillis <= startMillis) return 0f
        if (nowMillis >= deadlineMillis) return 1f
        return ((nowMillis - startMillis).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Human-friendly progress label for focused long-span checkpoint tags.
     * Never misleads users with "0%" when a multi-week task has already started!
     */
    fun formatSpanProgressLabel(
        startMillis: Long,
        deadlineMillis: Long,
        nowMillis: Long,
        isCompleted: Boolean
    ): String {
        if (isCompleted) return "已完成"
        if (nowMillis < startMillis) return "未开始"
        if (nowMillis >= deadlineMillis) return "已逾期"
        val total = (deadlineMillis - startMillis).coerceAtLeast(1L)
        val rawPct = ((nowMillis - startMillis).toDouble() / total.toDouble()) * 100.0
        return if (rawPct < 1.0) {
            "进行中 <1%"
        } else {
            "进行中 ${rawPct.toInt().coerceIn(1, 99)}%"
        }
    }

    fun formatCountdown(
        targetMillis: Long,
        nowMillis: Long,
        nodeType: TimelineNodeType,
        isCompleted: Boolean
    ): String {
        if (isCompleted) return "已完成"

        val diff = targetMillis - nowMillis
        val absDiff = abs(diff)
        val durationText = formatCompactDuration(absDiff)

        return when (nodeType) {
            TimelineNodeType.DEADLINE -> when {
                diff < -MINUTE_MS -> "已逾期 $durationText"
                diff < 0L -> "刚刚逾期"
                diff < MINUTE_MS -> "即将截止 (<1分)"
                else -> "${durationText}后截止"
            }
            TimelineNodeType.START -> when {
                diff < -MINUTE_MS -> "已开始 $durationText"
                diff < 0L -> "刚刚开始"
                diff < MINUTE_MS -> "即将开始 (<1分)"
                else -> "${durationText}后开始"
            }
        }
    }

    fun formatSpanDuration(startMillis: Long, deadlineMillis: Long): String {
        val diff = (deadlineMillis - startMillis).coerceAtLeast(0L)
        if (diff < MINUTE_MS) return "不足 1 分钟"
        return formatCompactDuration(diff)
    }

    /**
     * Ultra-concise span duration for floating portal jump tags ("跨34天 →") so pills stay sleek and compact.
     */
    fun formatShortPortalDuration(startMillis: Long, deadlineMillis: Long): String {
        val diff = (deadlineMillis - startMillis).coerceAtLeast(0L)
        val totalMinutes = (diff / MINUTE_MS).coerceAtLeast(1L)
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        return when {
            days >= 2 -> "${days}天"
            days == 1L && hours > 0L -> "1天${hours}时"
            days == 1L -> "1天"
            hours > 0L -> "${hours}小时"
            else -> "${totalMinutes}分"
        }
    }

    fun formatCompactDuration(durationMillis: Long): String {
        val totalMinutes = (durationMillis / MINUTE_MS).coerceAtLeast(0L)
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60

        return when {
            days > 0 && hours > 0 -> "${days}天${hours}小时"
            days > 0 -> "${days}天"
            hours > 0 && minutes > 0 -> "${hours}小时${minutes}分"
            hours > 0 -> "${hours}小时"
            else -> "${minutes.coerceAtLeast(1)}分钟"
        }
    }

    fun formatReminderLead(minutesBefore: Int?): String {
        return when (minutesBefore) {
            null -> "不提醒"
            0 -> "准点提醒"
            5 -> "提前 5 分钟"
            15 -> "提前 15 分钟"
            30 -> "提前 30 分钟"
            60 -> "提前 1 小时"
            1440 -> "提前 1 天"
            else -> if (minutesBefore % 60 == 0) {
                "提前 ${minutesBefore / 60} 小时"
            } else {
                "提前 ${minutesBefore} 分钟"
            }
        }
    }

    fun formatNodeTimeLabel(
        timestampMillis: Long,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val targetDateTime = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val targetDate = targetDateTime.toLocalDate()
        val timePart = targetDateTime.format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))

        return when (targetDate) {
            today -> "今天 $timePart"
            today.plusDays(1) -> "明天 $timePart"
            today.minusDays(1) -> "昨天 $timePart"
            else -> {
                val datePart = targetDateTime.format(DateTimeFormatter.ofPattern("MM/dd", Locale.CHINA))
                "$datePart $timePart"
            }
        }
    }

    fun formatFullDateTime(
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val dt = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
        return dt.format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.CHINA))
    }

    fun formatDayBadge(
        date: LocalDate,
        today: LocalDate
    ): String {
        val weekday = when (date.dayOfWeek.value) {
            1 -> "周一"
            2 -> "周二"
            3 -> "周三"
            4 -> "周四"
            5 -> "周五"
            6 -> "周六"
            else -> "周日"
        }
        return when (date) {
            today -> "今天 · ${date.monthValue}/${date.dayOfMonth}"
            today.plusDays(1) -> "明天 · ${date.monthValue}/${date.dayOfMonth}"
            today.minusDays(1) -> "昨天 · ${date.monthValue}/${date.dayOfMonth}"
            else -> "${date.monthValue}/${date.dayOfMonth} $weekday"
        }
    }
}
