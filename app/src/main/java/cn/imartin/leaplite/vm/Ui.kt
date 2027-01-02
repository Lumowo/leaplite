package cn.imartin.leaplite.vm

import cn.imartin.leaplite.data.CarModel
import cn.imartin.leaplite.data.CarState
import cn.imartin.leaplite.data.ChargePlan
import cn.imartin.leaplite.data.QuickLayout
import cn.imartin.leaplite.data.Sample
import cn.imartin.leaplite.data.Scene
import cn.imartin.leaplite.data.TrendInfo
import cn.imartin.leaplite.data.UpdateChecker
import cn.imartin.leaplite.data.VehicleInfo

data class Ui(
    val loggedIn: Boolean = false,
    val loading: Boolean = false,
    /** 有一条车控指令正在路上：界面立刻显示「正在下发」，不让人以为点了没反应 */
    val busy: Boolean = false,
    val state: CarState? = null,
    val updatedAt: Long = 0L,
    val msg: String? = null,
    val msgId: Long = 0L,
    val err: String? = null,
    val activeVin: String? = null,
    val vehicles: List<VehicleInfo> = emptyList(),
    val plan: ChargePlan? = null,
    val trend: TrendInfo? = null,
    val photo: ByteArray? = null,
    val pinSet: Boolean = false,
    val watching: Boolean = false,
    val scenes: List<Scene> = emptyList(),
    val quick: List<String> = emptyList(),
    val history: List<Sample> = emptyList(),
    val themeMode: Int = 0,
    val dark: Boolean = false,
    /** 配色下标，见 ui/Palettes.all */
    val palette: Int = 0,
    /** 桌面图标是否跟随配色 */
    val iconFollowPalette: Boolean = false,
    /** 刚发过"停止预热"，但车端还在加热：用来提示关不掉 */
    val ptcOffTried: Boolean = false,
    /** "读计划"正在请求：按钮要变成读取中，避免点了没反应 */
    val planBusy: Boolean = false,
    /** "更新"记录正在请求 */
    val trendBusy: Boolean = false,
    /** 本机账本：近 6 个月里程 / 充电估算 */
    val ledger: List<cn.imartin.leaplite.data.PeriodStat> = emptyList(),
    /** 今年累计 */
    val ledgerYear: cn.imartin.leaplite.data.PeriodStat? = null,
    /** 账本里攒了多少天快照 */
    val ledgerDays: Int = 0,
    /** 充电历史（本机快照合并出来的） */
    val sessions: List<cn.imartin.leaplite.data.ChargeSession> = emptyList(),
    /** 耗电历史（日快照和充电段合并估算） */
    val consumptions: List<cn.imartin.leaplite.data.ConsumptionDay> = emptyList(),
    /** 账本口径：电池容量（kWh） */
    val packKwh: Double = 70.0,
    /** 本机账本：电费单价（元/度） */
    val priceYuan: Double = 0.6,
    /** 离车值守轮询间隔（秒） */
    val pollSec: Int = 60,
    /** 驻车后等待多少秒才认定离车（秒） */
    val awayDelaySec: Int = 90,
    /** 位置场景最近几次触发（本机记录，新的在前） */
    val sceneLogs: List<String> = emptyList(),
    /** 本机操作记录：车控、设置、导入导出、登录，新的在前 */
    val ops: List<cn.imartin.leaplite.data.OpLog> = emptyList(),
    /** 全局二次确认弹窗（危险车控、清空数据共用） */
    val confirmTitle: String? = null,
    val confirmBody: String = "",
    val confirmLabel: String = "确认执行",
    val tireUnitKpa: Boolean = false,
    val preferDynamicRange: Boolean = false,
    val mapPreference: String = "auto",
    val unlockConfirm: Boolean = false,
    val trunkConfirm: Boolean = false,
    val windowConfirm: Boolean = false,
    val chargerConfirm: Boolean = false,
    val widgetConfirm: Boolean = false,
    val tileConfirm: Boolean = false,
    val appLockEnabled: Boolean = false,
    val autoCheckUpdate: Boolean = false,
    val updateChecking: Boolean = false,
    val updateStatus: String? = null,
    val latestRelease: UpdateChecker.ReleaseInfo? = null,
    val updateDownloading: Boolean = false,
    val updateProgress: Int = 0,
    val updateHasApk: Boolean = false,
    val recentErrors: List<String> = emptyList(),
    val carAlias: String = "",
    /** 行程加速采样 Boost 截止时刻（毫秒），0 表示未开启 */
    val boostUntil: Long = 0L
) {
    val currentVehicle: VehicleInfo?
        get() = if (activeVin == null) vehicles.firstOrNull() else vehicles.find { it.vin == activeVin }

    val capabilities get() = CarModel.capabilities(currentVehicle, state)
    val quickLayout get() = QuickLayout(quick, capabilities)
}
