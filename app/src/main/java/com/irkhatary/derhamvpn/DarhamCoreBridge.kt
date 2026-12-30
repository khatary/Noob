package com.irkhatary.derhamvpn

import android.content.Context
import com.v2ray.ang.AppConfig
import com.v2ray.ang.core.LauncherManager
import com.v2ray.ang.handler.AngConfigManager
import com.v2ray.ang.handler.MmkvManager

/**
 * Bridge between Darham's Compose UI and the v2rayNG service layer.
 *
 * Do not call CoreServiceManager from the UI process: its native CoreController
 * belongs to the service/daemon process and initializing it here can crash the app.
 * Service state is delivered back to the UI through v2rayNG's activity broadcast.
 */
object DarhamCoreBridge {
    fun importAndSelect(rawConfig: String): Int {
        val (count, _) = AngConfigManager.importBatchConfig(
            rawConfig,
            AppConfig.DEFAULT_SUBSCRIPTION_ID,
            true
        )
        if (count <= 0) return 0

        val guid = MmkvManager.decodeServerList(AppConfig.DEFAULT_SUBSCRIPTION_ID)
            .lastOrNull() ?: return 0
        MmkvManager.setSelectServer(guid)
        return count
    }

    fun start(context: Context): Boolean {
        return LauncherManager.startServiceFromToggle(context.applicationContext)
    }

    fun stop(context: Context) {
        LauncherManager.stopService(context.applicationContext)
    }
}
