package com.mizuki.aabook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mizuki.aabook.ui.AABookTheme
import com.mizuki.aabook.ui.ExpenseEditScreen
import com.mizuki.aabook.ui.SceneDetailScreen
import com.mizuki.aabook.ui.SceneEditorScreen
import com.mizuki.aabook.ui.SceneListScreen
import com.mizuki.aabook.ui.SettlementScreen

class MainActivity : ComponentActivity() {
    private lateinit var store: AppStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = AppStore(applicationContext)
        setContent {
            AABookTheme {
                AppRoot(store)
            }
        }
    }
}

private sealed interface Screen {
    data object SceneList : Screen
    data class SceneDetail(val sceneId: String) : Screen
    data class SceneEditor(val sceneId: String?) : Screen
    data class ExpenseEditor(val sceneId: String, val expenseId: String?) : Screen
    data class Settlement(val sceneId: String) : Screen
}

/** 层级用来决定页面过渡的方向：往里走从右边进，退回来从左边进。 */
private fun Screen.depth(): Int = when (this) {
    is Screen.SceneList -> 0
    is Screen.SceneDetail -> 1
    is Screen.SceneEditor -> if (sceneId == null) 1 else 2
    is Screen.ExpenseEditor -> 2
    is Screen.Settlement -> 2
}

@Composable
private fun AppRoot(store: AppStore) {
    val data by store.data.collectAsState()
    var screen by remember { mutableStateOf<Screen>(Screen.SceneList) }
    val snackbar = remember { SnackbarHostState() }

    fun goBack() {
        screen = when (val current = screen) {
            is Screen.SceneList -> Screen.SceneList
            is Screen.SceneDetail -> Screen.SceneList
            is Screen.SceneEditor ->
                if (current.sceneId == null) Screen.SceneList else Screen.SceneDetail(current.sceneId)
            is Screen.ExpenseEditor -> Screen.SceneDetail(current.sceneId)
            is Screen.Settlement -> Screen.SceneDetail(current.sceneId)
        }
    }

    BackHandler(enabled = screen != Screen.SceneList) { goBack() }

    // 在过渡层下面垫一层应用自己的背景色：旧页淡出、新页滑入时透出的是这层，
    // 而不是窗口背景（深色模式下窗口背景一度是白的，会闪白）。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                val forward = targetState.depth() >= initialState.depth()
                val direction = if (forward) 1 else -1
                val enter = slideInHorizontally(
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    initialOffsetX = { width -> direction * width / 5 },
                ) + fadeIn(animationSpec = tween(durationMillis = 220))
                val exit = slideOutHorizontally(
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    targetOffsetX = { width -> -direction * width / 5 },
                ) + fadeOut(animationSpec = tween(durationMillis = 180))
                enter togetherWith exit
            },
            label = "screen",
        ) { target ->
        when (target) {
            is Screen.SceneList -> SceneListScreen(
                scenes = data.scenes,
                onOpen = { screen = Screen.SceneDetail(it) },
                onCreate = { screen = Screen.SceneEditor(null) },
                onDelete = { store.deleteScene(it) },
            )

            is Screen.SceneDetail -> {
                val scene = data.scenes.firstOrNull { it.id == target.sceneId }
                if (scene == null) {
                    LaunchedEffect(target.sceneId) { screen = Screen.SceneList }
                } else {
                    SceneDetailScreen(
                        scene = scene,
                        onBack = { goBack() },
                        onEditScene = { screen = Screen.SceneEditor(scene.id) },
                        onAddExpense = { screen = Screen.ExpenseEditor(scene.id, null) },
                        onEditExpense = { screen = Screen.ExpenseEditor(scene.id, it) },
                        onDeleteExpense = { store.deleteExpense(scene.id, it) },
                        onSettle = { screen = Screen.Settlement(scene.id) },
                        onDeleteScene = {
                            store.deleteScene(scene.id)
                            screen = Screen.SceneList
                        },
                    )
                }
            }

            is Screen.SceneEditor -> {
                val editing = target.sceneId?.let { id -> data.scenes.firstOrNull { it.id == id } }
                SceneEditorScreen(
                    existing = editing,
                    onBack = { goBack() },
                    onSave = { updated ->
                        if (editing == null) {
                            store.addScene(updated)
                        } else {
                            store.updateScene(updated)
                        }
                        screen = Screen.SceneDetail(updated.id)
                    },
                )
            }

            is Screen.ExpenseEditor -> {
                val scene = data.scenes.firstOrNull { it.id == target.sceneId }
                if (scene == null) {
                    LaunchedEffect(target.sceneId) { screen = Screen.SceneList }
                } else {
                    val existing = target.expenseId?.let { id -> scene.expenses.firstOrNull { it.id == id } }
                    ExpenseEditScreen(
                        scene = scene,
                        existing = existing,
                        onBack = { goBack() },
                        onSave = { expense ->
                            store.upsertExpense(scene.id, expense)
                            screen = Screen.SceneDetail(scene.id)
                        },
                        onDelete = if (existing == null) {
                            null
                        } else {
                            {
                                store.deleteExpense(scene.id, existing.id)
                                screen = Screen.SceneDetail(scene.id)
                            }
                        },
                        snackbar = snackbar,
                    )
                }
            }

            is Screen.Settlement -> {
                val scene = data.scenes.firstOrNull { it.id == target.sceneId }
                if (scene == null) {
                    LaunchedEffect(target.sceneId) { screen = Screen.SceneList }
                } else {
                    SettlementScreen(
                        scene = scene,
                        onBack = { goBack() },
                        snackbar = snackbar,
                    )
                }
            }
        }
    }
    }
}

