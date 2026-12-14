package com.roomhero.app.model

/**
 * 污渍规模换算规则。
 *
 * 参考 Steam 同类清洁游戏（PowerWash Simulator 等）的设计原则：
 * 污渍数量不写死，而是由「可清洁面积 × 污渍密度」决定，密度随房间面积自适应：
 * 小房间用高密度保证有足够内容可清，大房间用低密度避免数量爆炸。
 *
 * 抽出为纯函数便于单元测试（不依赖 PICO SDK）。
 */
object StainScaling {

    /** 污渍密度上限（处 / 平方米），用于小房间。 */
    const val DENSITY_MAX = 2.4f

    /** 污渍密度下限（处 / 平方米），用于大房间。 */
    const val DENSITY_MIN = 1.4f

    /** 密度自适应的面积下界（平方米），小于此面积用最高密度。 */
    const val AREA_MIN = 12f

    /** 密度自适应的面积上界（平方米），大于此面积用最低密度。 */
    const val AREA_MAX = 45f

    /** 单局污渍数量下限。 */
    const val MIN_STAIN_COUNT = 12

    /**
     * 污渍密度（处 / 平方米）。
     */
    fun densityForArea(area: Float): Float {
        val t = ((area - AREA_MIN) / (AREA_MAX - AREA_MIN)).coerceIn(0f, 1f)
        return DENSITY_MAX + (DENSITY_MIN - DENSITY_MAX) * t
    }

    /**
     * 某个区域在一局中的目标污渍数量。
     *
     * @param area 该区域的可清洁面积（平方米）
     * @param requestedCount 用户在配置界面设定的数量
     * @param nominalCount 该区域的基准数量（标准房间下的期望值）
     * @param maxCount 全局上限
     */
    fun targetCountFor(
        area: Float,
        requestedCount: Int,
        nominalCount: Int,
        maxCount: Int,
    ): Int {
        val weight = if (nominalCount > 0) requestedCount.toFloat() / nominalCount else 1f
        val desired = area * densityForArea(area) * weight
        return desired.toInt().coerceIn(1, maxCount)
    }
}
