package com.roomhero.app.model

/**
 * 清洁评级。
 *
 * 参考 Steam 同类清洁游戏的结算做法：把「完成率」和「用时」两个维度合成为评级。
 * 官方并未公开这些阈值，因此这里的数值是按本作的清洁节奏自行标定的：
 * 一处污渍的基准清洁时间是 3 秒，因此"标准工时"约等于污渍总数 × 4 秒
 * （留一点余量给找污渍和走动）。
 */
enum class CleaningGrade(
    val label: String,
    val description: String,
) {
    S("S", "完美洁净"),
    A("A", "干净利落"),
    B("B", "基本达标"),
    C("C", "仍需努力"),
    D("D", "草草了事"),
}

/**
 * 结算评级计算器。
 */
object CleaningEvaluator {

    /** 每一处污渍计入标准工时的秒数（基准清洁 3 秒 + 走动/寻找的余量）。 */
    private const val SECONDS_PER_STAIN = 4f

    /** 最短标准工时（秒），避免小房间的评级过于苛刻。 */
    private const val MIN_TARGET_SECONDS = 60f

    /**
     * 计算评级。
     *
     * @param completed 已彻底清洁的污渍数
     * @param total 污渍总数
     * @param elapsedSeconds 已用时（秒）
     */
    fun grade(completed: Int, total: Int, elapsedSeconds: Int): CleaningGrade {
        if (total <= 0) return CleaningGrade.D
        val completion = completed.toFloat() / total
        val targetSeconds = maxOf(MIN_TARGET_SECONDS, total * SECONDS_PER_STAIN)
        val timeRatio = elapsedSeconds / targetSeconds

        return when {
            completion >= 0.99f && timeRatio <= 1.0f -> CleaningGrade.S
            completion >= 0.95f && timeRatio <= 1.3f -> CleaningGrade.A
            completion >= 0.85f -> CleaningGrade.B
            completion >= 0.6f -> CleaningGrade.C
            else -> CleaningGrade.D
        }
    }

    /**
     * 标准工时（秒），用于在结算面板里告诉用户"用了多久算达标"。
     */
    fun targetSeconds(total: Int): Int =
        maxOf(MIN_TARGET_SECONDS.toInt(), (total * SECONDS_PER_STAIN).toInt())
}
