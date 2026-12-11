package com.mizuki.aabook

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private fun attachments(context: Context): File =
    File(context.filesDir, "attachments").apply { mkdirs() }

fun attachmentFile(context: Context, name: String): File = File(attachments(context), name)

/** 把相册里选的图片复制进应用私有目录，返回存下来的文件名。 */
fun importAttachment(context: Context, uri: Uri): String? = runCatching {
    val name = UUID.randomUUID().toString().replace("-", "").take(12) + ".img"
    val target = File(attachments(context), name)
    context.contentResolver.openInputStream(uri)?.use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
    } ?: return null
    name
}.getOrNull()

fun copyText(context: Context, text: String) {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return
    manager.setPrimaryClip(ClipData.newPlainText("结算单", text))
}

fun shareText(context: Context, text: String, subject: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "分享结算单"))
}

fun shareBitmap(context: Context, bitmap: Bitmap, fileName: String) {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, fileName)
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享长图"))
}

fun settlementText(scene: Scene, result: SettlementResult): String {
    val text = StringBuilder()
    text.appendLine("【${scene.name}】结算单")
    text.appendLine("总支出：${formatYuan(result.totalCents)}")
    text.appendLine("成员：${scene.people.joinToString("、") { it.name }}")
    text.appendLine()
    if (result.transfers.isEmpty()) {
        text.appendLine("账已平，不需要转账。")
    } else {
        text.appendLine("转账清单")
        result.transfers.forEachIndexed { index, transfer ->
            text.appendLine(
                "${index + 1}. ${scene.nameOf(transfer.fromId)} 需要给 ${scene.nameOf(transfer.toId)} 转账 " +
                    "${formatCents(transfer.cents)} 元",
            )
        }
    }
    text.appendLine()
    text.appendLine("明细")
    result.balances.forEach { balance ->
        val net = balance.netCents
        val tail = when {
            net > 0 -> "应收 ${formatCents(net)} 元"
            net < 0 -> "应付 ${formatCents(-net)} 元"
            else -> "已结清"
        }
        text.appendLine("${scene.nameOf(balance.personId)}：已付 ${formatCents(balance.paidCents)} 元，$tail")
    }
    if (result.unallocatedCents != 0L) {
        text.appendLine()
        text.appendLine("未分摊金额：${formatYuan(result.unallocatedCents)}")
    }
    return text.toString().trimEnd()
}

private const val CANVAS_WIDTH = 1080
private const val PAD = 56f
private const val TOP = 80f

/** 预先按绘制顺序累加，算出长图高度，保证画布和内容严丝合缝。 */
private fun layoutHeight(transferCount: Int, peopleCount: Int, hasUnallocated: Boolean): Int {
    var y = TOP + 40f + 52f + 44f + 34f
    y += 62f + 54f
    y += if (transferCount == 0) 74f else transferCount * 74f
    y += 24f + 62f + 54f + peopleCount * 90f
    if (hasUnallocated) y += 30f + 40f
    return (y + 110f).toInt()
}

/** 画一张适合发群里的结算长图。 */
fun renderSettlementBitmap(scene: Scene, result: SettlementResult): Bitmap {
    val transferCount = if (result.transfers.isEmpty()) 0 else result.transfers.size
    val peopleCount = result.balances.size
    val height = layoutHeight(transferCount, peopleCount, result.unallocatedCents != 0L)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF111827.toInt()
        textSize = 60f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF6B7280.toInt()
        textSize = 34f
    }
    val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0F766E.toInt()
        textSize = 32f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1F2937.toInt()
        textSize = 36f
    }
    val rowSmallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF6B7280.toInt()
        textSize = 28f
    }
    val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF111827.toInt()
        textSize = 36f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }
    val positivePaint = Paint(amountPaint).apply { color = 0xFF047857.toInt(); textSize = 34f }
    val negativePaint = Paint(amountPaint).apply { color = 0xFFB91C1C.toInt(); textSize = 34f }
    val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE5E7EB.toInt()
        strokeWidth = 2f
    }
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    val warningPaint = Paint(rowPaint).apply { color = 0xFFB91C1C.toInt(); textSize = 30f }

    val bitmap = Bitmap.createBitmap(CANVAS_WIDTH, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(0xFFF1F5F4.toInt())
    val card = RectF(PAD - 24f, TOP - 40f, CANVAS_WIDTH - PAD + 24f, height - 32f)
    canvas.drawRoundRect(card, 36f, 36f, cardPaint)

    var y = TOP + 40f
    canvas.drawText("结算单", PAD, y, titlePaint)

    y += 52f
    canvas.drawText(scene.name.ifBlank { "未命名场景" }, PAD, y, subPaint)

    y += 44f
    canvas.drawText(
        "总支出 ${formatYuan(result.totalCents)} · ${scene.people.size} 人 · ${scene.expenses.size} 笔",
        PAD,
        y,
        subPaint,
    )

    y += 34f
    canvas.drawLine(PAD, y, CANVAS_WIDTH - PAD, y, dividerPaint)

    y += 62f
    canvas.drawText("转账清单", PAD, y, sectionPaint)

    y += 54f
    if (result.transfers.isEmpty()) {
        canvas.drawText("账已平，不需要转账。", PAD, y, rowPaint)
        y += 74f
    } else {
        for (transfer in result.transfers) {
            canvas.drawText(
                "${scene.nameOf(transfer.fromId)} → ${scene.nameOf(transfer.toId)}",
                PAD,
                y,
                rowPaint,
            )
            canvas.drawText(formatYuan(transfer.cents), CANVAS_WIDTH - PAD, y, amountPaint)
            y += 74f
        }
    }

    y += 24f
    canvas.drawLine(PAD, y, CANVAS_WIDTH - PAD, y, dividerPaint)

    y += 62f
    canvas.drawText("每人明细", PAD, y, sectionPaint)

    y += 54f
    for (balance in result.balances) {
        canvas.drawText(scene.nameOf(balance.personId), PAD, y, rowPaint)
        val net = balance.netCents
        when {
            net > 0 -> canvas.drawText("应收 ${formatCents(net)}", CANVAS_WIDTH - PAD, y, positivePaint)
            net < 0 -> canvas.drawText("应付 ${formatCents(-net)}", CANVAS_WIDTH - PAD, y, negativePaint)
            else -> canvas.drawText("已结清", CANVAS_WIDTH - PAD, y, rowSmallPaint)
        }
        y += 44f
        canvas.drawText("已付 ${formatCents(balance.paidCents)}", PAD + 8f, y, rowSmallPaint)
        y += 46f
    }

    if (result.unallocatedCents != 0L) {
        y += 30f
        canvas.drawText("未分摊金额 ${formatYuan(result.unallocatedCents)}", PAD, y, warningPaint)
        y += 40f
    }

    val stamp = SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA).format(Date())
    canvas.drawText("AA记账 · $stamp", PAD, height - 66f, rowSmallPaint)

    return bitmap
}
