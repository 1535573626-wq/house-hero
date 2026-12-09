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

private const val VACUUM_DISTANCE = 0.8f

/**
 * 管理虚拟清洁工具。
 *
 * 锚定优先级：
 * 1. 手部追踪（用户徒手擦/拿抹布时）
 * 2. 右手柄（用户手持真实吸尘器/洗地机时）
 * 3. HMD 前方固定点（无追踪时的兜底）
 *
 * 工具模型会显示在用户手/手柄位置，并带有朝向提示。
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
     * 吸尘器：长柄 + 球形吸头
     * 洗地机：长柄 + 扁平底座
     * 抹布：短柄 + 扁平圆盘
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
                    components.set(ModelComponent(MeshResource.createSphere(0.07f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, 0.12f)
                }
                val handle = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.04f, 0.04f, 0.35f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, -0.06f)
                }
                Entity().apply {
                    addChild(head)
                    addChild(handle)
                }
            }
            CleaningTool.MOP -> {
                val pad = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.20f, 0.03f, 0.14f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, 0.10f)
                }
                val handle = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.04f, 0.04f, 0.40f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0.04f, -0.12f)
                }
                Entity().apply {
                    addChild(pad)
                    addChild(handle)
                }
            }
            CleaningTool.CLOTH -> {
                val pad = Entity().apply {
                    components.set(ModelComponent(MeshResource.createSphere(0.06f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, 0.06f)
                }
                val handle = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.03f, 0.03f, 0.12f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, -0.03f)
                }
                Entity().apply {
                    addChild(pad)
                    addChild(handle)
                }
            }
        }
    }

    private fun fallbackBox(): MeshResource =
        MeshResource.createBox(Vector3(0.10f, 0.10f, 0.10f), 0f)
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
        // 1. 优先使用手部追踪位置（用户徒手擦/拿抹布时）
        if (HandTrackingManager.isTracking) {
            val handPos = HandTrackingManager.currentHandPosition
            root.components[TransformComponent::class.java]?.apply {
                position = handPos
                quaternion = Quat.identity()
            }
            currentPosition = handPos
            return
        }

        // 2. 其次使用右手柄位置（用户手持真实吸尘器/洗地机时）
        val controllerData = controllerProvider?.latestData
        val rightController = controllerData?.right
        if (rightController != null) {
            val pos = rightController.position
            val rot = rightController.rotation
            root.components[TransformComponent::class.java]?.apply {
                position = pos
                quaternion = rot
            }
            currentPosition = pos
            return
        }

        // 3. 回退到 HMD 前方固定点
        val provider = hmdProvider ?: return
        val pose = provider.latestData.hmdPose

        val forward = pose.rotation.rotateVector(Vector3(0f, 0f, -1f))
        val position = pose.position + forward * VACUUM_DISTANCE

        root.components[TransformComponent::class.java]?.apply {
            this.position = position
            quaternion = pose.rotation
        }
        currentPosition = position
    }
}
