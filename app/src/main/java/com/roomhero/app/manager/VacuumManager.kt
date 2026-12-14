package com.roomhero.app.manager

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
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

private const val TAG = "VacuumTool"

/**
 * 管理虚拟清洁工具光标。
 *
 * 视觉与判定分离：
 * - 工具模型固定在"显示器位置"（头显前方偏右下），并始终随头显视线转动；
 * - 清洁判定用的光标是视线与地面的交点，用户"看哪清哪"。
 *
 * 同时把 HMD 朝向同步给 [MiniMapManager]。
 */
object VacuumManager {
    val root: Entity = Entity()

    private var hmdProvider: HMDTrackingProvider? = null
    private var controllerProvider: ControllerTrackingProvider? = null
    private var updateJob: Job? = null

    /** 清洁判定的光标位置（视线与地面的交点）。 */
    var currentPosition: Vector3 = Vector3(0f, 0f, 0f)
        private set

    /** 用户视线方向（HMD 朝向），世界坐标单位向量。 */
    var viewForward: Vector3 = Vector3(0f, 0f, -1f)
        private set

    /** 用户视线水平偏航角（度），0 表示朝向小地图的正上方（世界 -Z）。 */
    var headingDegrees: Float = 0f
        private set

    /** 头显位置（世界坐标）。 */
    var headPosition: Vector3 = Vector3(0f, 0f, 0f)
        private set

    /** 工具模型相对头显的偏移：正前方偏右下，模拟"拿在手里"的效果。 */
    private const val TOOL_FORWARD = 0.42f
    private const val TOOL_RIGHT = 0.20f
    private const val TOOL_DOWN = 0.22f

    /** 视线落地时，光标距头显的最远距离（米）。 */
    private const val MAX_REACH = 3.0f

    /** 视线接近水平时的兜底距离（米）。 */
    private const val FALLBACK_REACH = 1.2f

    private var currentTool: CleaningTool = CleaningTool.VACUUM

    /** 诊断日志计数器。 */
    private var diagnosticTick = 0

    /** 工具模型实体（切换工具时会被替换）。 */
    private var visualEntity: Entity? = null

    /** 已吸附污渍的挂载节点（挂在 root 下，随工具一起移动）。 */
    private var debrisHolder: Entity? = null

    /** 工具当前的世界位置（root 的 transform）。 */
    var toolPosition: Vector3 = Vector3(0f, 0f, 0f)
        private set

    /** 工具当前的世界旋转（root 的 transform）。 */
    var toolQuaternion: com.pico.spatial.core.math.Quat = com.pico.spatial.core.math.Quat.identity()
        private set

    /**
     * 已吸附污渍的挂载节点。
     *
     * 污渍被吸走后挂到这里，会跟着吸尘器一起移动（"污渍堆在吸尘器上"）。
     */
    fun debrisHolder(): Entity? = debrisHolder

    fun currentTool(): CleaningTool = currentTool

    /**
     * 初始化当前清洁工具的可视化模型并启动位置更新。
     */
    fun start(tool: CleaningTool = CleaningTaskManager.config.value.primaryTool) {
        currentTool = tool
        stop()

        val visual = createToolVisual(tool)
        visualEntity = visual
        root.addChild(visual)

        // 污渍挂载节点：独立于工具模型，切换工具时不会被销毁
        val holder = Entity()
        debrisHolder = holder
        root.addChild(holder)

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
        // 只替换工具模型，已吸附的污渍保留在 debrisHolder 上
        visualEntity?.destroy()
        val visual = createToolVisual(tool)
        visualEntity = visual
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
                // 前端（吸头）位于 -Z，与头显视线方向一致
                val head = Entity().apply {
                    components.set(ModelComponent(MeshResource.createSphere(0.04f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, -0.07f)
                }
                val handle = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.025f, 0.025f, 0.22f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, 0.04f)
                }
                Entity().apply {
                    addChild(head)
                    addChild(handle)
                }
            }
            CleaningTool.MOP -> {
                val pad = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.12f, 0.02f, 0.08f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, -0.06f)
                }
                val handle = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.025f, 0.025f, 0.25f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0.025f, 0.08f)
                }
                Entity().apply {
                    addChild(pad)
                    addChild(handle)
                }
            }
            CleaningTool.CLOTH -> {
                val pad = Entity().apply {
                    components.set(ModelComponent(MeshResource.createSphere(0.035f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, -0.035f)
                }
                val handle = Entity().apply {
                    components.set(ModelComponent(MeshResource.createBox(Vector3(0.02f, 0.02f, 0.08f), 0f) ?: fallbackBox(), material))
                    components[TransformComponent::class.java]?.position = Vector3(0f, 0f, 0.02f)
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
        visualEntity = null
        debrisHolder = null
    }

    private fun updatePosition() {
        val transform = root.components[TransformComponent::class.java] ?: return

        // 工具朝向始终跟随头显（即"显示器的朝向"/用户视线）。
        // 头显局部 -Z 为视线方向，因此工具模型的前端建在 -Z 侧。
        val hmdPose = hmdProvider?.latestData?.hmdPose ?: return
        val displayRotation = hmdPose.rotation
        val forward = displayRotation.rotateVector(Vector3(0f, 0f, -1f))
        val right = displayRotation.rotateVector(Vector3(1f, 0f, 0f))
        val up = displayRotation.rotateVector(Vector3(0f, 1f, 0f))
        viewForward = forward
        headPosition = hmdPose.position
        headingDegrees = Math.toDegrees(atan2(forward.x.toDouble(), -forward.z.toDouble())).toFloat()
        MiniMapManager.setHeading(headingDegrees)

        // 视觉：工具模型固定在"显示器位置"（头显前方偏右下），随视线转动
        val visualPosition = hmdPose.position +
            forward * TOOL_FORWARD +
            right * TOOL_RIGHT +
            up * -TOOL_DOWN
        transform.apply {
            position = visualPosition
            quaternion = displayRotation
            scaleVector = Vector3(1f)
        }
        toolPosition = visualPosition
        toolQuaternion = displayRotation

        // 判定：清洁光标取"视线与地面的交点"，实现看哪清哪
        currentPosition = groundCursor(hmdPose.position, forward)

        // 低频诊断日志：确认工具朝向与清洁光标确实跟随视线
        if (diagnosticTick++ % 30 == 0) {
            Log.i(
                TAG,
                "heading=%.1f° tool=(%.2f,%.2f,%.2f) cursor=(%.2f,%.2f,%.2f)".format(
                    headingDegrees,
                    visualPosition.x, visualPosition.y, visualPosition.z,
                    currentPosition.x, currentPosition.y, currentPosition.z,
                ),
            )
        }
    }

    /**
     * 计算视线落在地面上的光标位置。
     *
     * 视线向下时与地面求交；视线接近水平时退化为前方固定距离的落点，
     * 保证光标始终在用户前方的地面上，不会跑到无穷远。
     */
    private fun groundCursor(origin: Vector3, forward: Vector3): Vector3 {
        val floorY = RoomSurfaceManager.currentFloorY()
        val downward = forward.y < -0.05f
        if (downward) {
            val t = ((floorY - origin.y) / forward.y).coerceIn(0.2f, MAX_REACH)
            return origin + forward * t
        }
        // 视线接近水平：取前方 FALLBACK_REACH 处的落点
        val horizontal = Vector3(forward.x, 0f, forward.z)
        val len = kotlin.math.sqrt(horizontal.x * horizontal.x + horizontal.z * horizontal.z)
        val dir = if (len > 0.001f) horizontal / len else Vector3(0f, 0f, -1f)
        val point = origin + dir * FALLBACK_REACH
        return Vector3(point.x, floorY, point.z)
    }
}

