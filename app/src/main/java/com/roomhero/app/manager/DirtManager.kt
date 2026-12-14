package com.roomhero.app.manager

import android.util.Log
import androidx.compose.ui.geometry.Offset
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.base.SemanticLabelType
import com.roomhero.app.model.CleaningConfig
import com.roomhero.app.model.CleaningTool
import com.roomhero.app.model.CleaningZone
import com.roomhero.app.model.StainScaling
import com.roomhero.app.model.StainType
import com.roomhero.app.model.ToolProfiles
import com.roomhero.app.model.nominalTargetCount
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.yield

// ---------------------------------------------------------------------------
// 规模与判定（参考 Steam 同类 VR/模拟清洁游戏的设计原则自行标定）
//
// 规模：不用固定"每处污渍占多少面积"，而是按「每平方米可清洁面上的污渍数量」
// 的密度区间换算，并让密度随房间面积自适应——小房间偏密、大房间偏疏，
// 既保证小房间也有足够可玩的内容，又不会让大房间的污渍数量失控。
// 具体换算规则见 [com.roomhero.app.model.StainScaling]（纯逻辑，便于单元测试）。
//
// 判定：污渍是**连续量**而不是开关——工具必须持续作用在同一处污渍上，
// 进度才会累积；移开后进度缓慢衰减。
// ---------------------------------------------------------------------------

/** 单局污渍数量上限（性能护栏）。 */
private const val MAX_STAIN_PIECES = 160
private const val DEMO_MAX_STAIN_PIECES = 40
private const val GRID_CELL_SIZE = 0.35f
private const val CLEAN_RADIUS = 0.18f
private const val LOD_DISTANCE = 1.5f

/** 判定阈值：进度达到该值才算清洁完成（留一点余量，避免反复清理同一处）。 */
private const val CLEAN_THRESHOLD = 0.9f

/** 清洁一处污渍的基准耗时（秒），难度会再按污渍类型缩放。 */
private const val CLEAN_SECONDS_PER_STAIN = 3.0f

/** 离开后污渍进度的衰减速度（每秒），避免"点一下就攒满"。 */
private const val CLEAN_PROGRESS_DECAY = 0.12f

/** 单个表面上的污渍数量下限。 */
private const val MIN_PER_SURFACE_STAINS = 2

/** 当前允许的最大污渍数量，受 Emulator 演示模式影响。 */
private fun maxStainPieces(): Int =
    if (SettingsManager.settings.value.emulatorDemoMode) DEMO_MAX_STAIN_PIECES else MAX_STAIN_PIECES

// 各污渍基础尺寸
private const val CONFETTI_WIDTH = 0.26f
private const val CONFETTI_DEPTH = 0.08f
private const val CONFETTI_SPACING = 0.06f
private const val CONFETTI_HEIGHT_OFFSET = 0.008f

// 5 种不同形状的落叶模型（长宽比、颜色各异）
private val LEAF_VARIANTS = listOf(
    LeafVariant(width = 0.18f, depth = 0.06f, color = Color4(0.62f, 0.42f, 0.10f, 0.95f)), // 细长枯叶
    LeafVariant(width = 0.12f, depth = 0.10f, color = Color4(0.75f, 0.55f, 0.12f, 0.95f)), // 圆黄叶
    LeafVariant(width = 0.16f, depth = 0.07f, color = Color4(0.55f, 0.35f, 0.08f, 0.95f)), // 椭圆褐叶
    LeafVariant(width = 0.10f, depth = 0.08f, color = Color4(0.80f, 0.45f, 0.10f, 0.95f)), // 小橙叶
    LeafVariant(width = 0.14f, depth = 0.09f, color = Color4(0.68f, 0.50f, 0.15f, 0.95f)), // 标准秋叶
)

private data class LeafVariant(
    val width: Float,
    val depth: Float,
    val color: Color4,
)

private const val MUD_SIZE = 0.10f
private const val CAT_HAIR_SIZE = 0.06f

/**
 * 单个污渍记录。
 *
 * @param entity 渲染实体
 * @param worldPos 世界坐标
 * @param gridKey 空间分区网格键
 * @param use3dDistance 是否使用 3D 距离检测（墙面/玻璃等垂直表面用 true）
 * @param baseScale 实体初始缩放（清洁时按进度逐渐缩小，作为"正在被清理"的视觉反馈）
 * @param difficulty 清洁难度系数，越大需要停留清洁的时间越长
 * @param progress 当前清洁进度（0~1），达到阈值后污渍消失
 */
private data class StainPiece(
    val entity: Entity,
    val worldPos: Vector3,
    val gridKey: Pair<Int, Int>,
    val stainType: StainType,
    val zone: CleaningZone = CleaningZone.FLOOR,
    val use3dDistance: Boolean = false,
    val baseScale: Float = 1f,
    val difficulty: Float = 1f,
    var progress: Float = 0f,
    /** 该污渍依附的真实锚点 UUID；锚点失效时据此销毁，避免家具移动后悬空。 */
    val anchorUUID: java.util.UUID? = null,
)

/**
 * 世界坐标下的 XZ 轴对齐矩形。
 */
private data class XZRect(val minX: Float, val minZ: Float, val maxX: Float, val maxZ: Float) {
    fun contains(x: Float, z: Float): Boolean = x in minX..maxX && z in minZ..maxZ
}

/**
 * 污渍生成表面。
 *
 * 复用 [FloorSurface] 结构，但可表示地面、桌面、墙面、沙发、玻璃等任意平面。
 *
 * @param avoidRect 需要避开的矩形（用于"桌下"这类与主地面重叠的补充表面）
 */
private data class StainSurface(
    val position: Vector3,
    val rotation: Quat,
    val bounds: Vector2,
    val isVertical: Boolean = false,
    val zone: CleaningZone = CleaningZone.FLOOR,
    val avoidRect: XZRect? = null,
    val anchorUUID: java.util.UUID? = null,
)

/**
 * 管理各区域、各类型污渍的生成与清洁。
 *
 * 支持：
 * - 多区域：地面/桌面/沙发/玻璃/墙面
 * - 多污渍：彩带/落叶/泥巴/水渍/岩浆/灰尘
 * - 不同工具匹配（吸尘/洗地/抹布）
 * - 按颜色/类型缓存材质，共享减少 DrawCall
 * - 二维网格空间分区，清洁检测接近 O(1)
 */
object DirtManager {
    val root: Entity = Entity()

    private val stainPieces = mutableListOf<StainPiece>()
    private val stainGrid = mutableMapOf<Pair<Int, Int>, MutableList<StainPiece>>()
    private val surfaceParents = mutableListOf<Entity>()
    /** 真实锚点 → 该锚点上污渍的父实体，锚点失效时整组销毁。 */
    private val surfaceParentByAnchor = mutableMapOf<java.util.UUID, Entity>()

    /** 自由模式补污渍时复用最近一次的生成参数，避免重新扫描房间。 */
    private var lastSpawnSurfaces: List<StainSurface> = emptyList()
    private var lastSpawnStainType: StainType = StainType.CONFETTI
    private var lastSpawnHmdPosition: Vector3 = Vector3(0f, 0f, 0f)
    private var lastSpawnMeshes: Map<StainType, List<MeshResource>> = emptyMap()

    /** 本局各区域实际生成的污渍数（面积换算后的真实值，作为清单分母）。 */
    private var spawnedByZone: Map<CleaningZone, Int> = emptyMap()

    /** 本局生成的污渍总数，用于计算整体清洁度与完成率。 */
    private var totalSpawned = 0

    /** 本局已彻底清除的污渍数。 */
    private var cleanedTotal = 0

    private val _remainingCount = MutableStateFlow(0)

    /** 剩余污渍数量（供 UI 订阅）。 */
    val remainingCountFlow: StateFlow<Int> = _remainingCount

    private const val CLEAN_COMBO_TIMEOUT_MS = 2000L
    private const val BASE_CLEAN_SCORE = 10
    private const val COMBO_SCORE_BONUS = 3

    private var comboCount = 0
    private var lastCleanTime = 0L

    private val partyColors = listOf(
        Color4(1.00f, 0.20f, 0.20f, 0.90f),
        Color4(1.00f, 0.75f, 0.10f, 0.90f),
        Color4(0.15f, 0.55f, 1.00f, 0.90f),
        Color4(0.20f, 0.85f, 0.30f, 0.90f),
        Color4(0.80f, 0.20f, 1.00f, 0.90f),
        Color4(1.00f, 0.50f, 0.10f, 0.90f),
        Color4(1.00f, 0.35f, 0.70f, 0.90f),
        Color4(0.10f, 0.90f, 1.00f, 0.90f),
    )

    /** 落叶基准色（枯叶的暖棕色）。 */
    private val LEAF_COLOR = Color4(0.55f, 0.32f, 0.12f, 0.90f)

    /** 泥巴基准色（深褐）。 */
    private val MUD_COLOR = Color4(0.32f, 0.22f, 0.15f, 0.92f)

    /** 猫毛基准色（灰白）。 */
    private val CAT_HAIR_COLOR = Color4(0.85f, 0.82f, 0.78f, 0.90f)

    /** 缓存落叶变体材质（按变体索引）。 */
    private val leafMaterials = mutableMapOf<Int, PhysicallyBasedMaterial>()

    /** 缓存通用几何体。 */
    private val meshes by lazy {
        StainMeshes(
            confettiPlane = MeshResource.createPlane(CONFETTI_WIDTH, CONFETTI_DEPTH, 0f)
                ?: MeshResource.createBox(Vector3(CONFETTI_WIDTH, 0.004f, CONFETTI_DEPTH), 0f),
            confettiBox = MeshResource.createBox(Vector3(CONFETTI_WIDTH, 0.004f, CONFETTI_DEPTH), 0f)
                ?: MeshResource.createPlane(CONFETTI_WIDTH, CONFETTI_DEPTH, 0f),
            leafVariants = LEAF_VARIANTS.map { variant ->
                LeafMeshes(
                    plane = MeshResource.createPlane(variant.width, variant.depth, 0f)
                        ?: MeshResource.createBox(Vector3(variant.width, 0.004f, variant.depth), 0f),
                    box = MeshResource.createBox(Vector3(variant.width, 0.004f, variant.depth), 0f)
                        ?: MeshResource.createPlane(variant.width, variant.depth, 0f),
                )
            },
            mudSphere = MeshResource.createSphere(MUD_SIZE)
                ?: MeshResource.createBox(Vector3(MUD_SIZE), 0f),
            catHairSphere = MeshResource.createSphere(CAT_HAIR_SIZE)
                ?: MeshResource.createBox(Vector3(CAT_HAIR_SIZE), 0f),
        )
    }

    /**
     * 根据 [config] 在检测到的真实表面上生成对应污渍。
     */
    suspend fun spawnWithConfig(
        surface: FloorSurface,
        config: CleaningConfig,
        hmdPosition: Vector3 = Vector3(0f, 0f, 0f),
        stainMeshes: Map<StainType, List<MeshResource>> = emptyMap(),
    ) {
        // 保存生成参数，供自由模式在清完后原地补充污渍
        lastSpawnHmdPosition = hmdPosition
        lastSpawnMeshes = stainMeshes
        lastSpawnStainType = config.tasks.firstOrNull()?.stainType ?: StainType.CONFETTI
        lastSpawnSurfaces = config.tasks.flatMap { surfacesForZone(it.zone, surface) }
        if (config.isEmpty) {
            spawnDirtGrid(surface, hmdPosition, stainMeshes)
            return
        }

        reset()

        var createdTotal = 0
        var surfaceTotal = 0
        val zoneCounts = mutableMapOf<CleaningZone, Int>()
        config.tasks.forEach { task ->
            val stainSurfaces = surfacesForZone(task.zone, surface)
            surfaceTotal += stainSurfaces.size
            var taskCreated = 0
            // 按面积分配数量：桌下这类补充表面也能拿到合理的污渍数量
            val totalArea = stainSurfaces
                .sumOf { (it.bounds.x * it.bounds.y).toDouble() }
                .toFloat()
                .coerceAtLeast(1f)

            // 规模：不是固定"每处多少面积"，而是按可清洁面积换算污渍密度。
            // 用户设定的 targetCount 作为"相对标准房间的密度倍率"参与计算，
            // 这样小房间不会被塞爆、大房间也不会少到没内容可清。
            val desiredTotal = StainScaling.targetCountFor(
                area = totalArea,
                requestedCount = task.targetCount,
                nominalCount = task.zone.nominalTargetCount(),
                maxCount = maxStainPieces(),
            )

            stainSurfaces.forEach { stainSurface ->
                val area = stainSurface.bounds.x * stainSurface.bounds.y
                val countPerSurface =
                    ((desiredTotal * (area / totalArea)).toInt()).coerceAtLeast(1)

                val created = spawnStainsOnSurface(
                    stainSurface = stainSurface,
                    stainType = task.stainType,
                    requestedCount = countPerSurface,
                    hmdPosition = hmdPosition,
                    startOffset = createdTotal,
                    stainMeshes = stainMeshes,
                )
                createdTotal += created
                taskCreated += created
                Log.i(
                    "DirtManager",
                    "surface zone=${stainSurface.zone.id} area=${"%.1f".format(area)}m2 " +
                        "request=$countPerSurface created=$created",
                )
            }
            zoneCounts[task.zone] = taskCreated
        }
        spawnedByZone = zoneCounts
        totalSpawned = createdTotal
        _remainingCount.value = createdTotal
        Log.i(
            "DirtManager",
            "spawn ${config.tasks.size} task(s) -> $createdTotal stains on $surfaceTotal surface(s)",
        )
    }

    /**
     * 自由模式专用：污渍全部清完后，用最近一次的生成参数原地补充一批。
     *
     * 与 [spawnWithConfig] 的区别是不重置累计计数 [totalSpawned]/[cleanedTotal]，
     * 因为自由模式没有"一局结束"，可以无限续玩；同时施加单局上限护栏避免无限堆积。
     *
     * @return 本次新补充的污渍数；0 表示尚未生成过或已达到上限。
     */
    suspend fun respawnForFreeMode(): Int {
        val targetSurface = lastSpawnSurfaces.firstOrNull() ?: return 0
        // 性能护栏：场上污渍过多时不再补充
        if (stainPieces.size >= maxStainPieces() / 2) return 0

        val created = spawnStainsOnSurface(
            stainSurface = targetSurface,
            stainType = lastSpawnStainType,
            requestedCount = MIN_PER_SURFACE_STAINS + 2,
            hmdPosition = lastSpawnHmdPosition,
            startOffset = totalSpawned,
            stainMeshes = lastSpawnMeshes,
        )
        totalSpawned += created
        _remainingCount.value = stainPieces.size
        Log.i("DirtManager", "free mode respawned $created stains (total alive=${stainPieces.size})")
        return created
    }

    /**
     * 在 [surface] 上随机散落彩带（无配置时的默认行为）。
     *
     * 数量按「可清洁面积 × 污渍密度」估算，密度随房间面积自适应，
     * 再做上下限与总量裁剪；位置由随机散布算法决定，不再是规则网格。
     */
    suspend fun spawnDirtGrid(
        surface: FloorSurface,
        hmdPosition: Vector3 = Vector3(0f, 0f, 0f),
        stainMeshes: Map<StainType, List<MeshResource>> = emptyMap(),
    ) {
        reset()

        val stainSurfaces = surfacesForZone(CleaningZone.FLOOR, surface)
        val totalArea = stainSurfaces
            .sumOf { (it.bounds.x * it.bounds.y).toDouble() }
            .toFloat()
            .coerceAtLeast(1f)

        val density = StainScaling.densityForArea(totalArea)
        val desiredTotal = (totalArea * density)
            .toInt()
            .coerceIn(StainScaling.MIN_STAIN_COUNT, maxStainPieces())

        var createdTotal = 0
        stainSurfaces.forEach { stainSurface ->
            val area = stainSurface.bounds.x * stainSurface.bounds.y
            val requestedCount =
                ((desiredTotal * (area / totalArea)).toInt()).coerceAtLeast(MIN_PER_SURFACE_STAINS)

            createdTotal += spawnStainsOnSurface(
                stainSurface = stainSurface,
                stainType = StainType.CONFETTI,
                requestedCount = requestedCount,
                hmdPosition = hmdPosition,
                stainMeshes = stainMeshes,
            )
        }
        totalSpawned = createdTotal
        _remainingCount.value = createdTotal
        Log.i(
            "DirtManager",
            "spawn default confetti -> $createdTotal stains (area=${"%.1f".format(totalArea)}m2 " +
                "density=${"%.2f".format(density)}/m2)",
        )
    }

    /**
     * 在指定表面上生成 [stainType] 污渍。
     *
     * 散布策略：随机簇心 + 拒绝采样（泊松式），避免出现规则网格；
     * 同时随机旋转与随机缩放，让真实污渍看起来更自然。
     */
    private suspend fun spawnStainsOnSurface(
        stainSurface: StainSurface,
        stainType: StainType,
        requestedCount: Int,
        hmdPosition: Vector3,
        startOffset: Int = 0,
        stainMeshes: Map<StainType, List<MeshResource>> = emptyMap(),
    ): Int {
        val tripomeshes = stainMeshes[stainType]
        val parent = Entity().apply {
            components[TransformComponent::class.java]?.apply {
                position = stainSurface.position
                quaternion = stainSurface.rotation
            }
        }
        surfaceParents.add(parent)
        if (stainSurface.anchorUUID != null) {
            surfaceParentByAnchor[stainSurface.anchorUUID!!] = parent
        }
        root.addChild(parent)

        val parentPos = stainSurface.position
        val parentRot = stainSurface.rotation

        val (spacingX, spacingZ, heightOffset, nearMesh, farMesh) = meshSpecsFor(stainType)
        val random = Random.Default

        // 随机散布位置（局部坐标）
        val minSpacing = maxOf(spacingX, spacingZ) * 0.8f
        val localPositions = scatterLocalPositions(
            stainSurface = stainSurface,
            stainType = stainType,
            count = requestedCount,
            minSpacing = minSpacing,
            random = random,
        )

        var createdCount = 0
        val totalCapacityLeft = maxStainPieces() - stainPieces.size
        val limit = localPositions.size.coerceAtMost(totalCapacityLeft)

        for (localPos in localPositions) {
            if (createdCount >= limit) break

            val worldPos = parentPos + parentRot.rotateVector(localPos)
            val dist = if (stainSurface.isVertical) {
                distance3d(worldPos, hmdPosition)
            } else {
                horizontalDistance(worldPos, hmdPosition)
            }

            // 优先使用 Tripo 预生成模型的随机形态；落叶仍保留 5 个程序化变体作为 fallback
            val tripomesh = if (!tripomeshes.isNullOrEmpty()) tripomeshes.random(random) else null
            val (leafMesh, leafMaterial) = if (stainType == StainType.LEAVES && tripomesh == null) {
                val variantIdx = random.nextInt(LEAF_VARIANTS.size)
                val variantMeshes = meshes.leafVariants[variantIdx]
                val variantMaterial = leafMaterials.getOrPut(variantIdx) {
                    PhysicallyBasedMaterial.create().apply {
                        setBaseColor(LEAF_VARIANTS[variantIdx].color)
                        setOpacity(LEAF_VARIANTS[variantIdx].color.alpha)
                    }
                }
                val m = if (dist < LOD_DISTANCE) variantMeshes.plane else variantMeshes.box
                m to variantMaterial
            } else {
                null to null
            }

            val mesh = tripomesh ?: leafMesh ?: if (dist < LOD_DISTANCE) nearMesh else farMesh
            // 每处污渍使用自己的材质实例与配色：彩带取随机派对色，
            // 其余类型使用各自的固有色，避免所有污渍看起来是同一个颜色。
            val pieceMaterial = leafMaterial ?: materialFor(stainType, random)

            // 随机大小，避免每个污渍完全一致
            val scale = 0.85f + random.nextFloat() * 0.35f

            val entity = Entity().apply {
                components.set(ModelComponent(mesh, pieceMaterial))
            }
            entity.components[TransformComponent::class.java]?.apply {
                position = localPos
                quaternion = rotationFor(stainType, random)
                scaleVector = Vector3(scale, scale, scale)
            }
            parent.addChild(entity)

            val gridKey = worldPosToGridKey(worldPos)
            val piece = StainPiece(
                entity = entity,
                worldPos = worldPos,
                gridKey = gridKey,
                stainType = stainType,
                zone = stainSurface.zone,
                use3dDistance = stainSurface.isVertical,
                baseScale = scale,
                difficulty = difficultyFor(stainType),
                anchorUUID = stainSurface.anchorUUID,
            )
            stainPieces.add(piece)
            stainGrid.getOrPut(gridKey) { mutableListOf() }.add(piece)

            createdCount++
            if ((startOffset + createdCount) % 20 == 0) yield()
        }
        return createdCount
    }

    /**
     * 在表面上生成随机散布的位置（局部坐标）。
     *
     * 1. 随机挑选若干"簇心"，模拟真实的成片污渍区域
     * 2. 每个污渍围绕簇心做随机偏移
     * 3. 用最小间距做拒绝采样，避免堆在一起；家具占位内的点会被跳过
     */
    private fun scatterLocalPositions(
        stainSurface: StainSurface,
        stainType: StainType,
        count: Int,
        minSpacing: Float,
        random: Random,
    ): List<Vector3> {
        if (count <= 0) return emptyList()

        val halfW = stainSurface.bounds.x / 2f
        val halfD = stainSurface.bounds.y / 2f
        val margin = minSpacing * 0.5f

        // 簇心：数量随污渍数增长，但保持稀疏
        val clusterCount = (count / 7).coerceIn(2, 8)
        val clusters = (0 until clusterCount).map {
            Offset(
                random.nextFloat() * (halfW * 1.6f - margin) - (halfW * 0.8f - margin),
                random.nextFloat() * (halfD * 1.6f - margin) - (halfD * 0.8f - margin),
            )
        }

        val accepted = mutableListOf<Pair<Float, Float>>()
        val result = mutableListOf<Vector3>()

        repeat(count) {
            var chosen: Pair<Float, Float>? = null
            repeat(12) {
                if (chosen != null) return@repeat
                val center = clusters[random.nextInt(clusters.size)]
                val angle = random.nextFloat() * 2f * Math.PI.toFloat()
                val radius = minSpacing * (0.4f + random.nextFloat() * 2.2f)
                val px = (center.x + kotlin.math.cos(angle) * radius)
                    .coerceIn(-halfW + margin, halfW - margin)
                val pz = (center.y + kotlin.math.sin(angle) * radius)
                    .coerceIn(-halfD + margin, halfD - margin)

                val tooClose = accepted.any { other ->
                    val dx = other.first - px
                    val dz = other.second - pz
                    dx * dx + dz * dz < minSpacing * minSpacing
                }
                if (!tooClose) {
                    chosen = px to pz
                }
            }
            val point = chosen ?: return@repeat
            accepted.add(point)

            // 家具内部不放污渍
            val world = stainSurface.position + stainSurface.rotation.rotateVector(
                Vector3(point.first, 0f, point.second),
            )
            if (isInsideFurniture(world)) return@repeat

            // 桌下表面与主地面重叠的部分不再重复生成，避免同一位置出现两处污渍
            stainSurface.avoidRect?.let { rect ->
                if (rect.contains(world.x, world.z)) return@repeat
            }

            val height = when {
                stainSurface.isVertical -> 0f
                stainType == StainType.MUD -> MUD_SIZE / 2f
                stainType == StainType.CAT_HAIR -> CAT_HAIR_SIZE / 2f
                else -> 0.008f
            }
            val local = if (stainSurface.isVertical) {
                Vector3(point.first, point.second, if (stainType == StainType.MUD) 0.02f else 0.06f)
            } else {
                Vector3(point.first, height, point.second)
            }
            result.add(local)
        }
        return result
    }

    /**
     * 主地面表面在世界坐标下的 XZ 轴对齐包围盒。
     */
    private fun worldRectOf(surface: FloorSurface): XZRect {
        val halfW = surface.bounds.x / 2f
        val halfD = surface.bounds.y / 2f
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE
        var maxZ = -Float.MAX_VALUE
        listOf(
            Vector3(-halfW, 0f, -halfD),
            Vector3(halfW, 0f, -halfD),
            Vector3(halfW, 0f, halfD),
            Vector3(-halfW, 0f, halfD),
        ).forEach { local ->
            val world = surface.position + surface.rotation.rotateVector(local)
            if (world.x < minX) minX = world.x
            if (world.x > maxX) maxX = world.x
            if (world.z < minZ) minZ = world.z
            if (world.z > maxZ) maxZ = world.z
        }
        return XZRect(minX, minZ, maxX, maxZ)
    }

    /**
     * 判断世界坐标是否落在家具网格内部。
     *
     * 规则：
     * - 点在家具顶面之上（例如桌面上的污渍）不算在家具内部；
     * - 桌子/椅子下方是开放空间，允许放置地面污渍（弯腰时能清洁桌下）；
     * - 沙发、柜子、床等"实心到地面"的家具仍然排除内部点位。
     */
    private fun isInsideFurniture(worldPos: Vector3): Boolean {
        return RoomSurfaceManager.getAllFurnitureMeshes().any { anchor ->
            val size = anchor.boundingBoxSize
            if (size.x <= 0.05f || size.z <= 0.05f) return@any false
            val center = anchor.transform.position
            val halfX = size.x / 2f
            val halfZ = size.z / 2f
            val dx = worldPos.x - center.x
            val dz = worldPos.z - center.z
            if (!(abs(dx) < halfX && abs(dz) < halfZ)) return@any false

            val topY = center.y + size.y / 2f
            // 家具顶面之上（例如桌面上的污渍）不算在家具内部
            if (worldPos.y > topY - 0.03f) return@any false

            // 桌下是开放空间，允许地面污渍
            if (anchor.semantics.any {
                    it == SemanticLabelType.TABLE || it == SemanticLabelType.CHAIR
                }
            ) {
                return@any false
            }

            worldPos.y > center.y - 0.2f && worldPos.y < topY
        }
    }

    /**
     * 清洁 [position] 周围 [radius] 范围内的污渍。
     *
     * 判定方式参考 Steam 同类清洁游戏：**污渍不是一个"碰到就没"的开关，
     * 而是一个连续量**——工具必须持续作用在同一处污渍上，进度才会累积；
     * 移开视线后进度会缓慢衰减，避免"点一下就攒满"。
     *
     * 清洁进度达到阈值后污渍才会消失（消失即"被吸走"，不做堆积）。
     *
     * @param dtSeconds 本次作用时长（秒），用于把进度换算成"停留时间"
     * @return 本次**彻底清除**的污渍数量，并更新连击计数。
     */
    fun cleanAt(
        position: Vector3,
        radius: Float = CLEAN_RADIUS,
        tool: CleaningTool = CleaningTool.VACUUM,
        dtSeconds: Float = 0f,
    ): Int {
        var cleaned = 0
        val centerKey = worldPosToGridKey(position)
        // 工具差异化：功率、作用半径、特长污渍加成均由 ToolProfile 提供
        val profile = ToolProfiles.forTool(tool)
        val effectiveRadius = radius * profile.radius
        val radiusSq = effectiveRadius * effectiveRadius
        // 本次正在被作用的污渍：只有它们不参与衰减
        val touched = HashSet<StainPiece>()

        // 1) 范围内的污渍累积进度
        for (dx in -1..1) {
            for (dz in -1..1) {
                val key = Pair(centerKey.first + dx, centerKey.second + dz)
                val cell = stainGrid[key] ?: continue
                val iterator = cell.iterator()
                while (iterator.hasNext()) {
                    val piece = iterator.next()
                    val distSq = if (piece.use3dDistance) {
                        distance3dSq(piece.worldPos, position)
                    } else {
                        horizontalDistanceSq(piece.worldPos, position)
                    }
                    if (distSq > radiusSq) continue

                    touched.add(piece)

                    val dist = kotlin.math.sqrt(distSq)
                    // 工具效率 = 功率 × 距离衰减 × 特长加成；不匹配工具保留基础效率避免卡死
                    val typePower = if (piece.stainType.requiredTool == tool) 1f else 0.45f
                    val efficiency = profile.efficiencyFor(piece.stainType, dist, radius)
                    val rate = efficiency * typePower /
                        (CLEAN_SECONDS_PER_STAIN * piece.difficulty)

                    piece.progress = (piece.progress + dtSeconds * rate).coerceIn(0f, 1f)
                    applyProgressVisual(piece)

                    if (piece.progress >= CLEAN_THRESHOLD) {
                        // 被吸走的污渍直接消失，不在吸尘器上堆积
                        FeedbackManager.playCleanSuccess(piece.worldPos)
                        FeedbackManager.playSparkle(piece.worldPos, sparkleColorFor(piece.entity))
                        FeedbackManager.fadeOutEntity(piece.entity)
                        iterator.remove()
                        stainPieces.remove(piece)
                        touched.remove(piece)
                        cleaned++
                        cleanedTotal++
                    }
                }
            }
        }

        // 2) 没有被作用的污渍进度缓慢衰减（移开视线后进度会慢慢退去）
        if (dtSeconds > 0f && stainPieces.isNotEmpty()) {
            val decay = CLEAN_PROGRESS_DECAY * dtSeconds
            stainPieces.forEach { piece ->
                if (piece.progress > 0f && piece !in touched) {
                    piece.progress = (piece.progress - decay).coerceAtLeast(0f)
                    applyProgressVisual(piece)
                }
            }
        }

        if (cleaned > 0) {
            val now = System.currentTimeMillis()
            if (now - lastCleanTime > CLEAN_COMBO_TIMEOUT_MS) comboCount = 0
            comboCount += cleaned
            lastCleanTime = now
            _remainingCount.value = stainPieces.size
        }

        return cleaned
    }

    /**
     * 按清洁进度缩放污渍实体：进度越高污渍越小，给用户"正在被清掉"的直观反馈。
     */
    private fun applyProgressVisual(piece: StainPiece) {
        val shrink = (1f - 0.65f * piece.progress).coerceAtLeast(0.35f)
        val scale = piece.baseScale * shrink
        piece.entity.components[TransformComponent::class.java]?.scaleVector =
            Vector3(scale, scale, scale)
    }

    /**
     * 污渍类型的清洁难度系数：越难清洁，停留时间越长。
     */
    private fun difficultyFor(stainType: StainType): Float = when (stainType) {
        StainType.CONFETTI -> 1.0f
        StainType.LEAVES -> 0.85f
        StainType.MUD -> 1.5f
        StainType.CAT_HAIR -> 1.25f
    }

    fun remainingCount(): Int = stainPieces.size
    fun totalCount(): Int = stainPieces.size

    /** 各区域剩余污渍数，用于驱动本局任务清单的逐项打勾。 */
    fun remainingByZone(): Map<CleaningZone, Int> =
        stainPieces.groupingBy { it.zone }.eachCount()

    /** 各区域本局实际生成的污渍数（清单分母）。 */
    fun spawnedByZone(): Map<CleaningZone, Int> = spawnedByZone

    /** 剩余污渍的世界坐标，用于小地图投影。 */
    fun remainingPositions(): List<Vector3> = stainPieces.map { it.worldPos }

    /**
     * 整体清洁度（0~100）：已彻底清除的污渍按 100% 计，
     * 正在清理中的污渍按当前进度折算。
     */
    fun cleanlinessPercent(): Int {
        if (totalSpawned <= 0) return 0
        val accumulated = stainPieces.sumOf { it.progress.toDouble() }.toFloat()
        val percent = ((cleanedTotal + accumulated) / totalSpawned * 100f).toInt()
        return percent.coerceIn(0, 100)
    }

    /** 本局生成的污渍总数（用于结算时的完成率与评级）。 */
    fun spawnedCount(): Int = totalSpawned

    /**
     * 最近污渍的指引信息。
     *
     * @param position 目标污渍的世界坐标
     * @param stainType 目标污渍类型
     * @param distance 与光标的距离（米）
     */
    data class StainGuide(
        val position: Vector3,
        val stainType: StainType,
        val distance: Float,
    )

    private val _guide = MutableStateFlow<StainGuide?>(null)

    /** 当前指引目标（离光标最近的未清洁污渍）。 */
    val guide: StateFlow<StainGuide?> = _guide

    /** 指引标记（地面发光圆环 + 悬浮信标）。 */
    private var guideMarker: Entity? = null

    /**
     * 找到离光标最近的未清洁污渍。
     */
    fun nearestStain(cursor: Vector3): StainGuide? {
        var best: StainGuide? = null
        var bestDistance = Float.MAX_VALUE
        stainPieces.forEach { piece ->
            val distance = distance3d(piece.worldPos, cursor)
            if (distance < bestDistance) {
                bestDistance = distance
                best = StainGuide(piece.worldPos, piece.stainType, distance)
            }
        }
        return best
    }

    /**
     * 更新指引标记，让用户明确知道应该对准哪里清洁。
     *
     * @param cursor 当前工具光标位置
     * @return 当前指引目标
     */
    fun updateGuide(cursor: Vector3): StainGuide? {
        val target = nearestStain(cursor)
        _guide.value = target
        val marker = guideMarker
        if (target == null) {
            marker?.components[TransformComponent::class.java]?.scaleVector = Vector3(0f, 0f, 0f)
            return null
        }
        val active = marker ?: createGuideMarker()
        active.components[TransformComponent::class.java]?.apply {
            position = target.position + Vector3(0f, 0.012f, 0f)
            quaternion = Quat.identity()
            scaleVector = Vector3(1f, 1f, 1f)
        }
        return target
    }

    /**
     * 创建指引标记实体（发光圆环 + 信标球）。
     */
    private fun createGuideMarker(): Entity {
        val material = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(1.0f, 0.72f, 0.15f, 0.95f))
            setOpacity(0.95f)
        }
        val ringMesh = MeshResource.createTorus(0.13f, 0.014f)
        val beaconMesh = MeshResource.createSphere(0.022f)

        val ring = Entity().apply {
            if (ringMesh != null) {
                components.set(ModelComponent(ringMesh, material))
            }
        }
        val beacon = Entity().apply {
            if (beaconMesh != null) {
                components.set(ModelComponent(beaconMesh, material))
            }
            components[TransformComponent::class.java]?.position = Vector3(0f, 0.14f, 0f)
        }
        val marker = Entity().apply {
            addChild(ring)
            addChild(beacon)
            components[TransformComponent::class.java]?.scaleVector = Vector3(0f, 0f, 0f)
        }
        root.addChild(marker)
        guideMarker = marker
        return marker
    }

    /** 当前清洁连击数。 */
    fun currentCombo(): Int = comboCount

    /** 根据当前连击计算本次清洁每处污渍的分数。 */
    fun scorePerStain(): Int = BASE_CLEAN_SCORE + (comboCount.coerceAtLeast(1) - 1) * COMBO_SCORE_BONUS

    /** 重置连击，游戏结束/切换模式时调用。 */
    fun resetCombo() {
        comboCount = 0
        lastCleanTime = 0
    }

    /**
     * 找到 [position] 附近最近的污渍所属区域，用于自动切换清洁工具。
     */
    fun nearestZone(position: Vector3, radius: Float = 0.5f): CleaningZone? {
        var nearest: StainPiece? = null
        var nearestDistSq = Float.MAX_VALUE
        val radiusSq = radius * radius
        val centerKey = worldPosToGridKey(position)

        for (dx in -2..2) {
            for (dz in -2..2) {
                val key = Pair(centerKey.first + dx, centerKey.second + dz)
                val cell = stainGrid[key] ?: continue
                for (piece in cell) {
                    val distSq = if (piece.use3dDistance) {
                        distance3dSq(piece.worldPos, position)
                    } else {
                        horizontalDistanceSq(piece.worldPos, position)
                    }
                    if (distSq <= radiusSq && distSq < nearestDistSq) {
                        nearest = piece
                        nearestDistSq = distSq
                    }
                }
            }
        }
        return nearest?.zone
    }

    fun reset() {
        stainPieces.forEach { it.entity.destroy() }
        stainPieces.clear()
        stainGrid.clear()
        surfaceParents.forEach { it.destroy() }
        surfaceParents.clear()
        surfaceParentByAnchor.clear()
        totalSpawned = 0
        cleanedTotal = 0
        _remainingCount.value = 0
        _guide.value = null
        guideMarker?.components[TransformComponent::class.java]?.scaleVector = Vector3(0f, 0f, 0f)
        resetCombo()
    }

    /**
     * 锚点失效（家具被移除或挪动）：销毁该锚点对应的全部污渍，不做重建。
     *
     * 简洁版处理，符合竞赛优先级——必要且主要的功能先成立：
     * 污渍依附的真实家具不存在/移位后，旧污渍会悬空，直接清掉比留在错误位置更合理。
     * 计数（remaining/total/清单）都从 stainPieces 派生，删除后 UI 自动同步。
     */
    fun onAnchorInvalidated(uuid: java.util.UUID) {
        val doomed = stainPieces.filter { it.anchorUUID == uuid }
        val parent = surfaceParentByAnchor.remove(uuid)
        if (doomed.isEmpty() && parent == null) return

        doomed.forEach { piece ->
            piece.entity.destroy()
            stainPieces.remove(piece)
            stainGrid[piece.gridKey]?.remove(piece)
        }
        if (parent != null) {
            surfaceParents.remove(parent)
            parent.destroy()
        }
        _remainingCount.value = stainPieces.size
        Log.i("DirtManager", "anchor $uuid invalidated, removed ${doomed.size} stain(s)")
    }

    /**
     * 根据 [zone] 获取合适的污渍表面。
     */
    private fun surfacesForZone(zone: CleaningZone, floorSurface: FloorSurface): List<StainSurface> = when (zone) {
        CleaningZone.FLOOR -> {
            val surfaces = mutableListOf(
                StainSurface(
                    position = floorSurface.position,
                    rotation = floorSurface.rotation,
                    bounds = floorSurface.bounds,
                    zone = CleaningZone.FLOOR,
                ),
            )
            // 桌下也要有污渍：真实扫描出的地面矩形往往只覆盖房间的一小块，
            // 用户弯腰看桌子底下时如果只有桌子的框架会非常突兀，
            // 因此为每张桌子额外生成一块"桌下地面"表面。
            val floorRect = worldRectOf(floorSurface)
            RoomSurfaceManager.tableLikeMeshes().forEach { table ->
                val size = table.boundingBoxSize
                if (size.x < 0.25f || size.z < 0.25f) return@forEach
                val center = table.transform.position
                surfaces.add(
                    StainSurface(
                        position = Vector3(center.x, RoomSurfaceManager.currentFloorY(), center.z),
                        rotation = table.transform.rotation.toQuat(),
                        bounds = Vector2(size.x, size.z),
                        zone = CleaningZone.FLOOR,
                        avoidRect = floorRect,
                        anchorUUID = table.anchorUUID,
                    ),
                )
            }
            surfaces
        }
        CleaningZone.TABLE -> {
            val tables = RoomSurfaceManager.getFurnitureMeshes(SemanticLabelType.TABLE)
            if (tables.isNotEmpty()) {
                tables.map {
                    StainSurface(
                        position = it.transform.position,
                        rotation = it.transform.rotation.toQuat(),
                        bounds = Vector2(it.boundingBoxSize.x, it.boundingBoxSize.z),
                        zone = CleaningZone.TABLE,
                        anchorUUID = it.anchorUUID,
                    )
                }
            } else {
                listOf(
                    StainSurface(
                        position = Vector3(floorSurface.position.x, 0.8f, floorSurface.position.z),
                        rotation = Quat.identity(),
                        bounds = Vector2(1.2f, 0.8f),
                        zone = CleaningZone.TABLE,
                    ),
                )
            }
        }
        CleaningZone.SOFA -> {
            val sofas = RoomSurfaceManager.getFurnitureMeshes(SemanticLabelType.SOFA)
            if (sofas.isNotEmpty()) {
                sofas.map {
                    StainSurface(
                        position = it.transform.position,
                        rotation = it.transform.rotation.toQuat(),
                        bounds = Vector2(it.boundingBoxSize.x, it.boundingBoxSize.z),
                        zone = CleaningZone.SOFA,
                        anchorUUID = it.anchorUUID,
                    )
                }
            } else {
                listOf(
                    StainSurface(
                        position = Vector3(floorSurface.position.x + 0.8f, 0.45f, floorSurface.position.z - 0.5f),
                        rotation = Quat.identity(),
                        bounds = Vector2(1.0f, 0.6f),
                        zone = CleaningZone.SOFA,
                    ),
                )
            }
        }
        CleaningZone.GLASS -> {
            // 玻璃：在房间前方生成垂直平面
            listOf(
                StainSurface(
                    position = Vector3(floorSurface.position.x, 1.2f, floorSurface.position.z - 1.5f),
                    rotation = Quat.identity(),
                    bounds = Vector2(1.5f, 1.0f),
                    isVertical = true,
                    zone = CleaningZone.GLASS,
                ),
            )
        }
        CleaningZone.WALL -> {
            // 墙面：在房间两侧生成垂直平面
            listOf(
                StainSurface(
                    position = Vector3(floorSurface.position.x - 1.5f, 1.0f, floorSurface.position.z),
                    rotation = EulerAngles(0f, 90f, 0f).toQuat(),
                    bounds = Vector2(1.5f, 1.0f),
                    isVertical = true,
                    zone = CleaningZone.WALL,
                ),
                StainSurface(
                    position = Vector3(floorSurface.position.x + 1.5f, 1.0f, floorSurface.position.z),
                    rotation = EulerAngles(0f, -90f, 0f).toQuat(),
                    bounds = Vector2(1.5f, 1.0f),
                    isVertical = true,
                    zone = CleaningZone.WALL,
                ),
            )
        }
    }

    /**
     * 为某处污渍创建材质。
     *
     * 每处污渍使用独立材质实例，这样即使同类型污渍也可以有不同颜色：
     * - 彩带：随机取一种派对色，呈现真实的彩带缤纷感
     * - 落叶：偏暖的枯叶色（不同实例略有深浅差异）
     * - 泥巴：深褐色
     * - 猫毛：灰白色
     */
    private fun materialFor(stainType: StainType, random: Random): PhysicallyBasedMaterial {
        val baseColor = when (stainType) {
            StainType.CONFETTI -> partyColors[random.nextInt(partyColors.size)]
            StainType.LEAVES -> vary(LEAF_COLOR, random)
            StainType.MUD -> vary(MUD_COLOR, random)
            StainType.CAT_HAIR -> vary(CAT_HAIR_COLOR, random)
        }
        return PhysicallyBasedMaterial.create().apply {
            setBaseColor(baseColor)
            setOpacity(baseColor.alpha.coerceIn(0.3f, 1.0f))
        }
    }

    /**
     * 在基准色上做轻微明暗扰动，让同类污渍不显得完全一致。
     */
    private fun vary(base: Color4, random: Random): Color4 {
        val factor = 0.85f + random.nextFloat() * 0.30f
        return Color4(
            (base.red * factor).coerceIn(0f, 1f),
            (base.green * factor).coerceIn(0f, 1f),
            (base.blue * factor).coerceIn(0f, 1f),
            base.alpha,
        )
    }

    private fun meshSpecsFor(stainType: StainType): MeshSpecs = when (stainType) {
        StainType.CONFETTI -> MeshSpecs(
            spacingX = CONFETTI_WIDTH + CONFETTI_SPACING,
            spacingZ = CONFETTI_DEPTH + CONFETTI_SPACING,
            heightOffset = CONFETTI_HEIGHT_OFFSET,
            nearMesh = meshes.confettiPlane,
            farMesh = meshes.confettiBox,
        )
        StainType.LEAVES -> {
            val avg = LEAF_VARIANTS.map { it.width }.average().toFloat() to
                LEAF_VARIANTS.map { it.depth }.average().toFloat()
            MeshSpecs(
                spacingX = avg.first + 0.04f,
                spacingZ = avg.second + 0.04f,
                heightOffset = 0.006f,
                nearMesh = meshes.leafVariants.first().plane,
                farMesh = meshes.leafVariants.first().box,
            )
        }
        StainType.MUD -> MeshSpecs(
            spacingX = MUD_SIZE + 0.08f,
            spacingZ = MUD_SIZE + 0.08f,
            heightOffset = MUD_SIZE / 2f,
            nearMesh = meshes.mudSphere,
            farMesh = meshes.mudSphere,
        )
        StainType.CAT_HAIR -> MeshSpecs(
            spacingX = CAT_HAIR_SIZE + 0.10f,
            spacingZ = CAT_HAIR_SIZE + 0.10f,
            heightOffset = CAT_HAIR_SIZE / 2f,
            nearMesh = meshes.catHairSphere,
            farMesh = meshes.catHairSphere,
        )
    }

    /**
     * 污渍朝向：全部随机，避免每个污渍角度一致。
     */
    private fun rotationFor(stainType: StainType, random: Random): Quat = when (stainType) {
        StainType.CONFETTI,
        StainType.LEAVES -> EulerAngles(0f, random.nextFloat() * 360f, 0f).toQuat()
        StainType.MUD,
        StainType.CAT_HAIR -> EulerAngles(
            (random.nextFloat() - 0.5f) * 18f,
            random.nextFloat() * 360f,
            (random.nextFloat() - 0.5f) * 18f,
        ).toQuat()
    }

    private fun sparkleColorFor(entity: Entity): Color4 {
        return partyColors.random(Random.Default)
    }

    private fun worldPosToGridKey(pos: Vector3): Pair<Int, Int> {
        return Pair(
            kotlin.math.floor(pos.x / GRID_CELL_SIZE).toInt(),
            kotlin.math.floor(pos.z / GRID_CELL_SIZE).toInt(),
        )
    }

    private fun horizontalDistance(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dz = a.z - b.z
        return kotlin.math.sqrt(dx * dx + dz * dz)
    }

    private fun horizontalDistanceSq(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dz = a.z - b.z
        return dx * dx + dz * dz
    }

    private fun distance3d(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    }

    private fun distance3dSq(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return dx * dx + dy * dy + dz * dz
    }

    private data class StainMeshes(
        val confettiPlane: MeshResource,
        val confettiBox: MeshResource,
        val leafVariants: List<LeafMeshes>,
        val mudSphere: MeshResource,
        val catHairSphere: MeshResource,
    )

    private data class LeafMeshes(
        val plane: MeshResource,
        val box: MeshResource,
    )

    private data class MeshSpecs(
        val spacingX: Float,
        val spacingZ: Float,
        val heightOffset: Float,
        val nearMesh: MeshResource,
        val farMesh: MeshResource,
    )
}
