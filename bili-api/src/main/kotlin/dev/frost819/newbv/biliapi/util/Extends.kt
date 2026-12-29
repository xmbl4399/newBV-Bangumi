package dev.frost819.newbv.biliapi.util

/**
 * 把 `HH:MM:SS` / `MM:SS` 形式的时长字符串转换为秒数。
 *
 * 部分稿件没有时长：Web 接口返回 `"NaN:NaN:NaN"`，App 接口返回空字符串；
 * 个别异常数据还会缺冒号或分段不是数字。这些情况统一返回 0，
 * 避免调用方（首页推荐、热门、搜索结果、动态等解析路径）因单个坏值整页失败。
 */
fun String.convertStringTimeToSeconds(): Int {
    val text = trim()
    if (text.isEmpty() || text.startsWith("NaN", ignoreCase = true)) return 0
    val parts = text.split(":")
    if (parts.size < 2) return 0
    val hours = if (parts.size == 3) parts[0].toIntOrNull() ?: 0 else 0
    val minutes = parts[parts.size - 2].toIntOrNull() ?: 0
    val seconds = parts[parts.size - 1].toIntOrNull() ?: 0
    return ((hours * 3600) + (minutes * 60) + seconds).coerceAtLeast(0)
}

fun Long.toBv(): String = AvBvConverter.av2bv(this)

fun String.toAv(): Long = AvBvConverter.bv2av(this)
