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
import kotlin.math.sin

private const val RING_COUNT = 3
private const val RING_PERIOD = 1.4f
private const val RING_MAX_RADIUS = 2.2f
private const val SWEEP_LENGTH = 1.6f

/** 扫描点刷新最小间隔（秒），避免频繁重建实体。 */
private const val POINT_REFRESH_INTERVAL = 1.0f

/** 扫描点最大数量。 */
private const val MAX_SCAN_POINTS = 120

/**
 * 房间扫描特效。
 *
 * 包含三部分：
 * 1. 地面上不断向外扩散的扫描光环
 * 2. 绕着中心旋转的扫描射线
 * 3. 把真实扫描到的空间网格顶点显示成青色光点，让用户直观看到"扫到了什么"
 */
object ScanEffectManager {

    val root: Entity = Entity()

    private val rings = mutableListOf<Pair<Entity, PhysicallyBasedMaterial>>()
    private var sweep: Entity? = null
    private var sweepMaterial: PhysicallyBasedMaterial? = null
    private var pointRoot: Entity? = null
    private var lastMeshCount = 0
    private var lastPointRefreshElapsed = 0f
    private var elapsed = 0f
    private var running = false

    /**
     * 开始扫描特效。
     *
     * @param center 扫描中心（一般是地面锚点位置）
     * @param floorY 地面高度
     */
    fun start(center: Vector3, floorY: Float) {
        stop()
        elapsed = 0f
        running = true
        lastMeshCount = -1

        // 1. 扩散光环
        val ringMesh = MeshResource.createTorus(1f, 0.02f)
        repeat(RING_COUNT) { index ->
            val material = PhysicallyBasedMaterial.create().apply {
                setBaseColor(Color4(0.15f, 0.85f, 1.0f, 0.9f))
                setOpacity(0.9f)
            }
            val entity = Entity().apply {
                if (ringMesh != null) {
                    components.set(ModelComponent(ringMesh, material))
                }
                components[TransformComponent::class.java]?.apply {
                    position = Vector3(center.x, floorY + 0.01f, center.z)
                    quaternion = EulerAngles(0f, 0f, 0f).toQuat()
                    scaleVector = Vector3(0.05f, 0.05f, 0.05f)
                }
            }
            root.addChild(entity)
            rings.add(entity to material)
        }

        // 2. 旋转扫描射线
        val sweepMesh = MeshResource.createBox(Vector3(SWEEP_LENGTH, 0.006f, 0.03f), 0f)
        sweepMaterial = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.35f, 0.95f, 1.0f, 0.85f))
            setOpacity(0.85f)
        }
        val sweepEntity = Entity().apply {
            if (sweepMesh != null) {
                components.set(ModelComponent(sweepMesh, sweepMaterial!!))
            }
            components[TransformComponent::class.java]?.apply {
                position = Vector3(center.x, floorY + 0.012f, center.z)
                quaternion = EulerAngles(0f, 0f, 0f).toQuat()
                scaleVector = Vector3(1f, 1f, 1f)
            }
        }
        root.addChild(sweepEntity)
        sweep = sweepEntity

        // 3. 真实扫描点
        spawnScanPoints()
    }

    /**
     * 把真实扫描到的网格顶点显示为光点。
     */
    private fun spawnScanPoints() {
        val points = RoomSurfaceManager.roomMeshPoints(MAX_SCAN_POINTS)
        if (points.isEmpty()) return
        val mesh = MeshResource.createSphere(0.018f) ?: return
        val material = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.25f, 0.9f, 1.0f, 0.8f))
            setOpacity(0.8f)
        }
        val parent = Entity()
        points.forEach { point ->
            val entity = Entity().apply {
                components.set(ModelComponent(mesh, material))
                components[TransformComponent::class.java]?.position = point
            }
            parent.addChild(entity)
        }
        root.addChild(parent)
        pointRoot = parent
    }

    /**
     * 每帧更新特效。
     */
    fun update(dt: Float) {
        if (!running) return
        elapsed += dt

        // 识别到的空间网格增加时刷新扫描点，让"扫到了什么"实时增加。
        // 网格数量在扫描过程中变化频繁，这里做节流，避免每帧重建上百个实体。
        val meshCount = RoomSurfaceManager.meshAnchorCount()
        if (meshCount != lastMeshCount && elapsed - lastPointRefreshElapsed > POINT_REFRESH_INTERVAL) {
            lastMeshCount = meshCount
            lastPointRefreshElapsed = elapsed
            pointRoot?.destroy()
            pointRoot = null
            spawnScanPoints()
        }

        // 光环扩散
        rings.forEachIndexed { index, (entity, material) ->
            val phase = ((elapsed / RING_PERIOD) + index.toFloat() / RING_COUNT) % 1f
            val radius = 0.1f + phase * RING_MAX_RADIUS
            entity.components[TransformComponent::class.java]?.scaleVector =
                Vector3(radius, radius, radius)
            material.setOpacity((1f - phase) * 0.85f)
        }

        // 扫描射线旋转
        val angle = elapsed * 72f
        sweep?.components[TransformComponent::class.java]?.quaternion =
            EulerAngles(0f, angle, 0f).toQuat()
        sweepMaterial?.setOpacity(0.35f + 0.5f * kotlin.math.abs(sin(elapsed * 2.2f)))
    }

    /**
     * 停止并清理特效。
     */
    fun stop() {
        running = false
        rings.clear()
        sweep = null
        sweepMaterial = null
        pointRoot = null
        lastMeshCount = 0
        lastPointRefreshElapsed = 0f
        root.getChildren().forEach { it.destroy() }
    }
}
