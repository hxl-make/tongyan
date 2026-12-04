package com.tongyan.app.data

import com.tongyan.app.model.*

/** Local edits survive later game polls. Bills also reconcile individual diners and payment progress. */
internal fun DormState.withLocalEdits(base: DormState, local: DormState): DormState = copy(
    dormName = if (local.dormName != base.dormName) local.dormName else dormName,
    members = mergeRecords(base.members, local.members, members, appendLocal = true, key = Roommate::id),
    expenses = mergeRecords(base.expenses, local.expenses, expenses, key = SharedExpense::id) { old, ours, theirs ->
        theirs.copy(shares = mergeRecords(old.shares, ours.shares, theirs.shares, key = ExpenseShare::memberId) { _, a, b ->
            b.copy(status = if (a.cents == b.cents) furthestPayment(a.status, b.status) else b.status)
        })
    },
    mealOrders = mergeRecords(base.mealOrders, local.mealOrders, mealOrders, key = MealOrder::id, resolve = ::mergeMeal),
    healthAreas = mergeRecords(base.healthAreas, local.healthAreas, healthAreas, key = HealthArea::id),
    chores = if (local.chores != base.chores) local.chores else chores,
    quietRule = if (local.quietRule != base.quietRule) local.quietRule else quietRule,
    reminders = mergeRecent(base.reminders, local.reminders, reminders, SoftReminder::id, SoftReminder::at, 8),
    acVotes = mergeRecords(base.acVotes, local.acVotes, acVotes, key = AcVote::memberId),
    sharedItems = mergeRecords(base.sharedItems, local.sharedItems, sharedItems, key = SharedItem::id),
    notices = mergeRecent(base.notices, local.notices, notices, DormNotice::id, DormNotice::at, 8),
    drawRounds = mergeRecent(base.drawRounds, local.drawRounds, drawRounds, DrawRound::id, DrawRound::drawnAt, 20),
    gameHistory = mergeRecent(base.gameHistory, local.gameHistory, gameHistory, GameRecord::id, GameRecord::at, 20),
    anonymousPosts = mergeRecent(base.anonymousPosts, local.anonymousPosts, anonymousPosts, AnonymousPost::id, AnonymousPost::at, 30),
)

private fun mergeMeal(base: MealOrder, local: MealOrder, host: MealOrder): MealOrder {
    if (host.phase == "billed") {
        if (base.phase != "billed" || local.phase != "billed") return host
        val localItems = local.items.associateBy(MealItem::memberId)
        return host.copy(items = host.items.map { item ->
            val ours = localItems[item.memberId]
            if (ours != null && ours.finalCents == item.finalCents)
                item.copy(payment = furthestPayment(ours.payment, item.payment))
            else item
        })
    }
    if (local.phase == "billed") return local
    if (host.phase == "buying") return host
    if (local.phase == "buying") return local
    return host.copy(items = mergeRecords(base.items, local.items, host.items, appendLocal = true, key = MealItem::memberId))
}

private fun furthestPayment(local: String, host: String): String = when {
    host == "self" -> host
    local == "done" -> local
    local == "sent" && host == "due" -> local
    else -> host
}

private fun <T : Any> mergeRecent(
    base: List<T>, local: List<T>, host: List<T>,
    key: (T) -> String, timestamp: (T) -> Long, limit: Int,
): List<T> {
    val merged = mergeRecords(base, local, host, key = key)
    return if (merged === local || merged === host) merged else merged.sortedByDescending(timestamp).take(limit)
}

private fun <T : Any> mergeRecords(
    base: List<T>, local: List<T>, host: List<T>,
    appendLocal: Boolean = false, key: (T) -> String,
    resolve: (base: T, local: T, host: T) -> T = { _, ours, _ -> ours },
): List<T> {
    if (local == base) return host
    if (host == base || host == local) return local
    val previous = base.associateBy(key)
    val localById = local.associateBy(key)
    val hostIds = host.mapTo(hashSetOf(), key)
    val retained = local.filter { key(it) !in hostIds && it != previous[key(it)] }
    val shared = host.mapNotNull { record ->
        val id = key(record)
        val old = previous[id]
        val ours = localById[id]
        when {
            ours == old -> record
            old != null && ours != null && old != record -> resolve(old, ours, record)
            else -> ours
        }
    }
    return if (appendLocal) shared + retained else retained + shared
}
