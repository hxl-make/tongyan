package com.tongyan.app.domain

import com.tongyan.app.model.*
import java.math.BigInteger
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

object DormLogic {

    const val SHIELD_COST = 30

    fun formatYuan(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val abs = kotlin.math.abs(cents)
        return "%s¥%d.%02d".format(sign, abs / 100, abs % 100)
    }

    fun parseYuanToCents(text: String): Long? {
        val clean = text.trim()
        if (clean.isEmpty()) return 0L
        val regex = Regex("^\\d{1,5}(?:\\.\\d{1,2})?$")
        if (!regex.matches(clean)) return null
        val parts = clean.split(".")
        val whole = parts[0].toLong()
        val frac = if (parts.size > 1) parts[1].padEnd(2, '0').toLong() else 0L
        return whole * 100L + frac
    }

    /** Exact largest-remainder integer proportional allocation (zero lost pennies). */
    fun allocateProportionally(weights: List<Long>, total: Long): List<Long> {
        if (total <= 0L || weights.isEmpty()) return List(weights.size) { 0L }
        val sum = weights.fold(BigInteger.ZERO) { acc, v -> acc + BigInteger.valueOf(max(0L, v)) }
        if (sum == BigInteger.ZERO) return List(weights.size) { 0L }
        val totalBig = BigInteger.valueOf(total)

        data class Slot(val idx: Int, var cents: Long, val rem: BigInteger)
        val slots = weights.mapIndexed { idx, w ->
            val num = BigInteger.valueOf(max(0L, w)) * totalBig
            val (q, r) = num.divideAndRemainder(sum)
            Slot(idx, q.toLong(), r)
        }
        val leftover = (total - slots.sumOf { it.cents }).toInt()
        slots.sortedWith(compareByDescending<Slot> { it.rem }.thenBy { it.idx })
            .take(max(0, leftover))
            .forEach { it.cents += 1L }
        return slots.sortedBy { it.idx }.map { it.cents }
    }

    fun equalSplit(totalCents: Long, count: Int): List<Long> {
        if (count <= 0) return emptyList()
        val base = totalCents / count
        val rem = (totalCents - base * count).toInt()
        return List(count) { idx -> base + if (idx < rem) 1L else 0L }
    }

    /** Computes minimum-transfer debt settlement across all unsettled meal orders + shared AA expenses. */
    fun simplifyDebts(
        members: List<Roommate>,
        orders: List<MealOrder>,
        expenses: List<SharedExpense>,
    ): List<TransferSuggestion> {
        val nameMap = members.associate { it.id to it.name }
        val balances = members.associate { it.id to 0L }.toMutableMap()

        for (exp in expenses) {
            for (share in exp.shares) {
                if (share.status == "done" || share.status == "self" || share.cents <= 0L) continue
                if (balances.containsKey(exp.payerId) && balances.containsKey(share.memberId)) {
                    balances[exp.payerId] = balances.getValue(exp.payerId) + share.cents
                    balances[share.memberId] = balances.getValue(share.memberId) - share.cents
                }
            }
        }

        for (order in orders) {
            if (order.phase != "billed") continue
            for (item in order.items) {
                if (!item.bought || item.finalCents <= 0L || item.payment == "done" || item.payment == "self") continue
                if (balances.containsKey(order.ownerId) && balances.containsKey(item.memberId)) {
                    balances[order.ownerId] = balances.getValue(order.ownerId) + item.finalCents
                    balances[item.memberId] = balances.getValue(item.memberId) - item.finalCents
                }
            }
        }

        val active = balances.filterValues { it != 0L }
        val greedy = settleGroup(active, nameMap)
        val creditorsCount = active.count { it.value > 0 }
        val lowerBound = max(creditorsCount, active.size - creditorsCount)
        if (greedy.size == lowerBound || active.size > MAX_DORM_MEMBERS) return greedy

        // A zero-sum group of k people needs at most k-1 transfers. Maximize the
        // number of disjoint zero-sum groups by adding one person at a time.
        val accounts = active.entries.toList()
        val subsetCount = 1 shl accounts.size
        val sums = LongArray(subsetCount)
        val groups = ByteArray(subsetCount)
        for (mask in 1 until subsetCount) {
            val first = Integer.lowestOneBit(mask)
            sums[mask] = sums[mask xor first] + accounts[Integer.numberOfTrailingZeros(first)].value
            var best = 0
            var remaining = mask
            while (remaining != 0) {
                val bit = Integer.lowestOneBit(remaining)
                best = max(best, groups[mask xor bit].toInt())
                remaining = remaining xor bit
            }
            groups[mask] = (best + if (sums[mask] == 0L) 1 else 0).toByte()
        }
        var mask = subsetCount - 1
        if (accounts.size - groups[mask] == greedy.size) return greedy

        val result = mutableListOf<TransferSuggestion>()
        val group = mutableMapOf<String, Long>()
        while (mask != 0) {
            val previous = groups[mask].toInt() - if (sums[mask] == 0L) 1 else 0
            val index = accounts.indices.first { i ->
                val bit = 1 shl i
                mask and bit != 0 && groups[mask xor bit].toInt() == previous
            }
            group[accounts[index].key] = accounts[index].value
            mask = mask xor (1 shl index)
            if (sums[mask] == 0L) {
                result += settleGroup(group, nameMap)
                group.clear()
            }
        }
        return result
    }

    private fun settleGroup(balances: Map<String, Long>, nameMap: Map<String, String>): List<TransferSuggestion> {
        data class Node(val id: String, var amount: Long)
        val debtors = balances.filterValues { it < 0 }.map { Node(it.key, -it.value) }.sortedByDescending { it.amount }.toMutableList()
        val creditors = balances.filterValues { it > 0 }.map { Node(it.key, it.value) }.sortedByDescending { it.amount }.toMutableList()

        val result = mutableListOf<TransferSuggestion>()
        var i = 0
        var j = 0
        while (i < debtors.size && j < creditors.size) {
            val pay = min(debtors[i].amount, creditors[j].amount)
            if (pay > 0L) {
                result += TransferSuggestion(
                    fromId = debtors[i].id,
                    fromName = nameMap[debtors[i].id] ?: "室友",
                    toId = creditors[j].id,
                    toName = nameMap[creditors[j].id] ?: "室友",
                    cents = pay,
                )
            }
            debtors[i].amount -= pay
            creditors[j].amount -= pay
            if (debtors[i].amount == 0L) i++
            if (creditors[j].amount == 0L) j++
        }
        return result
    }

    /** Personal receivable & payable totals for active member. */
    fun myLedgerTotals(meId: String, orders: List<MealOrder>, expenses: List<SharedExpense>): Pair<Long, Long> {
        var incoming = 0L
        var outgoing = 0L
        for (o in orders) {
            if (o.phase != "billed") continue
            for (it in o.items) {
                if (!it.bought || it.finalCents <= 0L || it.payment == "self" || it.payment == "done") continue
                if (o.ownerId == meId) incoming += it.finalCents
                else if (it.memberId == meId) outgoing += it.finalCents
            }
        }
        for (e in expenses) {
            for (s in e.shares) {
                if (s.cents <= 0L || s.status == "self" || s.status == "done") continue
                if (e.payerId == meId) incoming += s.cents
                else if (s.memberId == meId) outgoing += s.cents
            }
        }
        return incoming to outgoing
    }

    fun computeHealthHp(area: HealthArea, nowMs: Long = System.currentTimeMillis()): Int {
        val elapsedHours = max(0.0, (nowMs - area.updatedAt) / 3600000.0)
        val drop = ((elapsedHours / max(1, area.decayHours)) * 100.0).roundToInt()
        return (100 - drop - area.penalty).coerceIn(0, 100)
    }

    data class AcConsensus(
        val suggested: Int?,
        val overlap: Boolean,
        val overlapRange: Pair<Int, Int>? = null,
    )

    fun computeAcConsensus(votes: List<AcVote>): AcConsensus {
        if (votes.isEmpty()) return AcConsensus(null, false)
        val maxMin = votes.maxOf { it.minTemp }
        val minMax = votes.minOf { it.maxTemp }
        if (maxMin <= minMax) {
            return AcConsensus(((maxMin + minMax) / 2.0).roundToInt(), true, maxMin to minMax)
        }
        val mids = votes.map { (it.minTemp + it.maxTemp) / 2.0 }.sorted()
        val median = if (mids.size % 2 == 1) mids[mids.size / 2] else (mids[mids.size / 2 - 1] + mids[mids.size / 2]) / 2.0
        return AcConsensus(median.roundToInt(), false)
    }

    /** Anti-unlucky fair weighted sampling for 「天选打工人」. */
    fun computeFairWeights(entrants: List<String>, pastRounds: List<DrawRound>, fairMode: Boolean): Map<String, Int> {
        if (!fairMode) return entrants.associateWith { 100 }
        val recent = pastRounds.take(10)
        val hits = entrants.associateWith { 0 }.toMutableMap()
        for (r in recent) {
            for (w in r.winnerIds) {
                if (hits.containsKey(w)) hits[w] = hits.getValue(w) + 1
            }
        }
        return entrants.associateWith { id ->
            max(10, (100.0 / 2.0.pow(hits.getValue(id))).roundToInt())
        }
    }

    fun weightedSample(
        candidates: List<String>,
        weights: Map<String, Int>,
        count: Int,
        rng: Random = Random.Default,
    ): List<String> {
        val pool = candidates.toMutableList()
        val chosen = mutableListOf<String>()
        repeat(min(count, pool.size)) {
            val total = pool.sumOf { max(1, weights[it] ?: 100) }
            var r = rng.nextInt(total)
            var pickIdx = 0
            for (i in pool.indices) {
                r -= max(1, weights[pool[i]] ?: 100)
                if (r < 0) {
                    pickIdx = i
                    break
                }
            }
            chosen += pool.removeAt(pickIdx)
        }
        return chosen
    }
}

// ===== Playing Cards & Party Game Engines (小姐牌 + 趣味炸金花) =====

data class PlayingCard(
    val rank: String,
    val value: Int, // 2..14 (A=14)
    val suit: String, // S, H, C, D
    val symbol: String, // ♠, ♥, ♣, ♦
    val isRed: Boolean,
)

data class ZjhHandEval(
    val category: Int, // 6=豹子, 5=顺金, 4=金花, 3=顺子, 2=对子, 1=单牌
    val label: String,
    val score: List<Int>,
    val is235: Boolean = false,
)

object PokerEngine {
    val RANKS = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
    private val SUITS = listOf(
        Triple("S", "♠", false),
        Triple("H", "♥", true),
        Triple("C", "♣", false),
        Triple("D", "♦", true),
    )

    fun shuffledDeck(rng: Random = Random.Default): MutableList<PlayingCard> {
        val deck = mutableListOf<PlayingCard>()
        for ((code, sym, red) in SUITS) {
            RANKS.forEachIndexed { idx, r ->
                deck += PlayingCard(rank = r, value = if (idx == 0) 14 else idx + 1, suit = code, symbol = sym, isRed = red)
            }
        }
        deck.shuffle(rng)
        return deck
    }

    fun evaluateZjh(cards: List<PlayingCard>): ZjhHandEval {
        require(cards.size == 3)
        val vals = cards.map { it.value }.sortedDescending()
        val flush = cards[0].suit == cards[1].suit && cards[1].suit == cards[2].suit
        val isA23 = vals[0] == 14 && vals[1] == 3 && vals[2] == 2
        val straight = isA23 || (vals[0] == vals[1] + 1 && vals[1] == vals[2] + 1)
        val straightTop = if (isA23) listOf(3, 2, 1) else vals
        val is235 = !flush && vals[0] == 5 && vals[1] == 3 && vals[2] == 2

        return when {
            vals[0] == vals[1] && vals[1] == vals[2] -> ZjhHandEval(6, "豹子", listOf(6, vals[0], vals[1], vals[2]))
            flush && straight -> ZjhHandEval(5, "顺金", listOf(5) + straightTop)
            flush -> ZjhHandEval(4, "金花", listOf(4) + vals)
            straight -> ZjhHandEval(3, "顺子", listOf(3) + straightTop)
            vals[0] == vals[1] || vals[1] == vals[2] -> {
                val pair = vals[1]
                val kicker = if (vals[0] == vals[1]) vals[2] else vals[0]
                ZjhHandEval(2, "对子", listOf(2, pair, kicker, 0))
            }
            else -> ZjhHandEval(1, if (is235) "235单牌" else "单牌", listOf(1) + vals, is235)
        }
    }

    fun compareZjh(a: List<PlayingCard>, b: List<PlayingCard>, rule235: Boolean = true): Int {
        val ea = evaluateZjh(a)
        val eb = evaluateZjh(b)
        if (rule235) {
            if (ea.is235 && eb.category == 6) return 1
            if (eb.is235 && ea.category == 6) return -1
        }
        for (i in 0 until 4) {
            if (ea.score[i] != eb.score[i]) return if (ea.score[i] > eb.score[i]) 1 else -1
        }
        return 0
    }
}
