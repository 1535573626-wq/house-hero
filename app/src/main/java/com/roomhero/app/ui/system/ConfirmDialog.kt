package com.roomhero.app.ui.system

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import com.roomhero.app.ui.AppTheme

/**
 * 通用确认弹窗。
 *
 * 用于返回上一级、退出应用等需要用户二次确认的场景。
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "确认",
    cancelText: String = "取消",
    confirmColor: Color = AppTheme.accentOrange,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    GlassPanel(
        modifier = Modifier.fillMaxWidth(0.6f),
        glowColor = confirmColor.copy(alpha = 0.4f),
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = title,
                fontSize = 30.sp,
                color = AppTheme.textPrimary,
            )
            Text(
                text = message,
                fontSize = 20.sp,
                color = AppTheme.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onCancel) {
                    Text(text = cancelText, fontSize = 22.sp)
                }
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = confirmColor,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(text = confirmText, fontSize = 22.sp)
                }
            }
        }
    }
}
