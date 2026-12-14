package com.roomhero.app

import com.pico.spatial.sense.base.SemanticLabelType
import com.roomhero.app.model.SurfaceCleanability
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 不可清洁表面过滤的纯逻辑测试。
 */
class SurfaceCleanabilityTest {

    @Test
    fun `地面沙发桌面可清洁`() {
        assertTrue(SurfaceCleanability.isCleanable(listOf(SemanticLabelType.FLOOR)))
        assertTrue(SurfaceCleanability.isCleanable(listOf(SemanticLabelType.SOFA)))
        assertTrue(SurfaceCleanability.isCleanable(listOf(SemanticLabelType.TABLE)))
    }

    @Test
    fun `窗门屏幕不可清洁`() {
        assertFalse(SurfaceCleanability.isCleanable(listOf(SemanticLabelType.WINDOW)))
        assertFalse(SurfaceCleanability.isCleanable(listOf(SemanticLabelType.DOOR)))
        assertFalse(SurfaceCleanability.isCleanable(listOf(SemanticLabelType.SCREEN)))
    }

    @Test
    fun `混合语义含不可清洁面则整体剔除`() {
        // 一个锚点同时是墙+窗时，不应在上面撒污渍
        assertFalse(
            SurfaceCleanability.isCleanable(
                listOf(SemanticLabelType.WALL, SemanticLabelType.WINDOW),
            ),
        )
    }

    @Test
    fun `未知语义不剔除由几何兜底`() {
        assertTrue(SurfaceCleanability.isCleanable(emptyList()))
        assertTrue(SurfaceCleanability.isCleanable(listOf(SemanticLabelType.UNKNOWN)))
    }
}
