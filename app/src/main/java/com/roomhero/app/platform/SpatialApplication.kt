package com.roomhero.app.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.roomhero.app.mainApp
import com.roomhero.app.manager.AchievementManager
import com.roomhero.app.manager.AppFlowController
import com.roomhero.app.manager.ChallengeManager
import com.roomhero.app.manager.CharacterManager
import com.roomhero.app.manager.FeedbackManager
import com.roomhero.app.manager.FurnitureAnchorManager
import com.roomhero.app.manager.ProfileManager
import com.roomhero.app.manager.RoomBaselineManager
import com.roomhero.app.manager.RoomScanManager
import com.roomhero.app.manager.SettingsManager
import com.roomhero.app.network.TripoClient

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        FeedbackManager.init(this)
        FurnitureAnchorManager.init(this)
        // SettingsManager 先初始化：TripoClient.init 需要读取用户运行时保存的 token
        SettingsManager.init(this)
        TripoClient.init(this)
        ProfileManager.init(this)
        RoomBaselineManager.init(this)
        RoomScanManager.init(this)
        CharacterManager.init(this)
        AchievementManager.init(this)
        AchievementManager.onAppOpened()
        ChallengeManager.init(this)
        AppFlowController.onAppStart()
        launch(::mainApp)
    }

    override fun onTerminate() {
        super.onTerminate()
        // 释放共享的 Tripo 网格（已转为全局资源，需要显式关闭）
        TripoClient.releaseAssetMeshes()
    }
}
