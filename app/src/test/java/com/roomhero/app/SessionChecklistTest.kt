package com.roomhero.app

import com.roomhero.app.model.CleaningConfig
import com.roomhero.app.model.CleaningTask
import com.roomhero.app.model.CleaningTool
import com.roomhero.app.model.CleaningZone
import com.roomhero.app.model.SessionChecklist
import com.roomhero.app.model.StainType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本局任务清单的纯逻辑测试。
 */
class SessionChecklistTest {

    private val config = CleaningConfig(
        tasks = listOf(
            CleaningTask(CleaningZone.FLOOR, StainType.CONFETTI, CleaningTool.VACUUM, 30),
            CleaningTask(CleaningZone.TABLE, StainType.CAT_HAIR, CleaningTool.CLOTH, 12),
        ),
    )

    @Test
    fun `用实际生成数作为分母`() {
        // 面积换算后地面只生成了 20 处、桌面 10 处，清单应以真实值为分母
        val items = SessionChecklist.build(
            config,
            totalByZone = mapOf(CleaningZone.FLOOR to 20, CleaningZone.TABLE to 10),
            remainingByZone = mapOf(CleaningZone.FLOOR to 5, CleaningZone.TABLE to 10),
        )
        assertEquals(20, items[0].total)
        assertEquals(10, items[1].total)
        assertEquals(15, items[0].cleaned) // 20 生成 - 5 剩余 = 15 已清
        assertEquals(75, items[0].percent) // 15/20 = 75%
    }

    @Test
    fun `单项完成判定`() {
        val items = SessionChecklist.build(
            config,
            totalByZone = mapOf(CleaningZone.FLOOR to 20, CleaningZone.TABLE to 10),
            remainingByZone = mapOf(CleaningZone.FLOOR to 0, CleaningZone.TABLE to 3),
        )
        assertTrue(items[0].isDone)
        assertFalse(items[1].isDone)
        assertEquals(1, SessionChecklist.doneCount(items))
        assertFalse(SessionChecklist.allDone(items))
    }

    @Test
    fun `全部完成时 allDone 为真`() {
        val items = SessionChecklist.build(
            config,
            totalByZone = mapOf(CleaningZone.FLOOR to 20, CleaningZone.TABLE to 10),
            remainingByZone = emptyMap(), // 没有剩余 = 全清完
        )
        assertTrue(SessionChecklist.allDone(items))
        assertEquals(2, SessionChecklist.doneCount(items))
    }

    @Test
    fun `空清单不算完成`() {
        assertTrue(SessionChecklist.build(CleaningConfig(), emptyMap(), emptyMap()).isEmpty())
        assertFalse(SessionChecklist.allDone(emptyList()))
    }

    @Test
    fun `未配置区域时回退到 targetCount`() {
        val items = SessionChecklist.build(config, emptyMap(), emptyMap())
        assertEquals(30, items[0].total) // 回退到 task.targetCount
    }
}
