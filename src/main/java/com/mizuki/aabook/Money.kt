package com.mizuki.aabook

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import kotlin.math.abs

private val AMOUNT_PATTERN = Regex("^\\d*(\\.\\d{0,2})?$")
private val THOUSANDS = DecimalFormat("#,###")

/** "12.30" -> 1230；无法解析返回 null。 */
fun parseCents(input: String): Long? {
    val cleaned = input.trim()
        .replace(",", "")
        .replace("，", "")
        .removePrefix("¥")
        .removePrefix("￥")
        .trim()
    if (cleaned.isEmpty() || !AMOUNT_PATTERN.matches(cleaned)) return null
    return try {
        BigDecimal(cleaned).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
    } catch (_: NumberFormatException) {
        null
    }
}

/** 1230 -> "12.30"（不带千分位，用于回填输入框）。 */
fun plainAmount(cents: Long): String {
    val sign = if (cents < 0) "-" else ""
    val absCents = abs(cents)
    return "$sign${absCents / 100}.${(absCents % 100).toString().padStart(2, '0')}"
}

/** 1230 -> "12.30"；123456 -> "1,234.56"。 */
fun formatCents(cents: Long): String {
    val sign = if (cents < 0) "-" else ""
    val absCents = abs(cents)
    return "$sign${THOUSANDS.format(absCents / 100)}.${(absCents % 100).toString().padStart(2, '0')}"
}

fun formatYuan(cents: Long): String = "¥" + formatCents(cents)

/** 输入框里只保留数字和一个小数点，最多两位小数。 */
fun sanitizeAmount(raw: String): String {
    var s = raw.filter { it.isDigit() || it == '.' }
    val dot = s.indexOf('.')
    if (dot >= 0) {
        s = s.substring(0, dot + 1) + s.substring(dot + 1).replace(".", "")
        if (s.length - dot - 1 > 2) s = s.substring(0, dot + 3)
    }
    if (s.startsWith("0") && !s.startsWith("0.") && s.length > 1) s = s.trimStart('0')
    return s.take(12)
}
