package cn.imartin.leaplite.ui

import cn.imartin.leaplite.data.VehicleInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun n0(d: Double?): String = if (d == null || d.isNaN()) "—" else d.toInt().toString()
fun n1(d: Double?): String = if (d == null || d.isNaN()) "—" else String.format(Locale.CHINA, "%.1f", d)

/** 里程整数加千分位：12345 -> 12,345。 */
fun kmGrouped(d: Double?): String =
    if (d == null || d.isNaN()) "—" else String.format(Locale.CHINA, "%,d", d.toInt())
fun hhmm(ts: Long): String =
    if (ts <= 0) "—" else SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ts))

/**
 * 车牌：账号里的 plateNumber 有时是空的，有时直接塞了 17 位 VIN。
 * 这两种都不显示——首页标题已经写了车型，没必要再顶一串车架号。
 */
internal fun showPlate(v: VehicleInfo?): String? {
    val p = v?.plate?.trim().orEmpty()
    if (p.isEmpty()) return null
    val vinLike = p.length >= 15 && p.none { it == '·' || it == '-' } && p.all { it.isLetterOrDigit() }
    return if (vinLike) null else p
}
