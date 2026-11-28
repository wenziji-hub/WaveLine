package com.waveline.timeline.domain.layout

import com.waveline.timeline.domain.model.WaveCurveStyle
import kotlin.math.max
import kotlin.math.min

data class StyleMorphPair(
    val fromStyle: WaveCurveStyle,
    val toStyle: WaveCurveStyle
)

/**
 * Dual-endpoint pre-sampled 1D curve `(axisCoords[i], fromCross[i] -> toCross[i])`.
 * Computed ONCE on style change or zoom settle so 420ms curve-style morphing performs
 * pure viewport-clipped linear interpolation in DrawScope with ZERO recompositions and ZERO trig!
 */
class DualSampledCurve(
    val axisCoords: FloatArray,
    val fromCross: FloatArray,
    val toCross: FloatArray
) {
    val size: Int get() = axisCoords.size

    fun evalCrossAtIndex(index: Int, progress: Float): Float {
        val f = fromCross[index]
        if (progress <= 0.0005f) return f
        val t = toCross[index]
        if (progress >= 0.9995f) return t
        return f + (t - f) * progress
    }

    fun evalCrossAtAxis(axisPos: Float, progress: Float): Float {
        val n = axisCoords.size
        if (n == 0) return 0f
        if (n == 1 || axisPos <= axisCoords[0]) return evalCrossAtIndex(0, progress)
        if (axisPos >= axisCoords[n - 1]) return evalCrossAtIndex(n - 1, progress)
        var lo = 0
        var hi = n - 1
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (axisCoords[mid] <= axisPos) lo = mid else hi = mid
        }
        val span = (axisCoords[hi] - axisCoords[lo]).coerceAtLeast(0.001f)
        val frac = ((axisPos - axisCoords[lo]) / span).coerceIn(0f, 1f)
        val c0 = evalCrossAtIndex(lo, progress)
        val c1 = evalCrossAtIndex(hi, progress)
        return c0 + (c1 - c0) * frac
    }

    /**
     * Returns inclusive `[firstIdx, lastIdx]` range covering `[visStart, visEnd]` with 1-point bleed
     * on both ends for seamless viewport clipping. Returns `-1 to -1` if completely outside.
     */
    fun visibleIndexRange(visStart: Float, visEnd: Float): IntRange {
        val n = axisCoords.size
        if (n < 2) return IntRange.EMPTY
        if (axisCoords[n - 1] < visStart || axisCoords[0] > visEnd) return IntRange.EMPTY

        var lo = 0
        var hi = n - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (axisCoords[mid] < visStart) lo = mid + 1 else hi = mid
        }
        val startIdx = (lo - 1).coerceAtLeast(0)

        lo = startIdx
        hi = n - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (axisCoords[mid] > visEnd) hi = mid - 1 else lo = mid
        }
        val endIdx = (lo + 1).coerceAtMost(n - 1)
        return if (endIdx > startIdx) startIdx..endIdx else IntRange.EMPTY
    }
}

object CurveMorphSampler {

    /**
     * Pre-samples the full base wave spine ONCE for both [fromStyle] and [toStyle].
     */
    fun sampleBaseWave(
        totalAxisPx: Float,
        columnAxisPx: List<Float>,
        startOffsetPx: Float,
        halfWavePx: Float,
        centerCrossPx: Float,
        amplitudePx: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle
    ): DualSampledCurve {
        val safeHalf = halfWavePx.coerceAtLeast(1f)
        val sameStyle = fromStyle == toStyle

        if (columnAxisPx.size <= 1) {
            val anchor = columnAxisPx.firstOrNull() ?: startOffsetPx
            val steps = 64
            val axis = FloatArray(steps + 1)
            val fromC = FloatArray(steps + 1)
            val toC = if (sameStyle) fromC else FloatArray(steps + 1)
            for (i in 0..steps) {
                val pos = totalAxisPx * (i.toFloat() / steps)
                val u = ((pos - anchor) / safeHalf).toDouble()
                axis[i] = pos
                fromC[i] = centerCrossPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(u, fromStyle)
                if (!sameStyle) {
                    toC[i] = centerCrossPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(u, toStyle)
                }
            }
            return DualSampledCurve(axis, fromC, toC)
        }

        val leadSteps = 12
        val segSteps = 16
        val tailSteps = 12
        val segCount = columnAxisPx.lastIndex
        val totalPts = (leadSteps + 1) + segCount * segSteps + tailSteps
        val axis = FloatArray(totalPts)
        val fromC = FloatArray(totalPts)
        val toC = if (sameStyle) fromC else FloatArray(totalPts)

        var idx = 0
        val firstPos = columnAxisPx.first()
        for (i in 0..leadSteps) {
            val pos = firstPos * (i.toFloat() / leadSteps)
            val u = ((pos - firstPos) / safeHalf).toDouble()
            axis[idx] = pos
            fromC[idx] = centerCrossPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(u, fromStyle)
            if (!sameStyle) {
                toC[idx] = centerCrossPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(u, toStyle)
            }
            idx++
        }
        for (c in 0 until segCount) {
            val p0 = columnAxisPx[c]
            val p1 = columnAxisPx[c + 1]
            for (k in 1..segSteps) {
                val frac = k.toFloat() / segSteps
                val pos = p0 + (p1 - p0) * frac
                val u = c.toDouble() + frac.toDouble()
                axis[idx] = pos
                fromC[idx] = centerCrossPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(u, fromStyle)
                if (!sameStyle) {
                    toC[idx] = centerCrossPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(u, toStyle)
                }
                idx++
            }
        }
        val lastIdx = columnAxisPx.lastIndex
        val lastPos = columnAxisPx[lastIdx]
        for (k in 1..tailSteps) {
            val pos = lastPos + (totalAxisPx - lastPos).coerceAtLeast(0f) * (k.toFloat() / tailSteps)
            val u = lastIdx.toDouble() + ((pos - lastPos) / safeHalf).toDouble()
            axis[idx] = pos
            fromC[idx] = centerCrossPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(u, fromStyle)
            if (!sameStyle) {
                toC[idx] = centerCrossPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(u, toStyle)
            }
            idx++
        }

        return DualSampledCurve(axis, fromC, toC)
    }

    /**
     * Pre-samples a paired bridge/track curve ONCE for both [fromStyle] and [toStyle] over `[startAxis, endAxis]`.
     */
    fun sampleDualSpanCurve(
        startAxis: Float,
        endAxis: Float,
        samples: Int,
        sameEndpointGeometry: Boolean,
        evalFrom: (Float) -> Float,
        evalTo: (Float) -> Float
    ): DualSampledCurve {
        val lo = min(startAxis, endAxis)
        val hi = max(startAxis, endAxis)
        val n = samples.coerceAtLeast(2)
        val axis = FloatArray(n + 1)
        val fromC = FloatArray(n + 1)
        val toC = if (sameEndpointGeometry) fromC else FloatArray(n + 1)
        for (i in 0..n) {
            val pos = lo + (hi - lo) * (i.toFloat() / n)
            axis[i] = pos
            fromC[i] = evalFrom(pos)
            if (!sameEndpointGeometry) {
                toC[i] = evalTo(pos)
            }
        }
        return DualSampledCurve(axis, fromC, toC)
    }
}
