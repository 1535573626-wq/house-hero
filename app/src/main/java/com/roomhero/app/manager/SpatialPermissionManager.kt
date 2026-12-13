package com.roomhero.app.manager

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat

private const val TAG = "SpatialPermission"

/**
 * 空间感知运行时权限管理。
 *
 * PICO 的平面检测 / 空间网格依赖运行时权限 `com.picovr.permission.SPATIAL_DATA`：
 * 即使已在 AndroidManifest 中声明，未获用户授权时系统也不会向应用下发任何环境锚点，
 * 表现为"扫描一直扫不到东西"。
 */
object SpatialPermissionManager {

    /** 空间数据权限（平面检测、空间网格、场景理解）。 */
    const val SPATIAL_DATA = "com.picovr.permission.SPATIAL_DATA"

    /** 手部追踪权限。 */
    const val HAND_TRACKING = "com.picovr.permission.HAND_TRACKING"

    /**
     * 检查空间数据权限是否已授予。
     */
    fun hasSpatialData(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, SPATIAL_DATA) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * 检查手部追踪权限是否已授予。
     */
    fun hasHandTracking(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, HAND_TRACKING) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * 是否需要申请空间数据权限。
     */
    fun needsSpatialData(context: Context): Boolean = !hasSpatialData(context)

    /**
     * 权限被授予时回调。用于在授权后重新触发房间扫描。
     */
    var onSpatialDataGranted: (() -> Unit)? = null

    /**
     * 记录一次权限申请结果，便于排查"为什么扫不到锚点"。
     */
    fun logResult(permission: String, granted: Boolean) {
        Log.i(TAG, "permission $permission granted=$granted")
    }

    /** 供 Compose 侧使用的权限名常量（与 Manifest 保持一致）。 */
    val spatialDataPermission: String get() = SPATIAL_DATA

    /** 标准 Android 相机权限常量（部分空间能力需要）。 */
    val cameraPermission: String get() = Manifest.permission.CAMERA
}
