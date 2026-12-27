package cn.imartin.leaplite.ui

import cn.imartin.leaplite.R

import androidx.compose.ui.draw.shadow
import android.content.ClipboardManager
import android.content.ClipData
import android.content.Context
import cn.imartin.leaplite.data.DiagReport

import android.content.Intent
import android.os.Build
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import java.util.Locale

@Composable
fun DiagScreen(s: cn.imartin.leaplite.data.CarState?, repo: Repo) {
    var hidden by remember { mutableStateOf(repo.store.hiddenSignals) }
    val raw = s?.raw ?: emptyMap()
    Screen {

        VCard(pad = 16) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${raw.size}", style = T.numBig.copy(fontSize = 28.sp), color = D.ink)
                Text(
                    " 项数据",
                    style = T.capM.copy(fontSize = 12.5.sp),
                    color = D.ink3,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "车端上报时刻 ${s?.sts?.toLong() ?: 0}",
                style = T.micro.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = D.ink3
            )
        }
        Gap(8)
        VCard(pad = 16) {
            CardHead("全部车况字段", "${raw.size} 项 · 点按标灰/恢复")
            val keys = raw.keys.sortedBy { it.toIntOrNull() ?: 999999 }
            if (keys.isEmpty()) EmptyState(
                text = "还没有读到车况",
                sub = "下拉刷新一次，车端上报的全量字段会列在这里",
                icon = R.drawable.ic_v_gauge,
                compact = true
            )
            keys.forEachIndexed { idx, k ->
                val isHidden = hidden.contains(k)
                if (idx > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(D.line))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = if (isHidden) hidden - k else hidden + k
                            hidden = next
                            repo.store.hiddenSignals = next
                        }
                        .padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        SIG[k] ?: "未命名数据",
                        style = T.capM.copy(fontSize = 12.sp),
                        color = if (isHidden) D.ink3 else D.ink,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "#$k",
                        style = T.micro.copy(fontSize = 9.sp, letterSpacing = 0.sp),
                        color = D.ink3,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Text(
                        String.format(Locale.CHINA, "%.2f", raw[k] ?: 0.0),
                        style = T.capM.copy(fontSize = 12.sp),
                        color = if (isHidden) D.ink3 else D.accent
                    )
                }
            }
        }
        Gap(8)
        EmptyHint("已命名 ${raw.keys.count { SIG.containsKey(it) }}/${raw.size} 项 · 标灰 ${hidden.size} 项")
    }
}

/** 设置行里的小步进键：30dp 圆点，比 Kit 的 44dp StepButton 更适合塞进一行。 */

internal val SIG: Map<String, String> = mapOf(
    "2" to "经度", "3" to "纬度", "1" to "车端时间",
    "100003" to "电量%", "1204" to "电量(整)", "2188" to "续航", "3260" to "续航(高速标准)",
    "1318" to "总里程", "1319" to "车速", "1010" to "档位",
    "1298" to "门锁", "1277" to "主驾门", "1278" to "副驾门", "1279" to "左后门", "1280" to "右后门",
    "1281" to "后备箱", "1693" to "窗1", "1694" to "窗2", "1695" to "窗3", "1696" to "窗4",
    "644" to "窗开度左前", "865" to "窗开度右前", "645" to "窗开度左后", "866" to "窗开度右后",
    "1724" to "遮阳帘", "1718" to "天窗",
    "2646" to "胎压左前", "2653" to "胎压右前", "2660" to "胎压左后", "2667" to "胎压右后",
    "2641" to "胎压报左前", "2648" to "胎压报右前", "2655" to "胎压报左后", "2662" to "胎压报右后",
    "1149" to "充电枪", "1177" to "充电电压", "1178" to "充电电流", "1200" to "剩余充电分钟",
    "1182" to "电池最低温", "1186" to "电池加热", "48" to "健康充电",
    "1938" to "空调开关", "3713" to "空调模式", "2183" to "设定温度左", "2184" to "设定温度右",
    "1349" to "车内温度", "1941" to "风量", "1943" to "内外循环", "1945" to "前挡除霜",
    "2100" to "主驾加热", "2101" to "主驾通风", "2118" to "副驾加热", "2119" to "副驾通风",
    "1816" to "方向盘加热", "1624" to "方向盘余时", "49" to "左镜加热", "50" to "右镜加热",
    "3636" to "停车监控", "3638" to "驻车照片", "1255" to "防盗",
    "1348" to "加热功率", "3736" to "充满截断", "3737" to "预约跳过",
    "1946" to "后风挡加热", "1197" to "直流快充枪", "1480" to "电子手刹",
    "2669" to "极速降温中", "2681" to "极速升温中", "1258" to "整车就绪", "1944" to "车辆状态码",
    "1879" to "二排左加热", "1880" to "二排右加热", "3727" to "二排左通风", "3728" to "二排右通风",
    "12276" to "三排左加热", "12277" to "三排右加热",
    "47" to "充电插枪", "1256" to "远程会话", "1939" to "空调模式(旧)",
    "2189" to "泊车辅助", "2190" to "纬度2", "2191" to "经度2",
    "12054" to "限速开关", "6047" to "限速单位", "6048" to "限速值",
    "2956" to "燃油加热档",
    "3235" to "油量%", "3263" to "油量毫升",
    "3257" to "纯电续航(城市标准)", "3256" to "燃油续航(城市标准)", "3258" to "综合续航(城市标准)",
    "3259" to "燃油续航(高速标准)", "3261" to "综合续航(高速标准)", "3262" to "续航标准编号",
    "sts" to "车端上报时刻"
)

@Composable
fun DiagReportSection(st: Ui, vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<String?>(null) }

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftAction(
            if (busy) "正在生成诊断报告…" else "一键脱敏诊断报告",
            Modifier.fillMaxWidth(),
            primary = true,
            enabled = !busy
        ) {
            busy = true
            scope.launch {
                val text = runCatching { DiagReport.build(ctx, vm.st.value.state, vm.st.value.recentErrors) }
                    .getOrElse { "诊断报告生成失败：${it.message}" }
                busy = false
                report = text
            }
        }
    }

    report?.let { text ->
        Dialog(onDismissRequest = { report = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 650.dp)
                    .shadow(24.dp, RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    .background(D.card)
                    .border(1.dp, D.line, RoundedCornerShape(24.dp))
                    .padding(18.dp)
            ) {
                Text("脱敏诊断报告", style = T.h2, color = D.ink)
                Spacer(Modifier.height(4.dp))
                Text("已脱敏经纬度、VIN、手机号与登录凭证，可直接发送。", style = T.micro.copy(fontSize = 10.5.sp), color = D.ink3)
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(D.bg)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(text, style = T.micro.copy(fontSize = 10.5.sp, lineHeight = 16.sp), color = D.ink2)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftAction("复制报告", Modifier.weight(1f), primary = false) {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("LeapLite诊断报告", text))
                        vm.note("诊断报告已复制，可直接粘贴发送")
                    }
                    SoftAction("分享", Modifier.weight(1f), primary = true) {
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "轻驭 LeapLite 诊断报告")
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        ctx.startActivity(Intent.createChooser(i, "发送诊断报告"))
                    }
                }
            }
        }
    }
}
