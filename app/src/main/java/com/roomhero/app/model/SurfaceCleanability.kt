package com.roomhero.app.model

import com.pico.spatial.sense.base.SemanticLabelType

/**
 * 不可清洁表面判定（借鉴 AirScan 对镜面/窗户/纯色过暗面扫描差的失效兜底）。
 *
 * 玻璃、镜子、屏幕、门洞这类表面在真实扫描里要么数据不稳定，要么在现实中不需要
 * 用清洁工具处理。给它们生成虚拟污渍会导致"怎么擦都不掉/悬空"的挫败感，
 * 因此在生成污渍前先按语义剔除。
 */
object SurfaceCleanability {

    /** 明确不可生成虚拟污渍的语义集合。 */
    val NON_CLEANABLE: Set<SemanticLabelType> = setOf(
        SemanticLabelType.WINDOW,
        SemanticLabelType.DOOR,
        SemanticLabelType.OPENING,
        SemanticLabelType.SCREEN,
        SemanticLabelType.CURTAIN,
        SemanticLabelType.CEILING,
        SemanticLabelType.HUMAN,
        SemanticLabelType.VIRTUAL_WALL,
    )

    /**
     * 一个网格锚点是否可作为清洁目标。
     *
     * @param semantics 该锚点的语义标签集合（一个锚点可能同时跨多类）
     * @return true 表示至少有一个可清洁语义且不含明确不可清洁语义
     */
    fun isCleanable(semantics: Collection<SemanticLabelType>): Boolean {
        if (semantics.isEmpty()) return true // UNKNOWN 由几何兜底，不在语义层剔除
        if (semantics.any { it in NON_CLEANABLE }) return false
        return true
    }
}
