package com.roomhero.app.manager

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3

/**
 * 程序化 3D 奖励生成器。
 *
 * 当 Tripo API 不可用或 token 为空时，用组合几何体生成奖杯/奖牌/皇冠，
 * 避免奖励只是单调方块，提升演示观感。
 */
object ProceduralRewards {

    /**
     * 创建一个金牌奖杯复合实体：底座 + 支柱 + 杯身 + 双耳。
     */
    fun createGoldTrophy(color: Color4): Entity {
        val root = Entity()
        val material = PhysicallyBasedMaterial.create().apply {
            setBaseColor(color)
            setOpacity(0.95f)
        }

        // 底座
        addChildMesh(root, MeshResource.createCylinder(0.06f, 0.04f), material, Vector3(0f, 0f, 0f))
        // 支柱
        addChildMesh(root, MeshResource.createCylinder(0.015f, 0.12f), material, Vector3(0f, 0.08f, 0f))
        // 杯身
        addChildMesh(root, MeshResource.createSphere(0.055f), material, Vector3(0f, 0.16f, 0f))
        // 左耳
        addChildMesh(root, MeshResource.createCylinder(0.008f, 0.06f), material, Vector3(-0.055f, 0.16f, 0f), Quat(0f, 0f, 0.707f, 0.707f))
        // 右耳
        addChildMesh(root, MeshResource.createCylinder(0.008f, 0.06f), material, Vector3(0.055f, 0.16f, 0f), Quat(0f, 0f, 0.707f, 0.707f))

        return root
    }

    /**
     * 创建一个银牌奖牌：圆盘 + 星形装饰（用五个小圆柱模拟）。
     */
    fun createSilverMedal(color: Color4): Entity {
        val root = Entity()
        val material = PhysicallyBasedMaterial.create().apply {
            setBaseColor(color)
            setOpacity(0.95f)
        }

        // 圆盘
        addChildMesh(root, MeshResource.createCylinder(0.07f, 0.02f), material, Vector3(0f, 0f, 0f), Quat(0.707f, 0f, 0f, 0.707f))
        // 中心星（小圆锥/金字塔用圆柱+缩放近似）
        addChildMesh(root, MeshResource.createCylinder(0.025f, 0.04f), material, Vector3(0f, 0.02f, 0f))

        return root
    }

    /**
     * 创建一个铜牌奖杯：宽口杯造型。
     */
    fun createBronzeTrophy(color: Color4): Entity {
        val root = Entity()
        val material = PhysicallyBasedMaterial.create().apply {
            setBaseColor(color)
            setOpacity(0.95f)
        }

        // 底座
        addChildMesh(root, MeshResource.createBox(Vector3(0.08f, 0.03f, 0.05f), 0f), material, Vector3(0f, 0f, 0f))
        // 杯身（扁平盒）
        addChildMesh(root, MeshResource.createBox(Vector3(0.07f, 0.09f, 0.04f), 0f), material, Vector3(0f, 0.06f, 0f))
        // 杯口左右沿
        addChildMesh(root, MeshResource.createSphere(0.02f), material, Vector3(-0.04f, 0.11f, 0f))
        addChildMesh(root, MeshResource.createSphere(0.02f), material, Vector3(0.04f, 0.11f, 0f))

        return root
    }

    private fun addChildMesh(
        parent: Entity,
        mesh: MeshResource?,
        material: PhysicallyBasedMaterial,
        position: Vector3,
        rotation: Quat = Quat.identity(),
    ) {
        mesh ?: return
        val child = Entity().apply {
            components.set(ModelComponent(mesh, material))
        }
        child.components[TransformComponent::class.java]?.apply {
            this.position = position
            this.quaternion = rotation
        }
        parent.addChild(child)
    }
}
