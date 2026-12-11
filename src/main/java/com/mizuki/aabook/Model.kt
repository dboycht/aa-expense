package com.mizuki.aabook

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Person(
    val id: String = newId(),
    val name: String = "",
)

@Serializable
enum class SplitMode {
    /** 参加的每个人平均分 */
    EQUAL,

    /** 按份额比例分，比如有人只算半份 */
    SHARES,

    /** 每个人写死具体金额 */
    AMOUNTS,
}

@Serializable
data class Expense(
    val id: String = newId(),
    val title: String = "",
    val icon: String = "📦",
    val amountCents: Long = 0,
    val payerId: String = "",
    val participantIds: List<String> = emptyList(),
    val splitMode: SplitMode = SplitMode.EQUAL,
    val shares: Map<String, Double> = emptyMap(),
    val amounts: Map<String, Long> = emptyMap(),
    val note: String = "",
    val attachments: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class Scene(
    val id: String = newId(),
    val name: String = "",
    val people: List<Person> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun person(id: String): Person? = people.firstOrNull { it.id == id }

    fun nameOf(id: String): String = person(id)?.name ?: "已删除成员"

    val totalCents: Long get() = expenses.sumOf { it.amountCents }

    /** 有多少笔账目动用了这个人，用于禁止删除已参与结算的成员。 */
    fun usedBy(personId: String): Boolean =
        expenses.any { it.payerId == personId || personId in it.participantIds }
}

@Serializable
data class AppData(
    val scenes: List<Scene> = emptyList(),
)

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(12)
