package com.roomhero.app.manager

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.roomhero.app.model.CleaningTool

private const val MAX_TRAIL_POINTS = 30
private const val TRAIL_LIFETIME_SECONDS = 1.2f
private const val TRAIL_SPAWN_INTERVAL = 0.05f
private const val TRAIL_RADIUS = 0.035f

/**
 * 清洁工具移动轨迹（光轨）管理器。
 *
 * 吸尘器/洗地机/抹布在真实空间中移动时，在身后留下短暂的发光轨迹点，
 * 随时间淡出缩小，增强 MR 清洁的爽快感与空间存在感。
 *
 * 性能考虑：
 * - 固定上限 30 个点，避免无限增长。
 * - 使用对象池复用 Entity，减少运行时创建/销毁开销。
 * - 仅更新 Transform scale 与 Material opacity，不重建 Mesh。
 */
object VacuumTrailManager {
    val root: Entity = Entity()

    private data class TrailPoint(
        val entity: Entity,
        val material: PhysicallyBasedMaterial,
        val bornAt: Long,
    )

    private val pool = mutableListOf<Entity>()
    private val active = mutableListOf<TrailPoint>()
    private var lastPosition: Vector3? = null
    private var currentTool: CleaningTool = CleaningTool.VACUUM

    private val mesh by lazy {
        MeshResource.createSphere(TRAIL_RADIUS)
            ?: MeshResource.createBox(Vector3(TRAIL_RADIUS * 2f, TRAIL_RADIUS * 2f, TRAIL_RADIUS * 2f), 0f)
            ?: throw IllegalStateException("无法创建 VacuumTrail mesh")
    }

    fun setTool(tool: CleaningTool) {
        currentTool = tool
    }

    /**
     * 在 [position] 处生成一个新的轨迹点。
     * 如果与上一个点距离过近则跳过，避免点重叠。
     */
    fun spawn(position: Vector3) {
        val last = lastPosition
        if (last != null && horizontalDistance(position, last) < TRAIL_SPAWN_INTERVAL) {
            return
        }

        val point = obtainPoint(position, toolColor(currentTool))
        active.add(point)
        lastPosition = position

        if (active.size > MAX_TRAIL_POINTS) {
            val oldest = active.removeAt(0)
            recycle(oldest)
        }
    }

    /**
     * 每帧更新，淡出并移除过期轨迹点。
     */
    fun update(dt: Float) {
        val now = System.currentTimeMillis()
        val iterator = active.iterator()
        while (iterator.hasNext()) {
            val point = iterator.next()
            val ageSeconds = (now - point.bornAt) / 1000f
            if (ageSeconds >= TRAIL_LIFETIME_SECONDS) {
                iterator.remove()
                recycle(point)
            } else {
                val t = ageSeconds / TRAIL_LIFETIME_SECONDS
                val scale = 1f - t
                val alpha = (1f - t) * currentTool.trailAlpha()
                point.entity.components[TransformComponent::class.java]?.scaleVector = Vector3(scale, scale, scale)
                point.material.setOpacity(alpha.coerceIn(0f, 1f))
            }
        }
    }

    /**
     * 清空所有轨迹点，模式切换或游戏结束时调用。
     */
    fun reset() {
        active.forEach { recycle(it) }
        active.clear()
        lastPosition = null
    }

    private fun obtainPoint(position: Vector3, color: Color4): TrailPoint {
        val entity = pool.removeFirstOrNull() ?: createEntity()
        val material = createMaterial(color)
        entity.components.set(ModelComponent(mesh, material))
        entity.components[TransformComponent::class.java]?.apply {
            this.position = position
            this.scaleVector = Vector3(1f, 1f, 1f)
        }
        return TrailPoint(entity, material, System.currentTimeMillis())
    }

    private fun createEntity(): Entity {
        return Entity().apply {
            components.set(ModelComponent(mesh, createMaterial(toolColor(currentTool))))
            root.addChild(this)
        }
    }

    private fun recycle(point: TrailPoint) {
        point.entity.components[TransformComponent::class.java]?.scaleVector = Vector3(0f, 0f, 0f)
        pool.add(point.entity)
    }

    private fun createMaterial(color: Color4): PhysicallyBasedMaterial {
        return PhysicallyBasedMaterial.create().apply {
            setBaseColor(color)
            setOpacity(color.alpha)
        }
    }

    private fun toolColor(tool: CleaningTool): Color4 = when (tool) {
        CleaningTool.VACUUM -> Color4(1.0f, 0.9f, 0.2f, 0.7f)
        CleaningTool.MOP -> Color4(0.2f, 0.7f, 1.0f, 0.7f)
        CleaningTool.CLOTH -> Color4(0.9f, 0.3f, 0.5f, 0.7f)
    }

    private fun CleaningTool.trailAlpha(): Float = when (this) {
        CleaningTool.VACUUM -> 0.7f
        CleaningTool.MOP -> 0.75f
        CleaningTool.CLOTH -> 0.65f
    }

    private fun horizontalDistance(a: Vector3, b: Vector3): Float {
        val dx = a.x - b.x
        val dz = a.z - b.z
        return kotlin.math.sqrt(dx * dx + dz * dz)
    }
}
