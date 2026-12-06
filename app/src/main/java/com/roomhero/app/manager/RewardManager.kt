package com.roomhero.app.manager

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.roomhero.app.model.TripoModelCategory
import com.roomhero.app.network.TripoClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.sin

private const val REWARD_DISTANCE = 0.8f
private const val REWARD_SPACING = 0.35f
private const val REWARD_HEIGHT = 0.15f
private const val BOB_AMP = 0.04f
private const val BOB_SPEED = 3f
private const val ROTATE_SPEED = 60f // 度/秒

/**
 * 对象池槽位。
 *
 * 奖励实体和材质被复用，避免每次游戏结束都新建/销毁 Entity。
 * [meshReady] 标记是否已完成 Tripo 模型加载；加载前显示旋转的 loading 占位。
 */
private data class RewardSlot(
    val entity: Entity,
    var material: PhysicallyBasedMaterial,
    var inUse: Boolean = false,
    var meshReady: Boolean = false,
    var baseY: Float = 0f,
    var rotateSpeed: Float = ROTATE_SPEED,
    var bobPhase: Float = 0f,
    var compositeRoot: Entity? = null,
)

/**
 * 3D 奖励管理器。
 *
 * - 使用对象池复用奖励 Entity 与 Material，减少运行时分配
 * - 多个 Tripo 模型并发生成，生成过程中显示旋转 loading 方块，不阻塞 HUD
 * - 游戏结束时根据得分/进度在 HMD 前方地面上生成漂浮旋转的奖杯
 */
object RewardManager {
    val root: Entity = Entity()

    private val slots = mutableListOf<RewardSlot>()
    private var elapsedSeconds = 0f

    private var lastScore = 0
    private var lastProgress = 0
    private var lastHmdPosition = Vector3(0f, 0f, 0f)
    private var lastFloorY = 0f

    private var loadingMesh: MeshResource? = null

    /**
     * 在游戏结束时记录当前成绩与位置，供后续手动触发奖励生成。
     */
    fun prepare(score: Int, progress: Int, hmdPosition: Vector3, floorY: Float) {
        lastScore = score
        lastProgress = progress
        lastHmdPosition = hmdPosition
        lastFloorY = floorY
    }

    /**
     * 立即在 HMD 前方生成 3D 奖励。
     *
     * @param score 最终得分，未传则使用 [prepare] 时记录的值
     * @param progress 完成百分比，未传则使用 [prepare] 时记录的值
     */
    suspend fun spawnReward(score: Int = lastScore, progress: Int = lastProgress) {
        clear()

        val rank = rankFromProgress(progress)
        val count = rank.starCount
        val category = when (rank) {
            Rank.GOLD -> TripoModelCategory.TROPHY_GOLD
            Rank.SILVER -> TripoModelCategory.TROPHY_SILVER
            Rank.BRONZE -> TripoModelCategory.TROPHY_BRONZE
        }

        val startX = -(count - 1) * REWARD_SPACING / 2f

        // Emulator 演示模式直接跳过 Tripo，避免网络/内存开销导致被杀
        val useTripo = !SettingsManager.settings.value.emulatorDemoMode

        // 并发请求 Tripo 模型，避免串行等待；优先加载 assets 预置模型
        val deferredMeshes = coroutineScope {
            List(count) { index ->
                async {
                    if (useTripo) TripoClient.generateCategory(category) else null
                }
            }
        }

        // 先立即展示 loading 占位，让用户感知到奖励正在生成
        val assignedSlots = (0 until count).map { index ->
            val slot = acquireSlot()
            val x = lastHmdPosition.x + startX + index * REWARD_SPACING
            val z = lastHmdPosition.z - REWARD_DISTANCE
            val baseY = lastFloorY + REWARD_HEIGHT / 2f

            slot?.let {
                it.inUse = true
                it.meshReady = false
                it.baseY = baseY
                it.rotateSpeed = ROTATE_SPEED * (0.8f + 0.4f * index)
                it.bobPhase = index * 1.2f

                it.entity.components[TransformComponent::class.java]?.apply {
                    position = Vector3(x, baseY, z)
                    quaternion = Quat.identity()
                    scaleVector = Vector3(1f)
                }
                // loading 阶段用半透明方块；每次新建 material，避免复用已关闭的资源
                it.material = PhysicallyBasedMaterial.create().apply {
                    setBaseColor(rank.color)
                    setOpacity(0.85f)
                }
                it.entity.components.set(ModelComponent(ensureLoadingMesh(), it.material))
                root.addChild(it.entity)
            }
            slot
        }

        // 等待所有 Tripo 模型加载完成，再替换 mesh
        val meshes = try {
            deferredMeshes.awaitAll()
        } catch (e: Exception) {
            e.printStackTrace()
            List(count) { null }
        }

        meshes.forEachIndexed { index, mesh ->
            val slot = assignedSlots.getOrNull(index) ?: return@forEachIndexed

            // 移除之前的 loading 方块
            slot.entity.components.remove(ModelComponent::class.java)

            val finalMesh = mesh ?: getOrCreateFallback()
            // 再次新建 material：移除旧 ModelComponent 后旧 material 可能被关闭
            slot.material = PhysicallyBasedMaterial.create().apply {
                setBaseColor(rank.color)
                setOpacity(0.95f)
            }
            slot.entity.components.set(ModelComponent(finalMesh, slot.material))
            slot.meshReady = true
        }
    }

    /**
     * 每帧更新奖励动画：Y 轴自转 + 上下浮动。
     */
    fun update(dtSeconds: Float) {
        elapsedSeconds += dtSeconds
        slots.filter { it.inUse }.forEach { slot ->
            val transform = slot.entity.components[TransformComponent::class.java] ?: return@forEach

            // loading 阶段加快旋转，让用户知道正在生成
            val speed = if (slot.meshReady) slot.rotateSpeed else slot.rotateSpeed * 2.5f
            val currentRot = transform.quaternion ?: Quat.identity()
            val deltaRot = EulerAngles(0f, speed * dtSeconds, 0f).toQuat()
            transform.quaternion = deltaRot * currentRot

            // 上下浮动
            val yOffset = sin(elapsedSeconds * BOB_SPEED + slot.bobPhase) * BOB_AMP
            transform.position = Vector3(
                transform.position.x,
                slot.baseY + yOffset,
                transform.position.z,
            )
        }
    }

    /**
     * 释放所有在用槽位（放回池中，不销毁 Entity）。
     */
    fun clear() {
        slots.forEach { slot ->
            if (slot.inUse) {
                slot.inUse = false
                slot.meshReady = false
                slot.compositeRoot?.let {
                    slot.entity.removeChild(it)
                    it.destroy()
                    slot.compositeRoot = null
                }
                root.removeChild(slot.entity)
                slot.entity.components[TransformComponent::class.java]?.apply {
                    position = Vector3(0f, -1000f, 0f) // 移出视野
                    scaleVector = Vector3(1f)
                }
                // 重新创建 material：从场景移除后旧 material 可能被 SDK 关闭，复用会导致 setBaseColor 崩溃
                slot.material = PhysicallyBasedMaterial.create().apply { setOpacity(0.95f) }
                // 恢复 loading 方块，方便下次复用
                slot.entity.components.set(ModelComponent(ensureLoadingMesh(), slot.material))
            }
        }
    }

    fun reset() {
        clear()
        elapsedSeconds = 0f
        lastScore = 0
        lastProgress = 0
        lastHmdPosition = Vector3(0f, 0f, 0f)
        lastFloorY = 0f
    }

    fun activeCount(): Int = slots.count { it.inUse }

    private fun acquireSlot(): RewardSlot {
        val free = slots.find { !it.inUse }
        if (free != null) return free

        // 池中没有空闲槽位时新建，最大 3 个
        val material = PhysicallyBasedMaterial.create().apply { setOpacity(0.95f) }
        val entity = Entity().apply {
            components.set(ModelComponent(ensureLoadingMesh(), material))
        }
        return RewardSlot(entity, material).also { slots.add(it) }
    }

    private fun ensureLoadingMesh(): MeshResource {
        return loadingMesh ?: MeshResource.createBox(Vector3(0.12f), 0f)?.also {
            loadingMesh = it
        } ?: throw IllegalStateException("Cannot create reward loading mesh")
    }

    private fun getOrCreateFallback(): MeshResource {
        return fallbackStar ?: createStarMesh().also { fallbackStar = it }
    }

    private var fallbackStar: MeshResource? = null

    private fun createStarMesh(): MeshResource {
        val radiusOuter = 0.15f
        val radiusInner = 0.06f
        val height = 0.04f
        val vertices = mutableListOf<Vector3>()
        val indices = mutableListOf<Int>()

        val topCenter = vertices.size
        vertices.add(Vector3(0f, height / 2f, 0f))
        val bottomCenter = vertices.size
        vertices.add(Vector3(0f, -height / 2f, 0f))

        val topStart = vertices.size
        for (i in 0 until 10) {
            val angle = Math.PI * 2 * i / 10 - Math.PI / 2
            val r = if (i % 2 == 0) radiusOuter else radiusInner
            vertices.add(
                Vector3(
                    (r * kotlin.math.cos(angle)).toFloat(),
                    height / 2f,
                    (r * kotlin.math.sin(angle)).toFloat(),
                ),
            )
        }

        val bottomStart = vertices.size
        for (i in 0 until 10) {
            val angle = Math.PI * 2 * i / 10 - Math.PI / 2
            val r = if (i % 2 == 0) radiusOuter else radiusInner
            vertices.add(
                Vector3(
                    (r * kotlin.math.cos(angle)).toFloat(),
                    -height / 2f,
                    (r * kotlin.math.sin(angle)).toFloat(),
                ),
            )
        }

        for (i in 0 until 10) {
            val next = (i + 1) % 10
            indices.add(topCenter)
            indices.add(topStart + next)
            indices.add(topStart + i)
        }

        for (i in 0 until 10) {
            val next = (i + 1) % 10
            indices.add(bottomCenter)
            indices.add(bottomStart + i)
            indices.add(bottomStart + next)
        }

        for (i in 0 until 10) {
            val next = (i + 1) % 10
            val t0 = topStart + i
            val t1 = topStart + next
            val b0 = bottomStart + i
            val b1 = bottomStart + next
            indices.add(t0)
            indices.add(b0)
            indices.add(t1)
            indices.add(t1)
            indices.add(b0)
            indices.add(b1)
        }

        val model = MeshModel(
            positions = vertices,
            triangleIndices = indices,
        )
        return MeshResource.createWithMeshModel(model, name = "fallback_star")
    }

    private fun rankFromProgress(progress: Int): Rank {
        return when {
            progress >= 90 -> Rank.GOLD
            progress >= 60 -> Rank.SILVER
            else -> Rank.BRONZE
        }
    }

    private enum class Rank(val starCount: Int, val color: Color4, val promptPrefix: String) {
        GOLD(3, Color4(1.0f, 0.84f, 0.0f, 1.0f), "shiny golden trophy"),
        SILVER(2, Color4(0.85f, 0.85f, 0.88f, 1.0f), "silver medal trophy"),
        BRONZE(1, Color4(0.8f, 0.5f, 0.2f, 1.0f), "bronze trophy"),
    }
}
