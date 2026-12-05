package com.roomhero.app.manager

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.roomhero.app.model.CleaningConfig
import com.roomhero.app.model.CleaningZone
import com.roomhero.app.model.StainType
import kotlin.random.Random
import kotlinx.coroutines.yield

private const val CONFETTI_WIDTH = 0.26f
private const val CONFETTI_DEPTH = 0.08f
private const val CONFETTI_SPACING = 0.06f
private const val CONFETTI_HEIGHT_OFFSET = 0.008f
private const val MAX_DIRT_PIECES = 200

// 空间分区单元大小：约 2 倍清洁半径，保证相邻网格覆盖全部可能命中范围
private const val GRID_CELL_SIZE = 0.35f
private const val CLEAN_RADIUS = 0.18f

// LOD：距离 HMD 超过此值的彩带用低模 box，减少远距离三角面
private const val LOD_DISTANCE = 1.5f

/**
 * 单张彩带记录。
 *
 * @param entity 渲染实体
 * @param worldPos 世界坐标（用于距离检测，避免父节点旋转后本地坐标误判）
 * @param gridKey 空间分区网格键
 */
private data class ConfettiPiece(
    val entity: Entity,
    val worldPos: Vector3,
    val gridKey: Pair<Int, Int>,
)

/**
 * 管理地面上的彩带纸屑。
 *
 * 彩带会锚定到 [FloorSurface]：若检测到真实地面则贴合真实地面，
 * 否则使用 fallback 虚拟地面，保证 Emulator 与无 Spatial Data 场景也能运行。
 *
 * 性能优化：
 * - 按颜色缓存 [PhysicallyBasedMaterial]，同颜色彩带共享材质，减少 GPU 状态切换
 * - 使用二维网格空间分区，清洁检测从 O(n) 降到接近 O(1)
 * - 距离比较使用平方，避免每帧开方
 */
object DirtManager {
    val root: Entity = Entity()

    private val confettiPieces = mutableListOf<ConfettiPiece>()
    private val confettiGrid = mutableMapOf<Pair<Int, Int>, MutableList<ConfettiPiece>>()
    private var floorEntity: Entity? = null

    private val partyColors = listOf(
        Color4(1.00f, 0.20f, 0.20f, 0.90f), // 红
        Color4(1.00f, 0.75f, 0.10f, 0.90f), // 金
        Color4(0.15f, 0.55f, 1.00f, 0.90f), // 蓝
        Color4(0.20f, 0.85f, 0.30f, 0.90f), // 绿
        Color4(0.80f, 0.20f, 1.00f, 0.90f), // 紫
        Color4(1.00f, 0.50f, 0.10f, 0.90f), // 橙
        Color4(1.00f, 0.35f, 0.70f, 0.90f), // 粉
        Color4(0.10f, 0.90f, 1.00f, 0.90f), // 青
    )

    /** 不同污渍类型的主色调。 */
    private val stainColors = mapOf(
        StainType.DUST to Color4(0.70f, 0.68f, 0.62f, 0.80f),
        StainType.LEAVES to Color4(0.60f, 0.35f, 0.15f, 0.90f),
        StainType.MUD to Color4(0.35f, 0.25f, 0.18f, 0.92f),
        StainType.WATER to Color4(0.30f, 0.50f, 0.75f, 0.70f),
        StainType.MAGMA to Color4(1.00f, 0.25f, 0.05f, 0.95f),
        StainType.CONFETTI to null, // 使用 partyColors
    )

    /** 近景高质量彩带 mesh：plane，仅 2 个三角形。 */
    private val planeMesh by lazy {
        MeshResource.createPlane(CONFETTI_WIDTH, CONFETTI_DEPTH, 0f)
            ?: MeshResource.createBox(Vector3(CONFETTI_WIDTH, 0.004f, CONFETTI_DEPTH), 0f)
    }

    /** 远景低模彩带 mesh：box，12 个三角形，距离远时看不出细节差异。 */
    private val boxMesh by lazy {
        MeshResource.createBox(Vector3(CONFETTI_WIDTH, 0.004f, CONFETTI_DEPTH), 0f)
            ?: MeshResource.createPlane(CONFETTI_WIDTH, CONFETTI_DEPTH, 0f)
    }

    /** 按颜色缓存材质，避免每张彩带都新建材质对象。 */
    private val confettiMaterials by lazy {
        partyColors.map { color ->
            PhysicallyBasedMaterial.create().apply {
                setBaseColor(color)
                setOpacity(0.88f)
            }
        }
    }

    /**
     * 根据 [config] 在 [surface] 上生成对应污渍。
     */
    suspend fun spawnWithConfig(surface: FloorSurface, config: CleaningConfig, hmdPosition: Vector3 = Vector3(0f, 0f, 0f)) {
        if (config.isEmpty) {
            spawnDirtGrid(surface, hmdPosition)
            return
        }

        reset()

        val stainType = config.tasks.firstOrNull()?.stainType ?: StainType.CONFETTI
        val baseColor = stainColors[stainType]
        val materials = if (baseColor != null) {
            listOf(
                PhysicallyBasedMaterial.create().apply {
                    setBaseColor(baseColor)
                    setOpacity(baseColor.alpha)
                },
            )
        } else {
            confettiMaterials
        }

        val nearMesh = planeMesh ?: return
        val farMesh = boxMesh ?: return

        val parent = Entity().apply {
            components[TransformComponent::class.java]?.apply {
                position = surface.position
                quaternion = surface.rotation
            }
        }
        floorEntity = parent
        root.addChild(parent)

        val parentPos = surface.position
        val parentRot = surface.rotation

        val totalTargets = config.totalTargets.coerceAtMost(MAX_DIRT_PIECES)
        val floorTask = config.tasks.find { it.zone == CleaningZone.FLOOR }
        val requestedCount = floorTask?.targetCount ?: totalTargets

        val area = surface.bounds.x * surface.bounds.y
        val density = requestedCount / area.coerceAtLeast(0.1f)
        val countX = kotlin.math.max(1, kotlin.math.sqrt(requestedCount.toFloat()).toInt())
        val countZ = kotlin.math.max(1, requestedCount / countX)

        val offsetX = (countX - 1) * (CONFETTI_WIDTH + CONFETTI_SPACING) / 2f
        val offsetZ = (countZ - 1) * (CONFETTI_DEPTH + CONFETTI_SPACING) / 2f

        val random = Random.Default
        var createdCount = 0
        for (x in 0 until countX) {
            for (z in 0 until countZ) {
                if (createdCount >= requestedCount) break

                val material = materials[random.nextInt(materials.size)]
                val localPos = Vector3(
                    x * (CONFETTI_WIDTH + CONFETTI_SPACING) - offsetX,
                    CONFETTI_HEIGHT_OFFSET,
                    z * (CONFETTI_DEPTH + CONFETTI_SPACING) - offsetZ,
                )
                val worldPos = parentPos + parentRot.rotateVector(localPos)
                val dist = horizontalDistance(worldPos, hmdPosition)
                val mesh = if (dist < LOD_DISTANCE) nearMesh else farMesh

                val entity = Entity().apply {
                    components.set(ModelComponent(mesh, material))
                }
                entity.components[TransformComponent::class.java]?.apply {
                    position = localPos
                    quaternion = EulerAngles(0f, random.nextFloat() * 360f, 0f).toQuat()
                }
                parent.addChild(entity)

                val gridKey = worldPosToGridKey(worldPos)
                val piece = ConfettiPiece(entity, worldPos, gridKey)
                confettiPieces.add(piece)
                confettiGrid.getOrPut(gridKey) { mutableListOf() }.add(piece)

                createdCount++
                if (createdCount % 20 == 0) yield()
            }
        }
    }

    /**
     * 在 [surface] 上生成派对彩带。
     *
     * @param hmdPosition HMD/吸尘器当前世界坐标，用于生成时决定每片彩带的 LOD mesh
     */
    suspend fun spawnDirtGrid(surface: FloorSurface, hmdPosition: Vector3 = Vector3(0f, 0f, 0f)) {
        reset()

        val nearMesh = planeMesh ?: return
        val farMesh = boxMesh ?: return
        val materials = confettiMaterials

        // 以 surface 中心为父节点，彩带使用本地坐标，自动继承地面旋转
        val parent = Entity().apply {
            components[TransformComponent::class.java]?.apply {
                position = surface.position
                quaternion = surface.rotation
            }
        }
        floorEntity = parent
        root.addChild(parent)

        val parentPos = surface.position
        val parentRot = surface.rotation

        val width = surface.bounds.x
        val depth = surface.bounds.y
        var countX = ((width - CONFETTI_SPACING) / (CONFETTI_WIDTH + CONFETTI_SPACING)).toInt().coerceAtLeast(1)
        var countZ = ((depth - CONFETTI_SPACING) / (CONFETTI_DEPTH + CONFETTI_SPACING)).toInt().coerceAtLeast(1)

        // 限制总彩带数量，避免超大房间拖垮性能
        val requestedCount = countX * countZ
        if (requestedCount > MAX_DIRT_PIECES) {
            val ratio = kotlin.math.sqrt(MAX_DIRT_PIECES.toFloat() / requestedCount)
            countX = (countX * ratio).toInt().coerceAtLeast(1)
            countZ = (countZ * ratio).toInt().coerceAtLeast(1)
        }

        val offsetX = (countX - 1) * (CONFETTI_WIDTH + CONFETTI_SPACING) / 2f
        val offsetZ = (countZ - 1) * (CONFETTI_DEPTH + CONFETTI_SPACING) / 2f

        val random = Random.Default
        var createdCount = 0
        for (x in 0 until countX) {
            for (z in 0 until countZ) {
                val colorIndex = random.nextInt(partyColors.size)
                val material = materials[colorIndex]

                val localPos = Vector3(
                    x * (CONFETTI_WIDTH + CONFETTI_SPACING) - offsetX,
                    CONFETTI_HEIGHT_OFFSET,
                    z * (CONFETTI_DEPTH + CONFETTI_SPACING) - offsetZ,
                )
                // 把本地坐标转成世界坐标，用于后续清洁检测
                val worldPos = parentPos + parentRot.rotateVector(localPos)

                // 根据与 HMD 的距离选择 LOD mesh
                val dist = horizontalDistance(worldPos, hmdPosition)
                val mesh = if (dist < LOD_DISTANCE) nearMesh else farMesh

                val entity = Entity().apply {
                    components.set(ModelComponent(mesh, material))
                }
                entity.components[TransformComponent::class.java]?.apply {
                    position = localPos
                    // 随机水平旋转，让彩带朝向自然杂乱
                    quaternion = EulerAngles(0f, random.nextFloat() * 360f, 0f).toQuat()
                }
                parent.addChild(entity)

                val gridKey = worldPosToGridKey(worldPos)
                val piece = ConfettiPiece(entity, worldPos, gridKey)
                confettiPieces.add(piece)
                confettiGrid.getOrPut(gridKey) { mutableListOf() }.add(piece)

                createdCount++
                // 每创建 20 片让出一帧，避免启动时一次性创建过多 entity 导致跳帧
                if (createdCount % 20 == 0) yield()
            }
        }
    }

    /**
     * 清洁 [position] 周围 [radius] 范围内的彩带。
     * 返回本次清洁掉的数量。
     */
    fun cleanAt(position: Vector3, radius: Float = CLEAN_RADIUS): Int {
        var cleaned = 0
        val radiusSq = radius * radius
        val centerKey = worldPosToGridKey(position)

        // 检查中心网格 + 周围 8 个相邻网格，覆盖圆形清洁范围
        for (dx in -1..1) {
            for (dz in -1..1) {
                val key = Pair(centerKey.first + dx, centerKey.second + dz)
                val cell = confettiGrid[key] ?: continue
                val iterator = cell.iterator()
                while (iterator.hasNext()) {
                    val piece = iterator.next()
                    if (horizontalDistanceSq(piece.worldPos, position) <= radiusSq) {
                        FeedbackManager.playCleanSuccess(piece.worldPos)
                        FeedbackManager.playSparkle(piece.worldPos, partyColors.random(Random.Default))
                        FeedbackManager.fadeOutEntity(piece.entity)
                        iterator.remove()
                        confettiPieces.remove(piece)
                        cleaned++
                    }
                }
            }
        }
        return cleaned
    }

    /**
     * 返回当前剩余彩带数量。
     */
    fun remainingCount(): Int = confettiPieces.size

    /**
     * 返回彩带总数。
     */
    fun totalCount(): Int = confettiPieces.size

    /**
     * 重置所有彩带。
     */
    fun reset() {
        confettiPieces.forEach { it.entity.destroy() }
        confettiPieces.clear()
        confettiGrid.clear()
        floorEntity?.destroy()
        floorEntity = null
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
}
