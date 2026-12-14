package com.roomhero.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.roomhero.app.manager.AppFlowController
import com.roomhero.app.manager.CharacterManager
import com.roomhero.app.manager.DEFAULT_WEIGHT_KG
import com.roomhero.app.manager.GENDER_UNSPECIFIED
import com.roomhero.app.manager.GameCharacter
import com.roomhero.app.manager.RoomScanManager
import com.roomhero.app.ui.system.ConfirmDialog
import com.roomhero.app.ui.system.GlassPanel
import com.roomhero.app.ui.system.StatusBar

/**
 * 角色选择 / 创建窗口。
 *
 * 学习任天堂游戏：首次进入先选角色或新建角色，命名 + 选头像。
 */
@Composable
fun WindowContainerScope.CharacterSelectWindow() {
    val characters by CharacterManager.characters.collectAsState()
    val active by CharacterManager.activeCharacter.collectAsState()
    var isCreating by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }

    PicoTheme {
        GlassPanel(
            modifier = Modifier
                .windowConstraints(minWidth = 880.dp, minHeight = 600.dp)
                .fillMaxSize()
                .padding(28.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    StatusBar(title = "选择角色")

                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isCreating) {
                            CreateCharacterPanel(
                                onCancel = { isCreating = false },
                                onCreated = {
                                    isCreating = false
                                    AppFlowController.onCharacterSelected(requireRoomScan = true)
                                },
                            )
                        } else {
                            CharacterListPanel(
                                characters = characters,
                                activeId = active?.id,
                                onSelect = { character ->
                                    CharacterManager.setActiveCharacter(character.id)
                                    AppFlowController.onCharacterSelected(requireRoomScan = false)
                                },
                                onCreate = { isCreating = true },
                                onExit = { showExitConfirm = true },
                            )
                        }
                    }
                }

                // 自动扫描提示：进入应用后会自动扫描房间，这里告诉用户环视即可
                val scanning by RoomScanManager.isScanning.collectAsState()
                val scanProgress by RoomScanManager.scanProgress.collectAsState()
                if (scanning) {
                    GlassPanel(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp),
                        glowColor = AppTheme.glowCyanDim,
                    ) {
                        Text(
                            text = "正在自动扫描房间… ${(scanProgress * 100).toInt()}%" +
                                "  请缓慢环顾四周",
                            fontSize = 16.sp,
                            color = AppTheme.textSecondary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                }

                if (showExitConfirm) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ConfirmDialog(
                            title = "退出应用？",
                            message = "确认要退出 House Hero 吗？",
                            confirmText = "退出",
                            confirmColor = AppTheme.warning,
                            onConfirm = {
                                showExitConfirm = false
                                android.os.Process.killProcess(android.os.Process.myPid())
                            },
                            onCancel = { showExitConfirm = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterListPanel(
    characters: List<GameCharacter>,
    activeId: String?,
    onSelect: (GameCharacter) -> Unit,
    onCreate: () -> Unit,
    onExit: () -> Unit,
) {
    // 角色较多时列表会超出窗口，允许上下左右滑动查看
    val listVerticalScroll = rememberScrollState()
    val listHorizontalScroll = rememberScrollState()

    Column(
        modifier = Modifier
            .verticalScroll(listVerticalScroll)
            .horizontalScroll(listHorizontalScroll),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(
            text = "选择你的家务英雄",
            fontSize = 40.sp,
            color = AppTheme.textPrimary,
        )

        if (characters.isEmpty()) {
            Text(
                text = "还没有角色，先创建一个吧",
                fontSize = 22.sp,
                color = AppTheme.textSecondary,
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                characters.forEach { character ->
                    CharacterCard(
                        character = character,
                        selected = character.id == activeId,
                        onClick = { onSelect(character) },
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = onCreate,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppTheme.glowCyan,
                    contentColor = Color.White,
                ),
                size = ButtonDefaults.Regular,
            ) {
                Text(text = if (characters.isEmpty()) "新建角色" else "新建第二角色", fontSize = 24.sp)
            }
            Button(
                onClick = onExit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppTheme.surfaceGlass,
                    contentColor = AppTheme.textSecondary,
                ),
                size = ButtonDefaults.Regular,
            ) {
                Text(text = "退出", fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun CharacterCard(
    character: GameCharacter,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = if (selected) AppTheme.accentOrange else AppTheme.glowCyan
    GlassPanel(
        modifier = Modifier
            .size(220.dp)
            .clickable(onClick = onClick),
        highlighted = selected,
        glowColor = accent,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            AvatarIcon(
                index = character.avatarIndex,
                size = 96.dp,
                selected = selected,
            )
            Text(
                text = character.name,
                fontSize = 28.sp,
                color = AppTheme.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Lv.${character.level}  ${character.totalXp} XP",
                fontSize = 18.sp,
                color = AppTheme.textSecondary,
            )
            Text(
                text = "${character.age} 岁 · ${character.gender} · ${String.format("%.1f", character.weightKg)} kg",
                fontSize = 16.sp,
                color = AppTheme.textMuted,
            )
        }
    }
}

@Composable
private fun CreateCharacterPanel(
    onCancel: () -> Unit,
    onCreated: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var selectedAvatar by remember { mutableIntStateOf(0) }
    var ageText by remember { mutableStateOf("25") }
    var weightText by remember { mutableStateOf("60") }
    var gender by remember { mutableStateOf(GENDER_UNSPECIFIED) }

    GlassPanel(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        glowColor = AppTheme.glowCyan,
    ) {
        // 面板内容可能超出窗口（尤其在小尺寸窗口或系统弹出键盘时），
        // 因此同时支持纵向与横向滑动，避免按钮被挡住无法操作。
        val verticalScroll = rememberScrollState()
        val horizontalScroll = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .verticalScroll(verticalScroll)
                .horizontalScroll(horizontalScroll),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "新建角色",
                fontSize = 32.sp,
                color = AppTheme.textPrimary,
            )

            TextField(
                value = name,
                onValueChange = { newValue -> name = newValue },
                placeholder = { Text("输入角色昵称", fontSize = 20.sp, color = AppTheme.textMuted) },
                modifier = Modifier.fillMaxWidth(0.7f),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth(0.7f),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "年龄",
                        fontSize = 18.sp,
                        color = AppTheme.textSecondary,
                    )
                    TextField(
                        value = ageText,
                        onValueChange = { newValue ->
                            ageText = newValue.filter { it.isDigit() }.take(3)
                        },
                        placeholder = { Text("25", fontSize = 18.sp, color = AppTheme.textMuted) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "体重 (kg)",
                        fontSize = 18.sp,
                        color = AppTheme.textSecondary,
                    )
                    TextField(
                        value = weightText,
                        onValueChange = { newValue ->
                            weightText = newValue.filter { it.isDigit() || it == '.' }.take(5)
                        },
                        placeholder = { Text("60", fontSize = 18.sp, color = AppTheme.textMuted) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Text(
                text = "性别",
                fontSize = 18.sp,
                color = AppTheme.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GENDER_OPTIONS.forEach { option ->
                    val selected = gender == option
                    Button(
                        onClick = { gender = option },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) AppTheme.accentOrange else AppTheme.surfaceGlass,
                            contentColor = if (selected) Color.White else AppTheme.textSecondary,
                        ),
                        size = ButtonDefaults.Regular,
                    ) {
                        Text(text = option, fontSize = 18.sp)
                    }
                }
            }

            Text(
                text = "选择头像",
                fontSize = 18.sp,
                color = AppTheme.textSecondary,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AVATAR_COLORS.forEachIndexed { index, color ->
                    AvatarIcon(
                        index = index,
                        size = 56.dp,
                        selected = selectedAvatar == index,
                        onClick = { selectedAvatar = index },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = onCancel) {
                    Text(text = "取消", fontSize = 22.sp)
                }
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            CharacterManager.createCharacter(
                                name = name.trim(),
                                avatarIndex = selectedAvatar,
                                age = ageText.toIntOrNull() ?: 25,
                                gender = gender,
                                weightKg = weightText.toFloatOrNull() ?: DEFAULT_WEIGHT_KG,
                            )
                            onCreated()
                        }
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppTheme.accentOrange,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(text = "创建并开始", fontSize = 24.sp)
                }
            }
        }
    }
}

/**
 * 头像图标：彩色圆形 + 首字母。
 */
@Composable
fun AvatarIcon(
    index: Int,
    size: androidx.compose.ui.unit.Dp,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val color = AVATAR_COLORS[index % AVATAR_COLORS.size]
    val shape = CircleShape
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(color.copy(alpha = 0.25f))
            .border(
                width = if (selected) 4.dp else 2.dp,
                color = if (selected) AppTheme.accentOrange else color,
                shape = shape,
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "${index + 1}",
            fontSize = (size.value * 0.4f).sp,
            color = color,
        )
    }
}

private val AVATAR_COLORS = listOf(
    Color(0xFFFF8C42),
    Color(0xFF2EC4B6),
    Color(0xFF59C36A),
    Color(0xFFE84855),
    Color(0xFF9B5DE5),
    Color(0xFFF15BB5),
)

/** 性别选项。 */
private val GENDER_OPTIONS = listOf("男", "女", "其他")
