package com.tongyan.app

import com.tongyan.app.domain.DormLogic
import com.tongyan.app.domain.PlayingCard
import com.tongyan.app.domain.PokerEngine
import com.tongyan.app.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class DormLogicTest {

    @Test
    fun proportionalAllocationZeroLostPennies() {
        val shares = DormLogic.allocateProportionally(listOf(1000L, 1000L, 1000L), 100L)
        assertEquals(100L, shares.sum())
        assertEquals(listOf(34L, 33L, 33L), shares)

        val weighted = DormLogic.allocateProportionally(listOf(1500L, 2500L, 1000L), 500L)
        assertEquals(500L, weighted.sum())
        assertEquals(listOf(150L, 250L, 100L), weighted)
    }

    @Test
    fun equalSplitPreservesTotal() {
        val split = DormLogic.equalSplit(1000L, 3)
        assertEquals(1000L, split.sum())
        assertEquals(listOf(334L, 333L, 333L), split)
    }

    @Test
    fun parseAndFormatYuan() {
        assertEquals(1250L, DormLogic.parseYuanToCents("12.5"))
        assertEquals(1250L, DormLogic.parseYuanToCents("12.50"))
        assertEquals(0L, DormLogic.parseYuanToCents(""))
        assertNull(DormLogic.parseYuanToCents("-5"))
        assertNull(DormLogic.parseYuanToCents("12.345"))
        assertEquals("¥12.50", DormLogic.formatYuan(1250L))
    }

    @Test
    fun simplifyDebtsCancelsCircularAndMutualDebts() {
        val m1 = Roommate(id = "a", name = "小禾")
        val m2 = Roommate(id = "b", name = "阿远")
        val m3 = Roommate(id = "c", name = "陈晨")
        val members = listOf(m1, m2, m3)

        // A paid 30 yuan for B, B paid 30 yuan for C -> net: C pays A 30 yuan in 1 transfer!
        val e1 = SharedExpense(
            title = "午饭",
            payerId = "a",
            payerName = "小禾",
            totalCents = 3000L,
            shares = listOf(ExpenseShare("b", "阿远", 3000L, "due")),
        )
        val e2 = SharedExpense(
            title = "水电",
            payerId = "b",
            payerName = "阿远",
            totalCents = 3000L,
            shares = listOf(ExpenseShare("c", "陈晨", 3000L, "due")),
        )
        val transfers = DormLogic.simplifyDebts(members, emptyList(), listOf(e1, e2))
        assertEquals(1, transfers.size)
        assertEquals("c", transfers[0].fromId)
        assertEquals("a", transfers[0].toId)
        assertEquals(3000L, transfers[0].cents)
    }

    private fun settleBalances(balances: List<Long>): List<TransferSuggestion> {
        val members = balances.indices.map { Roommate(id = it.toString(), name = "室友$it") }
        val expenses = (1 until members.size).map { i ->
            val amount = kotlin.math.abs(balances[i])
            val payer = if (balances[i] > 0) i else 0
            val debtor = if (balances[i] > 0) 0 else i
            SharedExpense(title = "AA", payerId = members[payer].id, payerName = members[payer].name,
                totalCents = amount, shares = listOf(ExpenseShare(members[debtor].id, members[debtor].name, amount, "due")))
        }
        val transfers = DormLogic.simplifyDebts(members, emptyList(), expenses)
        val actual = LongArray(members.size)
        transfers.forEach {
            assertTrue(it.cents > 0)
            actual[it.fromId.toInt()] -= it.cents
            actual[it.toId.toInt()] += it.cents
        }
        assertEquals(balances, actual.toList())
        return transfers
    }

    @Test
    fun settlementsFindTheFewestTransfersAndKeepAnAlreadyOptimalOrder() {
        assertEquals(3, settleBalances(listOf(700L, 600L, -600L, -400L, -300L)).size)
        // No independent zero-sum group: the original three transfers are already optimal.
        val best = settleBalances(listOf(800L, 500L, -700L, -600L))
        assertEquals(listOf("2" to "0", "3" to "0", "3" to "1"), best.map { it.fromId to it.toId })
    }

    @Test(timeout = 10000)
    fun settlementsStayBoundedForFullAndOversizedDorms() {
        val group = listOf(700L, 600L, -600L, -400L, -300L)
        val full = List(4) { group }.flatten()
        assertEquals(MAX_DORM_MEMBERS, full.size)
        assertEquals(12, settleBalances(full).size)
        settleBalances(full + group) // Historical imports above the member cap still settle every cent.
    }

    @Test
    fun acConsensusHandlesOverlapAndDisjoint() {
        val overlap = DormLogic.computeAcConsensus(
            listOf(
                AcVote("a", "A", 23, 26),
                AcVote("b", "B", 25, 28),
            ),
        )
        assertTrue(overlap.overlap)
        assertEquals(26, overlap.suggested)

        val disjoint = DormLogic.computeAcConsensus(
            listOf(
                AcVote("a", "A", 20, 22),
                AcVote("b", "B", 26, 28),
            ),
        )
        assertFalse(disjoint.overlap)
        assertEquals(24, disjoint.suggested)
    }

    @Test
    fun fairWeightsReduceRecentWinnersProbability() {
        val rounds = listOf(
            DrawRound(name = "讲座1", creatorName = "小禾", entrantIds = listOf("a", "b"), winnerIds = listOf("a")),
            DrawRound(name = "讲座2", creatorName = "小禾", entrantIds = listOf("a", "b"), winnerIds = listOf("a")),
        )
        val weights = DormLogic.computeFairWeights(listOf("a", "b"), rounds, fairMode = true)
        assertEquals(25, weights["a"])
        assertEquals(100, weights["b"])

        val picks = DormLogic.weightedSample(listOf("a", "b"), weights, 1, Random(42))
        assertEquals(1, picks.size)
    }

    @Test
    fun zhajinhuaHandEvaluationAnd235BeatsTrips() {
        val trips = listOf(
            PlayingCard("A", 14, "S", "♠", false),
            PlayingCard("A", 14, "H", "♥", true),
            PlayingCard("A", 14, "C", "♣", false),
        )
        val straightFlush = listOf(
            PlayingCard("Q", 12, "H", "♥", true),
            PlayingCard("K", 13, "H", "♥", true),
            PlayingCard("A", 14, "H", "♥", true),
        )
        val special235 = listOf(
            PlayingCard("2", 2, "S", "♠", false),
            PlayingCard("3", 3, "H", "♥", true),
            PlayingCard("5", 5, "C", "♣", false),
        )
        val pair = listOf(
            PlayingCard("9", 9, "S", "♠", false),
            PlayingCard("9", 9, "D", "♦", true),
            PlayingCard("K", 13, "C", "♣", false),
        )

        assertEquals(6, PokerEngine.evaluateZjh(trips).category)
        assertEquals(5, PokerEngine.evaluateZjh(straightFlush).category)
        assertTrue(PokerEngine.evaluateZjh(special235).is235)
        assertEquals(2, PokerEngine.evaluateZjh(pair).category)

        // Trips beats straight flush
        assertTrue(PokerEngine.compareZjh(trips, straightFlush, rule235 = true) > 0)
        // 235 off-suit beats trips when rule235 is enabled
        assertTrue(PokerEngine.compareZjh(special235, trips, rule235 = true) > 0)
        // Without rule235, trips beats 235
        assertTrue(PokerEngine.compareZjh(trips, special235, rule235 = false) > 0)
        // Pair beats 235
        assertTrue(PokerEngine.compareZjh(pair, special235, rule235 = true) > 0)
    }
}
