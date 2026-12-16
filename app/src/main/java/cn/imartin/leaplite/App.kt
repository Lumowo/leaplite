package cn.imartin.leaplite

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.svc.Notifier
import cn.imartin.leaplite.svc.WidgetUpdate

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        Notifier.channels(this)

        // 系统切深浅色时，静态注册的 receiver 收不到 ACTION_CONFIGURATION_CHANGED，只能在进程里注册。
        // App 外观设为"跟随系统"才刷小组件；手动选了白天/黑夜时以手动为准，系统怎么切都不动。
        runCatching {
            registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(c: Context?, i: Intent?) {
                    if (i?.action != Intent.ACTION_CONFIGURATION_CHANGED) return
                    runCatching {
                        if (Repo.get(this@App).store.themeMode == 0) {
                            WidgetUpdate.push(this@App)
                        }
                    }
                }
            }, IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED))
        }
    }
}
