package com.roomhero.app.model

/**
 * 工具差异化配置（借鉴《大力水冲》的「多喷嘴」设计）。
 *
 * 原实现里三种工具只有 [toolPower] 一个标量差异（1.0 / 1.1 / 0.8），
 * 玩家几乎感受不到区别。这里把工具拆成三个可感知的维度：
 * - [power]：清洁效率（进度累积速度）
 * - [radius]：作用半径（一次能覆盖多大范围）
 * - [specialty]：擅长污渍类型，命中时额外加成
 *
 * 这样吸尘器=大范围低效率、洗地机=专攻泥巴、抹布=小范围高精度，
 * 玩家切换工具时能明显感到手感不同。
 */
data class ToolProfile(
    val power: Float,
    val radius: Float,
    val specialty: StainType? = null,
    /** 命中擅长污渍时的额外效率倍率。 */
    val specialtyBonus: Float = 1f,
    val label: String,
) {
    /**
     * 计算某污渍在距中心 [distance]、作用半径 [baseRadius] 下的清洁效率倍率。
     *
     * 返回 0 表示完全不在作用范围。距离衰减保证越靠近中心越快，
     * 与特长的污渍类型匹配时再乘上加成。
     */
    fun efficiencyFor(stain: StainType, distance: Float, baseRadius: Float): Float {
        val effectiveRadius = baseRadius * radius
        if (distance > effectiveRadius) return 0f
        val falloff = (1f - distance / effectiveRadius).coerceIn(0.15f, 1f)
        val bonus = if (stain == specialty) specialtyBonus else 1f
        return power * falloff * bonus
    }
}

/** 各工具的差异化参数。集中放置，便于平衡调整与单元测试。 */
object ToolProfiles {
    /** 默认作用半径（米），工具的 [ToolProfile.radius] 在此基础上缩放。 */
    const val BASE_RADIUS = 0.18f

    val vacuum = ToolProfile(
        power = 0.9f,
        radius = 1.35f, // 范围最大
        specialty = StainType.CAT_HAIR,
        specialtyBonus = 1.6f,
        label = "吸尘器",
    )

    val mop = ToolProfile(
        power = 1.0f,
        radius = 1.0f,
        specialty = StainType.MUD,
        specialtyBonus = 2.0f, // 洗地机专攻泥巴
        label = "洗地机",
    )

    val cloth = ToolProfile(
        power = 1.15f,
        radius = 0.7f, // 范围最小、精度最高
        specialty = null,
        label = "抹布",
    )

    fun forTool(tool: CleaningTool): ToolProfile = when (tool) {
        CleaningTool.VACUUM -> vacuum
        CleaningTool.MOP -> mop
        CleaningTool.CLOTH -> cloth
    }
}
