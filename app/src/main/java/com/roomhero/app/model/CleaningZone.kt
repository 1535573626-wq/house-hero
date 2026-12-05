package com.roomhero.app.model

/**
 * 清洁区域。
 *
 * 用户可在清洁模式前多选要清洁的真实空间区域。
 */
enum class CleaningZone(
    val id: String,
    val label: String,
    val emoji: String,
    val supportedTools: List<CleaningTool>,
) {
    FLOOR(
        id = "floor",
        label = "地面",
        emoji = "🧹",
        supportedTools = listOf(CleaningTool.VACUUM, CleaningTool.MOP),
    ),
    SOFA(
        id = "sofa",
        label = "沙发/布艺",
        emoji = "🛋️",
        supportedTools = listOf(CleaningTool.VACUUM),
    ),
    TABLE(
        id = "table",
        label = "桌面",
        emoji = "🪑",
        supportedTools = listOf(CleaningTool.CLOTH),
    ),
    GLASS(
        id = "glass",
        label = "玻璃/镜面",
        emoji = "🪟",
        supportedTools = listOf(CleaningTool.CLOTH),
    ),
    WALL(
        id = "wall",
        label = "墙面/踢脚线",
        emoji = "🧱",
        supportedTools = listOf(CleaningTool.CLOTH),
    );

    companion object {
        fun fromId(id: String): CleaningZone? = entries.find { it.id == id }
    }
}

/**
 * 清洁工具。
 */
enum class CleaningTool(
    val id: String,
    val label: String,
    val emoji: String,
) {
    VACUUM("vacuum", "吸尘器", "🌪️"),
    MOP("mop", "洗地机", "💧"),
    CLOTH("cloth", "抹布", "🧽"),
}

/**
 * 污渍类型。
 */
enum class StainType(
    val id: String,
    val label: String,
    val emoji: String,
    val requiredTool: CleaningTool,
    val caloriesPerUnit: Float,
    val calorieMultiplier: Float = 1f,
) {
    DUST(
        id = "dust",
        label = "灰尘",
        emoji = "🌫️",
        requiredTool = CleaningTool.VACUUM,
        caloriesPerUnit = 0.5f,
        calorieMultiplier = 1.0f,
    ),
    LEAVES(
        id = "leaves",
        label = "落叶",
        emoji = "🍂",
        requiredTool = CleaningTool.VACUUM,
        caloriesPerUnit = 0.8f,
        calorieMultiplier = 1.1f,
    ),
    MUD(
        id = "mud",
        label = "泥巴",
        emoji = "💩",
        requiredTool = CleaningTool.MOP,
        caloriesPerUnit = 1.2f,
        calorieMultiplier = 1.3f,
    ),
    WATER(
        id = "water",
        label = "水渍",
        emoji = "💧",
        requiredTool = CleaningTool.MOP,
        caloriesPerUnit = 0.6f,
        calorieMultiplier = 1.0f,
    ),
    MAGMA(
        id = "magma",
        label = "岩浆",
        emoji = "🌋",
        requiredTool = CleaningTool.MOP,
        caloriesPerUnit = 2.0f,
        calorieMultiplier = 1.6f,
    ),
    CONFETTI(
        id = "confetti",
        label = "彩带",
        emoji = "🎉",
        requiredTool = CleaningTool.VACUUM,
        caloriesPerUnit = 0.7f,
        calorieMultiplier = 1.05f,
    );

    companion object {
        fun fromId(id: String): StainType? = entries.find { it.id == id }
    }
}

/**
 * 单个清洁任务配置。
 */
data class CleaningTask(
    val zone: CleaningZone,
    val stainType: StainType,
    val targetCount: Int,
)

/**
 * 一次清洁模式的完整配置。
 */
data class CleaningConfig(
    val tasks: List<CleaningTask> = emptyList(),
    val selectedTool: CleaningTool = CleaningTool.VACUUM,
) {
    val isEmpty: Boolean get() = tasks.isEmpty()
    val totalTargets: Int get() = tasks.sumOf { it.targetCount }
}
