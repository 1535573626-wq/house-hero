package com.roomhero.app

import com.roomhero.app.model.SurpriseEvent
import com.roomhero.app.model.SurpriseEventEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 意外事件调度的纯逻辑测试。
 */
class SurpriseEventTest {

    @Test
    fun `未到间隔不触发`() {
        val engine = SurpriseEventEngine(triggerChance = 1f, checkIntervalSeconds = 3)
        assertNull(engine.tick())
        assertNull(engine.tick())
    }

    @Test
    fun `概率为零永不触发`() {
        val engine = SurpriseEventEngine(triggerChance = 0f, checkIntervalSeconds = 1)
        repeat(20) { assertNull(engine.tick()) }
    }

    @Test
    fun `概率为一必定触发`() {
        val engine = SurpriseEventEngine(triggerChance = 1f, checkIntervalSeconds = 1)
        assertNotNull(engine.tick())
    }

    @Test
    fun `reset 后重新计时`() {
        val engine = SurpriseEventEngine(triggerChance = 1f, checkIntervalSeconds = 2)
        assertNull(engine.tick())
        engine.reset()
        assertNull(engine.tick()) // reset 后又要等 2 秒
        assertNotNull(engine.tick())
    }

    @Test
    fun `事件包含正负两类且分值合理`() {
        val positive = SurpriseEvent.entries.filter { it.isPositive }
        val negative = SurpriseEvent.entries.filter { !it.isPositive }
        assertTrue(positive.isNotEmpty())
        assertTrue(negative.isNotEmpty())
        assertTrue(positive.all { it.scoreDelta >= 0 })
        assertTrue(negative.all { it.scoreDelta < 0 })
        assertTrue(SurpriseEvent.entries.all { it.durationSeconds > 0 })
    }
}
