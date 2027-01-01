package cn.imartin.leaplite.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui

@Composable
fun SafetyScreen(st: Ui, vm: MainViewModel) {
    val s = st.state
    Screen {
        VCard(pad = 12) {
            CardHead(
                "停车监控",
                if (s?.sentry == true) "已布防" else "未开启",
                accent = s?.sentry == true,
                icon = R.drawable.ic_v_shield,
                note = "锁车后原地录像，耗电略增；子账号常无权限")
            VRow("监控开关", first = true) {
                CarToggle("sentry", s?.sentry == true) { vm.sentry(it) }
            }
        }

        Gap(8)
        VCard(pad = 12) {
            CardHead("车身状态")
            VRow("车门", R.drawable.ic_v_unlock, first = true) {
                Text(
                    when (s?.doorsClosed) {
                        true -> "全部关闭"
                        false -> "有门未关"
                        null -> "未完整上报"
                    },
                    style = T.cap,
                    color = if (s?.doorsOpen == true) D.warn else D.ink2
                )
            }
            VRow("门锁", R.drawable.ic_v_lock) {
                Text(
                    s.lockText,
                    style = T.cap,
                    color = if (s?.locked == false) D.warn else D.ink2
                )
            }
            VRow("车窗", R.drawable.ic_v_window) {
                Text(
                    s.windowText,
                    style = T.cap,
                    color = if ((s?.windowsOpen ?: 0) > 0) D.warn else D.ink2
                )
            }
            VRow("后备箱", R.drawable.ic_v_trunk) {
                Text(
                    when (s?.trunkClosed) {
                        true -> "关闭"
                        false -> "开启"
                        null -> "未上报"
                    },
                    style = T.cap,
                    color = if (s?.trunkOpen == true) D.warn else D.ink2
                )
            }
            VRow("遮阳帘", R.drawable.ic_v_sun) {
                Text(s?.sunshade?.let { if (it > 50) "已打开" else "已收起" } ?: "未上报", style = T.cap, color = D.ink2)
            }
            VRow("胎压报警", R.drawable.ic_v_tire) {
                Text(
                    when {
                        s?.tireAlarm == true -> "有报警"
                        s == null || s.tires.all { it == null } -> "未上报"
                        else -> "暂无报警"
                    },
                    style = T.cap,
                    color = if (s?.tireAlarm == true) D.warn else D.ink2
                )
            }
            VRow("防盗报警", R.drawable.ic_v_lock) {
                Text(
                    if ((s?.raw?.get("1255") ?: 0.0) != 0.0) "已开启" else "未开启",
                    style = T.cap,
                    color = D.ink2
                )
            }
            VRow("电子手刹", R.drawable.ic_v_park) {
                Text(
                    when (s?.epb) {
                        true -> "已拉起"
                        false -> "已释放"
                        else -> "未回报"
                    },
                    style = T.cap,
                    color = if (s?.epb == false) D.warn else D.ink2
                )
            }
        }

        Gap(8)
        val photoBmp = remember(st.photo) {
            st.photo?.let { bytes -> runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() }
        }
        VCard(pad = 12) {
            CardHead("驻车照片", if (photoBmp != null) "重新获取" else null, accent = true, onClick = if (photoBmp != null) ({ vm.loadPhoto() }) else null, icon = R.drawable.ic_v_chart)
            val showBmp = photoBmp
            if (showBmp != null) {
                Image(
                    bitmap = showBmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(D.rIn))
                )
            } else {
                Text(
                    if ((s?.raw?.get("3638") ?: 0.0) != 0.0) "车端已有照片，停稳后需等约半分钟上传完成。"
                    else "锁车停稳后，点下方从云端获取照片。",
                    style = T.cap,
                    color = D.ink2
                )
                Spacer(Modifier.height(11.dp))
                Btn("从云端获取照片") { vm.loadPhoto() }
            }
        }
    }
}
