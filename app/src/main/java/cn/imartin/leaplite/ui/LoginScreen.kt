package cn.imartin.leaplite.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.imartin.leaplite.R
import cn.imartin.leaplite.vm.MainViewModel
import cn.imartin.leaplite.vm.Ui
import kotlinx.coroutines.delay

@Composable
fun LoginScreen(st: Ui, vm: MainViewModel) {
    val phone = rememberTextFieldState()
    val code = remember { TextFieldState() }
    val codeFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    var retryAt by rememberSaveable { mutableLongStateOf(0L) }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(retryAt) {
        while (true) {
            val remaining = retryAt - SystemClock.elapsedRealtime()
            seconds = ((remaining.coerceAtLeast(0L) + 999) / 1000).toInt()
            if (seconds == 0) break
            delay(remaining.coerceAtMost(1000L))
        }
    }
    val phoneReady = phone.text.length == 11
    val canSend = phoneReady && seconds == 0 && !st.loading
    val canLogin = phoneReady && code.text.length >= 4 && !st.loading
    fun login() {
        if (!canLogin) return
        focus.clearFocus()
        vm.login(phone.text.toString(), code.text.toString())
    }

    Box(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth()) {
            VehiclePanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("轻驭", style = T.h1.copy(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold), color = D.onStage)
                        Spacer(Modifier.height(4.dp))
                        Text("LEAPLITE", style = T.capM.copy(letterSpacing = 2.sp), color = D.onStage2)
                    }
                    CarIllustration(Modifier.fillMaxWidth(0.58f))
                }
            }
            Gap(28)
            Text("手机号登录", style = T.pageTitle, color = D.ink)
            Gap(8)
            Text("使用零跑中国区账号同步车辆", style = T.body, color = D.ink2)
            Gap(20)
            AuthField(
                phone, "手机号", "11 位手机号", R.drawable.ic_v_phone, length = 11,
                keyboard = KeyboardType.Phone, ime = ImeAction.Next,
                onIme = { codeFocus.requestFocus() }
            )
            Gap(12)
            AuthField(
                code, "验证码", "短信验证码", R.drawable.ic_v_msg, length = 6,
                keyboard = KeyboardType.Number, ime = ImeAction.Done,
                modifier = Modifier.focusRequester(codeFocus), onIme = ::login
            ) {
                Text(
                    if (seconds > 0) "${seconds} 秒后重发" else "获取验证码",
                    style = T.btn, color = if (canSend) D.accent else D.ink3,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .background(if (canSend) D.accentSoft else D.trackBg)
                        .pressable(enabled = canSend) {
                            if (SystemClock.elapsedRealtime() >= retryAt) {
                                retryAt = SystemClock.elapsedRealtime() + 60_000L
                                vm.sendSms(phone.text.toString())
                                codeFocus.requestFocus()
                            }
                        }.padding(horizontal = 10.dp, vertical = 12.dp)
                )
            }
            Gap(8)
            Text(
                when {
                    phone.text.isNotEmpty() && !phoneReady -> "请填写完整的 11 位手机号"
                    code.text.isNotEmpty() && code.text.length < 4 -> "请输入 4 至 6 位验证码"
                    else -> "请等待短信送达，频繁获取可能需要等 15 分钟。"
                },
                style = T.cap, color = D.ink3
            )
            Gap(20)
            Btn(
                if (st.loading) "正在连接…" else "登录并同步车辆",
                modifier = Modifier.heightIn(min = 52.dp), enabled = canLogin, primary = true, onClick = ::login
            )
            Gap(24)
            Row(verticalAlignment = Alignment.CenterVertically) {
                VIcon(R.drawable.ic_v_shield, 18, D.warn)
                Spacer(Modifier.width(7.dp))
                Text("建议使用共享账号", style = T.bodyM, color = D.ink)
            }
            Gap(8)
            Text(
                "同一账号只能在一处登录。在轻驭登录会让官方 App 退出，蓝牙钥匙也会失效。请先在官方 App 将车辆共享给另一个账号，再用该账号登录轻驭。",
                style = T.cap.copy(lineHeight = 20.sp), color = D.ink2
            )
            Gap(28)
            Text("非官方应用 · 账号与密钥仅存本机", style = T.cap, color = D.ink3,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AuthField(
    state: TextFieldState,
    label: String,
    placeholder: String,
    icon: Int,
    length: Int,
    keyboard: KeyboardType,
    ime: ImeAction,
    onIme: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val digits = remember(length) {
        InputTransformation {
            val raw = asCharSequence().toString()
            val filtered = raw.filter { it in '0'..'9' }.take(length)
            if (filtered != raw) replace(0, this.length, filtered)
        }
    }
    BasicTextField(
        state = state,
        inputTransformation = digits,
        lineLimits = TextFieldLineLimits.SingleLine,
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label },
        textStyle = T.bodyM.copy(color = D.ink, fontSize = 16.sp, letterSpacing = 0.5.sp),
        cursorBrush = SolidColor(D.accent),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime),
        onKeyboardAction = { onIme() },
        decorator = { inner ->
            Row(
                Modifier.clip(shape).background(D.card).border(1.dp, if (focused) D.accent else D.line, shape)
                    .heightIn(min = 60.dp).padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VIcon(icon, 19, if (focused) D.accent else D.ink3)
                Spacer(Modifier.width(10.dp))
                if (keyboard == KeyboardType.Phone) {
                    Text("+86", style = T.bodyM, color = D.ink)
                    Spacer(Modifier.padding(horizontal = 10.dp).width(1.dp).height(16.dp).background(D.line))
                }
                Box(Modifier.weight(1f)) {
                    if (state.text.isEmpty()) Text(placeholder, style = T.body, color = D.ink3)
                    inner()
                }
                if (trailing != null) {
                    Spacer(Modifier.width(4.dp))
                    trailing()
                }
            }
        }
    )
}
