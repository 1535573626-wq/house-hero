package com.roomhero.app

import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.roomhero.app.content.GameStage
import com.roomhero.app.manager.WelcomeController
import com.roomhero.app.ui.AchievementWindow
import com.roomhero.app.ui.DailyChallengesWindow
import com.roomhero.app.ui.FurnitureLibraryWindow
import com.roomhero.app.ui.GameHUDWindow
import com.roomhero.app.ui.HelpWindow
import com.roomhero.app.ui.ProfileWindow
import com.roomhero.app.ui.SettingsWindow
import com.roomhero.app.ui.SpatialVideoWindow
import com.roomhero.app.ui.TransitionWindow
import com.roomhero.app.ui.WelcomeWindow
import com.roomhero.app.R

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        // 主游戏舞台：Mixed MR 3D 内容（使用命名 Stage，避免与 WindowContainer 默认入口冲突）
        Stage(id = "GameStage") {
            PicoTheme {
                GameStage()
            }
        }

        // 悬浮 HUD / 菜单窗口：支持手追踪交互
        WindowContainer(id = "HUD") {
            PicoTheme {
                GameHUDWindow()
            }
        }

        // 成就面板窗口
        WindowContainer(
            id = "Achievements",
            defaultSize = WindowContainerSize(width = 560.dp, height = 720.dp),
        ) {
            PicoTheme {
                AchievementWindow()
            }
        }

        // 帮助 / 玩法说明窗口
        WindowContainer(
            id = "Help",
            defaultSize = WindowContainerSize(width = 640.dp, height = 760.dp),
        ) {
            PicoTheme {
                HelpWindow()
            }
        }

        // 设置面板窗口
        WindowContainer(
            id = "Settings",
            defaultSize = WindowContainerSize(width = 560.dp, height = 720.dp),
        ) {
            PicoTheme {
                SettingsWindow()
            }
        }

        // 个人健身档案窗口
        WindowContainer(
            id = "Profile",
            defaultSize = WindowContainerSize(width = 680.dp, height = 820.dp),
        ) {
            PicoTheme {
                ProfileWindow()
            }
        }

        // 家具库 / 物品栏窗口
        WindowContainer(
            id = "FurnitureLibrary",
            defaultSize = WindowContainerSize(width = 640.dp, height = 600.dp),
        ) {
            PicoTheme {
                FurnitureLibraryWindow()
            }
        }

        // 每日挑战窗口
        WindowContainer(
            id = "DailyChallenges",
            defaultSize = WindowContainerSize(width = 560.dp, height = 660.dp),
        ) {
            PicoTheme {
                DailyChallengesWindow()
            }
        }

        // Spatial Video — 通用教程视频窗口（帮助面板用）
        WindowContainer(
            id = "SpatialVideo",
            defaultSize = WindowContainerSize(width = 960.dp, height = 640.dp),
        ) {
            PicoTheme {
                SpatialVideoWindow(
                    videoResId = R.raw.tutorial,
                    title = "教程视频",
                )
            }
        }

        // Spatial Video — 三种模式的教程视频窗口
        // Spatial Video — 三种模式的教程视频窗口
        WindowContainer(
            id = "SpatialVideoClean",
            defaultSize = WindowContainerSize(width = 960.dp, height = 640.dp),
        ) {
            val navigator = LocalSpatialNavigator.current
            PicoTheme {
                SpatialVideoWindow(
                    videoResId = R.raw.tutorial_clean,
                    title = "清洁教程",
                    onStartGame = {
                        navigator.closeWindowContainer("SpatialVideoClean")
                        WelcomeController.dismiss()
                    },
                )
            }
        }

        WindowContainer(
            id = "SpatialVideoOrganize",
            defaultSize = WindowContainerSize(width = 960.dp, height = 640.dp),
        ) {
            val navigator = LocalSpatialNavigator.current
            PicoTheme {
                SpatialVideoWindow(
                    videoResId = R.raw.tutorial_organize,
                    title = "整理教程",
                    onStartGame = {
                        navigator.closeWindowContainer("SpatialVideoOrganize")
                        WelcomeController.dismiss()
                    },
                )
            }
        }

        WindowContainer(
            id = "SpatialVideoFurniture",
            defaultSize = WindowContainerSize(width = 960.dp, height = 640.dp),
        ) {
            val navigator = LocalSpatialNavigator.current
            PicoTheme {
                SpatialVideoWindow(
                    videoResId = R.raw.tutorial_furniture,
                    title = "摆家具教程",
                    onStartGame = {
                        navigator.closeWindowContainer("SpatialVideoFurniture")
                        WelcomeController.dismiss()
                    },
                )
            }
        }

        // Welcome Space — 游戏大厅 / 模式选择
        WindowContainer(
            id = "Welcome",
            defaultSize = WindowContainerSize(width = 880.dp, height = 620.dp),
        ) {
            PicoTheme {
                WelcomeWindow()
            }
        }

        // 模式切换过渡画面
        WindowContainer(
            id = "Transition",
            defaultSize = WindowContainerSize(width = 520.dp, height = 360.dp),
        ) {
            PicoTheme {
                TransitionWindow()
            }
        }
    }
