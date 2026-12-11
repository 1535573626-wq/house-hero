package com.roomhero.app.manager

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
import com.roomhero.app.model.StainType
import kotlin.random.Random
import kotlinx.coroutines.yield

private const val MAX_STAIN_PIECES = 120
private const val DEMO_MAX_STAIN_PIECES = 30
private const val GRID_CELL_SIZE = 0.35f
private const val CLEAN_RADIUS = 0.18f
private const val LOD_DISTANCE = 1.5f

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
private const val WATER_RADIUS = 0.12f
private const val MAGMA_SIZE = 0.09f
private const val DUST_SIZE = 0.06f

/**
 * 单个污渍记录。
 *
 * @param entity 渲染实体
 * @param worldPos 世界坐标
 * @param gridKey 空间分区网格键
 * @param use3dDistance 是否使用 3D 距离检测（墙面/玻璃等垂直表面用 true）
 */
private data class StainPiece(
    val entity: Entity,
    val worldPos: Vector3,
    val gridKey: Pair<Int, Int>,
    val zone: CleaningZone = CleaningZone.FLOOR,
    val use3dDistance: Boolean = false,
)

/**
 * 污渍生成表面。
 *
 * 复用 [FloorSurface] 结构，但可表示地面、桌面、墙面、沙发、玻璃等任意平面。
 */
private data class StainSurface(
    val position: Vector3,
    val rotation: Quat,
    val bounds: Vector2,
    val isVertical: Boolean = false,
    val zone: CleaningZone = CleaningZone.FLOOR,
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

    private val stainBaseColors = mapOf(
        StainType.DUST to Color4(0.72f, 0.70f, 0.65f, 0.75f),
        StainType.LEAVES to Color4(0.55f, 0.32f, 0.12f, 0.90f),
        StainType.MUD to Color4(0.32f, 0.22f, 0.15f, 0.92f),
        StainType.WATER to Color4(0.25f, 0.45f, 0.70f, 0.55f),
        StainType.MAGMA to Color4(1.00f, 0.22f, 0.04f, 0.95f),
        StainType.CONFETTI to null,
    )

    /** 缓存每种污渍类型的材质，避免重复创建。 */
    private val stainMaterials = mutableMapOf<StainType, PhysicallyBasedMaterial>()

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
            waterPlane = MeshResource.createPlane(WATER_RADIUS * 2f, WATER_RADIUS * 2f, 0f)
                ?: MeshResource.createBox(Vector3(WATER_RADIUS * 2f, 0.004f, WATER_RADIUS * 2f), 0f),
            magmaSphere = MeshResource.createSphere(MAGMA_SIZE)
                ?: MeshResource.createBox(Vector3(MAGMA_SIZE), 0f),
            dustPlane = MeshResource.createPlane(DUST_SIZE, DUST_SIZE, 0f)
                ?: MeshResource.createBox(Vector3(DUST_SIZE, 0.004f, DUST_SIZE), 0f),
        )
    }

    /**
     * 根据 [config] 在检测到的真实表面上生成对应污渍。
     */
    suspend fun spawnWithConfig(
        surface: FloorSurface,
        config: CleaningConfig,
        hmdPosition: Vector3 = Vector3(0f, 0f, 0f),
        stainMeshes: Map<StainType, MeshResource> = emptyMap(),
    ) {
        if (config.isEmpty) {
            spawnDirtGrid(surface, hmdPosition, stainMeshes)
            return
        }

        reset()

        var createdTotal = 0
        config.tasks.forEach { task ->
            val stainSurfaces = surfacesForZone(task.zone, surface)
            val countPerSurface = task.targetCount / stainSurfaces.size.coerceAtLeast(1)
            val material = materialFor(task.stainType)

            stainSurfaces.forEach { stainSurface ->
                val created = spawnStainsOnSurface(
                    stainSurface = stainSurface,
                    stainType = task.stainType,
                    material = material,
                    requestedCount = countPerSurface,
                    hmdPosition = hmdPosition,
                    startOffset = createdTotal,
                    stainMeshes = stainMeshes,
                )
                createdTotal += created
            }
        }
    }

    /**
     * 在 [surface] 上生成派对彩带（无配置时的默认行为）。
     */
    suspend fun spawnDirtGrid(
        surface: FloorSurface,
        hmdPosition: Vector3 = Vector3(0f, 0f, 0f),
        stainMeshes: Map<StainType, MeshResource> = emptyMap(),
    ) {
        reset()

        val stainSurface = StainSurface(
            position = surface.position,
            rotation = surface.rotation,
            bounds = surface.bounds,
            zone = CleaningZone.FLOOR,
        )

        val width = surface.bounds.x
        val depth = surface.bounds.y
        var countX = ((width - CONFETTI_SPACING) / (CONFETTI_WIDTH + CONFETTI_SPACING)).toInt().coerceAtLeast(1)
        var countZ = ((depth - CONFETTI_SPACING) / (CONFETTI_DEPTH + CONFETTI_SPACING)).toInt().coerceAtLeast(1)
        val requestedCount = countX * countZ
        val cap = maxStainPieces()
        if (requestedCount > cap) {
            val ratio = kotlin.math.sqrt(cap.toFloat() / requestedCount)
            countX = (countX * ratio).toInt().coerceAtLeast(1)
            countZ = (countZ * ratio).toInt().coerceAtLeast(1)
        }

        spawnStainsOnSurface(
            stainSurface = stainSurface,
            stainType = StainType.CONFETTI,
            material = materialFor(StainType.CONFETTI),
            requestedCount = countX * countZ,
            hmdPosition = hmdPosition,
            gridCountX = countX,
            gridCountZ = countZ,
            stainMeshes = stainMeshes,
        )
    }

    /**
     * 在指定表面上生成 [stainType] 污渍。
     */
    private suspend fun spawnStainsOnSurface(
        stainSurface: StainSurface,
        stainType: StainType,
        material: PhysicallyBasedMaterial,
        requestedCount: Int,
        hmdPosition: Vector3,
        startOffset: Int = 0,
        gridCountX: Int? = null,
        gridCountZ: Int? = null,
        stainMeshes: Map<StainType, MeshResource> = emptyMap(),
    ): Int {
        val tripomesh = stainMeshes[stainType]
        val parent = Entity().apply {
            components[TransformComponent::class.java]?.apply {
                position = stainSurface.position
                quaternion = stainSurface.rotation
            }
        }
        surfaceParents.add(parent)
        root.addChild(parent)

        val parentPos = stainSurface.position
        val parentRot = stainSurface.rotation

        val (countX, countZ) = if (gridCountX != null && gridCountZ != null) {
            gridCountX to gridCountZ
        } else {
            val area = stainSurface.bounds.x * stainSurface.bounds.y
            val density = requestedCount / area.coerceAtLeast(0.1f)
            val cx = kotlin.math.max(1, kotlin.math.sqrt(requestedCount.toFloat()).toInt())
            val cz = kotlin.math.max(1, requestedCount / cx)
            cx to cz
        }

        val (spacingX, spacingZ, heightOffset, nearMesh, farMesh) = meshSpecsFor(stainType)
        val offsetX = (countX - 1) * spacingX / 2f
        val offsetZ = (countZ - 1) * spacingZ / 2f

        val random = Random.Default
        var createdCount = 0
        val totalCapacityLeft = maxStainPieces() - stainPieces.size
        val limit = requestedCount.coerceAtMost(totalCapacityLeft)

        for (x in 0 until countX) {
            for (z in 0 until countZ) {
                if (createdCount >= limit) break

                val localPos = localPositionFor(
                    stainType = stainType,
                    x = x,
                    z = z,
                    offsetX = offsetX,
                    offsetZ = offsetZ,
                    spacingX = spacingX,
                    spacingZ = spacingZ,
                    heightOffset = heightOffset,
                    isVertical = stainSurface.isVertical,
                    random = random,
                )
                val worldPos = parentPos + parentRot.rotateVector(localPos)
                val dist = if (stainSurface.isVertical) {
                    distance3d(worldPos, hmdPosition)
                } else {
                    horizontalDistance(worldPos, hmdPosition)
                }

                // 优先使用 Tripo 生成的模型；落叶仍保留 5 个程序化变体作为 fallback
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
                val pieceMaterial = leafMaterial ?: material

                val entity = Entity().apply {
                    components.set(ModelComponent(mesh, pieceMaterial))
                }
                entity.components[TransformComponent::class.java]?.apply {
                    position = localPos
                    quaternion = rotationFor(stainType, random)
                }
                parent.addChild(entity)

                val gridKey = worldPosToGridKey(worldPos)
                val piece = StainPiece(
                    entity = entity,
                    worldPos = worldPos,
                    gridKey = gridKey,
                    zone = stainSurface.zone,
                    use3dDistance = stainSurface.isVertical,
                )
                stainPieces.add(piece)
                stainGrid.getOrPut(gridKey) { mutableListOf() }.add(piece)

                createdCount++
                if ((startOffset + createdCount) % 20 == 0) yield()
            }
        }
        return createdCount
    }

    /**
     * 清洁 [position] 周围 [radius] 范围内的污渍。
     * 返回本次清洁掉的数量，并更新连击计数。
     */
    fun cleanAt(position: Vector3, radius: Float = CLEAN_RADIUS): Int {
        var cleaned = 0
        val radiusSq = radius * radius
        val centerKey = worldPosToGridKey(position)

        for (dx in -1..1) {
            for (dz in -1..1) {
                val key = Pair(centerKey.first + dx, centerKey.second + dz)
                val cell = stainGrid[key] ?: continue
                val iterator = cell.iterator()
                while (iterator.hasNext()) {
                    val piece = iterator.next()
                    val inRange = if (piece.use3dDistance) {
                        distance3dSq(piece.worldPos, position) <= radiusSq
                    } else {
                        horizontalDistanceSq(piece.worldPos, position) <= radiusSq
                    }
                    if (inRange) {
                        FeedbackManager.playCleanSuccess(piece.worldPos)
                        FeedbackManager.playSparkle(piece.worldPos, sparkleColorFor(piece.entity))
                        FeedbackManager.fadeOutEntity(piece.entity)
                        iterator.remove()
                        stainPieces.remove(piece)
                        cleaned++
                    }
                }
            }
        }

        if (cleaned > 0) {
            val now = System.currentTimeMillis()
            if (now - lastCleanTime > CLEAN_COMBO_TIMEOUT_MS) comboCount = 0
            comboCount += cleaned
            lastCleanTime = now
        }

        return cleaned
    }

    fun remainingCount(): Int = stainPieces.size
    fun totalCount(): Int = stainPieces.size

    /** 剩余污渍的世界坐标，用于小地图投影。 */
    fun remainingPositions(): List<Vector3> = stainPieces.map { it.worldPos }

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
        resetCombo()
    }

    /**
     * 根据 [zone] 获取合适的污渍表面。
     */
    private fun surfacesForZone(zone: CleaningZone, floorSurface: FloorSurface): List<StainSurface> = when (zone) {
        CleaningZone.FLOOR -> listOf(
            StainSurface(
                position = floorSurface.position,
                rotation = floorSurface.rotation,
                bounds = floorSurface.bounds,
                zone = CleaningZone.FLOOR,
            ),
        )
        CleaningZone.TABLE -> {
            val tables = RoomSurfaceManager.getFurnitureMeshes(SemanticLabelType.TABLE)
            if (tables.isNotEmpty()) {
                tables.map {
                    StainSurface(
                        position = it.transform.position,
                        rotation = it.transform.rotation.toQuat(),
                        bounds = Vector2(it.boundingBoxSize.x, it.boundingBoxSize.z),
                        zone = CleaningZone.TABLE,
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

    private fun materialFor(stainType: StainType): PhysicallyBasedMaterial {
        return stainMaterials.getOrPut(stainType) {
            val baseColor = stainBaseColors[stainType] ?: partyColors.first()
            PhysicallyBasedMaterial.create().apply {
                setBaseColor(baseColor)
                setOpacity(baseColor.alpha.coerceIn(0.3f, 1.0f))

            }
        }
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
        StainType.WATER -> MeshSpecs(
            spacingX = WATER_RADIUS * 2.2f,
            spacingZ = WATER_RADIUS * 2.2f,
            heightOffset = 0.004f,
            nearMesh = meshes.waterPlane,
            farMesh = meshes.waterPlane,
        )
        StainType.MAGMA -> MeshSpecs(
            spacingX = MAGMA_SIZE + 0.10f,
            spacingZ = MAGMA_SIZE + 0.10f,
            heightOffset = MAGMA_SIZE / 2f,
            nearMesh = meshes.magmaSphere,
            farMesh = meshes.magmaSphere,
        )
        StainType.DUST -> MeshSpecs(
            spacingX = DUST_SIZE + 0.10f,
            spacingZ = DUST_SIZE + 0.10f,
            heightOffset = 0.005f,
            nearMesh = meshes.dustPlane,
            farMesh = meshes.dustPlane,
        )
    }

    private fun localPositionFor(
        stainType: StainType,
        x: Int,
        z: Int,
        offsetX: Float,
        offsetZ: Float,
        spacingX: Float,
        spacingZ: Float,
        heightOffset: Float,
        isVertical: Boolean,
        random: Random,
    ): Vector3 {
        val baseX = x * spacingX - offsetX
        val baseZ = z * spacingZ - offsetZ
        val jitterX = (random.nextFloat() - 0.5f) * spacingX * 0.3f
        val jitterZ = (random.nextFloat() - 0.5f) * spacingZ * 0.3f

        return if (isVertical) {
            // 垂直表面：Y 作为上下，Z 作为深度偏移
            Vector3(
                baseX + jitterX,
                baseZ + jitterZ,
                if (stainType == StainType.WATER) 0.02f else 0.06f,
            )
        } else {
            Vector3(baseX + jitterX, heightOffset, baseZ + jitterZ)
        }
    }

    private fun rotationFor(stainType: StainType, random: Random): Quat = when (stainType) {
        StainType.CONFETTI,
        StainType.LEAVES,
        StainType.DUST -> EulerAngles(0f, random.nextFloat() * 360f, 0f).toQuat()
        StainType.MUD,
        StainType.MAGMA -> Quat.identity()
        StainType.WATER -> Quat.identity()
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
        val waterPlane: MeshResource,
        val magmaSphere: MeshResource,
        val dustPlane: MeshResource,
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
