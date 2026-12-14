package com.roomhero.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.foundation.geometry.IntOffset3D
import com.pico.spatial.ui.foundation.geometry.NormalizedPoint3D
import com.pico.spatial.ui.foundation.window.Augment
import com.pico.spatial.ui.foundation.window.AugmentContentAlignment
import com.pico.spatial.ui.platform.ViewPoint
import com.roomhero.app.manager.SettingsManager

/**
 * 跟随视线的面板容器。
 *
 * PICO 的窗口容器默认固定摆放在房间里的某个坐标，用户一转头面板就跑到视野之外，
 * 必须重新转回去才能看到。这里使用官方 [Augment] 容器的 `followViewpoints` 能力，
 * 让面板随视线方向重新摆放，始终停留在用户正前方。
 *
 * 注意：Augment 是一个弹出窗口，内容若使用 `fillMaxSize()` 会被按弹出窗口的
 * 可用区域（远大于面板本身）测量，导致贴在底部的按钮被推到屏幕外。
 * 因此这里用 [size] 给内容一个确定尺寸，保证面板内部布局与原来一致。
 *
 * 可通过设置项「面板跟随视线」关闭，关闭后退回普通窗口容器行为。
 */
@Composable
fun GazeFollowingPanel(
    size: DpSize,
    anchor: NormalizedPoint3D = NormalizedPoint3D.Center,
    alignment: AugmentContentAlignment = AugmentContentAlignment.Center,
    offset: IntOffset3D = IntOffset3D(0, 0, 0),
    enableMaterialBackground: Boolean = false,
    content: @Composable () -> Unit,
) {
    val settings by SettingsManager.settings.collectAsState()
    if (!settings.gazeFollowPanels) {
        content()
        return
    }

    Augment(
        anchor = anchor,
        alignment = alignment,
        offset = offset,
        followViewpoints = ViewPoint.All,
        enableMaterialBackground = enableMaterialBackground,
    ) {
        Box(modifier = Modifier.size(size)) {
            content()
        }
    }
}

/** 常用面板尺寸（dp），与各窗口的 defaultSize 保持一致。 */
object PanelSizes {
    val Hud = DpSize(960.dp, 560.dp)
    val CharacterSelect = DpSize(880.dp, 600.dp)
    val Achievements = DpSize(560.dp, 720.dp)
    val Help = DpSize(640.dp, 760.dp)
    val Settings = DpSize(560.dp, 720.dp)
    val Profile = DpSize(680.dp, 820.dp)
    val FurnitureLibrary = DpSize(640.dp, 600.dp)
    val Welcome = DpSize(960.dp, 560.dp)
    val Transition = DpSize(520.dp, 360.dp)
}
