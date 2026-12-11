package com.mizuki.aabook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mizuki.aabook.Person
import com.mizuki.aabook.Scene

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SceneEditorScreen(
    existing: Scene?,
    onBack: () -> Unit,
    onSave: (Scene) -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var people by remember { mutableStateOf(existing?.people ?: emptyList()) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingRemove by remember { mutableStateOf<Person?>(null) }

    val lockedIds = remember(existing) {
        existing?.people?.filter { existing.usedBy(it.id) }?.map { it.id }?.toSet() ?: emptySet()
    }

    fun addPerson() {
        val trimmed = input.trim()
        when {
            trimmed.isEmpty() -> error = "先填个名字"
            people.any { it.name.trim() == trimmed } -> error = "已经有「$trimmed」了"
            else -> {
                people = people + Person(name = trimmed)
                input = ""
                error = null
            }
        }
    }

    fun save() {
        val sceneName = name.trim()
        val names = people.map { it.name.trim() }
        when {
            sceneName.isEmpty() -> error = "给这次旅行起个名字"
            names.size < 2 -> error = "至少要有 2 个人才能 AA"
            names.any { it.isEmpty() } -> error = "有一个成员还没填名字"
            names.distinct().size != names.size -> error = "成员名字不能重复"
            else -> {
                val base = existing ?: Scene()
                onSave(
                    base.copy(
                        name = sceneName,
                        people = people.mapIndexed { index, person -> person.copy(name = names[index]) },
                    ),
                )
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "新建场景" else "编辑场景") },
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
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                label = { Text("场景名称") },
                placeholder = { Text("比如：京都五日游") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(24.dp))
            SectionTitle("一起玩的人 · ${people.size}")

            people.forEachIndexed { index, person ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = person.name,
                        onValueChange = { newName ->
                            people = people.map { if (it.id == person.id) it.copy(name = newName) else it }
                            error = null
                        },
                        label = { Text("成员 ${index + 1}") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            if (person.id in lockedIds) {
                                error = "「${person.name}」已经参与记账，不能删除"
                            } else {
                                pendingRemove = person
                            }
                        },
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "移除成员",
                            tint = if (person.id in lockedIds) {
                                MaterialTheme.colorScheme.outline
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    label = { Text("加一个人") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addPerson() }),
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { addPerson() }) {
                    Text("添加")
                }
            }

            Spacer(Modifier.height(16.dp))
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
            }
            Text(
                "至少 2 人；名字不要重复。已经记过账的成员不能删，需要先删掉相关账目。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { save() }, modifier = Modifier.fillMaxWidth()) {
                Text("保存场景")
            }
        }
    }

    pendingRemove?.let { person ->
        ConfirmDialog(
            title = "移除「${person.name}」？",
            message = "移除后这个人在当前场景里就不存在了。",
            confirmText = "移除",
            onConfirm = {
                people = people.filterNot { it.id == person.id }
                error = null
            },
            onDismiss = { pendingRemove = null },
        )
    }
}
