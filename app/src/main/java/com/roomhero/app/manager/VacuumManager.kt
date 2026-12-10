package com.roomhero.app.manager

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.controller.ControllerTrackingProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.roomhero.app.model.CleaningTool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.sqrt

private const val VACUUM_DISTANCE = 0.8f

/**
 * 管理虚拟清洁工具光标。
 *
 * 锚定优先级：
 * 1. 手部追踪（用户徒手擦/拿抹布时）
 * 2. 右手柄（用户手持真实吸尘器/洗地机时）
 * 3. HMD 前方固定点（无追踪时的兜底，Demo 中隐藏模型避免遮挡）
 *
 * 同时把 HMD 朝向同步给 [MiniMapManager]。
 */
object VacuumManager {
    val root: Entity = Entity()

    private var hmdProvider: HMDTrackingProvider? = null
    private var controllerProvider: ControllerTrackingProvider? = null
    private var updateJob: Job? = null

    var currentPosition: Vector3 = Vector3(0f, 0f, 0f)
        private set

    private var currentTool: CleaningTool = CleaningTool.VACUUM

    fun currentTool(): CleaningTool = currentTool

    /**
     * 初始化当前清洁工具的可视化模型并启动位置更新。
     */
    fun start(tool: CleaningTool = CleaningTaskManager.config.value.primaryTool) {
        currentTool = tool
        stop()

        val visual = createToolVisual(tool)
        root.addChild(visual)

        hmdProvider = HMDTrackingProvider().apply { start() }
        controllerProvider = ControllerTrackingProvider().apply { start() }

        updateJob = CoroutineScope(Dispatchers.Main).launch {
            while (isActive) {
                updatePosition()
                delay(16) // ~60fps
            }
        }
    }

    /**
     * 游戏中途切换清洁工具（如从吸尘器切到抹布），保留位置追踪。
     */
    fun switchTool(tool: CleaningTool) {
        if (tool == currentTool) return
        currentTool = tool
        root.getChildren().forEach { it.destroy() }

        val visual = createToolVisual(tool)
        root.addChild(visual)
    }

    /**
     * 构建工具可视化模型。
     * 尺寸已缩小，避免在 Emulator/无追踪时遮挡画面。
     */
    private fun createToolVisual(tool: CleaningTool): Entity {
        val color = when (tool) {
            CleaningTool.VACUUM -> Color4(1.0f, 0.85f, 0.15f, 0.85f)
            CleaningTool.MOP -> Color4(0.15f, 0.70f, 1.0f, 0.85f)
            CleaningTool.CLOTH -> Color4(0.95f, 0.35f, 0.55f, 0.85f)
        }
        val material = PhysicallyBasedMaterial.create().apply {
            setBaseColor(color)
            setOpacity(color.alpha)
        }

        return when (tool) {
            CleaningTool.VACUUM -> {
                val head = Entity().apply {
                    components.set(ModelComponent(MeshResource.createSphere(0.04f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, 0.07f)
                }
                val handle = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.025f, 0.025f, 0.22f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, -0.04f)
                }
                Entity().apply {
                    addChild(head)
                    addChild(handle)
                }
            }
            CleaningTool.MOP -> {
                val pad = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.12f, 0.02f, 0.08f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, 0.06f)
                }
                val handle = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.025f, 0.025f, 0.25f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0.025f, -0.08f)
                }
                Entity().apply {
                    addChild(pad)
                    addChild(handle)
                }
            }
            CleaningTool.CLOTH -> {
                val pad = Entity().apply {
                    components.set(ModelComponent(MeshResource.createSphere(0.035f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, 0.035f)
                }
                val handle = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.02f, 0.02f, 0.08f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, -0.02f)
                }
                Entity().apply {
                    addChild(pad)
                    addChild(handle)
                }
            }
        }
    }

    private fun fallbackBox(): MeshResource =
        MeshResource.createBox(Vector3(0.05f, 0.05f, 0.05f), 0f)
            ?: throw IllegalStateException("Unable to create fallback mesh")

    /**
     * 停止追踪并清理资源。
     */
    fun stop() {
        updateJob?.cancel()
        updateJob = null
        hmdProvider?.stop()
        hmdProvider = null
        controllerProvider?.stop()
        controllerProvider = null

        root.getChildren().forEach { it.destroy() }
    }

    private fun updatePosition() {
        val transform = root.components[TransformComponent::class.java] ?: return

        // 1. 优先使用手部追踪位置
        if (HandTrackingManager.isTracking) {
            val handPos = HandTrackingManager.currentHandPosition
            transform.apply {
                position = handPos
                quaternion = Quat.identity()
                scaleVector = Vector3(1f)
            }
            currentPosition = handPos
            updateHeadingFromTransform(transform)
            return
        }

        // 2. 其次使用右手柄位置
        val controllerData = controllerProvider?.latestData
        val rightController = controllerData?.right
        if (rightController != null) {
            val pos = rightController.position
            val rot = rightController.rotation
            transform.apply {
                position = pos
                quaternion = rot
                scaleVector = Vector3(1f)
            }
            currentPosition = pos
            updateHeadingFromRotation(rot)
            return
        }

        // 3. 回退到 HMD 前方固定点；无真机/Emulator 时将工具移到视野下方避免遮挡
        val provider = hmdProvider ?: return
        val pose = provider.latestData.hmdPose

        transform.apply {
            // 放在 HMD 正下方 10 米处，既保留逻辑光标又不可见
            position = pose.position + Vector3(0f, -10f, 0f)
            quaternion = pose.rotation
            scaleVector = Vector3(1f)
        }
        currentPosition = pose.position + Vector3(0f, -10f, 0f)
        updateHeadingFromRotation(pose.rotation)
    }

    private fun updateHeadingFromTransform(transform: TransformComponent) {
        updateHeadingFromRotation(transform.quaternion)
    }

    private fun updateHeadingFromRotation(rotation: Quat) {
        // 从四元数提取 yaw（绕 Y 轴旋转）
        val yaw = quaternionToYaw(rotation)
        MiniMapManager.setHeading(Math.toDegrees(yaw).toFloat())
    }

    private fun quaternionToYaw(q: Quat): Double {
        val x = q.x
        val y = q.y
        val z = q.z
        val w = q.w
        val siny = 2.0 * (w * y - z * x)
        val cosy = 1.0 - 2.0 * (x * x + y * y)
        return atan2(siny, cosy)
    }
}
