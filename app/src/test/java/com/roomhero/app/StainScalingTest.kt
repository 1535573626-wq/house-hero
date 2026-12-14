package com.roomhero.app

import com.roomhero.app.model.CleaningEvaluator
import com.roomhero.app.model.CleaningGrade
import com.roomhero.app.model.StainScaling
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 污渍规模换算与结算评级的单元测试。
 */
class StainScalingTest {

    @Test
    fun smallRoomUsesHigherDensity() {
        val small = StainScaling.densityForArea(8f)
        val large = StainScaling.densityForArea(60f)
        assertEquals(StainScaling.DENSITY_MAX, small, 1e-4f)
        assertEquals(StainScaling.DENSITY_MIN, large, 1e-4f)
        assertTrue(small > large)
    }

    @Test
    fun densityIsMonotonicBetweenBounds() {
        var previous = Float.MAX_VALUE
        var area = StainScaling.AREA_MIN
        while (area <= StainScaling.AREA_MAX) {
            val density = StainScaling.densityForArea(area)
            assertTrue(density <= previous)
            previous = density
            area += 3f
        }
    }

    @Test
    fun biggerRoomYieldsMoreStains() {
        val small = StainScaling.targetCountFor(
            area = 10f,
            requestedCount = 30,
            nominalCount = 30,
            maxCount = 160,
        )
        val large = StainScaling.targetCountFor(
            area = 40f,
            requestedCount = 30,
            nominalCount = 30,
            maxCount = 160,
        )
        assertTrue("大房间污渍应更多：small=$small large=$large", large > small)
    }

    @Test
    fun requestedCountActsAsDensityWeight() {
        val standard = StainScaling.targetCountFor(20f, 30, 30, 160)
        val doubled = StainScaling.targetCountFor(20f, 60, 30, 160)
        assertTrue(doubled > standard)
    }

    @Test
    fun countNeverExceedsCap() {
        val capped = StainScaling.targetCountFor(200f, 300, 30, 160)
        assertEquals(160, capped)
    }
}

/**
 * 结算评级测试。
 */
class CleaningEvaluatorTest {

    @Test
    fun fullClearWithinTargetTimeIsS() {
        // 60 处污渍 → 标准工时 240 秒
        val grade = CleaningEvaluator.grade(completed = 60, total = 60, elapsedSeconds = 200)
        assertEquals(CleaningGrade.S, grade)
    }

    @Test
    fun fullClearButTooSlowDropsBelowS() {
        val grade = CleaningEvaluator.grade(completed = 60, total = 60, elapsedSeconds = 400)
        assertTrue(grade != CleaningGrade.S)
    }

    @Test
    fun highCompletionWithinToleranceIsA() {
        val grade = CleaningEvaluator.grade(completed = 58, total = 60, elapsedSeconds = 280)
        assertEquals(CleaningGrade.A, grade)
    }

    @Test
    fun partialClearIsLowerGrade() {
        val grade = CleaningEvaluator.grade(completed = 30, total = 60, elapsedSeconds = 100)
        assertTrue(grade == CleaningGrade.C || grade == CleaningGrade.D)
    }

    @Test
    fun zeroTargetIsD() {
        assertEquals(CleaningGrade.D, CleaningEvaluator.grade(0, 0, 10))
    }

    @Test
    fun targetSecondsHasFloor() {
        assertTrue(CleaningEvaluator.targetSeconds(1) >= 60)
        assertEquals(240, CleaningEvaluator.targetSeconds(60))
    }
}
