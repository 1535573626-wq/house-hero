package com.roomhero.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.roomhero.app.manager.MuscleGroup
import com.roomhero.app.manager.ProfileManager
import com.roomhero.app.manager.WorkoutSession
import com.roomhero.app.viewmodel.AppMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 个人健身档案窗口。
 *
 * 借鉴健身环风格：展示累计卡路里、总时长、经验值、本次锻炼状态、
 * 激活的肌肉群光环，以及最近历史记录。
 */
@Composable
fun WindowContainerScope.ProfileWindow() {
    val profile by ProfileManager.profile.collectAsState()
    val currentCalories by ProfileManager.currentSessionCalories.collectAsState()
    val currentMuscles by ProfileManager.currentSessionMuscles.collectAsState()

    PicoTheme {
        Column(
            modifier = Modifier
                .windowConstraints(minWidth = 640.dp, minHeight = 760.dp)
                .padding(32.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = "🏋️ 健身档案",
                fontSize = 42.sp,
                color = AppTheme.cleanPrimary,
            )

            // 累计数据环卡片区
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                StatRingCard(
                    label = "累计卡路里",
                    value = "${String.format("%.1f", profile.totalCalories)}",
                    unit = "kcal",
                    color = AppTheme.cleanPrimary,
                )
                StatRingCard(
                    label = "累计经验",
                    value = "${profile.totalXp}",
                    unit = "XP",
                    color = AppTheme.organizePrimary,
                )
                StatRingCard(
                    label = "总时长",
                    value = formatMinutes(profile.totalActiveSeconds),
                    unit = "分钟",
                    color = AppTheme.furniturePrimary,
                )
            }

            // 本次会话实时状态
            if (currentCalories > 0f || currentMuscles.isNotEmpty()) {
                Text(
                    text = "本次锻炼",
                    fontSize = 28.sp,
                    color = AppTheme.neutral,
                )
                Text(
                    text = "已消耗 ${String.format("%.1f", currentCalories)} kcal",
                    fontSize = 24.sp,
                    color = AppTheme.cleanPrimary,
                )
                MuscleGlowRow(currentMuscles)
                MuscleBodyMap(currentMuscles)
            }

            // 各模式累计时长
            Text(
                text = "模式累计",
                fontSize = 28.sp,
                color = AppTheme.neutral,
            )
            ModeTimeRow(profile.totalCleanSeconds, profile.totalOrganizeSeconds, profile.totalFurnitureSeconds)

            // 体重设置
            Text(
                text = "体重：${String.format("%.1f", profile.bodyWeightKg)} kg（用于卡路里估算）",
                fontSize = 20.sp,
                color = AppTheme.neutral,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { ProfileManager.setBodyWeightKg(55f) }) {
                    Text(text = "55kg", fontSize = 18.sp)
                }
                Button(onClick = { ProfileManager.setBodyWeightKg(65f) }) {
                    Text(text = "65kg", fontSize = 18.sp)
                }
                Button(onClick = { ProfileManager.setBodyWeightKg(75f) }) {
                    Text(text = "75kg", fontSize = 18.sp)
                }
                Button(onClick = { ProfileManager.setBodyWeightKg(85f) }) {
                    Text(text = "85kg", fontSize = 18.sp)
                }
            }

            // 历史记录
            Text(
                text = "最近记录",
                fontSize = 28.sp,
                color = AppTheme.neutral,
            )
            if (profile.history.isEmpty()) {
                Text(
                    text = "还没有锻炼记录，快去完成一次清洁或整理吧！",
                    fontSize = 20.sp,
                    color = AppTheme.neutral,
                )
            } else {
                profile.history.take(8).forEach { session ->
                    SessionHistoryCard(session)
                }
            }
        }
    }
}

@Composable
private fun StatRingCard(
    label: String,
    value: String,
    unit: String,
    color: Color,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(12.dp),
    ) {
        Text(
            text = value,
            fontSize = 38.sp,
            color = color,
        )
        Text(
            text = unit,
            fontSize = 18.sp,
            color = AppTheme.neutral,
        )
        Text(
            text = label,
            fontSize = 18.sp,
            color = AppTheme.neutral,
        )
    }
}

@Composable
private fun MuscleGlowRow(muscles: Set<MuscleGroup>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(vertical = 8.dp),
    ) {
        MuscleGroup.entries.forEach { muscle ->
            val active = muscle in muscles
            Text(
                text = "${muscle.emoji} ${muscle.displayName}",
                fontSize = 20.sp,
                color = if (active) AppTheme.cleanPrimary else AppTheme.neutral.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
private fun ModeTimeRow(clean: Int, organize: Int, furniture: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ModeTimeBadge("🧹 清洁", clean, AppTheme.cleanPrimary)
        ModeTimeBadge("📦 整理", organize, AppTheme.organizePrimary)
        ModeTimeBadge("🛋️ 摆家具", furniture, AppTheme.furniturePrimary)
    }
}

@Composable
private fun ModeTimeBadge(label: String, seconds: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontSize = 20.sp, color = color)
        Text(
            text = formatMinutes(seconds),
            fontSize = 22.sp,
            color = AppTheme.neutral,
        )
    }
}

@Composable
private fun SessionHistoryCard(session: WorkoutSession) {
    val color = when (session.mode) {
        AppMode.Clean -> AppTheme.cleanPrimary
        AppMode.Organize -> AppTheme.organizePrimary
        AppMode.Furniture -> AppTheme.furniturePrimary
    }
    val modeLabel = when (session.mode) {
        AppMode.Clean -> "🧹 清洁"
        AppMode.Organize -> "📦 整理"
        AppMode.Furniture -> "🛋️ 摆家具"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "$modeLabel ${formatDate(session.startedAt)}",
                fontSize = 20.sp,
                color = color,
            )
            Text(
                text = "${String.format("%.1f", session.calories)} kcal",
                fontSize = 20.sp,
                color = AppTheme.cleanPrimary,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "时长 ${session.durationSeconds}s",
                fontSize = 16.sp,
                color = AppTheme.neutral,
            )
            Text(
                text = "得分 ${session.score}",
                fontSize = 16.sp,
                color = AppTheme.neutral,
            )
            Text(
                text = "进度 ${session.progressPercent}%",
                fontSize = 16.sp,
                color = AppTheme.neutral,
            )
            Text(
                text = "+${session.xpGained} XP",
                fontSize = 16.sp,
                color = AppTheme.organizePrimary,
            )
        }
    }
}

private fun formatMinutes(seconds: Int): String {
    val minutes = TimeUnit.SECONDS.toMinutes(seconds.toLong())
    return minutes.toString()
}

private fun formatDate(timestamp: Long): String {
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}

/**
 * 健身环风格的人体肌肉激活图。
 *
 * 用简单几何图形画出一个正面人体轮廓，当前激活的肌肉群会发光脉冲，
 * 让用户直观看到本次家务锻炼到了哪些部位。
 */
@Composable
private fun MuscleBodyMap(muscles: Set<MuscleGroup>) {
    val pulse by animateFloatAsState(
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "musclePulse",
    )

    Canvas(
        modifier = Modifier
            .width(220.dp)
            .height(320.dp)
            .padding(16.dp),
    ) {
        val width = size.width
        val height = size.height
        val centerX = width / 2f
        val headRadius = width * 0.12f
        val headCenter = Offset(centerX, height * 0.12f)

        // 头部
        drawCircle(
            color = AppTheme.neutral.copy(alpha = 0.6f),
            radius = headRadius,
            center = headCenter,
            style = Stroke(width = 4f),
        )

        // 躯干
        val torsoTop = headCenter.y + headRadius + height * 0.05f
        val torsoBottom = height * 0.58f
        drawLine(
            color = AppTheme.neutral.copy(alpha = 0.5f),
            start = Offset(centerX - width * 0.18f, torsoTop),
            end = Offset(centerX - width * 0.14f, torsoBottom),
            strokeWidth = 4f,
        )
        drawLine(
            color = AppTheme.neutral.copy(alpha = 0.5f),
            start = Offset(centerX + width * 0.18f, torsoTop),
            end = Offset(centerX + width * 0.14f, torsoBottom),
            strokeWidth = 4f,
        )

        // 手臂
        drawLine(
            color = AppTheme.neutral.copy(alpha = 0.5f),
            start = Offset(centerX - width * 0.18f, torsoTop + height * 0.04f),
            end = Offset(centerX - width * 0.38f, torsoTop + height * 0.22f),
            strokeWidth = 4f,
        )
        drawLine(
            color = AppTheme.neutral.copy(alpha = 0.5f),
            start = Offset(centerX + width * 0.18f, torsoTop + height * 0.04f),
            end = Offset(centerX + width * 0.38f, torsoTop + height * 0.22f),
            strokeWidth = 4f,
        )

        // 腿
        drawLine(
            color = AppTheme.neutral.copy(alpha = 0.5f),
            start = Offset(centerX - width * 0.12f, torsoBottom),
            end = Offset(centerX - width * 0.14f, height * 0.92f),
            strokeWidth = 4f,
        )
        drawLine(
            color = AppTheme.neutral.copy(alpha = 0.5f),
            start = Offset(centerX + width * 0.12f, torsoBottom),
            end = Offset(centerX + width * 0.14f, height * 0.92f),
            strokeWidth = 4f,
        )

        // 肌肉群光点
        val musclePositions = mapOf(
            MuscleGroup.SHOULDERS to listOf(
                Offset(centerX - width * 0.22f, torsoTop + height * 0.02f),
                Offset(centerX + width * 0.22f, torsoTop + height * 0.02f),
            ),
            MuscleGroup.ARMS to listOf(
                Offset(centerX - width * 0.32f, torsoTop + height * 0.13f),
                Offset(centerX + width * 0.32f, torsoTop + height * 0.13f),
            ),
            MuscleGroup.BACK to listOf(
                Offset(centerX, torsoTop + height * 0.08f),
            ),
            MuscleGroup.CORE to listOf(
                Offset(centerX, torsoTop + height * 0.18f),
            ),
            MuscleGroup.LEGS to listOf(
                Offset(centerX - width * 0.13f, torsoBottom + height * 0.18f),
                Offset(centerX + width * 0.13f, torsoBottom + height * 0.18f),
            ),
        )

        musclePositions.forEach { (muscle, positions) ->
            val active = muscle in muscles
            val baseColor = when (muscle) {
                MuscleGroup.ARMS -> AppTheme.cleanPrimary
                MuscleGroup.SHOULDERS -> AppTheme.cleanSecondary
                MuscleGroup.BACK -> AppTheme.organizePrimary
                MuscleGroup.CORE -> AppTheme.organizeSecondary
                MuscleGroup.LEGS -> AppTheme.furniturePrimary
            }
            val color = if (active) baseColor else AppTheme.neutral.copy(alpha = 0.25f)
            val glowRadius = if (active) width * 0.055f * (0.85f + 0.15f * pulse) else width * 0.04f
            val coreRadius = if (active) width * 0.035f else width * 0.025f

            positions.forEach { pos ->
                if (active) {
                    drawCircle(
                        color = color.copy(alpha = 0.35f),
                        radius = glowRadius,
                        center = pos,
                    )
                }
                drawCircle(
                    color = color,
                    radius = coreRadius,
                    center = pos,
                )
            }
        }
    }
}
