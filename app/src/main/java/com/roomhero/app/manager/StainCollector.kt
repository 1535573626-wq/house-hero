package com.roomhero.app.manager

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** 垃圾桶高度（米）。 */
private const val BIN_HEIGHT = 0.28f

/** 垃圾桶半径（米）。 */
private const val BIN_RADIUS = 0.11f

/** 污渍被吸到目标上所需的动画时长（秒）。 */
private const val SUCK_DURATION = 0.45f

/**
 * 污渍收集器。
 *
 * 参考 PICO《猫咪密室逃脱》的交互：先"选择物体"（吸尘器 / 收集桶）并把它锚定在房间里，
 * 再用工具扫过污渍，污渍就会被吸走、堆到那个物体上，而不是凭空消失。
 *
 * - [Target.VACUUM]：默认收集到吸尘器上（污渍挂在吸头附近，跟着手走）
 * - [Target.BIN]：把收集桶锚定在房间里（放置在视线落点），污渍飞进桶里堆起来
 */
object StainCollector {

    /** 收集目标。 */
    enum class Target {
        /** 吸尘器本体。 */
        VACUUM,

        /** 锚定在房间里的收集桶。 */
        BIN,
    }

    /** 场景根节点（承载收集桶与已吸附的污渍）。 */
    val root: Entity = Entity()

    private var binEntity: Entity? = null
    private var binPosition: Vector3? = null
    private var target: Target = Target.VACUUM
    private val flying = mutableListOf<FlyingStain>()
    private val collected = mutableListOf<Entity>()
    private val random = Random(System.nanoTime())

    private val _binPlaced = MutableStateFlow(false)

    /** 收集桶是否已放置（供 UI 订阅）。 */
    val binPlaced: StateFlow<Boolean> = _binPlaced

    private val _collectedCount = MutableStateFlow(0)

    /** 已吸附的污渍数量（供 UI 订阅）。 */
    val collectedCount: StateFlow<Int> = _collectedCount

    /** 已吸附的污渍计数（内部累加）。 */
    private var collectedTotal = 0

    /** 当前收集目标。 */
    fun currentTarget(): Target = target

    /** 收集桶是否已放置。 */
    fun isBinPlaced(): Boolean = binEntity != null

    /** 收集桶所在位置（未放置时为 null）。 */
    fun binWorldPosition(): Vector3? = binPosition

    /**
     * 在 [worldPos] 处放置 / 移除收集桶。
     *
     * @return true 表示放置了收集桶，false 表示移除了收集桶
     */
    fun toggleBin(worldPos: Vector3): Boolean {
        val existing = binEntity
        if (existing != null) {
            removeBin()
            target = Target.VACUUM
            return false
        }
        placeBin(worldPos)
        target = Target.BIN
        return true
    }

    /**
     * 在 [worldPos] 处放置收集桶（锚定在房间里的一个实体位置）。
     */
    private fun placeBin(worldPos: Vector3) {
        val body = MeshResource.createCylinder(BIN_HEIGHT, BIN_RADIUS)
        val rim = MeshResource.createTorus(BIN_RADIUS, 0.012f)
        val material = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.46f, 0.50f, 0.58f, 0.95f))
            setOpacity(0.95f)
        }

        val bodyEntity = Entity().apply {
            if (body != null) components.set(ModelComponent(body, material))
        }
        val rimEntity = Entity().apply {
            if (rim != null) components.set(ModelComponent(rim, material))
            components[TransformComponent::class.java]?.position = Vector3(0f, BIN_HEIGHT / 2f, 0f)
        }

        val bin = Entity().apply {
            addChild(bodyEntity)
            addChild(rimEntity)
            components[TransformComponent::class.java]?.apply {
                position = Vector3(worldPos.x, worldPos.y + BIN_HEIGHT / 2f, worldPos.z)
                quaternion = Quat.identity()
            }
        }
        root.addChild(bin)
        binEntity = bin
        binPosition = Vector3(worldPos.x, worldPos.y + BIN_HEIGHT / 2f, worldPos.z)
        _binPlaced.value = true
        Log.i(
            "StainCollector",
            "bin placed at (%.2f, %.2f, %.2f)".format(worldPos.x, worldPos.y, worldPos.z),
        )
    }

    /**
     * 移除收集桶，已吸附到桶里的污渍一并清理。
     */
    private fun removeBin() {
        val bin = binEntity ?: return
        collected.forEach { it.destroy() }
        collected.clear()
        flying.clear()
        bin.destroy()
        binEntity = null
        binPosition = null
        _binPlaced.value = false
    }

    /**
     * 把刚清洁掉的污渍"吸"到当前收集目标上。
     *
     * @param entity 污渍实体（会被重新挂到收集目标下）
     * @param worldPos 污渍原来的世界坐标
     */
    fun collect(entity: Entity, worldPos: Vector3) {
        val bin = binEntity
        val useBin = target == Target.BIN && bin != null

        val parent: Entity
        val parentPosition: Vector3
        val parentQuaternion: Quat
        val pileLocal: Vector3
        val arcHeight: Float

        if (useBin) {
            parent = bin
            parentPosition = binPosition ?: worldPos
            parentQuaternion = Quat.identity()
            // 堆在桶口上方，保证用户看得见"垃圾堆起来了"
            val angle = random.nextFloat() * 2f * PI.toFloat()
            val radius = random.nextFloat() * BIN_RADIUS * 0.7f
            pileLocal = Vector3(
                cos(angle) * radius,
                BIN_HEIGHT / 2f + random.nextFloat() * 0.02f,
                sin(angle) * radius,
            )
            arcHeight = 0.18f
        } else {
            val holder = VacuumManager.debrisHolder()
            if (holder == null) {
                // 工具还没初始化（理论上不会发生）：退回普通消失表现，避免污渍悬空
                FeedbackManager.fadeOutEntity(entity)
                return
            }
            parent = holder
            parentPosition = VacuumManager.toolPosition
            parentQuaternion = VacuumManager.toolQuaternion
            // 挂在吸头附近，跟随手部移动
            pileLocal = Vector3(
                (random.nextFloat() - 0.5f) * 0.05f,
                (random.nextFloat() - 0.5f) * 0.03f,
                -0.05f + (random.nextFloat() - 0.5f) * 0.03f,
            )
            arcHeight = 0.06f
        }

        // 旧父级是"表面父节点"（地面/桌面等），这里把它摘下来挂到收集目标上
        entity.setParent(parent)

        val transform = entity.components[TransformComponent::class.java]
        val startLocal = parentQuaternion.conjugate().rotateVector(worldPos - parentPosition)
        val startQuat = transform?.quaternion ?: Quat.identity()
        val startScale = transform?.scaleVector?.x ?: 1f

        val targetQuat = EulerAngles(0f, random.nextFloat() * 360f, 0f).toQuat()

        transform?.apply {
            position = startLocal
            quaternion = startQuat
        }

        flying.add(
            FlyingStain(
                entity = entity,
                start = startLocal,
                target = pileLocal,
                startQuat = startQuat,
                targetQuat = targetQuat,
                startScale = startScale,
                targetScale = (startScale * 0.65f).coerceAtLeast(0.25f),
                arcHeight = arcHeight,
            ),
        )
        collected.add(entity)
        collectedTotal++
        _collectedCount.value = collectedTotal
        if (collectedTotal == 1 || collectedTotal % 10 == 0) {
            Log.i(
                "StainCollector",
                "collected $collectedTotal stain(s) into ${if (useBin) "bin" else "vacuum"}",
            )
        }
    }

    /**
     * 每帧推进吸附动画。
     */
    fun update(dtSeconds: Float) {
        if (flying.isEmpty()) return
        val iterator = flying.iterator()
        while (iterator.hasNext()) {
            val stain = iterator.next()
            stain.progress = (stain.progress + dtSeconds / SUCK_DURATION).coerceIn(0f, 1f)
            val t = stain.progress
            val eased = t * t * (3f - 2f * t)
            val arc = sin(PI.toFloat() * t) * stain.arcHeight
            val scale = stain.startScale + (stain.targetScale - stain.startScale) * eased

            stain.entity.components[TransformComponent::class.java]?.apply {
                position = Vector3(
                    stain.start.x + (stain.target.x - stain.start.x) * eased,
                    stain.start.y + (stain.target.y - stain.start.y) * eased + arc,
                    stain.start.z + (stain.target.z - stain.start.z) * eased,
                )
                quaternion = Quat.nlerp(stain.startQuat, stain.targetQuat, eased)
                scaleVector = Vector3(scale, scale, scale)
            }

            if (t >= 1f) iterator.remove()
        }
    }

    /**
     * 清空收集状态（游戏结束 / 切换模式时调用）。
     */
    fun reset() {
        flying.clear()
        collected.forEach { it.destroy() }
        collected.clear()
        binEntity?.destroy()
        binEntity = null
        binPosition = null
        target = Target.VACUUM
        collectedTotal = 0
        _collectedCount.value = 0
        _binPlaced.value = false
    }

    /**
     * 正在飞向收集目标的污渍。
     */
    private class FlyingStain(
        val entity: Entity,
        val start: Vector3,
        val target: Vector3,
        val startQuat: Quat,
        val targetQuat: Quat,
        val startScale: Float,
        val targetScale: Float,
        val arcHeight: Float,
        var progress: Float = 0f,
    )
}
