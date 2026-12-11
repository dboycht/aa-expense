package com.mizuki.aabook

import kotlin.math.floor

data class PersonBalance(
    val personId: String,
    val paidCents: Long,
    val owedCents: Long,
) {
    /** 正数表示别人欠他，负数表示他欠别人。 */
    val netCents: Long get() = paidCents - owedCents
}

data class Transfer(
    val fromId: String,
    val toId: String,
    val cents: Long,
)

data class SettlementResult(
    val balances: List<PersonBalance>,
    val transfers: List<Transfer>,
    val totalCents: Long,
    /** 分摊金额合计与总额对不上时的差额。 */
    val unallocatedCents: Long,
)

fun expenseShares(expense: Expense): Map<String, Long> = when (expense.splitMode) {
    SplitMode.EQUAL -> splitEqual(expense.amountCents, expense.participantIds)
    SplitMode.SHARES -> splitByShares(
        expense.amountCents,
        expense.shares.filterKeys { it in expense.participantIds },
    )
    SplitMode.AMOUNTS -> expense.amounts.filterKeys { it in expense.participantIds }
}

/** 均分，余下的分（1 分钱）按顺序补给前面的人，保证合计分毫不差。 */
fun splitEqual(amountCents: Long, personIds: List<String>): Map<String, Long> {
    if (amountCents <= 0 || personIds.isEmpty()) return emptyMap()
    val n = personIds.size
    val base = amountCents / n
    var rest = amountCents - base * n
    val out = LinkedHashMap<String, Long>()
    for (id in personIds) {
        val extra = if (rest > 0) {
            rest -= 1
            1L
        } else {
            0L
        }
        out[id] = out.getOrDefault(id, 0L) + base + extra
    }
    return out
}

/** 按份额比例分，用最大余数法把余下的分钱补出去。 */
fun splitByShares(amountCents: Long, shares: Map<String, Double>): Map<String, Long> {
    val valid = shares.filterValues { it > 0.0 }
    val totalShares = valid.values.sum()
    if (amountCents <= 0 || valid.isEmpty() || totalShares <= 0.0) return emptyMap()

    val exact = valid.mapValues { (_, share) -> amountCents * share / totalShares }
    val out = exact.mapValues { (_, value) -> floor(value).toLong() }.toMutableMap()
    var rest = amountCents - out.values.sum()
    val order = exact.keys.sortedByDescending { exact.getValue(it) - out.getValue(it) }
    for (id in order) {
        if (rest <= 0) break
        out[id] = out.getValue(id) + 1
        rest -= 1
    }
    return out
}

fun computeSettlement(scene: Scene): SettlementResult {
    val paid = HashMap<String, Long>()
    val owed = HashMap<String, Long>()
    var unallocated = 0L

    for (expense in scene.expenses) {
        paid[expense.payerId] = paid.getOrDefault(expense.payerId, 0L) + expense.amountCents
        val shares = expenseShares(expense)
        if (shares.isEmpty()) {
            unallocated += expense.amountCents
            continue
        }
        unallocated += expense.amountCents - shares.values.sum()
        for ((personId, cents) in shares) {
            owed[personId] = owed.getOrDefault(personId, 0L) + cents
        }
    }

    val balances = scene.people.map { person ->
        PersonBalance(
            personId = person.id,
            paidCents = paid.getOrDefault(person.id, 0L),
            owedCents = owed.getOrDefault(person.id, 0L),
        )
    }

    return SettlementResult(
        balances = balances,
        transfers = greedyTransfers(balances),
        totalCents = scene.totalCents,
        unallocatedCents = unallocated,
    )
}

/** 贪心消债：多付的人从欠最多的人开始收，笔数最少。 */
fun greedyTransfers(balances: List<PersonBalance>): List<Transfer> {
    val creditors = balances.filter { it.netCents > 0 }
        .map { it.personId to it.netCents }
        .sortedByDescending { it.second }
        .toMutableList()
    val debtors = balances.filter { it.netCents < 0 }
        .map { it.personId to -it.netCents }
        .sortedByDescending { it.second }
        .toMutableList()

    val out = ArrayList<Transfer>()
    var i = 0
    var j = 0
    while (i < creditors.size && j < debtors.size) {
        val (creditorId, creditLeft) = creditors[i]
        val (debtorId, debtLeft) = debtors[j]
        val move = minOf(creditLeft, debtLeft)
        if (move > 0) out += Transfer(fromId = debtorId, toId = creditorId, cents = move)
        creditors[i] = creditorId to (creditLeft - move)
        debtors[j] = debtorId to (debtLeft - move)
        if (creditors[i].second == 0L) i += 1
        if (debtors[j].second == 0L) j += 1
    }
    return out
}
