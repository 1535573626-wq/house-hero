package com.roomhero.app

import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize

import com.roomhero.app.content.GameStage
import com.roomhero.app.ui.AchievementWindow
import com.roomhero.app.ui.CharacterSelectWindow
import com.roomhero.app.ui.FurnitureLibraryWindow
import com.roomhero.app.ui.GameHUDWindow
import com.roomhero.app.ui.GazeFollowingPanel
import com.roomhero.app.ui.HelpWindow
import com.roomhero.app.ui.PanelSizes
import com.roomhero.app.ui.ProfileWindow
import com.roomhero.app.ui.SettingsWindow
import com.roomhero.app.ui.TransitionWindow
import com.roomhero.app.ui.WelcomeWindow

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        // 主游戏舞台：Mixed MR 3D 内容（使用命名 Stage，避免与 WindowContainer 默认入口冲突）
        Stage(id = "GameStage") {
            PicoTheme {
                GameStage()
            }
        }

        // 悬浮 HUD / 菜单窗口：支持手追踪交互，Playing 阶段内嵌圆形计时器
        // 所有面板都用 GazeFollowingPanel 包裹，使 UI 跟随用户视线而不是固定在原地
        WindowContainer(
            id = "HUD",
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 420.dp, height = 220.dp),
            enableMaterialBackground = false,
        ) {
            PicoTheme {
                GazeFollowingPanel(size = PanelSizes.Hud) {
                    GameHUDWindow()
                }
            }
        }

        // 角色选择 / 创建窗口
        WindowContainer(
            id = "CharacterSelect",
            defaultSize = WindowContainerSize(width = 880.dp, height = 600.dp),
        ) {
            PicoTheme {
                GazeFollowingPanel(size = PanelSizes.CharacterSelect) {
                    CharacterSelectWindow()
                }
            }
        }

        // 成就面板窗口
        WindowContainer(
            id = "Achievements",
            defaultSize = WindowContainerSize(width = 560.dp, height = 720.dp),
        ) {
            PicoTheme {
                GazeFollowingPanel(size = PanelSizes.Achievements) {
                    AchievementWindow()
                }
            }
        }

        // 帮助 / 玩法说明窗口
        WindowContainer(
            id = "Help",
            defaultSize = WindowContainerSize(width = 640.dp, height = 760.dp),
        ) {
            PicoTheme {
                GazeFollowingPanel(size = PanelSizes.Help) {
                    HelpWindow()
                }
            }
        }

        // 设置面板窗口
        WindowContainer(
            id = "Settings",
            defaultSize = WindowContainerSize(width = 560.dp, height = 720.dp),
        ) {
            PicoTheme {
                GazeFollowingPanel(size = PanelSizes.Settings) {
                    SettingsWindow()
                }
            }
        }

        // 个人健身档案窗口
        WindowContainer(
            id = "Profile",
            defaultSize = WindowContainerSize(width = 680.dp, height = 820.dp),
        ) {
            PicoTheme {
                GazeFollowingPanel(size = PanelSizes.Profile) {
                    ProfileWindow()
                }
            }
        }

        // 家具库 / 物品栏窗口
        WindowContainer(
            id = "FurnitureLibrary",
            defaultSize = WindowContainerSize(width = 640.dp, height = 600.dp),
        ) {
            PicoTheme {
                GazeFollowingPanel(size = PanelSizes.FurnitureLibrary) {
                    FurnitureLibraryWindow()
                }
            }
        }

        // Welcome Space — 游戏大厅 / 模式选择
        WindowContainer(
            id = "Welcome",
            defaultSize = WindowContainerSize(width = 880.dp, height = 520.dp),
        ) {
            PicoTheme {
                GazeFollowingPanel(size = PanelSizes.Welcome) {
                    WelcomeWindow()
                }
            }
        }

        // 模式切换过渡画面
        WindowContainer(
            id = "Transition",
            defaultSize = WindowContainerSize(width = 520.dp, height = 360.dp),
        ) {
            PicoTheme {
                GazeFollowingPanel(size = PanelSizes.Transition) {
                    TransitionWindow()
                }
            }
        }
    }
