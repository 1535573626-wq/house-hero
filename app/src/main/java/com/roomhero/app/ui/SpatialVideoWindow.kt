package com.roomhero.app.ui

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.roomhero.app.R

/**
 * Spatial Video 教程窗口。
 *
 * 在独立 [WindowContainer] 中播放本地教程视频。
 * 当前使用 Android [VideoView] 作为 Spatial Video 的降级实现，
 * 后续可替换为 PICO Spatial SDK 的专属空间视频组件。
 */
@Composable
fun WindowContainerScope.SpatialVideoWindow(
    onClose: () -> Unit = {},
) {
    val context = LocalContext.current

    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(minWidth = 960.dp, minHeight = 640.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = "教程视频", fontSize = 40.sp)

            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.parse("android.resource://${ctx.packageName}/${R.raw.tutorial}"))
                        setOnPreparedListener { it.isLooping = true }
                        start()
                    }
                },
            )

            Button(onClick = onClose) {
                Text(text = "关闭", fontSize = 24.sp)
            }
        }
    }
}
