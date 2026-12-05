package com.roomhero.app.model

/**
 * Tripo 3D 模型分类。
 *
 * 用于统一管理团队可生成的 3D 模型，避免 prompt 散落各处。
 * 每个分类固定 1 个代表模型，通过内存/文件/assets 三级缓存复用。
 */
enum class TripoModelCategory(
    val id: String,
    val displayName: String,
    val prompt: String,
) {
    // 奖杯/奖励
    TROPHY_GOLD("trophy_gold", "金牌奖杯", "shiny golden trophy, low poly, game asset"),
    TROPHY_SILVER("trophy_silver", "银牌奖杯", "silver medal trophy, low poly, game asset"),
    TROPHY_BRONZE("trophy_bronze", "铜牌奖杯", "bronze trophy, low poly, game asset"),

    // 整理模式：收纳容器
    CONTAINER_BOOKSHELF("container_bookshelf", "书架", "small wooden bookshelf, low poly, game asset"),
    CONTAINER_CUP_TRAY("container_cup_tray", "杯托", "cup tray, low poly, game asset"),
    CONTAINER_STORAGE_BOX("container_storage_box", "收纳盒", "storage box, low poly, game asset"),
    CONTAINER_TOY_BOX("container_toy_box", "玩具箱", "toy box, low poly, game asset"),
    CONTAINER_WARDROBE("container_wardrobe", "衣柜层板", "wardrobe shelf, low poly, game asset"),

    // 清洁模式：污渍
    STAIN_LEAVES("stain_leaves", "落叶", "pile of autumn leaves, low poly, game asset"),
    STAIN_MUD("stain_mud", "泥巴", "mud blob, low poly, game asset"),
    STAIN_WATER("stain_water", "水渍", "water puddle, low poly, transparent, game asset"),
    STAIN_MAGMA("stain_magma", "岩浆", "magma patch, low poly, glowing, game asset"),
    STAIN_DUST("stain_dust", "灰尘", "dust cloud, low poly, game asset"),

    // 清洁模式：工具光标
    TOOL_VACUUM("tool_vacuum", "吸尘器", "vacuum cleaner, low poly, game asset"),
    TOOL_MOP("tool_mop", "洗地机", "mop bucket, low poly, game asset"),
    TOOL_CLOTH("tool_cloth", "抹布", "cleaning cloth, low poly, game asset"),

    // 家具模式：预置家具
    FURNITURE_SOFA("furniture_sofa", "小沙发", "small sofa, low poly, game asset"),
    FURNITURE_CABINET("furniture_cabinet", "木柜", "wooden cabinet, low poly, game asset"),
    FURNITURE_TABLE("furniture_table", "桌子", "wooden table, low poly, game asset"),
    FURNITURE_BED("furniture_bed", "床", "bed, low poly, game asset"),
}

/**
 * 根据污渍类型获取对应的 Tripo 模型分类。
 */
fun StainType.toTripoCategory(): TripoModelCategory = when (this) {
    StainType.DUST -> TripoModelCategory.STAIN_DUST
    StainType.LEAVES -> TripoModelCategory.STAIN_LEAVES
    StainType.MUD -> TripoModelCategory.STAIN_MUD
    StainType.WATER -> TripoModelCategory.STAIN_WATER
    StainType.MAGMA -> TripoModelCategory.STAIN_MAGMA
    StainType.CONFETTI -> TripoModelCategory.STAIN_LEAVES // 彩带暂无专用模型，复用落叶堆占位
}

/**
 * 根据清洁工具获取对应的 Tripo 模型分类。
 */
fun CleaningTool.toTripoCategory(): TripoModelCategory = when (this) {
    CleaningTool.VACUUM -> TripoModelCategory.TOOL_VACUUM
    CleaningTool.MOP -> TripoModelCategory.TOOL_MOP
    CleaningTool.CLOTH -> TripoModelCategory.TOOL_CLOTH
}

/**
 * 根据收纳标签获取对应的 Tripo 模型分类。
 */
fun organizeLabelToTripoCategory(label: String): TripoModelCategory = when (label) {
    "Book" -> TripoModelCategory.CONTAINER_BOOKSHELF
    "Cup" -> TripoModelCategory.CONTAINER_CUP_TRAY
    "Charger" -> TripoModelCategory.CONTAINER_STORAGE_BOX
    "Toy" -> TripoModelCategory.CONTAINER_TOY_BOX
    "Clothes" -> TripoModelCategory.CONTAINER_WARDROBE
    else -> TripoModelCategory.CONTAINER_STORAGE_BOX
}
