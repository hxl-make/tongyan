package com.tongyan.app.data

import android.content.Context
import com.tongyan.app.domain.DormLogic
import com.tongyan.app.domain.MultiplayerEngine
import com.tongyan.app.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class DormRepository(private val file: File) {

    constructor(context: Context) : this(File(context.filesDir, "dorm_state.json"))
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private var savedOwnDorm: DormState? = null
    private var activeGuestId: String? = null

    private val _inGuestMode = MutableStateFlow(false)
    val inGuestMode: StateFlow<Boolean> = _inGuestMode.asStateFlow()

    private val _state = MutableStateFlow(loadInitial())
    val state: StateFlow<DormState> = _state.asStateFlow()

    private fun loadInitial(): DormState {
        return runCatching {
            if (file.isFile) {
                val parsed = json.decodeFromString<DormState>(file.readText())
                if (parsed.members.isNotEmpty()) parsed else defaultSeedState()
            } else {
                defaultSeedState()
            }
        }.getOrElse { defaultSeedState() }
    }

    private fun defaultSeedState(): DormState {
        val m1 = Roommate(id = "m-1", name = "小禾", statusId = "in_dorm", merit = 40, shields = 1)
        val m2 = Roommate(id = "m-2", name = "阿远", statusId = "canteen", merit = 25, shields = 0)
        val m3 = Roommate(id = "m-3", name = "陈晨", statusId = "library", merit = 20, shields = 0)
        val m4 = Roommate(id = "m-4", name = "小满", statusId = "headphones", merit = 20, shields = 0)
        val members = listOf(m1, m2, m3, m4)
        return DormState(
            onboarded = true,
            dormName = "6栋402",
            activeMemberId = m1.id,
            members = members,
            chores = ChoreState(rotation = members.map { it.id }),
            quietRule = QuietRule(start = "23:30", end = "07:00", confirmedIds = listOf(m1.id, m2.id)),
            sharedItems = listOf(
                SharedItem(name = "大功率吹风机", note = "靠门桌角", ownerId = m1.id, ownerName = m1.name),
                SharedItem(name = "十字螺丝刀/工具盒", note = "阳台柜子", ownerId = m2.id, ownerName = m2.name),
            ),
        )
    }

    private fun persist(next: DormState) {
        val stamped = next.copy(updatedAt = System.currentTimeMillis())
        _state.value = stamped
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(stamped))
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(stamped))
                tmp.delete()
            }
        }
    }

    fun exportJson(): String = json.encodeToString(_state.value)

    fun importJson(raw: String): Result<Unit> = runCatching {
        val incoming = json.decodeFromString<DormState>(raw)
        require(incoming.members.isNotEmpty()) { "对方寝室数据为空" }
        applyRemoteState(incoming)
    }

    fun enterGuestSession(remoteHostState: DormState, guestId: String) {
        if (savedOwnDorm == null) savedOwnDorm = _state.value
        activeGuestId = guestId
        _inGuestMode.value = true
        val curDark = savedOwnDorm?.darkMode ?: _state.value.darkMode
        _state.value = remoteHostState.copy(activeMemberId = guestId, darkMode = curDark, onboarded = true)
    }

    fun exitGuestSession() {
        val own = savedOwnDorm
        savedOwnDorm = null
        activeGuestId = null
        _inGuestMode.value = false
        if (own != null) {
            _state.value = own.copy(darkMode = _state.value.darkMode)
        }
    }

    fun applyRemoteState(incoming: DormState) {
        val cur = _state.value
        if (_inGuestMode.value && activeGuestId != null) {
            // Never overwrite the guest's own dorm file on disk!
            _state.value = incoming.copy(
                activeMemberId = activeGuestId!!,
                darkMode = cur.darkMode,
                onboarded = true,
            )
            return
        }
        val activeId = incoming.allGamePlayers().find { it.id == cur.activeMemberId }?.id
            ?: incoming.members.first().id
        val merged = incoming.copy(
            activeMemberId = activeId,
            darkMode = cur.darkMode,
            onboarded = true,
        )
        _state.value = merged
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(merged))
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(merged))
                tmp.delete()
            }
        }
    }

    @Synchronized
    fun registerGameGuest(name: String, fromDorm: String = "外寝好友"): Result<GameGuest> {
        val clean = name.trim().take(12)
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("请输入你的游戏昵称"))
        val cur = _state.value
        val existingMember = cur.members.find { it.name == clean }
        if (existingMember != null) {
            return Result.success(GameGuest(id = existingMember.id, name = existingMember.name, fromDorm = cur.dormName))
        }
        val existingGuest = cur.gameGuests.find { it.name == clean }
        if (existingGuest != null) return Result.success(existingGuest)
        if (cur.gameGuests.size >= MAX_GAME_GUESTS) {
            return Result.failure(IllegalStateException("本局跨寝访客已满（最多 $MAX_GAME_GUESTS 人），可由房主清理旧访客"))
        }
        val guest = GameGuest(name = clean, fromDorm = fromDorm.trim().take(16).ifEmpty { "外寝好友" })
        update { st -> st.copy(gameGuests = st.gameGuests + guest) }
        return Result.success(guest)
    }

    fun clearGameGuests() = update { st ->
        val fallbackId = if (st.members.any { it.id == st.activeMemberId }) st.activeMemberId else st.members.firstOrNull()?.id.orEmpty()
        st.copy(gameGuests = emptyList(), activeMemberId = fallbackId)
    }

    @Synchronized
    fun applyGameAction(action: GameAction): Result<Pair<DormState, String>> {
        val res = MultiplayerEngine.apply(_state.value, action)
        res.onSuccess { (next, _) -> persist(next) }
        return res
    }

    fun update(transform: (DormState) -> DormState) {
        persist(transform(_state.value))
    }

    fun toggleDarkMode() = update { st ->
        val next = when (st.darkMode) {
            null -> true
            true -> false
            false -> true
        }
        st.copy(darkMode = next)
    }

    fun setupDorm(dormName: String, myName: String) = update { st ->
        val me = Roommate(name = myName.trim().ifEmpty { "我" }, merit = 20)
        st.copy(
            onboarded = true,
            dormName = dormName.trim().ifEmpty { "我的寝室" },
            activeMemberId = me.id,
            members = listOf(me),
            chores = st.chores.copy(rotation = listOf(me.id), index = 0),
        )
    }

    fun renameDorm(name: String) = update { st ->
        if (name.isBlank()) st else st.copy(dormName = name.trim().take(24))
    }

    fun addMember(name: String): String? {
        val clean = name.trim().take(12)
        if (clean.isEmpty()) return "请输入室友昵称"
        val cur = _state.value
        if (cur.members.size >= MAX_DORM_MEMBERS) return "寝室最多支持 $MAX_DORM_MEMBERS 位成员"
        if (cur.members.any { it.name == clean }) return "这个昵称已经存在"
        val added = Roommate(name = clean, merit = 20)
        update { st ->
            st.copy(
                members = st.members + added,
                chores = st.chores.copy(rotation = st.chores.rotation + added.id),
            )
        }
        return null
    }

    fun switchActiveMember(memberId: String) = update { st ->
        if (st.allGamePlayers().any { it.id == memberId }) st.copy(activeMemberId = memberId) else st
    }

    fun setMyStatus(statusId: String, note: String = "") = update { st ->
        st.copy(
            members = st.members.map {
                if (it.id == st.activeMemberId) it.copy(statusId = statusId, statusNote = note.trim().take(20)) else it
            },
        )
    }

    // ===== Meals =====

    fun createMealOrder(title: String, deadlineLabel: String): MealOrder {
        val st = _state.value
        val me = st.members.find { it.id == st.activeMemberId } ?: st.members.first()
        val order = MealOrder(
            title = title.trim().take(32),
            ownerId = me.id,
            ownerName = me.name,
            deadlineLabel = deadlineLabel.trim().ifEmpty { "20 分钟后" },
        )
        update { it.copy(mealOrders = listOf(order) + it.mealOrders) }
        return order
    }

    fun upsertMealDish(orderId: String, memberId: String, dish: String, note: String) = update { st ->
        val member = st.members.find { it.id == memberId } ?: return@update st
        st.copy(
            mealOrders = st.mealOrders.map { o ->
                if (o.id != orderId || o.phase != "open") o
                else {
                    val exists = o.items.any { it.memberId == memberId }
                    val newItem = MealItem(memberId = member.id, memberName = member.name, dish = dish.trim(), note = note.trim())
                    val nextItems = if (exists) o.items.map { if (it.memberId == memberId) newItem else it } else o.items + newItem
                    o.copy(items = nextItems)
                }
            },
        )
    }

    fun closeMealOrder(orderId: String) = update { st ->
        st.copy(mealOrders = st.mealOrders.map { if (it.id == orderId && it.phase == "open") it.copy(phase = "buying") else it })
    }

    fun billMealOrder(orderId: String, itemGoods: Map<String, Long>, discountCents: Long, deliveryCents: Long) = update { st ->
        var ownerBonusId: String? = null
        val updatedOrders = st.mealOrders.map { o ->
            if (o.id != orderId) o
            else {
                val goodsList = o.items.map { itemGoods[it.memberId] ?: 0L }
                val sumGoods = goodsList.sum()
                val safeDiscount = discountCents.coerceIn(0L, sumGoods)
                val safeDelivery = if (sumGoods > 0) deliveryCents.coerceAtLeast(0L) else 0L
                val discShares = DormLogic.allocateProportionally(goodsList, safeDiscount)
                val delivShares = DormLogic.allocateProportionally(goodsList, safeDelivery)
                val billedItems = o.items.mapIndexed { idx, it ->
                    val g = goodsList[idx]
                    val fin = if (g > 0L) g - discShares[idx] + delivShares[idx] else 0L
                    it.copy(
                        bought = g > 0L,
                        goodsCents = g,
                        discountCents = discShares[idx],
                        deliveryCents = delivShares[idx],
                        finalCents = fin,
                        payment = if (fin > 0L && it.memberId != o.ownerId) "due" else "self",
                    )
                }
                if (sumGoods > 0L) ownerBonusId = o.ownerId
                o.copy(
                    phase = "billed",
                    discountCents = safeDiscount,
                    deliveryCents = safeDelivery,
                    totalCents = sumGoods - safeDiscount + safeDelivery,
                    items = billedItems,
                )
            }
        }
        val nextMembers = if (ownerBonusId != null) {
            st.members.map { if (it.id == ownerBonusId) it.copy(merit = it.merit + 5) else it }
        } else st.members
        st.copy(mealOrders = updatedOrders, members = nextMembers)
    }

    fun updateMealPayment(orderId: String, memberId: String, nextStatus: String) = update { st ->
        st.copy(
            mealOrders = st.mealOrders.map { o ->
                if (o.id != orderId) o
                else o.copy(items = o.items.map { if (it.memberId == memberId) it.copy(payment = nextStatus) else it })
            },
        )
    }

    // ===== Shared AA Expenses =====

    fun addExpense(title: String, category: String, totalCents: Long, payerId: String, participantIds: List<String>, note: String) = update { st ->
        val payer = st.members.find { it.id == payerId } ?: return@update st
        val validIds = participantIds.filter { id -> st.members.any { it.id == id } }.distinct()
        if (validIds.isEmpty() || totalCents <= 0L) return@update st
        val parts = DormLogic.equalSplit(totalCents, validIds.size)
        val shares = validIds.mapIndexed { idx, id ->
            val m = st.members.first { it.id == id }
            ExpenseShare(
                memberId = id,
                memberName = m.name,
                cents = parts[idx],
                status = if (id == payerId || parts[idx] == 0L) "self" else "due",
            )
        }
        val exp = SharedExpense(
            title = title.trim().take(36),
            category = category,
            payerId = payer.id,
            payerName = payer.name,
            totalCents = totalCents,
            note = note.trim().take(60),
            shares = shares,
        )
        st.copy(expenses = listOf(exp) + st.expenses)
    }

    fun updateExpenseShare(expenseId: String, memberId: String, nextStatus: String) = update { st ->
        st.copy(
            expenses = st.expenses.map { e ->
                if (e.id != expenseId) e
                else e.copy(shares = e.shares.map { if (it.memberId == memberId) it.copy(status = nextStatus) else it })
            },
        )
    }

    fun deleteExpense(expenseId: String) = update { st ->
        st.copy(expenses = st.expenses.filterNot { it.id == expenseId })
    }

    // ===== Community: Health, Chores, Quiet, Soft Reminders, AC, Items, Notices =====

    fun reportHealthLow(areaId: String) = update { st ->
        st.copy(healthAreas = st.healthAreas.map { if (it.id == areaId) it.copy(penalty = (it.penalty + 35).coerceAtMost(100)) else it })
    }

    fun cleanHealthArea(areaId: String): Int {
        val st = _state.value
        val me = st.members.find { it.id == st.activeMemberId } ?: return 0
        val area = st.healthAreas.find { it.id == areaId } ?: return 0
        val earned = if (DormLogic.computeHealthHp(area) <= 85) area.merit else 0
        update { cur ->
            cur.copy(
                healthAreas = cur.healthAreas.map {
                    if (it.id == areaId) it.copy(updatedAt = System.currentTimeMillis(), penalty = 0, lastByName = me.name) else it
                },
                members = cur.members.map {
                    if (it.id == me.id) it.copy(merit = it.merit + earned) else it
                },
            )
        }
        return earned
    }

    fun completeChore(): Int {
        val st = _state.value
        val me = st.members.find { it.id == st.activeMemberId } ?: return 0
        val rot = st.chores.rotation.ifEmpty { st.members.map { it.id } }
        val curIdx = ((st.chores.index % rot.size) + rot.size) % rot.size
        val assignedId = rot[curIdx]
        val assignedName = st.members.find { it.id == assignedId }?.name ?: ""
        val earned = if (me.id != assignedId) 20 else 15
        val log = ChoreLog(byName = me.name, helpedName = if (me.id != assignedId) assignedName else "")
        update { cur ->
            cur.copy(
                chores = cur.chores.copy(
                    rotation = rot,
                    index = (curIdx + 1) % rot.size,
                    logs = (listOf(log) + cur.chores.logs).take(15),
                ),
                members = cur.members.map { if (it.id == me.id) it.copy(merit = it.merit + earned) else it },
            )
        }
        return earned
    }

    fun swapChoreWith(targetId: String) = update { st ->
        val rot = st.chores.rotation.ifEmpty { st.members.map { it.id } }.toMutableList()
        val i = rot.indexOf(st.activeMemberId)
        val j = rot.indexOf(targetId)
        if (i < 0 || j < 0 || i == j) return@update st
        val tmp = rot[i]
        rot[i] = rot[j]
        rot[j] = tmp
        st.copy(chores = st.chores.copy(rotation = rot))
    }

    fun saveQuietRule(start: String, end: String) = update { st ->
        st.copy(quietRule = QuietRule(start = start, end = end, confirmedIds = listOf(st.activeMemberId)))
    }

    fun confirmQuietRule() = update { st ->
        val ids = (st.quietRule.confirmedIds + st.activeMemberId).distinct()
        st.copy(quietRule = st.quietRule.copy(confirmedIds = ids))
    }

    fun sendSoftReminder(tpl: ReminderTemplate) = update { st ->
        val item = SoftReminder(templateId = tpl.id, icon = tpl.icon, title = tpl.title, text = tpl.text)
        st.copy(reminders = (listOf(item) + st.reminders).take(8))
    }

    fun voteAc(minTemp: Int, maxTemp: Int) = update { st ->
        val me = st.members.find { it.id == st.activeMemberId } ?: return@update st
        val next = st.acVotes.filterNot { it.memberId == me.id } + AcVote(me.id, me.name, minTemp, maxTemp)
        st.copy(acVotes = next)
    }

    fun clearAcVotes() = update { it.copy(acVotes = emptyList()) }

    fun addSharedItem(name: String, note: String) = update { st ->
        val me = st.members.find { it.id == st.activeMemberId } ?: return@update st
        val item = SharedItem(name = name.trim().take(24), note = note.trim().take(36), ownerId = me.id, ownerName = me.name)
        st.copy(sharedItems = listOf(item) + st.sharedItems)
    }

    fun toggleBorrowItem(itemId: String) = update { st ->
        val me = st.members.find { it.id == st.activeMemberId } ?: return@update st
        st.copy(
            sharedItems = st.sharedItems.map { item ->
                if (item.id != itemId) item
                else if (item.borrowerId == null) item.copy(borrowerId = me.id, borrowerName = me.name)
                else item.copy(borrowerId = null, borrowerName = "")
            },
        )
    }

    fun removeSharedItem(itemId: String) = update { st ->
        st.copy(sharedItems = st.sharedItems.filterNot { it.id == itemId })
    }

    fun addNotice(text: String) = update { st ->
        val me = st.members.find { it.id == st.activeMemberId } ?: return@update st
        val n = DormNotice(text = text.trim().take(80), authorName = me.name)
        st.copy(notices = (listOf(n) + st.notices).take(8))
    }

    fun removeNotice(id: String) = update { st ->
        st.copy(notices = st.notices.filterNot { it.id == id })
    }

    // ===== Anonymous Dorm Treehole Wall (No author identity stored!) =====

    fun addAnonymousPost(tag: String, text: String): String? {
        val clean = text.trim().take(120)
        if (clean.isEmpty()) return "写点想匿名说的话吧"
        val post = AnonymousPost(
            tag = tag,
            alias = ANON_ALIASES.random(),
            text = clean,
        )
        update { st -> st.copy(anonymousPosts = (listOf(post) + st.anonymousPosts).take(30)) }
        return null
    }

    fun reactAnonymousPost(postId: String, kind: String) = update { st ->
        st.copy(
            anonymousPosts = st.anonymousPosts.map { p ->
                if (p.id != postId) p
                else if (kind == "hug") p.copy(hugs = p.hugs + 1)
                else p.copy(acks = p.acks + 1)
            },
        )
    }

    fun deleteAnonymousPost(postId: String) = update { st ->
        st.copy(anonymousPosts = st.anonymousPosts.filterNot { it.id == postId })
    }

    // ===== Merit, Shields & 「天选打工人」 Fair Draw =====

    fun buyShield(): String? {
        val st = _state.value
        val me = st.members.find { it.id == st.activeMemberId } ?: return "未找到当前成员"
        if (me.merit < DormLogic.SHIELD_COST) return "功德分不足（需 ${DormLogic.SHIELD_COST} 分）"
        update { cur ->
            cur.copy(
                members = cur.members.map {
                    if (it.id == me.id) it.copy(merit = it.merit - DormLogic.SHIELD_COST, shields = it.shields + 1) else it
                },
            )
        }
        return null
    }

    fun runFairDraw(
        activityName: String,
        count: Int,
        fairMode: Boolean,
        entrantIds: List<String>,
        excuses: Map<String, String>,
    ): Result<DrawRound> {
        val st = _state.value
        val valid = entrantIds.filter { id -> st.members.any { it.id == id } }.distinct()
        val need = maxOf(2, count)
        if (valid.size < need) return Result.failure(IllegalArgumentException("至少需要 $need 位候选室友"))
        val weights = DormLogic.computeFairWeights(valid, st.drawRounds, fairMode)
        val winners = DormLogic.weightedSample(valid, weights, count.coerceIn(1, valid.size))
        val meName = st.members.find { it.id == st.activeMemberId }?.name ?: "室友"
        val round = DrawRound(
            name = activityName.trim().take(36),
            fairMode = fairMode,
            count = winners.size,
            creatorName = meName,
            entrantIds = valid,
            excuses = excuses,
            winnerIds = winners,
            taskStatuses = winners.associateWith { "offered" },
        )
        update { cur -> cur.copy(drawRounds = (listOf(round) + cur.drawRounds).take(20)) }
        return Result.success(round)
    }

    fun useShieldOnDraw(roundId: String, winnerId: String): String? {
        val st = _state.value
        val round = st.drawRounds.find { it.id == roundId } ?: return "找不到抽签记录"
        val member = st.members.find { it.id == winnerId } ?: return "找不到成员"
        if (member.shields < 1) return "${member.name} 当前没有免死金牌"
        val remaining = round.entrantIds.filterNot { it in round.winnerIds }
        if (remaining.isEmpty()) return "没有其他候选室友可供替补"
        val weights = DormLogic.computeFairWeights(remaining, st.drawRounds, round.fairMode)
        val replacement = DormLogic.weightedSample(remaining, weights, 1).first()
        val repName = st.members.find { it.id == replacement }?.name ?: "室友"
        val log = ShieldLog(byName = member.name, replacementName = repName)

        update { cur ->
            cur.copy(
                members = cur.members.map { if (it.id == member.id) it.copy(shields = it.shields - 1) else it },
                drawRounds = cur.drawRounds.map { r ->
                    if (r.id != roundId) r
                    else {
                        val nextWinners = r.winnerIds.filterNot { it == winnerId } + replacement
                        val nextTasks = r.taskStatuses.toMutableMap().apply {
                            remove(winnerId)
                            put(replacement, "offered")
                        }
                        r.copy(winnerIds = nextWinners, taskStatuses = nextTasks, shieldLogs = r.shieldLogs + log)
                    }
                },
            )
        }
        return null
    }

    fun updateDrawTask(roundId: String, winnerId: String, nextStatus: String): Int {
        var earned = 0
        update { cur ->
            val round = cur.drawRounds.find { it.id == roundId } ?: return@update cur
            val prev = round.taskStatuses[winnerId] ?: "offered"
            if (nextStatus == "done" && prev != "done") earned = round.rewardMerit
            cur.copy(
                drawRounds = cur.drawRounds.map { r ->
                    if (r.id != roundId) r
                    else r.copy(taskStatuses = r.taskStatuses + (winnerId to nextStatus))
                },
                members = if (earned > 0) cur.members.map { if (it.id == winnerId) it.copy(merit = it.merit + earned) else it } else cur.members,
            )
        }
        return earned
    }

    fun saveLadyRule(rank: String, title: String, desc: String) = update { st ->
        val next = st.ladyRules.toMutableMap()
        next[rank] = LadyRuleItem(rank, title.trim().take(16), desc.trim().take(80))
        st.copy(ladyRules = next)
    }

    fun recordGame(gameName: String, summary: String) = update { st ->
        val rec = GameRecord(gameName = gameName, summary = summary)
        st.copy(
            gameHistory = (listOf(rec) + st.gameHistory).take(20),
            members = st.members.map { if (it.id == st.activeMemberId) it.copy(merit = it.merit + 5) else it },
        )
    }
}
