package com.waveline.timeline.domain.model

import com.waveline.timeline.data.local.entity.TaskWithDetails

enum class TimelineNodeType(val shortLabel: String, val fullLabel: String) {
    START("开始", "开始时间"),
    DEADLINE("截止", "截止时间 (DDL)")
}

enum class WavePosition {
    PEAK,
    TROUGH
}

enum class BridgeSide {
    UPPER,
    LOWER
}

enum class TaskUrgency(val label: String) {
    COMPLETED("已完成"),
    OVERDUE("已逾期"),
    CRITICAL("非常紧急"),
    IN_PROGRESS("进行中"),
    SOON("即将到来"),
    UPCOMING("计划中")
}

data class WaveNodeLayout(
    val nodeKey: String,
    val taskWithDetails: TaskWithDetails,
    val nodeType: TimelineNodeType,
    val timestampMillis: Long,
    val xDp: Float,
    val wavePosition: WavePosition,
    val isPaired: Boolean,
    val isDimmed: Boolean,
    val slotIndex: Int,
    val urgency: TaskUrgency,
    val columnIndex: Int = slotIndex,
    val simultaneousGroupSize: Int = 1,
    val simultaneousIndex: Int = 0,
    val deckRank: Int = 0,
    val sameDeckSimultaneousCount: Int = 1
)

data class TimeColumnLayout(
    val columnIndex: Int,
    val timestampMillis: Long,
    val xDp: Float,
    val nodes: List<WaveNodeLayout>
)

data class WaveSpanArcLayout(
    val taskId: Long,
    val taskWithDetails: TaskWithDetails,
    val startXDp: Float,
    val endXDp: Float,
    val categoryColorHex: Long,
    val laneIndex: Int,
    val isInProgress: Boolean,
    val progressFraction: Float,
    val isDimmed: Boolean,
    val isCompleted: Boolean,
    val isLongSpan: Boolean = false,
    val slotDistance: Int = 1,
    val bridgeSide: BridgeSide = BridgeSide.UPPER,
    val concentricTier: Int = 0,
    val startWavePosition: WavePosition = WavePosition.PEAK,
    val endWavePosition: WavePosition = WavePosition.TROUGH,
    val isOverflowFolded: Boolean = false
)

data class DayMarkerLayout(
    val xDp: Float,
    val label: String,
    val isToday: Boolean
)

data class WaveTimelineLayout(
    val nodes: List<WaveNodeLayout>,
    val spanArcs: List<WaveSpanArcLayout>,
    val dayMarkers: List<DayMarkerLayout>,
    val nowXDp: Float,
    val totalWidthDp: Float,
    val startOffsetDp: Float,
    val halfWaveLengthDp: Float,
    val layoutMode: TimelineLayoutMode,
    val timeColumns: List<TimeColumnLayout> = emptyList()
)

data class TimelineStats(
    val activeCount: Int = 0,
    val inProgressCount: Int = 0,
    val urgentCount: Int = 0,
    val overdueCount: Int = 0
)

/**
 * Structured jump request emitted by quick target locator, detail-sheet focus,
 * notification deep-links, or paired-endpoint navigation pills.
 */
data class TimelineJumpRequest(
    val requestId: Long,
    val targetXDp: Float? = null,
    val targetTaskId: Long? = null,
    val targetNodeType: TimelineNodeType? = null,
    val focusTask: Boolean = false,
    val popCard: Boolean = true
)
