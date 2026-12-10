package com.roomhero.app.ui.system

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.roomhero.app.ui.AppTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 统一顶部状态栏。
 *
 * 左侧：PICO MR | 标题
 * 右侧：电量 + 时间
 * 底部带 subtle 深色条带，保证在明亮房间背景上也可读。
 */
@Composable
fun StatusBar(
    title: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var battery by remember { mutableIntStateOf(getBatteryLevel(context)) }
    var time by remember { mutableStateOf(formatTime()) }

    LaunchedEffect(Unit) {
        while (true) {
            battery = getBatteryLevel(context)
            time = formatTime()
            delay(60_000)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppTheme.surfaceDeep.copy(alpha = 0.55f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "PICO MR  |  $title",
            fontSize = 24.sp,
            color = AppTheme.textPrimary,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$battery%",
                fontSize = 22.sp,
                color = AppTheme.textSecondary,
            )
            Text(
                text = time,
                fontSize = 22.sp,
                color = AppTheme.textSecondary,
            )
        }
    }
}

private fun getBatteryLevel(context: Context): Int {
    val intent: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    return batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        ?: intent?.let {
            val level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) (level * 100 / scale) else 100
        }
        ?: 100
}

private fun formatTime(): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
