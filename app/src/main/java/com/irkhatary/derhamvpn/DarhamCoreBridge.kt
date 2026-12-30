package com.irkhatary.derhamvpn

import android.content.Context
import com.v2ray.ang.AppConfig
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.core.LauncherManager
import com.v2ray.ang.handler.AngConfigManager
import com.v2ray.ang.handler.MmkvManager

object DarhamCoreBridge {
    fun importAndSelect(rawConfig: String): Int {
        val (count, _) = AngConfigManager.importBatchConfig(rawConfig, AppConfig.DEFAULT_SUBSCRIPTION_ID, true)
        if (count <= 0) return 0
        val guid = MmkvManager.decodeServerList(AppConfig.DEFAULT_SUBSCRIPTION_ID).lastOrNull() ?: return 0
        MmkvManager.setSelectServer(guid)
        return count
    }
    fun start(context: Context) { LauncherManager.startService(context) }
    fun stop(context: Context) { LauncherManager.stopService(context) }
    fun isRunning(): Boolean = CoreServiceManager.isRunning()
}
