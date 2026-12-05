package com.roomhero.app.ui

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.delay

/**
 * Spatial Video 教程窗口。
 *
 * 在独立 [WindowContainer] 中播放本地教程视频。
 * 当前使用 Android [VideoView] 作为 Spatial Video 的降级实现，
 * 后续可替换为 PICO Spatial SDK 的专属空间视频组件。
 *
 * @param videoResId 视频资源 ID，如 [R.raw.tutorial_clean]
 * @param title 窗口标题
 * @param onStartGame 点击「开始」后的回调，通常用于关闭视频并进入游戏
 */
@Composable
fun WindowContainerScope.SpatialVideoWindow(
    videoResId: Int,
    title: String = "教程视频",
    onStartGame: () -> Unit = {},
    autoSkipSeconds: Int = 8,
) {
    val context = LocalContext.current
    var skipped by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(autoSkipSeconds) }

    val dismiss = {
        if (!skipped) {
            skipped = true
            onStartGame()
        }
    }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0 && !skipped) {
            delay(1000)
            secondsLeft -= 1
        }
        if (!skipped) dismiss()
    }

    DisposableEffect(Unit) {
        onDispose { skipped = true }
    }

    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(minWidth = 960.dp, minHeight = 640.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = title, fontSize = 40.sp)

            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.parse("android.resource://${ctx.packageName}/$videoResId"))
                        setOnPreparedListener { it.isLooping = true }
                        start()
                    }
                },
                update = { if (!skipped) it.start() },
            )

            Button(onClick = dismiss) {
                Text(
                    text = if (secondsLeft > 0) "开始游戏（${secondsLeft}秒后自动进入）" else "开始游戏",
                    fontSize = 24.sp,
                )
            }
        }
    }
}
