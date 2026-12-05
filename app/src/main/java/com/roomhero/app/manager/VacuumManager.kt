package com.roomhero.app.manager

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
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
 * 管理虚拟吸尘器。
 *
 * MVP 版本将吸尘器固定在 HMD 前方 [VACUUM_DISTANCE] 米处，跟随头部移动。
 * 后续可扩展为手柄追踪或手势追踪。
 */
object VacuumManager {
    val root: Entity = Entity()

    private var hmdProvider: HMDTrackingProvider? = null
    private var updateJob: Job? = null

    var currentPosition: Vector3 = Vector3(0f, 0f, 0f)
        private set

    private val vacuumMaterial by lazy {
        PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(1.0f, 0.9f, 0.2f, 1.0f))
            setOpacity(0.6f)
        }
    }

    private var currentTool: CleaningTool = CleaningTool.VACUUM

    fun currentTool(): CleaningTool = currentTool

    /**
     * 初始化当前清洁工具的可视化模型并启动位置更新。
     */
    fun start(tool: CleaningTool = CleaningTaskManager.config.value.primaryTool) {
        currentTool = tool
        stop()

        val (mesh, material) = createToolVisual(tool)
            ?: return

        val visual = Entity().apply {
            components.set(ModelComponent(mesh, material))
        }
        root.addChild(visual)

        hmdProvider = HMDTrackingProvider().apply { start() }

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

        val (mesh, material) = createToolVisual(tool)
            ?: return
        val visual = Entity().apply {
            components.set(ModelComponent(mesh, material))
        }
        root.addChild(visual)
    }

    private fun createToolVisual(tool: CleaningTool): Pair<com.pico.spatial.core.ecs.resource.MeshResource, PhysicallyBasedMaterial>? {
        val mesh = when (tool) {
            CleaningTool.VACUUM -> {
                // 吸尘器：球形吸头 + 细长手柄简化版
                MeshResource.createSphere(0.08f)
                    ?: MeshResource.createBox(Vector3(0.15f, 0.15f, 0.15f), 0f)
            }
            CleaningTool.MOP -> {
                // 洗地机：扁平底座
                MeshResource.createBox(Vector3(0.18f, 0.04f, 0.12f), 0f)
                    ?: MeshResource.createSphere(0.08f)
            }
            CleaningTool.CLOTH -> {
                // 抹布：小圆盘
                MeshResource.createSphere(0.06f)
                    ?: MeshResource.createBox(Vector3(0.12f, 0.04f, 0.12f), 0f)
            }
        } ?: return null

        val color = when (tool) {
            CleaningTool.VACUUM -> Color4(1.0f, 0.9f, 0.2f, 0.6f)
            CleaningTool.MOP -> Color4(0.2f, 0.7f, 1.0f, 0.6f)
            CleaningTool.CLOTH -> Color4(0.9f, 0.3f, 0.5f, 0.6f)
        }
        val material = PhysicallyBasedMaterial.create().apply {
            setBaseColor(color)
            setOpacity(color.alpha)
        }
        return mesh to material
    }

    /**
     * 停止追踪并清理资源。
     */
    fun stop() {
        updateJob?.cancel()
        updateJob = null
        hmdProvider?.stop()
        hmdProvider = null

        root.getChildren().forEach { it.destroy() }
    }

    private fun updatePosition() {
        // 优先使用手部追踪位置；未检测到手时回退到 HMD 前方固定点
        if (HandTrackingManager.isTracking) {
            val handPos = HandTrackingManager.currentHandPosition
            root.components[TransformComponent::class.java]?.position = handPos
            currentPosition = handPos
            return
        }

        val provider = hmdProvider ?: return
        val pose = provider.latestData.hmdPose

        val forward = pose.rotation.rotateVector(Vector3(0f, 0f, -1f))
        val position = pose.position + forward * VACUUM_DISTANCE

        root.components[TransformComponent::class.java]?.position = position
        currentPosition = position
    }
}
