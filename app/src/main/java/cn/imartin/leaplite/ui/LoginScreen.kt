package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.delay

/** 通用输入框：带标题的卡片式输入，自动化页也在用。 */
@Composable
fun InputField(
    label: String,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    placeholder: String = "",
    onValue: (String) -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(D.bg)
                .padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
            var focused by remember { mutableStateOf(false) }
            BasicTextField(
                value = value,
                onValueChange = onValue,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                textStyle = T.bodyM.copy(color = D.ink),
                cursorBrush = SolidColor(D.accent),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty() && !focused && placeholder.isNotEmpty()) {
                            Text(placeholder, style = T.body, color = D.ink3, maxLines = 1)
                        }
                        inner()
                    }
                }
            )
        }
    }
}

/**
 * 登录页的一行输入：左侧图标 + 可选前缀 + 输入区 + 右侧动作（获取验证码 / 倒计时）。
 * 两行共用一张卡片，中间用细线分隔，比两个独立卡片更紧凑也更好看。
 */
@Composable
private fun AuthRow(
    icon: Int,
    value: String,
    placeholder: String,
    keyboard: KeyboardType,
    prefix: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onValue: (String) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VIcon(icon, 18, D.ink3)
        Spacer(Modifier.width(12.dp))
        if (prefix != null) {
            Text(prefix, style = T.bodyM, color = D.ink)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(1.dp).height(16.dp).background(D.line))
            Spacer(Modifier.width(10.dp))
        }
        var focused by remember { mutableStateOf(false) }
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
            textStyle = T.bodyM.copy(color = D.ink),
            cursorBrush = SolidColor(D.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty() && !focused && placeholder.isNotEmpty()) {
                        Text(placeholder, style = T.body, color = D.ink3, maxLines = 1)
                    }
                    inner()
                }
            }
        )
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(1.dp).height(16.dp).background(D.line))
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
fun LoginScreen(st: Ui, vm: MainViewModel) {
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var left by remember { mutableStateOf(0) }

    LaunchedEffect(left) {
        if (left > 0) {
            delay(1000)
            left -= 1
        }
    }

    val canSend = phone.length == 11 && left == 0 && !st.loading
    val canLogin = phone.length == 11 && code.length >= 4 && !st.loading

    Screen {
        Spacer(Modifier.height(36.dp))

        // 品牌区：绿色方章 + 名称，比纯文字更有记忆点
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(58.dp)
                    .height(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(D.accent),
                contentAlignment = Alignment.Center
            ) {
                VIcon(R.drawable.ic_v_lock, 28, D.onAccent)
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    "轻驭",
                    style = T.h1.copy(fontSize = 26.sp, fontWeight = FontWeight.SemiBold),
                    color = D.ink
                )
                Spacer(Modifier.height(4.dp))
                Text("直连零跑官方云 · 单机版", style = T.cap, color = D.ink3)
            }
        }

        Spacer(Modifier.height(34.dp))

        // 输入卡：两行共用一张，中间细分隔线
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(
                    12.dp,
                    RoundedCornerShape(D.r),
                    clip = false,
                    ambientColor = D.shadowSoft,
                    spotColor = D.shadowSpot
                )
                .clip(RoundedCornerShape(D.r))
                .background(D.card)
        ) {
            AuthRow(
                icon = R.drawable.ic_v_phone,
                value = phone,
                placeholder = "请输入手机号",
                keyboard = KeyboardType.Phone,
                prefix = "+86"
            ) { phone = it.filter { c -> c.isDigit() }.take(11) }

            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 46.dp)
                    .height(1.dp)
                    .background(D.line.copy(alpha = 0.75f))
            )

            AuthRow(
                icon = R.drawable.ic_v_msg,
                value = code,
                placeholder = "短信验证码",
                keyboard = KeyboardType.Number,
                trailing = {
                    Text(
                        text = if (left > 0) "${left}s" else "获取验证码",
                        style = T.capM,
                        color = if (canSend || left > 0) D.accent else D.ink3,
                        // 点了就要有回应：正在倒计时、号码没填够，都说一句
                        modifier = Modifier.pressable {
                            when {
                                left > 0 -> vm.note("$left 秒后可以重发")
                                st.loading -> vm.note("正在连云端，稍等一下")
                                phone.length != 11 -> vm.note("手机号还没填够 11 位")
                                else -> {
                                    left = 60
                                    vm.sendSms(phone)
                                }
                            }
                        }
                    )
                }
            ) { code = it.filter { c -> c.isDigit() }.take(6) }
        }

        Spacer(Modifier.height(20.dp))

        Btn(
            text = if (st.loading) "正在连接零跑云端…" else "登录并同步车辆",
            enabled = canLogin
        ) { vm.login(phone, code) }
        // 按钮灰着也能点：点下去说清差什么，不留「点了没反应」
        if (!canLogin) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(D.r))
                    .pressable {
                        when {
                            st.loading -> vm.note("正在连云端，稍等一下")
                            phone.length != 11 -> vm.note("先把手机号填成 11 位")
                            code.length < 4 -> vm.note("验证码还没填")
                            else -> vm.note("还不能登录，检查一下手机号和验证码")
                        }
                    }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Text("点这里看还差什么", style = T.cap, color = D.ink3)
            }
        }

        Spacer(Modifier.height(22.dp))

        // 提示改成浅绿底，弱化但不打扰
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(D.r))
                .background(D.accentSoft)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VIcon(R.drawable.ic_v_shield, 16, D.accent)
                Spacer(Modifier.width(8.dp))
                Text("登录前先看两条", style = T.capM, color = D.accent)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "1. 国内云为单会话：在此登录会顶掉官方 App 并使蓝牙钥匙失效，建议在官方 App 共享副账号给轻驭登录。",
                style = T.cap,
                color = D.ink2
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "2. 验证码发一次就等，连续点会触发冷却，大概 15 分钟。",
                style = T.cap,
                color = D.ink2
            )
        }

        Spacer(Modifier.height(28.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                "不采集任何数据 · 账号与密钥只存本机",
                style = T.micro,
                color = D.ink3,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}
