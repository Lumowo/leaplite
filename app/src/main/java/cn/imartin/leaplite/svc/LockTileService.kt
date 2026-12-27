package cn.imartin.leaplite.svc

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 下拉快捷设置面板的「一键锁车」磁贴：锁车是安全动作，不需要二次确认。 */
class LockTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    private fun refreshTile() {
        runCatching {
            val tile = qsTile ?: return
            val store = Repo.get(applicationContext).store
            val locked = store.wLocked
            tile.label = getString(R.string.tile_lock)
            tile.contentDescription = if (locked) "轻驭锁车：当前已上锁" else "轻驭锁车：当前未上锁"
            tile.state = if (locked) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= 29) {
                tile.subtitle = if (locked) "已上锁" else "点按锁车"
            }
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val ctx = applicationContext
        val repo = Repo.get(ctx)
        if (!repo.loggedIn() || !repo.hasPin()) {
            Notifier.alert(ctx, "还不能车控", "先打开轻驭登录并设置 4 位操作密码")
            return
        }
        qsTile?.let {
            it.state = Tile.STATE_UNAVAILABLE
            if (Build.VERSION.SDK_INT >= 29) it.subtitle = "锁车中…"
            it.updateTile()
        }
        scope.launch {
            try {
                val msg = repo.cmd(110, mapOf("value" to "lock"), "已上锁")
                Ledger.op(ctx, repo.vin(), "cmd", "磁贴·上锁", 1, msg)
                repo.store.wMsg = "已上锁"
                repo.store.wMsgBad = false
                repo.store.wMsgAt = System.currentTimeMillis()
            } catch (e: Exception) {
                val why = (e.message ?: "未知原因").take(28)
                Ledger.op(ctx, repo.vin(), "cmd", "磁贴·上锁", 0, why)
                repo.store.wMsg = "没成功"
                repo.store.wMsgBad = true
                repo.store.wMsgAt = System.currentTimeMillis()
                Notifier.alert(ctx, "磁贴锁车未成功", why)
            }
            runCatching { WidgetUpdate.push(ctx) }
            android.os.Handler(android.os.Looper.getMainLooper()).post { refreshTile() }
        }
    }
}
