package com.tongyan.app

import com.tongyan.app.data.DormRepository
import com.tongyan.app.model.GameAction
import com.tongyan.app.model.GameGuest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class DormRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val file get() = File(folder.root, "dorm.json")

    @Test
    fun freshInstallStartsEmptyUntilLeaderCreatesDorm() {
        val repo = DormRepository(file)
        assertFalse(repo.state.value.onboarded)
        assertTrue(repo.state.value.members.isEmpty())
        assertEquals("", repo.state.value.dormName)
        assertFalse(file.exists())

        // Toggling theme before creating a dorm stays in memory without writing an empty file.
        repo.toggleDarkMode(currentlyDark = false)
        assertEquals(true, repo.state.value.darkMode)
        assertFalse(file.exists())

        // Validation guards.
        assertNotNull(repo.setupDorm("  ", "小禾"))
        assertNotNull(repo.setupDorm("5栋301", "  "))
        assertNotNull(repo.setupDorm("5栋301", "小禾", listOf("小禾")))
        assertNotNull(repo.setupDorm("5栋301", "小禾", listOf("阿远", "阿远")))
        assertNotNull(repo.setupDorm("5栋301", "小禾", (1..20).map { "室友$it" }))
        assertFalse(repo.state.value.onboarded)

        // Valid leader setup creates a clean dorm preserving chosen theme.
        assertNull(repo.setupDorm(" 5栋301 ", " 小禾 ", listOf(" 阿远 ", "陈晨", "  ")))
        val created = repo.state.value
        assertTrue(created.onboarded)
        assertEquals("5栋301", created.dormName)
        assertEquals(true, created.darkMode)
        assertEquals(listOf("小禾", "阿远", "陈晨"), created.members.map { it.name })
        assertEquals(created.members.first().id, created.activeMemberId)
        assertEquals(created.members.map { it.id }, created.chores.rotation)
        assertTrue(created.sharedItems.isEmpty())
        assertEquals(created, DormRepository(file).state.value)
    }

    @Test
    fun legacySavedDormWithoutOnboardedFlagLoadsAsOnboarded() {
        val legacy = sampleDormState("老寝室").copy(onboarded = false)
        file.writeText(kotlinx.serialization.json.Json { encodeDefaults = true }.encodeToString(com.tongyan.app.model.DormState.serializer(), legacy))
        val loaded = DormRepository(file).state.value
        assertTrue(loaded.onboarded)
        assertEquals("老寝室", loaded.dormName)
        assertEquals(4, loaded.members.size)
    }

    @Test
    fun guestEditsAndThemeNeverReplacePersonalDorm() {
        val repo = seededRepo(file)
        repo.renameDorm("自己的寝室")
        repo.addExpense("电费", "水电费", 800, "m-1", listOf("m-2"), "")
        val own = repo.state.value
        val guest = GameGuest(name = "新访客")
        repo.enterGuestSession(own.copy(dormName = "房主寝室", expenses = emptyList(), gameGuests = listOf(guest)), guest.id)
        repo.switchActiveMember("m-1")
        assertEquals(guest.id, repo.state.value.activeMemberId)
        repo.addAnonymousPost("打招呼", "访客房的临时内容")
        assertEquals(own, DormRepository(file).state.value)
        repo.toggleDarkMode(currentlyDark = true)
        val expected = own.copy(darkMode = false)
        assertEquals(expected, DormRepository(file).state.value)
        repo.exitGuestSession()
        assertEquals(expected, repo.state.value)
    }

    @Test
    fun sameNicknameCannotReuseAnotherSeat() {
        val repo = seededRepo(file)
        assertTrue(repo.registerGameGuest(repo.state.value.members.first().name).isFailure)
        val guest = repo.registerGameGuest("好友").getOrThrow()
        assertTrue(repo.registerGameGuest("好友").isFailure)
        assertTrue(repo.registerGameGuest("好友", reconnectId = "another-id").isFailure)
        assertEquals(guest, repo.registerGameGuest("好友", reconnectId = guest.id).getOrThrow())
        assertEquals(1, repo.state.value.gameGuests.size)
    }

    @Test
    fun laterRoomSnapshotsKeepLocalBillsAndReceiveIndependentHostChanges() {
        val host = seededRepo(File(folder.root, "host.json"))
        val client = seededRepo(file)
        fun addBill(repo: DormRepository, title: String): String {
            repo.addExpense(title, "水电费", 800, "m-1", listOf("m-2"), "")
            return repo.state.value.expenses.first().id
        }
        val localDeletion = addBill(host, "本机撤销")
        val localEdit = addBill(host, "本机已转")
        val hostEdit = addBill(host, "房主已转")
        val initial = host.state.value
        client.applyRemoteState(initial)
        client.switchActiveMember("m-2")
        client.toggleDarkMode(currentlyDark = false)
        client.deleteExpense(localDeletion)
        client.updateExpenseShare(localEdit, "m-2", "sent")
        val clientBill = addBill(client, "本机账单")
        host.updateExpenseShare(localDeletion, "m-2", "sent")
        host.deleteExpense(localEdit)
        host.updateExpenseShare(hostEdit, "m-2", "sent")
        val hostBill = addBill(host, "房主账单")
        host.applyGameAction(GameAction("lady_ready", "m-1")).getOrThrow()
        val next = host.state.value
        client.applyRemoteState(next, initial)

        val merged = client.state.value
        val bills = merged.expenses.associateBy { it.id }
        assertEquals(setOf(localEdit, hostEdit, clientBill, hostBill), bills.keys)
        assertEquals("sent", bills.getValue(localEdit).shares.single().status)
        assertEquals("sent", bills.getValue(hostEdit).shares.single().status)
        assertEquals(next.mp, merged.mp)
        assertEquals("m-2", merged.activeMemberId)
        assertEquals(true, merged.darkMode)
        host.addNotice("房主新通知")
        client.applyRemoteState(host.state.value, next)
        assertEquals(merged.expenses, client.state.value.expenses)
        assertEquals(host.state.value.notices, client.state.value.notices)
        assertEquals(client.state.value, DormRepository(file).state.value)
    }

    @Test
    fun concurrentPaymentsOnOneExpensePreserveEachMembersProgress() {
        val host = seededRepo(File(folder.root, "host.json"))
        val client = seededRepo(file)
        host.addExpense("AA", "水电费", 900, "m-1", listOf("m-2", "m-3", "m-4"), "")
        val initial = host.state.value
        val id = initial.expenses.single().id
        client.applyRemoteState(initial)
        client.updateExpenseShare(id, "m-2", "sent")
        client.updateExpenseShare(id, "m-2", "done")
        client.updateExpenseShare(id, "m-3", "sent")
        host.updateExpenseShare(id, "m-2", "sent")
        host.updateExpenseShare(id, "m-4", "sent")
        client.applyRemoteState(host.state.value, initial)
        client.updateExpenseShare(id, "m-2", "sent")
        val payments = client.state.value.expenses.single().shares.associate { it.memberId to it.status }
        assertEquals(mapOf("m-2" to "done", "m-3" to "sent", "m-4" to "sent"), payments)
    }

    @Test
    fun openMealsMergeSeparateDinersAndHostBillingClosesLocalDraft() {
        val host = seededRepo(File(folder.root, "host.json"))
        val client = seededRepo(file)
        val id = host.createMealOrder("午饭", "").id
        host.upsertMealDish(id, "m-1", "米饭", "")
        val initial = host.state.value
        client.applyRemoteState(initial)
        host.upsertMealDish(id, "m-2", "面", "")
        client.upsertMealDish(id, "m-3", "粥", "")
        val open = host.state.value
        client.applyRemoteState(open, initial)
        assertEquals(setOf("m-1", "m-2", "m-3"), client.state.value.mealOrders.single().items.map { it.memberId }.toSet())
        client.upsertMealDish(id, "m-1", "另点一份", "")
        host.closeMealOrder(id)
        host.billMealOrder(id, mapOf("m-1" to 800L, "m-2" to 1200L), 200, 100)
        client.applyRemoteState(host.state.value, open)
        client.billMealOrder(id, emptyMap(), 0, 0)
        assertEquals("billed", client.state.value.mealOrders.single().phase)
        assertEquals(host.state.value.mealOrders.single(), client.state.value.mealOrders.single())
    }

    @Test
    fun gameResponseMatchesPublishedRevisionEvenIfClockMovesBackwards() {
        val repo = seededRepo(file)
        val olderSnapshot = repo.exportJson()
        val future = System.currentTimeMillis() + 60_000
        repo.applyRemoteState(repo.state.value.copy(updatedAt = future))
        val response = repo.applyGameAction(GameAction("lady_ready", "m-1")).getOrThrow().first
        assertTrue(response.updatedAt > future)
        assertEquals(response, repo.state.value)
        assertEquals(response, DormRepository(file).state.value)
        repo.importJson(olderSnapshot).getOrThrow()
        assertTrue(repo.state.value.updatedAt > response.updatedAt)
        assertEquals(repo.state.value, DormRepository(file).state.value)
    }

    @Test
    fun startupRecoversCompleteTempSnapshotWhenMainFileIsUnreadable() {
        val repo = seededRepo(file)
        repo.renameDorm("保存到临时文件")
        val expected = repo.state.value
        val tmp = File(folder.root, "dorm.json.tmp")
        file.copyTo(tmp)
        file.writeText("{")
        assertEquals(expected, DormRepository(file).state.value)
        assertFalse(tmp.exists())
        assertEquals(expected, DormRepository(file).state.value)
    }

    @Test
    fun emptyObjectAndDamagedTempAreRetainedBeforeSavingNewChanges() {
        file.writeText("{}")
        File(folder.root, "dorm.json.tmp").writeText("{unfinished")
        val repo = DormRepository(file)
        assertFalse(repo.state.value.onboarded)
        assertTrue(repo.state.value.members.isEmpty())
        assertNull(repo.setupDorm("恢复后", "室长"))
        val damaged = folder.root.listFiles().orEmpty().filter { it.extension == "unreadable" }
        assertEquals(setOf("{}", "{unfinished"), damaged.map { it.readText() }.toSet())
        assertEquals("恢复后", DormRepository(file).state.value.dormName)
    }

    @Test
    fun failedReplacementRetainsLastFileAndReportsFailure() = runBlocking {
        val repo = seededRepo(file)
        repo.renameDorm("已保存")
        val saved = repo.state.value
        assertTrue(File(folder.root, "dorm.json.tmp").mkdir())
        assertTrue(repo.applyGameAction(GameAction("lady_ready", "m-1")).isFailure)
        assertEquals(saved, repo.state.value)
        withTimeout(2000L) { repo.saveFailures.first() }
        repo.renameDorm("等待重试")
        assertEquals("等待重试", repo.state.value.dormName)
        assertEquals(saved, DormRepository(file).state.value)
    }

    @Test
    fun simultaneousChangesKeepAllEntriesInMemoryAndOnDisk() {
        val repo = seededRepo(file)
        val pool = Executors.newFixedThreadPool(4)
        val go = CountDownLatch(1)
        try {
            val writes = (1..16).map { n ->
                pool.submit {
                    go.await()
                    repo.addAnonymousPost("并发记录", "记录$n")
                }
            }
            go.countDown()
            writes.forEach { it.get() }
            assertEquals(16, repo.state.value.anonymousPosts.size)
            assertEquals(repo.state.value, DormRepository(file).state.value)
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun billingTwicePreservesReceivedPaymentAndAwardsMeritOnce() {
        val repo = seededRepo(file)
        val initialMerit = repo.state.value.members.first().merit
        val order = repo.createMealOrder("午饭", "")
        repo.upsertMealDish(order.id, "m-2", "面", "")
        repo.closeMealOrder(order.id)
        repo.billMealOrder(order.id, mapOf("m-2" to 800L), 0, 0)
        repo.updateMealPayment(order.id, "m-2", "sent")
        repo.updateMealPayment(order.id, "m-2", "done")
        repo.billMealOrder(order.id, mapOf("m-2" to 500L), 0, 0)
        assertEquals(800L, repo.state.value.mealOrders.single().totalCents)
        assertEquals("done", repo.state.value.mealOrders.single().items.single().payment)
        assertEquals(initialMerit + 5, repo.state.value.members.first().merit)
    }

    @Test
    fun staleDrawActionsCannotAwardPointsOrSpendShieldsTwice() {
        val repo = seededRepo(file)
        val round = repo.runFairDraw("跑腿", 1, false, listOf("m-1", "m-2"), emptyMap()).getOrThrow()
        val winner = round.winnerIds.single()
        val other = round.entrantIds.first { it != winner }
        assertEquals(0, repo.updateDrawTask(round.id, other, "done"))
        assertEquals(round.rewardMerit, repo.updateDrawTask(round.id, winner, "done"))
        repo.updateDrawTask(round.id, winner, "accepted")
        assertEquals(0, repo.updateDrawTask(round.id, winner, "done"))
        assertNotNull(repo.useShieldOnDraw(round.id, "m-1"))
        assertEquals(listOf(winner), repo.state.value.drawRounds.single().winnerIds)
    }

    @Test
    fun unchangedOrInvalidQuietHoursKeepExistingConfirmations() {
        val repo = seededRepo(file)
        val before = repo.state.value.quietRule
        assertNotNull(repo.saveQuietRule(before.start, before.end))
        assertNotNull(repo.saveQuietRule("25:01", ""))
        assertNotNull(repo.saveQuietRule("12:00", "12:00"))
        assertEquals(before, repo.state.value.quietRule)
        assertNull(repo.saveQuietRule("22:45", "06:30"))
        assertEquals(listOf("m-1"), repo.state.value.quietRule.confirmedIds)
    }
}
