package cn.imartin.leaplite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 单价输入过滤：只留数字和一个小数点，整数位最多 3 位、小数位最多 2 位。
 * 允许 ".5" 这种中间态，保存时再解析；不按总长度截断，避免输入被吞掉。
 */
internal fun decimalFilter(raw: String): String {
    val clean = raw.filter { it.isDigit() || it == '.' }
    val dot = clean.indexOf('.')
    if (dot < 0) return clean.take(3)
    val intPart = clean.substring(0, dot).take(3)
    val decPart = clean.substring(dot + 1).filter { it.isDigit() }.take(2)
    return "$intPart.$decPart"
}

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
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = T.capM.copy(fontSize = 12.sp), color = D.ink2)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(D.bg)
                .border(1.dp, if (focused) D.accent else D.line, shape)
                .padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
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
