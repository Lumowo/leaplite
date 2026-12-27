package cn.imartin.leaplite.svc

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.Repo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 下拉快捷设置面板的「轻驭车锁」磁贴。
 *
 * 点一下切到相反状态：已上锁就解锁，未上锁就上锁。
 *
 * 两个安全考虑：
 * 1. 动手前先读一次真车况。本地缓存可能是几小时前同步的，拿过期状态做开关判断，
 *    有可能把「已经锁着」误判成「开着」而去解锁——那一下就把门打开了。
 * 2. 解锁是开门动作，沿用小组件的确认开关（默认开）：要在面板里一步把门解开，太危险。
 *    读不到车况时按「已上锁」处理，宁可多锁一次，不往解锁那边猜。
 */
class LockTileService : TileService() {

    private val scope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    private fun refreshTile() {
        runCatching {
            val tile = qsTile ?: return
            val locked = Repo.get(applicationContext).store.wLocked
            // 名字可能要改（老版本叫「轻驭锁车」），每次监听都重设一遍，已添加的磁贴才会跟着变
            tile.label = getString(R.string.tile_lock)
            tile.contentDescription =
                if (locked) "轻驭车锁：已上锁，点按解锁" else "轻驭车锁：未上锁，点按上锁"
            tile.state = if (locked) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= 29) {
                tile.subtitle = if (locked) "已上锁 · 点按解锁" else "未上锁 · 点按上锁"
            }
            tile.updateTile()
        }
    }

    private fun setBusy(text: String) {
        runCatching {
            val tile = qsTile ?: return
            tile.state = Tile.STATE_UNAVAILABLE
            if (Build.VERSION.SDK_INT >= 29) tile.subtitle = text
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
        setBusy("同步车况…")
        scope.launch {
            // 读不到就返回 null，下面按缓存兜底
            val live = runCatching { repo.state() }.getOrNull()
            val locked = live?.locked ?: repo.store.wLocked
            if (locked && repo.store.widgetConfirm) {
                // 开门先确认：拉起的透明页会自己弹那张确认卡，这里只负责折叠面板
                withContext(Dispatchers.Main) {
                    collapseToUnlockConfirm()
                    refreshTile()
                }
                return@launch
            }
            // 已上锁 → 解锁；未上锁 → 上锁。这里别取反，取反了就成了"锁的再锁、开的再开"
            send(repo, unlock = locked)
        }
    }

    private suspend fun send(repo: Repo, unlock: Boolean) {
        val ctx = applicationContext
        val name = if (unlock) "解锁" else "上锁"
        try {
            val msg = if (unlock) {
                repo.cmd(110, mapOf("value" to "unlock"), "已解锁")
            } else {
                repo.cmd(110, mapOf("value" to "lock"), "已上锁")
            }
            Ledger.op(ctx, repo.vin(), "cmd", "磁贴·$name", 1, msg)
            // 指令成功了就把缓存状态写回：不写的话磁贴和小组件会一直显示旧状态，
            // 下一次点击又按旧状态判断，就会连点十次都是同一个动作
            repo.store.wLocked = !unlock
            repo.store.wMsg = msg.ifEmpty { "已$name" }
            repo.store.wMsgBad = false
            repo.store.wMsgAt = System.currentTimeMillis()
        } catch (e: Exception) {
            val why = (e.message ?: "未知原因").take(28)
            Ledger.op(ctx, repo.vin(), "cmd", "磁贴·$name", 0, why)
            repo.store.wMsg = "没成功"
            repo.store.wMsgBad = true
            repo.store.wMsgAt = System.currentTimeMillis()
            Notifier.alert(ctx, "磁贴${name}未成功", why)
        }
        runCatching { WidgetUpdate.push(ctx) }
        main.post { refreshTile() }
    }

    /** 折叠面板并拉起小组件那套透明页，动作给解锁，它自己会走确认流程 */
    private fun collapseToUnlockConfirm() {
        val i = Intent(this, WidgetRunActivity::class.java)
            .setAction(WidgetProvider.A_UNLOCK)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        if (Build.VERSION.SDK_INT >= 34) {
            // 34 起只接受 PendingIntent，直接传 Intent 的旧写法被废弃
            val pi = PendingIntent.getActivity(
                this, 31, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}
