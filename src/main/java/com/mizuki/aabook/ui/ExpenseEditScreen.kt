package com.mizuki.aabook.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mizuki.aabook.Expense
import com.mizuki.aabook.Scene
import com.mizuki.aabook.SplitMode
import com.mizuki.aabook.attachmentFile
import com.mizuki.aabook.formatYuan
import com.mizuki.aabook.importAttachment
import com.mizuki.aabook.parseCents
import com.mizuki.aabook.plainAmount
import com.mizuki.aabook.sanitizeAmount
import com.mizuki.aabook.splitEqual
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PRESETS = listOf(
    "餐饮" to "🍜",
    "交通" to "🚕",
    "住宿" to "🏨",
    "门票" to "🎫",
    "购物" to "🛍",
    "其他" to "📦",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseEditScreen(
    scene: Scene,
    existing: Expense?,
    onBack: () -> Unit,
    onSave: (Expense) -> Unit,
    onDelete: (() -> Unit)?,
    snackbar: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var icon by remember { mutableStateOf(existing?.icon ?: "📦") }
    var amountText by remember { mutableStateOf(existing?.let { plainAmount(it.amountCents) } ?: "") }
    var payerId by remember {
        mutableStateOf(existing?.payerId ?: (scene.people.firstOrNull()?.id ?: ""))
    }
    var participants by remember {
        mutableStateOf((existing?.participantIds ?: scene.people.map { it.id }).toSet())
    }
    var mode by remember { mutableStateOf(existing?.splitMode ?: SplitMode.EQUAL) }
    var shareTexts by remember {
        mutableStateOf(existing?.shares?.mapValues { it.value.toString() } ?: emptyMap())
    }
    var amountTexts by remember {
        mutableStateOf(existing?.amounts?.mapValues { plainAmount(it.value) } ?: emptyMap())
    }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var attachments by remember { mutableStateOf(existing?.attachments ?: emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val pickImages = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(12),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val names = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri -> importAttachment(context, uri) }
                }
                attachments = attachments + names
                if (names.isEmpty()) snackbar.showSnackbar("图片没能导入，换一张试试")
            }
        }
    }

    val chosen = scene.people.filter { it.id in participants }
    val amount = parseCents(amountText)

    fun save() {
        fun fail(message: String) {
            error = message
            scope.launch { snackbar.showSnackbar(message) }
        }

        when {
            title.isBlank() -> fail("给这笔支出起个名字")
            amount == null || amount <= 0 -> fail("金额要大于 0")
            payerId.isBlank() -> fail("选一下是谁先付的钱")
            chosen.isEmpty() -> fail("选一下这笔钱花在谁身上")
            mode == SplitMode.SHARES && chosen.any { (shareTexts[it.id]?.toDoubleOrNull() ?: 1.0) <= 0.0 } ->
                fail("每个人的份额都要大于 0")
            mode == SplitMode.AMOUNTS && chosen.any { (parseCents(amountTexts[it.id] ?: "") ?: 0L) <= 0L } ->
                fail("每个人的金额都要大于 0")
            mode == SplitMode.AMOUNTS && chosen.sumOf { parseCents(amountTexts[it.id] ?: "") ?: 0L } != amount ->
                fail(
                    "分摊合计 ${formatYuan(chosen.sumOf { parseCents(amountTexts[it.id] ?: "") ?: 0L })}，" +
                        "和总额 ${formatYuan(amount)} 对不上",
                )
            else -> {
                val sharesMap = if (mode == SplitMode.SHARES) {
                    chosen.associate { it.id to (shareTexts[it.id]?.toDoubleOrNull() ?: 1.0) }
                } else {
                    emptyMap()
                }
                val amountsMap = if (mode == SplitMode.AMOUNTS) {
                    chosen.associate { it.id to (parseCents(amountTexts[it.id] ?: "") ?: 0L) }
                } else {
                    emptyMap()
                }
                val expense = (existing ?: Expense()).copy(
                    title = title.trim(),
                    icon = icon,
                    amountCents = amount ?: 0L,
                    payerId = payerId,
                    participantIds = chosen.map { it.id },
                    splitMode = mode,
                    shares = sharesMap,
                    amounts = amountsMap,
                    note = note.trim(),
                    attachments = attachments,
                )
                onSave(expense)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "记一笔" else "改一笔") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { save() }) {
                        Text("保存", fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    error = null
                },
                label = { Text("这笔钱花在哪") },
                placeholder = { Text("比如：机场打车") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PRESETS.forEach { (presetName, presetIcon) ->
                    FilterChip(
                        selected = title == presetName && icon == presetIcon,
                        onClick = {
                            title = presetName
                            icon = presetIcon
                            error = null
                        },
                        label = { Text("$presetIcon $presetName") },
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = sanitizeAmount(it)
                    error = null
                },
                label = { Text("金额") },
                prefix = { Text("¥") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(22.dp))
            HorizontalDivider()
            Spacer(Modifier.height(18.dp))

            SectionTitle("谁先付的钱")
            if (scene.people.isEmpty()) {
                Text("场景里还没有成员", color = MaterialTheme.colorScheme.error)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    scene.people.forEach { person ->
                        FilterChip(
                            selected = payerId == person.id,
                            onClick = {
                                payerId = person.id
                                error = null
                            },
                            label = { Text(person.name) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle("这笔钱花在谁身上", modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        participants = if (participants.size == scene.people.size) {
                            emptySet()
                        } else {
                            scene.people.map { it.id }.toSet()
                        }
                        error = null
                    },
                ) {
                    Text(if (participants.size == scene.people.size) "全不选" else "全选")
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                scene.people.forEach { person ->
                    FilterChip(
                        selected = person.id in participants,
                        onClick = {
                            participants = if (person.id in participants) {
                                participants - person.id
                            } else {
                                participants + person.id
                            }
                            error = null
                        },
                        label = { Text(person.name) },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("怎么分")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = mode == SplitMode.EQUAL,
                    onClick = { mode = SplitMode.EQUAL },
                    label = { Text("均分") },
                )
                FilterChip(
                    selected = mode == SplitMode.SHARES,
                    onClick = { mode = SplitMode.SHARES },
                    label = { Text("按份额") },
                )
                FilterChip(
                    selected = mode == SplitMode.AMOUNTS,
                    onClick = { mode = SplitMode.AMOUNTS },
                    label = { Text("按金额") },
                )
            }
            Spacer(Modifier.height(10.dp))

            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(durationMillis = 220)) +
                        slideInVertically(animationSpec = tween(durationMillis = 260)) { height -> height / 6 }) togetherWith
                        fadeOut(animationSpec = tween(durationMillis = 140))
                },
                label = "splitMode",
            ) { currentMode ->
                // AnimatedContent 的内容容器是层叠式的，分支里必须自己包一层 Column，
                // 否则份额 / 金额的多行会画在同一位置。
                Column {
                    when (currentMode) {
                        SplitMode.EQUAL -> {
                    if (chosen.isNotEmpty() && amount != null && amount > 0) {
                        val perHead = splitEqual(amount, chosen.map { it.id }).values
                        val low = perHead.minOrNull() ?: 0L
                        val high = perHead.maxOrNull() ?: 0L
                        val each = if (low == high) formatYuan(low) else "${formatYuan(low)}～${formatYuan(high)}"
                        Text(
                            "${chosen.size} 人均分，每人 $each",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            "选好人、填好金额，自动平摊。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                SplitMode.SHARES -> {
                    if (chosen.isEmpty()) {
                        Text("先选参与的人", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        chosen.forEach { person ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(person.name, modifier = Modifier.weight(1f))
                                OutlinedTextField(
                                    value = shareTexts[person.id] ?: "1",
                                    onValueChange = { raw ->
                                        shareTexts = shareTexts + (person.id to sanitizeShare(raw))
                                        error = null
                                    },
                                    singleLine = true,
                                    suffix = { Text("份") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.width(140.dp),
                                )
                            }
                        }
                        Text(
                            "份额不要求是整数，比如有人只算 0.5 份。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                SplitMode.AMOUNTS -> {
                    if (chosen.isEmpty()) {
                        Text("先选参与的人", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val assigned = chosen.sumOf { parseCents(amountTexts[it.id] ?: "") ?: 0L }
                        chosen.forEach { person ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(person.name, modifier = Modifier.weight(1f))
                                OutlinedTextField(
                                    value = amountTexts[person.id] ?: "",
                                    onValueChange = { raw ->
                                        amountTexts = amountTexts + (person.id to sanitizeAmount(raw))
                                        error = null
                                    },
                                    singleLine = true,
                                    prefix = { Text("¥") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.width(150.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    if (amount != null && amount > 0) {
                                        val split = splitEqual(amount, chosen.map { it.id })
                                        amountTexts = split.mapValues { plainAmount(it.value) }
                                        error = null
                                    }
                                },
                            ) {
                                Text("平均分配")
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "已分 ${formatYuan(assigned)}" +
                                    if (amount != null && amount > 0) " / ${formatYuan(amount)}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (amount != null && assigned == amount) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
            }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("备注")
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = { Text("谁点了什么、为什么多摊一点，写在这里") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(20.dp))
            SectionTitle("小票 / 照片")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(attachments, key = { it }) { name ->
                    Box(modifier = Modifier.size(96.dp)) {
                        AsyncImage(
                            model = attachmentFile(context, name),
                            contentDescription = "附件图片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp)),
                        )
                        IconButton(
                            onClick = { attachments = attachments - name },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(28.dp)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(14.dp)),
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "删除图片",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                item {
                    OutlinedCard(
                        onClick = {
                            pickImages.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier.size(96.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("加图片", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = error != null,
                enter = fadeIn(animationSpec = tween(durationMillis = 200)) +
                    slideInVertically(animationSpec = tween(durationMillis = 240)) { height -> height / 3 },
                exit = fadeOut(animationSpec = tween(durationMillis = 150)),
            ) {
                Column {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        error ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            if (onDelete != null) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("删除这笔支出", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这笔账？") },
            text = { Text("删掉之后结算结果会跟着变。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}

private fun sanitizeShare(raw: String): String {
    val digits = raw.filter { it.isDigit() || it == '.' }
    val first = digits.indexOf('.')
    if (first < 0) return digits.take(6)
    val whole = digits.substring(0, first).take(4)
    val decimals = digits.substring(first + 1).replace(".", "").take(2)
    return "$whole.$decimals"
}
