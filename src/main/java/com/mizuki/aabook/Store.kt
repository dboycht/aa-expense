package com.mizuki.aabook

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 全部数据存在应用私有目录的一个 JSON 文件里：不需要联网、不需要登录、卸载即清空。
 */
class AppStore(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val file = File(context.filesDir, "aabook.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()

    private val _data = MutableStateFlow(load())
    val data: StateFlow<AppData> = _data.asStateFlow()

    private fun load(): AppData = runCatching {
        if (file.exists()) json.decodeFromString<AppData>(file.readText()) else AppData()
    }.getOrElse { AppData() }

    fun scene(id: String): Scene? = _data.value.scenes.firstOrNull { it.id == id }

    private fun mutate(transform: (AppData) -> AppData) {
        _data.update(transform)
        val snapshot = _data.value
        scope.launch {
            writeLock.withLock {
                runCatching { write(snapshot) }
            }
        }
    }

    private fun write(snapshot: AppData) {
        val text = json.encodeToString(snapshot)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    fun addScene(scene: Scene) {
        mutate { it.copy(scenes = it.scenes + scene) }
    }

    fun updateScene(scene: Scene) {
        mutate { data -> data.copy(scenes = data.scenes.map { if (it.id == scene.id) scene else it }) }
    }

    fun deleteScene(sceneId: String) {
        mutate { data -> data.copy(scenes = data.scenes.filterNot { it.id == sceneId }) }
    }

    fun upsertExpense(sceneId: String, expense: Expense) {
        mutate { data ->
            data.copy(
                scenes = data.scenes.map { scene ->
                    if (scene.id != sceneId) {
                        scene
                    } else {
                        val exists = scene.expenses.any { it.id == expense.id }
                        scene.copy(
                            expenses = if (exists) {
                                scene.expenses.map { if (it.id == expense.id) expense else it }
                            } else {
                                scene.expenses + expense
                            },
                        )
                    }
                },
            )
        }
    }

    fun deleteExpense(sceneId: String, expenseId: String) {
        mutate { data ->
            data.copy(
                scenes = data.scenes.map { scene ->
                    if (scene.id == sceneId) {
                        scene.copy(expenses = scene.expenses.filterNot { it.id == expenseId })
                    } else {
                        scene
                    }
                },
            )
        }
    }
}
