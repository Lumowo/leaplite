package cn.imartin.leaplite.svc

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import cn.imartin.leaplite.R
import cn.imartin.leaplite.data.Ledger
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.ui.tip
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
 * 2. 解锁是开门动作，走磁贴自己的确认开关（默认关，可在设置里单独打开）：打开后要在面板里一步把门解开，太危险。
 *    读不到车况时按「已上锁」处理，宁可多锁一次，不往解锁那边猜。
 *
 * 反馈设计：磁贴主文字（label）直接显示当前状态和进行中的动作。
 * subtitle 只有部分 ROM 会显示，label 则是每个 ROM 都必然显示的，所以结果写在 label 上，
 * 用户点完一定看得见「已上锁 / 未上锁」，不会觉得点了没反应。
 */
class LockTileService : TileService() {

    companion object {
        /** 正在下发指令时置位，避免连点重复发指令（忙碌时磁贴仍可点，故需自锁）。 */
        @Volatile
        private var busy = false

        private const val NAME = "轻驭车锁"
    }

    private val scope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())

    override fun onStartListening() {
        super.onStartListening()
        // 进来一次就清掉忙碌标记：上一条指令已收尾，新的一轮可以点了
        busy = false
        refreshTile()
    }

    private fun refreshTile() {
        runCatching {
            val tile = qsTile ?: return
            val locked = Repo.get(applicationContext).store.wLocked
            tile.label = if (locked) "$NAME · 已上锁" else "$NAME · 未上锁"
            tile.contentDescription =
                if (locked) "$NAME：已上锁，点按解锁" else "$NAME：未上锁，点按上锁"
            // 图标也跟随状态：闭锁 / 开锁，一眼看出当前是哪种
            tile.icon = Icon.createWithResource(
                applicationContext,
                if (locked) R.drawable.ic_w_lock_ink else R.drawable.ic_w_unlock_ink
            )
            tile.state = if (locked) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= 29) {
                tile.subtitle = if (locked) "点按解锁" else "点按上锁"
            }
            tile.updateTile()
        }
    }

    /** 进行中的临时文案。不设 STATE_UNAVAILABLE，避免磁贴变灰像坏掉一样。 */
    private fun setBusy(text: String) {
        runCatching {
            val tile = qsTile ?: return
            tile.label = "$NAME · $text"
            if (Build.VERSION.SDK_INT >= 29) tile.subtitle = text
            tile.updateTile()
        }
    }

    /** 面板收起后 qsTile 就取不到了，用这条让系统重新进一次监听，磁贴才会刷成最终结果。 */
    private fun requestRefresh() {
        runCatching {
            requestListeningState(
                applicationContext,
                ComponentName(applicationContext, LockTileService::class.java)
            )
        }
    }

    private fun toast(text: String) {
        tip(applicationContext, text)
    }

    override fun onClick() {
        super.onClick()
        val ctx = applicationContext
        val repo = Repo.get(ctx)
        if (!repo.loggedIn() || !repo.hasPin()) {
            Notifier.alert(ctx, "还不能车控", "先打开轻驭登录并设置 4 位操作密码")
            return
        }
        if (busy) return
        busy = true

        setBusy("读取车况…")
        scope.launch {
            // 读不到就返回 null，下面按缓存兜底
            val live = runCatching { repo.state() }.getOrNull()
            val locked = live?.locked ?: repo.store.wLocked
            // 已上锁 → 解锁；未上锁 → 上锁。这里别取反，取反了就成了"锁的再锁、开的再开"
            val unlock = locked

            if (unlock && repo.store.tileConfirm) {
                // 开门先确认：拉起的透明页会自己弹那张确认卡，这里只负责折叠面板
                busy = false
                withContext(Dispatchers.Main) {
                    setBusy("待确认…")
                    collapseToUnlockConfirm()
                }
                return@launch
            }

            withContext(Dispatchers.Main) { setBusy(if (unlock) "正在解锁…" else "正在上锁…") }
            send(repo, unlock)
        }
    }

    private suspend fun send(repo: Repo, unlock: Boolean) {
        val ctx = applicationContext
        val name = if (unlock) "解锁" else "上锁"
        var ok = false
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
            ok = true
        } catch (e: Exception) {
            val why = (e.message ?: "未知原因").take(28)
            Ledger.op(ctx, repo.vin(), "cmd", "磁贴·$name", 0, why)
            repo.store.wMsg = "没成功"
            repo.store.wMsgBad = true
            repo.store.wMsgAt = System.currentTimeMillis()
            Notifier.alert(ctx, "磁贴${name}未成功", why)
        }
        busy = false
        runCatching { WidgetUpdate.push(ctx) }
        main.post {
            // 面板还开着时这一下立刻生效
            refreshTile()
            // 面板已收起时靠它把磁贴重新激活再刷新，否则会停在「正在上锁…」
            requestRefresh()
            if (ok) toast(if (unlock) "已解锁" else "已上锁")
        }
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
            // 26~33 只有 Intent 重载可用；PendingIntent 版本在 34 以下会抛 NoSuchMethod。
            // 这里的抑制 id 是 lint 检查名（StartActivityAndCollapseDeprecated），不是编译器警告名。
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(i)
        }
    }
}
