package com.roomhero.app.manager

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
import com.roomhero.app.model.StainType
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
private const val CAT_HAIR_SIZE = 0.06f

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
    val stainType: StainType,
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
        StainType.CONFETTI to null,
        StainType.LEAVES to Color4(0.55f, 0.32f, 0.12f, 0.90f),
        StainType.MUD to Color4(0.32f, 0.22f, 0.15f, 0.92f),
        StainType.CAT_HAIR to Color4(0.85f, 0.82f, 0.78f, 0.90f),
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
     * 在 [surface] 上随机散落彩带（无配置时的默认行为）。
     *
     * 数量按面积估算（每处约 0.06 平方米），再做上限裁剪；
     * 位置由随机散布算法决定，不再是规则网格。
     */
    suspend fun spawnDirtGrid(
        surface: FloorSurface,
        hmdPosition: Vector3 = Vector3(0f, 0f, 0f),
        stainMeshes: Map<StainType, List<MeshResource>> = emptyMap(),
    ) {
        reset()

        val stainSurface = StainSurface(
            position = surface.position,
            rotation = surface.rotation,
            bounds = surface.bounds,
            zone = CleaningZone.FLOOR,
        )

        val area = (surface.bounds.x * surface.bounds.y).coerceAtLeast(1f)
        val estimated = (area / 0.06f).toInt().coerceAtLeast(6)
        val requestedCount = estimated.coerceAtMost(maxStainPieces())

        spawnStainsOnSurface(
            stainSurface = stainSurface,
            stainType = StainType.CONFETTI,
            material = materialFor(StainType.CONFETTI),
            requestedCount = requestedCount,
            hmdPosition = hmdPosition,
            stainMeshes = stainMeshes,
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
        material: PhysicallyBasedMaterial,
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
            val pieceMaterial = leafMaterial ?: material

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
     * 判断世界坐标是否落在家具网格内部。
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
            abs(dx) < halfX && abs(dz) < halfZ && worldPos.y > center.y - 0.2f &&
                worldPos.y < center.y + size.y + 0.2f
        }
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
        _guide.value = null
        guideMarker?.components[TransformComponent::class.java]?.scaleVector = Vector3(0f, 0f, 0f)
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
