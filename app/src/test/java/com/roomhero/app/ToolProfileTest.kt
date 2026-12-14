package com.roomhero.app

import com.roomhero.app.model.CleaningTool
import com.roomhero.app.model.PlayMode
import com.roomhero.app.model.StainType
import com.roomhero.app.model.ToolProfiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 工具差异化与双模式的纯逻辑测试。
 */
class ToolProfileTest {

    private val baseRadius = ToolProfiles.BASE_RADIUS

    @Test
    fun `吸尘器范围大于抹布`() {
        // 同样的距离 0.1m：吸尘器仍在范围内，抹布（0.7倍=0.126m）也在，
        // 但到 0.15m 时抹布已出界而吸尘器（1.35倍=0.243m）仍可作用。
        val distance = 0.15f
        assertTrue(ToolProfiles.vacuum.efficiencyFor(StainType.CONFETTI, distance, baseRadius) > 0f)
        assertEquals(0f, ToolProfiles.cloth.efficiencyFor(StainType.CONFETTI, distance, baseRadius), 0f)
    }

    @Test
    fun `洗地机专攻泥巴时有额外加成`() {
        val distance = 0.05f
        val onMud = ToolProfiles.mop.efficiencyFor(StainType.MUD, distance, baseRadius)
        val onConfetti = ToolProfiles.mop.efficiencyFor(StainType.CONFETTI, distance, baseRadius)
        assertTrue("泥巴应比彩带清洁更快", onMud > onConfetti)
    }

    @Test
    fun `吸尘器专攻猫毛`() {
        val distance = 0.05f
        val onHair = ToolProfiles.vacuum.efficiencyFor(StainType.CAT_HAIR, distance, baseRadius)
        val onMud = ToolProfiles.vacuum.efficiencyFor(StainType.MUD, distance, baseRadius)
        assertTrue("猫毛应比泥巴清洁更快", onHair > onMud)
    }

    @Test
    fun `距离越远效率越低`() {
        val near = ToolProfiles.vacuum.efficiencyFor(StainType.CONFETTI, 0.02f, baseRadius)
        val far = ToolProfiles.vacuum.efficiencyFor(StainType.CONFETTI, 0.2f, baseRadius)
        assertTrue("近处效率应高于远处", near > far)
    }

    @Test
    fun `超出半径完全无效`() {
        val eff = ToolProfiles.cloth.efficiencyFor(StainType.MUD, 1f, baseRadius)
        assertEquals(0f, eff, 0f)
    }

    @Test
    fun `抹布无特长污渍`() {
        assertNull(ToolProfiles.cloth.specialty)
    }

    @Test
    fun `forTool 映射三种工具`() {
        assertEquals("吸尘器", ToolProfiles.forTool(CleaningTool.VACUUM).label)
        assertEquals("洗地机", ToolProfiles.forTool(CleaningTool.MOP).label)
        assertEquals("抹布", ToolProfiles.forTool(CleaningTool.CLOTH).label)
    }

    @Test
    fun `双模式解析`() {
        assertEquals(PlayMode.CAREER, PlayMode.fromId("career"))
        assertEquals(PlayMode.FREE, PlayMode.fromId("free"))
        assertEquals(null, PlayMode.fromId("unknown"))
    }
}
