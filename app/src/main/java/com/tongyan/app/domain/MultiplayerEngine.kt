package com.tongyan.app.domain

import com.tongyan.app.model.*
import kotlin.random.Random

/**
 * Authoritative multiplayer state reducer with:
 * - Honor-of-Kings style ALL-READY lobby confirmation for every multiplayer game
 * - Strict per-player turn & identity enforcement
 * - True zero-author anonymity for Anonymous Question Box & Anonymous Prompts
 */
object MultiplayerEngine {

    val UNDERCOVER_PAIRS = listOf(
        "奶茶" to "咖啡",
        "食堂糖醋里脊" to "锅包肉",
        "早八课" to "体育课",
        "微信" to "QQ",
        "火锅" to "麻辣烫",
        "空调" to "电风扇",
        "电动牙刷" to "普通牙刷",
        "寝室群" to "班级群",
        "高数" to "线代",
        "螺蛳粉" to "酸辣粉",
        "共享单车" to "电动车",
        "蓝牙耳机" to "头戴耳机",
        "西瓜" to "哈密瓜",
        "外卖" to "跑腿",
    )

    val MOST_LIKELY_PROMPTS = listOf(
        "谁最可能早八前 5 分钟才睁开眼睛？",
        "谁最可能毕业后第一个实现财务自由？",
        "谁最可能半夜一点点烧烤诱惑全寝室？",
        "谁最可能在恋爱后秒变“重色轻友”？",
        "谁最可能一边喊“我要减肥”一边点奶茶？",
        "谁最可能去超市只买水结果拎回两大袋零食？",
        "谁最可能把闹钟叫醒全寝室唯独叫不醒自己？",
        "谁最可能十年后依然负责组织寝室聚会？",
    )

    private val NAMED_CARD_TEMPLATES = listOf(
        "{A} 用一句话夸夸 {B}，如果笑场了就受罚！",
        "{A} 和 {B} 猜拳三局两胜，输的人接受本轮惩罚！",
        "全场投票：{A} 和 {B} 谁最容易在早八迟到？票多者受罚！",
        "{A} 模仿 {B} 平时在寝室最常说的一句口头禅。",
        "{A} 说出手机里最近拍的一张照片是什么，不想说就受罚。",
        "{B} 指定 {A} 给下一位室友发一个搞笑表情包。",
        "如果明天突然放假一天，{A} 最可能去干嘛？答错让 {B} 罚一口。",
        "{A} 闭眼数 5 秒并喊停，误差超过 1 秒受罚！",
    )

    private val NEVER_HAVE_I = listOf(
        "我从来没有在早八课上睡着超过半节课。",
        "我从来没有点外卖凑满减结果吃不完。",
        "我从来没有忘带校园卡/钥匙被锁在寝室门外。",
        "我从来没有在熄灯后说“再玩五分钟”结果熬到两点。",
        "我从来没有考试前一天晚上才开始通宵预习。",
        "我从来没有在寝室偷偷吃泡面被香味出卖。",
        "我从来没有把闹钟按掉五个还没起床。",
        "我从来没有在图书馆占座结果去睡了一觉。",
    )

    private val TRUTH_OR_DARE = listOf(
        "【真心话】大学以来最后悔没早点做的一件事是什么？",
        "【真心话】寝室里你觉得谁最适合当以后婚礼的伴郎/伴娘？",
        "【真心话】你手机里使用时长最长的一个 App 是什么？",
        "【真心话】最近一次偷偷 emo 是因为什么？",
        "【大冒险】用播音腔深情朗读上一条微信聊天记录。",
        "【大冒险】原地单脚站立坚持 15 秒并背诵寝室门牌号。",
        "【大冒险】给右边室友倒满水/饮料并鞠躬说“老板请用茶”。",
        "【大冒险】用家乡话或夹子音说一句“明天早八我一定起”。",
    )

    private fun nameOf(state: DormState, id: String): String = state.playerNameOf(id)

    private fun hasPlayer(state: DormState, id: String): Boolean = state.allGamePlayers().any { it.id == id }

    private fun penaltyOf(name: String): PenaltyMode =
        PenaltyMode.entries.find { it.name == name } ?: PenaltyMode.TIPSY

    private fun appendHistory(state: DormState, gameName: String, summary: String): DormState {
        val rec = GameRecord(gameName = gameName, summary = summary)
        return state.copy(gameHistory = (listOf(rec) + state.gameHistory).take(20))
    }

    private fun validateAllReady(
        state: DormState,
        gameName: String,
        joined: List<String>,
        ready: List<String>,
        minPlayers: Int,
    ): String? {
        if (joined.size < minPlayers) return "$gameName 至少需要 $minPlayers 位室友入座并各自确认准备！"
        val missing = joined.filterNot { it in ready }
        if (missing.isNotEmpty()) {
            val names = missing.joinToString("、") { nameOf(state, it) }
            return "等待 $names 在各自手机上点击「确认准备」！"
        }
        return null
    }

    /** Older saves could clear the guest registry without releasing those players' seats. */
    fun recoverOrphanedSeats(state: DormState): DormState {
        val rooms = state.mp
        val players = state.allGamePlayers().map { it.id }.toSet()
        val orphanIds = (rooms.lady.playerIds + rooms.zjh.joinedIds + rooms.undercover.joinedIds +
            rooms.roulette.playerIds + rooms.roulette.minePlayerIds + rooms.bomb.playerIds +
            rooms.dice.dice789PlayerIds).toSet() - players
        if (orphanIds.isEmpty()) return state
        val member = state.members.firstOrNull() ?: return state
        var restored = state
        fun resetIfMissing(game: String, phase: String, required: List<String>) {
            if (phase == "playing" && required.any { it in orphanIds }) {
                restored = apply(restored, GameAction("${game}_reset", member.id)).getOrThrow().first
            }
        }
        resetIfMissing("lady", rooms.lady.phase, rooms.lady.playerIds)
        resetIfMissing("zjh", rooms.zjh.phase, rooms.zjh.players.filterNot { it.folded }.map { it.memberId })
        resetIfMissing("uc", rooms.undercover.phase, rooms.undercover.joinedIds - rooms.undercover.eliminatedIds.toSet())
        resetIfMissing("rl", rooms.roulette.phase, rooms.roulette.playerIds)
        resetIfMissing("mine", rooms.roulette.minePhase, rooms.roulette.minePlayerIds)
        resetIfMissing("bomb", rooms.bomb.phase, rooms.bomb.playerIds)
        return restored.copy(mp = restored.mp.withoutGuests(orphanIds))
    }

    fun apply(state: DormState, action: GameAction, rng: Random = Random.Default): Result<Pair<DormState, String>> {
        val actor = state.allGamePlayers().find { it.id == action.actorId }
            ?: return Result.failure(IllegalArgumentException("未找到当前玩家身份，请先选择昵称或扫码加入"))
        val mp = state.mp

        return when (action.type) {
            // ==================== 1. 小姐牌 (>=2 & All Ready) ====================
            "lady_rule" -> {
                if (actor.isGuest) return Result.failure(IllegalStateException("只有本寝室成员可以修改牌规"))
                val rank = PokerEngine.RANKS.getOrNull(action.n1) ?: return Result.failure(IllegalArgumentException("请选择有效点数"))
                val title = action.p1.trim().take(16)
                if (title.isEmpty()) return Result.failure(IllegalArgumentException("请填写规则标题"))
                val rule = LadyRuleItem(rank, title, action.p2.trim().take(80))
                Result.success(state.copy(ladyRules = state.ladyRules + (rank to rule)) to "已保存 $rank 的牌规")
            }
            "lady_penalty" -> Result.success(state.copy(mp = mp.copy(lady = mp.lady.copy(penalty = penaltyOf(action.p1).name))) to "已切换惩罚模式")
            "lady_join" -> {
                val room = mp.lady
                if (room.phase == "playing") return Result.failure(IllegalStateException("本局正在进行中，等待本局结束后加入"))
                val nextIds = (room.playerIds + actor.id).distinct()
                Result.success(state.copy(mp = mp.copy(lady = room.copy(playerIds = nextIds))) to "${actor.name} 已进入小姐牌房间（待准备）")
            }
            "lady_ready" -> {
                val room = mp.lady
                if (room.phase == "playing") return Result.failure(IllegalStateException("本局已开始"))
                val nextIds = (room.playerIds + actor.id).distinct()
                val already = actor.id in room.readyIds
                val nextReady = if (already) room.readyIds - actor.id else (room.readyIds + actor.id).distinct()
                Result.success(
                    state.copy(mp = mp.copy(lady = room.copy(playerIds = nextIds, readyIds = nextReady))) to
                        if (already) "${actor.name} 取消了准备" else "✅ ${actor.name} 已准备（${nextReady.size}/${nextIds.size}）",
                )
            }
            "lady_leave" -> {
                val room = mp.lady
                if (room.phase == "playing") return Result.failure(IllegalStateException("对局中无法退出，可先重置回大厅"))
                Result.success(state.copy(mp = mp.copy(lady = room.copy(playerIds = room.playerIds - actor.id, readyIds = room.readyIds - actor.id))) to "${actor.name} 已退出房间")
            }
            "lady_start" -> {
                val room = mp.lady
                if (room.phase == "playing") return Result.failure(IllegalStateException("牌局已经开始"))
                val valid = room.playerIds.filter { hasPlayer(state, it) }
                validateAllReady(state, "小姐牌", valid, room.readyIds, 2)?.let { return Result.failure(IllegalStateException(it)) }
                val shuffled = PokerEngine.shuffledDeck(rng).map { CardDto.from(it) }
                val started = room.copy(
                    phase = "playing",
                    playerIds = valid,
                    deck = shuffled,
                    turnIndex = 0,
                    lastCard = null,
                    lastDrawerId = "",
                    lastDrawerName = "",
                    ladyHolderName = "暂无",
                    toiletHolderName = "暂无",
                    crazyHolderName = "暂无",
                    kingCount = 0,
                    drawCount = 0,
                )
                Result.success(state.copy(mp = mp.copy(lady = started)) to "全员就绪洗牌完成！请 ${nameOf(state, valid.first())} 翻第 1 张牌")
            }
            "lady_draw" -> {
                val room = mp.lady
                if (room.phase != "playing") return Result.failure(IllegalStateException("牌局尚未开始，请全员确认准备后开局"))
                val turnId = room.currentTurnId() ?: return Result.failure(IllegalStateException("牌桌暂无玩家"))
                if (turnId != actor.id) {
                    return Result.failure(IllegalStateException("当前轮到 ${nameOf(state, turnId)} 在 TA 自己手机上抽牌，不能代抽！"))
                }
                if (room.deck.isEmpty()) {
                    return Result.success(state.copy(mp = mp.copy(lady = room.copy(phase = "finished"))) to "52 张牌已全部抽完！")
                }
                val drawn = room.deck.first()
                val rest = room.deck.drop(1)
                val nextTurn = (room.turnIndex + 1) % room.playerIds.size
                val nextKings = if (drawn.rank == "K") (room.kingCount + 1).coerceAtMost(4) else room.kingCount
                val updated = room.copy(
                    phase = if (rest.isEmpty()) "finished" else "playing",
                    deck = rest,
                    turnIndex = nextTurn,
                    lastCard = drawn,
                    lastDrawerId = actor.id,
                    lastDrawerName = actor.name,
                    ladyHolderName = if (drawn.rank == "2") actor.name else room.ladyHolderName,
                    toiletHolderName = if (drawn.rank == "8") actor.name else room.toiletHolderName,
                    crazyHolderName = if (drawn.rank == "10") actor.name else room.crazyHolderName,
                    kingCount = nextKings,
                    drawCount = room.drawCount + 1,
                )
                var nextState = state.copy(mp = mp.copy(lady = updated))
                if (drawn.rank == "K" && nextKings == 4) {
                    nextState = appendHistory(nextState, "小姐牌", "${actor.name} 抽到第 4 张 K，喜提公杯一锅端！")
                }
                val ruleTitle = state.ladyRules[drawn.rank]?.title ?: drawn.rank
                Result.success(nextState to "${actor.name} 翻出 ${drawn.symbol}${drawn.rank} · $ruleTitle")
            }
            "lady_reset" -> {
                val room = mp.lady.copy(
                    phase = "lobby",
                    readyIds = emptyList(),
                    deck = emptyList(),
                    turnIndex = 0,
                    lastCard = null,
                    lastDrawerId = "",
                    lastDrawerName = "",
                    ladyHolderName = "暂无",
                    toiletHolderName = "暂无",
                    crazyHolderName = "暂无",
                    kingCount = 0,
                    drawCount = 0,
                )
                Result.success(state.copy(mp = mp.copy(lady = room)) to "已回到准备大厅，请各位室友重新确认准备")
            }

            // ==================== 2. 趣味炸金花 (>=2 & All Ready) ====================
            "zjh_penalty" -> Result.success(state.copy(mp = mp.copy(zjh = mp.zjh.copy(penalty = penaltyOf(action.p1).name))) to "已切换惩罚模式")
            "zjh_rule235" -> Result.success(state.copy(mp = mp.copy(zjh = mp.zjh.copy(rule235 = action.b1))) to "已更新 235 压豹子规则")
            "zjh_join" -> {
                val room = mp.zjh
                if (room.phase == "playing") return Result.failure(IllegalStateException("牌局进行中，请等本局结束"))
                val nextIds = (room.joinedIds + actor.id).distinct()
                Result.success(state.copy(mp = mp.copy(zjh = room.copy(joinedIds = nextIds))) to "${actor.name} 已进入炸金花房间（待准备）")
            }
            "zjh_ready" -> {
                val room = mp.zjh
                if (room.phase == "playing") return Result.failure(IllegalStateException("牌局进行中"))
                val nextIds = (room.joinedIds + actor.id).distinct()
                val already = actor.id in room.readyIds
                val nextReady = if (already) room.readyIds - actor.id else (room.readyIds + actor.id).distinct()
                Result.success(
                    state.copy(mp = mp.copy(zjh = room.copy(joinedIds = nextIds, readyIds = nextReady))) to
                        if (already) "${actor.name} 取消了准备" else "✅ ${actor.name} 已准备（${nextReady.size}/${nextIds.size}）",
                )
            }
            "zjh_leave" -> {
                val room = mp.zjh
                if (room.phase == "playing") return Result.failure(IllegalStateException("牌局进行中不可离座"))
                Result.success(state.copy(mp = mp.copy(zjh = room.copy(joinedIds = room.joinedIds - actor.id, readyIds = room.readyIds - actor.id))) to "${actor.name} 已退出房间")
            }
            "zjh_start" -> {
                val room = mp.zjh
                if (room.phase == "playing") return Result.failure(IllegalStateException("牌局已经开始"))
                val valid = room.joinedIds.filter { hasPlayer(state, it) }
                if (valid.size > 17) return Result.failure(IllegalStateException("一副牌 52 张，炸金花单局最多 17 人同时上桌！"))
                validateAllReady(state, "趣味炸金花", valid, room.readyIds, 2)?.let { return Result.failure(IllegalStateException(it)) }
                val deck = PokerEngine.shuffledDeck(rng).map { CardDto.from(it) }
                val seats = valid.mapIndexed { idx, id ->
                    ZjhPlayerState(
                        memberId = id,
                        name = nameOf(state, id),
                        cards = deck.subList(idx * 3, idx * 3 + 3).toList(),
                        peeked = false,
                        folded = false,
                        bet = 1,
                    )
                }
                val started = room.copy(
                    phase = "playing",
                    joinedIds = valid,
                    players = seats,
                    turnIndex = 0,
                    pot = seats.size,
                    baseBet = 1,
                    log = "全员准备就绪发牌完成！底注 1 分，轮到 ${seats.first().name} 操作。",
                    winnerText = "",
                )
                Result.success(state.copy(mp = mp.copy(zjh = started)) to "已发牌！轮到 ${seats.first().name} 操作")
            }
            "zjh_peek" -> {
                val room = mp.zjh
                if (room.phase != "playing") return Result.failure(IllegalStateException("牌局未开始"))
                val me = room.players.find { it.memberId == actor.id } ?: return Result.failure(IllegalStateException("你不在本局牌桌中"))
                if (me.folded) return Result.failure(IllegalStateException("你已弃牌"))
                val updatedPlayers = room.players.map { if (it.memberId == actor.id) it.copy(peeked = true) else it }
                val eval = PokerEngine.evaluateZjh(me.cards.map { it.toPlayingCard() }).label
                Result.success(state.copy(mp = mp.copy(zjh = room.copy(players = updatedPlayers, log = "${actor.name} 悄悄看了自己的底牌"))) to "你的底牌牌型：$eval")
            }
            "zjh_call", "zjh_raise" -> {
                val room = mp.zjh
                if (room.phase != "playing") return Result.failure(IllegalStateException("牌局未开始"))
                val cur = room.players.getOrNull(room.turnIndex) ?: return Result.failure(IllegalStateException("牌桌无玩家"))
                if (cur.memberId != actor.id) return Result.failure(IllegalStateException("当前轮到 ${cur.name} 在 TA 自己手机上操作！"))
                val isRaise = action.type == "zjh_raise"
                val nextBase = if (isRaise) (room.baseBet + 1).coerceAtMost(4) else room.baseBet
                val cost = if (cur.peeked) nextBase * 2 else nextBase
                val updatedPlayers = room.players.mapIndexed { idx, p -> if (idx == room.turnIndex) p.copy(bet = p.bet + cost) else p }
                val nextIdx = nextAliveZjhIndex(updatedPlayers, room.turnIndex)
                val verb = if (isRaise) "加注" else if (cur.peeked) "跟注" else "闷跟"
                val updated = room.copy(players = updatedPlayers, turnIndex = nextIdx, pot = room.pot + cost, baseBet = nextBase, log = "${actor.name} $verb +$cost 饮品分，轮到 ${updatedPlayers[nextIdx].name} 操作")
                Result.success(state.copy(mp = mp.copy(zjh = updated)) to "$verb +$cost 分")
            }
            "zjh_compare" -> {
                val room = mp.zjh
                if (room.phase != "playing") return Result.failure(IllegalStateException("牌局未开始"))
                val cur = room.players.getOrNull(room.turnIndex) ?: return Result.failure(IllegalStateException("牌桌无玩家"))
                if (cur.memberId != actor.id) return Result.failure(IllegalStateException("当前轮到 ${cur.name} 操作，不能越权比牌！"))
                val targetIdx = room.players.indexOfFirst { it.memberId == action.p1 && !it.folded && it.memberId != actor.id }
                if (targetIdx < 0) return Result.failure(IllegalStateException("请选择一位未弃牌的对手比牌"))
                val opp = room.players[targetIdx]
                val myCards = cur.cards.map { it.toPlayingCard() }
                val oppCards = opp.cards.map { it.toPlayingCard() }
                val cmp = PokerEngine.compareZjh(myCards, oppCards, room.rule235)
                val myEval = PokerEngine.evaluateZjh(myCards).label
                val oppEval = PokerEngine.evaluateZjh(oppCards).label
                val pen = penaltyOf(room.penalty)
                val loserIdx = if (cmp >= 0) targetIdx else room.turnIndex
                val updatedPlayers = room.players.mapIndexed { i, p -> if (i == loserIdx) p.copy(folded = true) else p }
                val alive = updatedPlayers.mapIndexedNotNull { i, p -> if (!p.folded) i else null }
                if (alive.size == 1) {
                    val w = updatedPlayers[alive.first()]
                    val winMsg = "🏆 ${w.name} 赢下本局（奖池 ${room.pot} 分）！${cur.name}($myEval) vs ${opp.name}($oppEval)，输家${pen.half}"
                    val fin = room.copy(phase = "finished", players = updatedPlayers, log = winMsg, winnerText = winMsg)
                    Result.success(appendHistory(state.copy(mp = mp.copy(zjh = fin)), "趣味炸金花", winMsg) to winMsg)
                } else {
                    val nextIdx = nextAliveZjhIndex(updatedPlayers, room.turnIndex)
                    val msg = if (cmp >= 0) "⚔️ ${cur.name} 比牌淘汰了 ${opp.name}！轮到 ${updatedPlayers[nextIdx].name}" else "💥 ${cur.name} 比牌败给 ${opp.name} 出局！轮到 ${updatedPlayers[nextIdx].name}"
                    Result.success(state.copy(mp = mp.copy(zjh = room.copy(players = updatedPlayers, turnIndex = nextIdx, log = msg))) to msg)
                }
            }
            "zjh_fold" -> {
                val room = mp.zjh
                if (room.phase != "playing") return Result.failure(IllegalStateException("牌局未开始"))
                val cur = room.players.getOrNull(room.turnIndex) ?: return Result.failure(IllegalStateException("牌桌无玩家"))
                if (cur.memberId != actor.id) return Result.failure(IllegalStateException("当前轮到 ${cur.name} 操作"))
                val pen = penaltyOf(room.penalty)
                val updatedPlayers = room.players.mapIndexed { i, p -> if (i == room.turnIndex) p.copy(folded = true) else p }
                val alive = updatedPlayers.mapIndexedNotNull { i, p -> if (!p.folded) i else null }
                if (alive.size == 1) {
                    val w = updatedPlayers[alive.first()]
                    val winMsg = "🏳️ ${cur.name} 弃牌，🏆 ${w.name} 赢下奖池（${room.pot} 分）！输家${pen.sip}"
                    val fin = room.copy(phase = "finished", players = updatedPlayers, log = winMsg, winnerText = winMsg)
                    Result.success(appendHistory(state.copy(mp = mp.copy(zjh = fin)), "趣味炸金花", winMsg) to winMsg)
                } else {
                    val nextIdx = nextAliveZjhIndex(updatedPlayers, room.turnIndex)
                    val msg = "🏳️ ${cur.name} 主动弃牌，轮到 ${updatedPlayers[nextIdx].name} 操作"
                    Result.success(state.copy(mp = mp.copy(zjh = room.copy(players = updatedPlayers, turnIndex = nextIdx, log = msg))) to msg)
                }
            }
            "zjh_showdown" -> {
                val room = mp.zjh
                if (room.phase != "playing") return Result.failure(IllegalStateException("牌局未开始"))
                val cur = room.players.getOrNull(room.turnIndex)
                if (cur?.memberId != actor.id) return Result.failure(IllegalStateException("当前轮到 ${cur?.name ?: "对手"} 才能发起摊牌"))
                val alive = room.players.filterNot { it.folded }
                var best = alive.first()
                for (p in alive.drop(1)) {
                    if (PokerEngine.compareZjh(p.cards.map { it.toPlayingCard() }, best.cards.map { it.toPlayingCard() }, room.rule235) > 0) best = p
                }
                val bestLabel = PokerEngine.evaluateZjh(best.cards.map { it.toPlayingCard() }).label
                val pen = penaltyOf(room.penalty)
                val winMsg = "🃏 全员摊牌！🏆 ${best.name}($bestLabel) 牌面最大，其余玩家${pen.half}"
                val fin = room.copy(phase = "finished", log = winMsg, winnerText = winMsg)
                Result.success(appendHistory(state.copy(mp = mp.copy(zjh = fin)), "趣味炸金花", winMsg) to winMsg)
            }
            "zjh_reset" -> {
                val reset = mp.zjh.copy(phase = "lobby", readyIds = emptyList(), players = emptyList(), turnIndex = 0, pot = 0, baseBet = 1, winnerText = "", log = "已返回准备大厅，请各位室友重新确认准备。")
                Result.success(state.copy(mp = mp.copy(zjh = reset)) to "已返回准备大厅")
            }

            // ==================== 3. 谁是卧底 (>=3 & All Ready) ====================
            "uc_join" -> {
                val room = mp.undercover
                if (room.phase == "playing") return Result.failure(IllegalStateException("本局已发词进行中，请等待下一局"))
                val nextIds = (room.joinedIds + actor.id).distinct()
                Result.success(state.copy(mp = mp.copy(undercover = room.copy(joinedIds = nextIds))) to "${actor.name} 已加入房间（待准备）")
            }
            "uc_leave" -> {
                val room = mp.undercover
                if (room.phase == "playing") return Result.failure(IllegalStateException("本局进行中无法离房"))
                Result.success(state.copy(mp = mp.copy(undercover = room.copy(joinedIds = room.joinedIds - actor.id, readyIds = room.readyIds - actor.id))) to "${actor.name} 已离开房间")
            }
            "uc_ready" -> {
                val room = mp.undercover
                if (room.phase == "playing") return Result.failure(IllegalStateException("本局已经开始"))
                val nextJoined = (room.joinedIds + actor.id).distinct()
                val alreadyReady = actor.id in room.readyIds
                val nextReady = if (alreadyReady) room.readyIds - actor.id else (room.readyIds + actor.id).distinct()
                Result.success(
                    state.copy(mp = mp.copy(undercover = room.copy(joinedIds = nextJoined, readyIds = nextReady))) to
                        if (alreadyReady) "${actor.name} 取消了准备" else "✅ ${actor.name} 已准备（${nextReady.size}/${nextJoined.size}）",
                )
            }
            "uc_words" -> Result.success(state.copy(mp = mp.copy(undercover = mp.undercover.copy(customCivWord = action.p1.trim().take(16), customSpyWord = action.p2.trim().take(16)))) to "自定义词语已同步")
            "uc_start" -> {
                val room = mp.undercover
                if (room.phase == "playing") return Result.failure(IllegalStateException("本局已经开始"))
                val valid = room.joinedIds.filter { hasPlayer(state, it) }
                validateAllReady(state, "谁是卧底", valid, room.readyIds, 3)?.let { return Result.failure(IllegalStateException(it)) }
                val customCiv = if (action.b1) action.p1.trim().take(16) else room.customCivWord
                val customSpy = if (action.b1) action.p2.trim().take(16) else room.customSpyWord
                val pair = if (customCiv.isNotBlank() && customSpy.isNotBlank()) customCiv to customSpy else UNDERCOVER_PAIRS.random(rng)
                val spyId = valid.random(rng)
                val words = valid.associateWith { id -> if (id == spyId) pair.second else pair.first }
                val started = room.copy(
                    phase = "playing",
                    joinedIds = valid,
                    customCivWord = customCiv,
                    customSpyWord = customSpy,
                    wordsByMember = words,
                    spyId = spyId,
                    civWord = pair.first,
                    spyWord = pair.second,
                    eliminatedIds = emptyList(),
                    votesByMember = emptyMap(),
                    roundNumber = 1,
                    lastSummary = "全员发词完成！请各自在自己的手机点击「查看我的词语」。",
                    winnerBanner = "",
                )
                Result.success(state.copy(mp = mp.copy(undercover = started)) to "已独立发词到每位室友的手机！")
            }
            "uc_vote" -> {
                val room = mp.undercover
                if (room.phase != "playing") return Result.failure(IllegalStateException("当前不在投票阶段"))
                if (actor.id !in room.joinedIds || actor.id in room.eliminatedIds) return Result.failure(IllegalStateException("只有本局存活玩家才能在自己手机投票"))
                val targetId = action.p1
                if (targetId !in room.joinedIds || targetId in room.eliminatedIds) return Result.failure(IllegalStateException("目标玩家无效或已出局"))
                val nextVotes = room.votesByMember + (actor.id to targetId)
                val aliveIds = room.joinedIds.filterNot { it in room.eliminatedIds }
                if (nextVotes.keys.containsAll(aliveIds)) {
                    val counts = nextVotes.values.groupingBy { it }.eachCount()
                    val maxVotes = counts.values.maxOrNull() ?: 0
                    val topIds = counts.filterValues { it == maxVotes }.keys.toList()
                    if (topIds.size > 1) {
                        val tieNames = topIds.joinToString("、") { nameOf(state, it) }
                        Result.success(state.copy(mp = mp.copy(undercover = room.copy(votesByMember = emptyMap(), lastSummary = "⚖️ 第 ${room.roundNumber} 轮平票（$tieNames 各 $maxVotes 票），请各自重新投票！"))) to "平票，请重新投票")
                    } else {
                        val outId = topIds.first()
                        val outName = nameOf(state, outId)
                        val nextElim = room.eliminatedIds + outId
                        val remainingAlive = room.joinedIds.filterNot { it in nextElim }
                        when {
                            outId == room.spyId -> {
                                val banner = "🎉 平民胜利！第 ${room.roundNumber} 轮成功揪出卧底 $outName"
                                val fin = room.copy(phase = "finished", eliminatedIds = nextElim, votesByMember = nextVotes, lastSummary = banner, winnerBanner = banner)
                                Result.success(appendHistory(state.copy(mp = mp.copy(undercover = fin)), "谁是卧底", banner) to banner)
                            }
                            remainingAlive.size <= 2 -> {
                                val banner = "🕵️ 卧底胜利！$outName 是平民，卧底 ${nameOf(state, room.spyId)} 笑到最后"
                                val fin = room.copy(phase = "finished", eliminatedIds = nextElim, votesByMember = nextVotes, lastSummary = banner, winnerBanner = banner)
                                Result.success(appendHistory(state.copy(mp = mp.copy(undercover = fin)), "谁是卧底", banner) to banner)
                            }
                            else -> {
                                val summary = "第 ${room.roundNumber} 轮：$outName 出局（身份：平民），进入第 ${room.roundNumber + 1} 轮发言！"
                                Result.success(state.copy(mp = mp.copy(undercover = room.copy(eliminatedIds = nextElim, votesByMember = emptyMap(), roundNumber = room.roundNumber + 1, lastSummary = summary))) to summary)
                            }
                        }
                    }
                } else {
                    Result.success(state.copy(mp = mp.copy(undercover = room.copy(votesByMember = nextVotes))) to "你已投票（全员已投 ${nextVotes.size}/${aliveIds.size}）")
                }
            }
            "uc_reset" -> Result.success(state.copy(mp = mp.copy(undercover = mp.undercover.copy(phase = "lobby", readyIds = emptyList(), wordsByMember = emptyMap(), spyId = "", eliminatedIds = emptyList(), votesByMember = emptyMap(), roundNumber = 1, lastSummary = "", winnerBanner = ""))) to "已回到准备大厅")

            // ==================== 4. 摇骰子工具箱 ====================
            "dice_penalty" -> Result.success(state.copy(mp = mp.copy(dice = mp.dice.copy(penalty = penaltyOf(action.p1).name))) to "已切换惩罚模式")
            "dice_liar_roll" -> {
                val room = mp.dice
                val newHand = List(5) { rng.nextInt(1, 7) }.sorted()
                val updated = room.copy(
                    liarHands = room.liarHands + (actor.id to newHand),
                    liarRollTicks = room.liarRollTicks + (actor.id to ((room.liarRollTicks[actor.id] ?: 0) + 1)),
                    liarRevealed = false,
                )
                Result.success(state.copy(mp = mp.copy(dice = updated)) to "🎲 ${actor.name} 已在自己手机摇好 5 颗骰子")
            }
            "dice_liar_bid" -> {
                val bid = action.p1.trim().take(24)
                if (bid.isEmpty()) return Result.failure(IllegalArgumentException("请输入叫点数，例如：4个6"))
                Result.success(state.copy(mp = mp.copy(dice = mp.dice.copy(liarBidText = bid, liarBidderName = actor.name))) to "${actor.name} 叫出：$bid")
            }
            "dice_liar_reveal" -> Result.success(state.copy(mp = mp.copy(dice = mp.dice.copy(liarRevealed = action.b1))) to if (action.b1) "全场已开蛊亮骰！" else "已合上骰盅，开始新一轮")
            "dice_789_join" -> {
                val ids = (mp.dice.dice789PlayerIds + actor.id).distinct()
                Result.success(state.copy(mp = mp.copy(dice = mp.dice.copy(dice789PlayerIds = ids))) to "${actor.name} 已入座 789（待准备）")
            }
            "dice_789_ready" -> {
                val room = mp.dice
                val ids = (room.dice789PlayerIds + actor.id).distinct()
                val already = actor.id in room.dice789ReadyIds
                val nextReady = if (already) room.dice789ReadyIds - actor.id else (room.dice789ReadyIds + actor.id).distinct()
                Result.success(
                    state.copy(mp = mp.copy(dice = room.copy(dice789PlayerIds = ids, dice789ReadyIds = nextReady))) to
                        if (already) "${actor.name} 取消了准备" else "✅ ${actor.name} 已准备 789（${nextReady.size}/${ids.size}）",
                )
            }
            "dice_789_leave" -> {
                val room = mp.dice
                val updated = room.without789Players(setOf(actor.id))
                Result.success(state.copy(mp = mp.copy(dice = updated)) to "${actor.name} 已退出 789")
            }
            "dice_789_roll" -> {
                val room = mp.dice
                val players = room.dice789PlayerIds.filter { hasPlayer(state, it) }
                validateAllReady(state, "789 摇骰", players, room.dice789ReadyIds, 2)?.let { return Result.failure(IllegalStateException(it)) }
                val turnId = players[room.dice789TurnIndex % players.size]
                if (turnId != actor.id) return Result.failure(IllegalStateException("现在轮到 ${nameOf(state, turnId)} 在自己手机掷 789！"))
                val d1 = rng.nextInt(1, 7)
                val d2 = rng.nextInt(1, 7)
                val sum = d1 + d2
                val nextPool = when (sum) { 7 -> room.pool789 + 1; 9 -> 1; else -> room.pool789 }
                val updated = room.copy(dice789 = listOf(d1, d2), dice789LastBy = actor.name, pool789 = nextPool, dice789TurnIndex = (room.dice789TurnIndex + 1) % players.size)
                Result.success(state.copy(mp = mp.copy(dice = updated)) to "${actor.name} 掷出 $d1 + $d2 = $sum 点")
            }
            "dice_hl_roll" -> {
                val room = mp.dice
                if (actor.id in room.hlRolls) return Result.failure(IllegalStateException("你本轮已经摇过了，等待其他室友摇骰！"))
                val rolled = List(3) { rng.nextInt(1, 7) }
                Result.success(state.copy(mp = mp.copy(dice = room.copy(hlRolls = room.hlRolls + (actor.id to rolled)))) to "${actor.name} 摇出 ${rolled.sum()} 点")
            }
            "dice_hl_reset" -> Result.success(state.copy(mp = mp.copy(dice = mp.dice.copy(hlRolls = emptyMap()))) to "已开启新一轮比大小")
            "dice_custom_roll" -> {
                val idx = rng.nextInt(6)
                val updated = mp.dice.copy(customResultIdx = idx, customLastBy = actor.name)
                Result.success(state.copy(mp = mp.copy(dice = updated)) to "${actor.name} 掷出：${updated.customFaces[idx]}")
            }
            "dice_custom_face" -> {
                val faces = mp.dice.customFaces.toMutableList()
                if (action.n1 in faces.indices) faces[action.n1] = action.p1.take(14)
                Result.success(state.copy(mp = mp.copy(dice = mp.dice.copy(customFaces = faces))) to "已更新自定义骰面")
            }

            // ==================== 5. 俄罗斯轮盘 & 16 宫格 (>=2 & All Ready) ====================
            "rl_penalty" -> Result.success(state.copy(mp = mp.copy(roulette = mp.roulette.copy(penalty = penaltyOf(action.p1).name))) to "已切换惩罚模式")
            "rl_join" -> {
                val r = mp.roulette
                if (r.phase == "playing") return Result.failure(IllegalStateException("轮盘进行中"))
                Result.success(state.copy(mp = mp.copy(roulette = r.copy(playerIds = (r.playerIds + actor.id).distinct()))) to "${actor.name} 已进入轮盘房间（待准备）")
            }
            "rl_ready" -> {
                val r = mp.roulette
                if (r.phase == "playing") return Result.failure(IllegalStateException("轮盘进行中"))
                val ids = (r.playerIds + actor.id).distinct()
                val already = actor.id in r.readyIds
                val nextReady = if (already) r.readyIds - actor.id else (r.readyIds + actor.id).distinct()
                Result.success(
                    state.copy(mp = mp.copy(roulette = r.copy(playerIds = ids, readyIds = nextReady))) to
                        if (already) "${actor.name} 取消了准备" else "✅ ${actor.name} 已准备（${nextReady.size}/${ids.size}）",
                )
            }
            "rl_leave" -> {
                val r = mp.roulette
                if (r.phase == "playing") return Result.failure(IllegalStateException("轮盘进行中不可退座"))
                Result.success(state.copy(mp = mp.copy(roulette = r.copy(playerIds = r.playerIds - actor.id, readyIds = r.readyIds - actor.id))) to "${actor.name} 已离开轮盘")
            }
            "rl_bullets" -> Result.success(state.copy(mp = mp.copy(roulette = mp.roulette.copy(bullets = action.n1.coerceIn(1, 3)))) to "已设为 ${action.n1.coerceIn(1, 3)} 发装弹")
            "rl_start" -> {
                val r = mp.roulette
                if (r.phase == "playing") return Result.failure(IllegalStateException("轮盘已经开始"))
                val valid = r.playerIds.filter { hasPlayer(state, it) }
                validateAllReady(state, "俄罗斯轮盘", valid, r.readyIds, 2)?.let { return Result.failure(IllegalStateException(it)) }
                val ch = (List(r.bullets) { true } + List(6 - r.bullets) { false }).shuffled(rng)
                val started = r.copy(phase = "playing", playerIds = valid, turnIndex = 0, chambers = ch, shotIndex = 0, banged = false, lastActorName = "")
                Result.success(state.copy(mp = mp.copy(roulette = started)) to "全员就绪！轮到 ${nameOf(state, valid.first())} 扣扳机")
            }
            "rl_pull" -> {
                val r = mp.roulette
                if (r.phase != "playing" || r.banged) return Result.failure(IllegalStateException("请先全员准备并开局"))
                val turnId = r.playerIds.getOrNull(r.turnIndex) ?: return Result.failure(IllegalStateException("无玩家"))
                if (turnId != actor.id) return Result.failure(IllegalStateException("现在轮到 ${nameOf(state, turnId)} 在自己手机扣扳机！"))
                val hit = r.chambers.getOrElse(r.shotIndex) { false }
                val nextShot = r.shotIndex + 1
                val updated = r.copy(phase = if (hit || nextShot >= 6) "finished" else "playing", shotIndex = nextShot, banged = hit, lastActorName = actor.name, turnIndex = (r.turnIndex + 1) % r.playerIds.size)
                var nextState = state.copy(mp = mp.copy(roulette = updated))
                if (hit) nextState = appendHistory(nextState, "俄罗斯轮盘", "${actor.name} 第 $nextShot 枪中弹！")
                Result.success(nextState to if (hit) "💥 砰！${actor.name} 中弹！" else "😮‍💨 咔哒！${actor.name} 空弹过关")
            }
            "rl_reset" -> Result.success(state.copy(mp = mp.copy(roulette = mp.roulette.copy(phase = "lobby", readyIds = emptyList(), shotIndex = 0, banged = false, lastActorName = ""))) to "轮盘已重置回准备大厅")

            "mine_join" -> {
                val r = mp.roulette
                if (r.minePhase == "playing") return Result.failure(IllegalStateException("踩雷局进行中"))
                Result.success(state.copy(mp = mp.copy(roulette = r.copy(minePlayerIds = (r.minePlayerIds + actor.id).distinct()))) to "${actor.name} 已进入 16 宫格（待准备）")
            }
            "mine_ready" -> {
                val r = mp.roulette
                if (r.minePhase == "playing") return Result.failure(IllegalStateException("踩雷局进行中"))
                val ids = (r.minePlayerIds + actor.id).distinct()
                val already = actor.id in r.mineReadyIds
                val nextReady = if (already) r.mineReadyIds - actor.id else (r.mineReadyIds + actor.id).distinct()
                Result.success(
                    state.copy(mp = mp.copy(roulette = r.copy(minePlayerIds = ids, mineReadyIds = nextReady))) to
                        if (already) "${actor.name} 取消了准备" else "✅ ${actor.name} 已准备（${nextReady.size}/${ids.size}）",
                )
            }
            "mine_leave" -> {
                val r = mp.roulette
                if (r.minePhase == "playing") return Result.failure(IllegalStateException("踩雷局进行中"))
                Result.success(state.copy(mp = mp.copy(roulette = r.copy(minePlayerIds = r.minePlayerIds - actor.id, mineReadyIds = r.mineReadyIds - actor.id))) to "${actor.name} 已退出")
            }
            "mine_count" -> Result.success(state.copy(mp = mp.copy(roulette = mp.roulette.copy(mineCount = action.n1.coerceIn(1, 4)))) to "已设为 ${action.n1.coerceIn(1, 4)} 颗暗雷")
            "mine_start" -> {
                val r = mp.roulette
                if (r.minePhase == "playing") return Result.failure(IllegalStateException("踩雷局已经开始"))
                val valid = r.minePlayerIds.filter { hasPlayer(state, it) }
                validateAllReady(state, "16 宫格踩雷", valid, r.mineReadyIds, 2)?.let { return Result.failure(IllegalStateException(it)) }
                val mines = (0 until 16).shuffled(rng).take(r.mineCount)
                val started = r.copy(minePhase = "playing", minePlayerIds = valid, mineTurnIndex = 0, mines = mines, revealedTiles = emptyList(), mineHit = false, mineLastActor = "")
                Result.success(state.copy(mp = mp.copy(roulette = started)) to "全员就绪埋雷完成！轮到 ${nameOf(state, valid.first())} 翻格子")
            }
            "mine_tap" -> {
                val r = mp.roulette
                if (r.minePhase != "playing" || r.mineHit) return Result.failure(IllegalStateException("请先全员准备开局"))
                val turnId = r.minePlayerIds.getOrNull(r.mineTurnIndex) ?: return Result.failure(IllegalStateException("无玩家"))
                if (turnId != actor.id) return Result.failure(IllegalStateException("现在轮到 ${nameOf(state, turnId)} 在自己手机翻格！"))
                val idx = action.n1
                if (idx !in 0..15 || idx in r.revealedTiles) return Result.failure(IllegalStateException("该格子已翻开"))
                val isMine = idx in r.mines
                val updated = r.copy(minePhase = if (isMine) "finished" else "playing", revealedTiles = r.revealedTiles + idx, mineHit = isMine, mineLastActor = actor.name, mineTurnIndex = (r.mineTurnIndex + 1) % r.minePlayerIds.size)
                var nextState = state.copy(mp = mp.copy(roulette = updated))
                if (isMine) nextState = appendHistory(nextState, "16宫格踩雷", "${actor.name} 翻到第 ${idx + 1} 格踩雷！")
                Result.success(nextState to if (isMine) "💥 ${actor.name} 踩雷啦！" else "🍀 ${actor.name} 翻开第 ${idx + 1} 格安全")
            }
            "mine_reset" -> Result.success(state.copy(mp = mp.copy(roulette = mp.roulette.copy(minePhase = "lobby", mineReadyIds = emptyList(), revealedTiles = emptyList(), mineHit = false, mineLastActor = ""))) to "16 宫格已重置回准备大厅")

            // ==================== 6. 数字炸弹 (>=2 & All Ready) ====================
            "bomb_penalty" -> Result.success(state.copy(mp = mp.copy(bomb = mp.bomb.copy(penalty = penaltyOf(action.p1).name))) to "已切换惩罚模式")
            "bomb_join" -> {
                val b = mp.bomb
                if (b.phase == "playing") return Result.failure(IllegalStateException("数字炸弹进行中"))
                Result.success(state.copy(mp = mp.copy(bomb = b.copy(playerIds = (b.playerIds + actor.id).distinct()))) to "${actor.name} 已进入数字炸弹（待准备）")
            }
            "bomb_ready" -> {
                val b = mp.bomb
                if (b.phase == "playing") return Result.failure(IllegalStateException("数字炸弹进行中"))
                val ids = (b.playerIds + actor.id).distinct()
                val already = actor.id in b.readyIds
                val nextReady = if (already) b.readyIds - actor.id else (b.readyIds + actor.id).distinct()
                Result.success(
                    state.copy(mp = mp.copy(bomb = b.copy(playerIds = ids, readyIds = nextReady))) to
                        if (already) "${actor.name} 取消了准备" else "✅ ${actor.name} 已准备（${nextReady.size}/${ids.size}）",
                )
            }
            "bomb_leave" -> {
                val b = mp.bomb
                if (b.phase == "playing") return Result.failure(IllegalStateException("数字炸弹进行中"))
                Result.success(state.copy(mp = mp.copy(bomb = b.copy(playerIds = b.playerIds - actor.id, readyIds = b.readyIds - actor.id))) to "${actor.name} 已离座")
            }
            "bomb_start" -> {
                val b = mp.bomb
                if (b.phase == "playing") return Result.failure(IllegalStateException("数字炸弹已经开始"))
                val valid = b.playerIds.filter { hasPlayer(state, it) }
                validateAllReady(state, "数字炸弹", valid, b.readyIds, 2)?.let { return Result.failure(IllegalStateException(it)) }
                val started = b.copy(phase = "playing", playerIds = valid, turnIndex = 0, low = 1, high = 100, secret = rng.nextInt(2, 100), attempts = 0, boom = false, lastLog = "全员就绪！炸弹已藏好（1–100），轮到 ${nameOf(state, valid.first())} 报数")
                Result.success(state.copy(mp = mp.copy(bomb = started)) to "炸弹已埋下！")
            }
            "bomb_guess" -> {
                val b = mp.bomb
                if (b.phase != "playing" || b.boom) return Result.failure(IllegalStateException("请先全员准备开局"))
                val turnId = b.playerIds.getOrNull(b.turnIndex) ?: return Result.failure(IllegalStateException("无玩家"))
                if (turnId != actor.id) return Result.failure(IllegalStateException("现在轮到 ${nameOf(state, turnId)} 在自己手机报数！"))
                val g = action.n1
                if (g <= b.low || g >= b.high) return Result.failure(IllegalArgumentException("请输入 ${b.low} 到 ${b.high} 之间的整数"))
                val nextAttempts = b.attempts + 1
                val nextTurn = (b.turnIndex + 1) % b.playerIds.size
                when {
                    g == b.secret -> {
                        val msg = "💥 ${actor.name} 报出 $g 引爆炸弹！"
                        val fin = b.copy(phase = "finished", attempts = nextAttempts, boom = true, lastLog = msg)
                        Result.success(appendHistory(state.copy(mp = mp.copy(bomb = fin)), "数字炸弹", msg) to msg)
                    }
                    g < b.secret -> {
                        val msg = "${actor.name} 报 $g 安全，区间缩小为 $g — ${b.high}，轮到 ${nameOf(state, b.playerIds[nextTurn])}"
                        Result.success(state.copy(mp = mp.copy(bomb = b.copy(low = g, attempts = nextAttempts, turnIndex = nextTurn, lastLog = msg))) to msg)
                    }
                    else -> {
                        val msg = "${actor.name} 报 $g 安全，区间缩小为 ${b.low} — $g，轮到 ${nameOf(state, b.playerIds[nextTurn])}"
                        Result.success(state.copy(mp = mp.copy(bomb = b.copy(high = g, attempts = nextAttempts, turnIndex = nextTurn, lastLog = msg))) to msg)
                    }
                }
            }
            "bomb_reset" -> Result.success(state.copy(mp = mp.copy(bomb = mp.bomb.copy(phase = "lobby", readyIds = emptyList(), low = 1, high = 100, attempts = 0, boom = false, lastLog = ""))) to "已重置回准备大厅")

            // ==================== 7. 谁最可能 (Anonymous Prompt Submission + Blind Vote) ====================
            "ml_add_prompt" -> {
                val text = action.p1.trim().take(48)
                if (text.isEmpty()) return Result.failure(IllegalArgumentException("请输入匿名题目"))
                val formatted = if (text.startsWith("谁")) text else "谁最可能$text"
                // Zero author stored! Truly anonymous submission!
                val updated = mp.mostLikely.copy(
                    prompt = formatted,
                    isAnonPrompt = true,
                    customPrompts = (listOf(formatted) + mp.mostLikely.customPrompts).take(20),
                    votesByMember = emptyMap(),
                    revealed = false,
                )
                Result.success(state.copy(mp = mp.copy(mostLikely = updated)) to "🎭 已匿名投出一道新题（不会显示出题人）")
            }
            "ml_vote" -> {
                val ml = mp.mostLikely
                if (ml.revealed) return Result.failure(IllegalStateException("本题已开奖，点「下一题」继续"))
                val players = state.allGamePlayers()
                val target = players.find { it.id == action.p1 } ?: return Result.failure(IllegalArgumentException("请选择候选玩家"))
                val nextJoined = (ml.joinedIds + actor.id).distinct()
                val nextVotes = ml.votesByMember + (actor.id to target.id)
                val shouldReveal = nextVotes.size >= 2 && players.all { it.id in nextVotes }
                val updated = ml.copy(joinedIds = nextJoined, votesByMember = nextVotes, revealed = shouldReveal)
                var nextState = state.copy(mp = mp.copy(mostLikely = updated))
                if (shouldReveal) {
                    val topId = nextVotes.values.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: target.id
                    nextState = appendHistory(nextState, "谁最可能", "「${ml.prompt}」最高票：${nameOf(state, topId)}")
                }
                Result.success(nextState to if (shouldReveal) "全员投完，结果已同步揭晓！" else "🎭 你已匿名投给 ${target.name}（已投 ${nextVotes.size}/${players.size}）")
            }
            "ml_reveal" -> {
                val ml = mp.mostLikely
                if (ml.revealed) return Result.failure(IllegalStateException("本题已开奖，点「下一题」继续"))
                if (ml.votesByMember.size < 2) return Result.failure(IllegalStateException("至少需要 2 位室友投完票才能揭晓！"))
                val topId = ml.votesByMember.values.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: ""
                val updated = ml.copy(revealed = true)
                Result.success(appendHistory(state.copy(mp = mp.copy(mostLikely = updated)), "谁最可能", "「${ml.prompt}」最高票：${nameOf(state, topId)}") to "匿名盲投结果已揭晓！")
            }
            "ml_next" -> {
                val pool = (mp.mostLikely.customPrompts + MOST_LIKELY_PROMPTS).distinct()
                val nextPrompt = pool.filterNot { it == mp.mostLikely.prompt }.ifEmpty { pool }.random(rng)
                val isAnon = nextPrompt in mp.mostLikely.customPrompts
                Result.success(state.copy(mp = mp.copy(mostLikely = mp.mostLikely.copy(prompt = nextPrompt, isAnonPrompt = isAnon, votesByMember = emptyMap(), revealed = false))) to "已切换下一题")
            }

            // ==================== 8. 实名派对卡 & 🎭 匿名问题盒 ====================
            "tipsy_penalty" -> Result.success(state.copy(mp = mp.copy(tipsy = mp.tipsy.copy(penalty = penaltyOf(action.p1).name))) to "已切换惩罚模式")
            "tipsy_add_anon" -> {
                val q = action.p1.trim().take(80)
                if (q.isEmpty()) return Result.failure(IllegalArgumentException("写一个匿名真心话问题塞进盒子吧"))
                if (mp.tipsy.anonQuestions.size >= 30) return Result.failure(IllegalStateException("匿名问题盒已满，请先抽题"))
                // Zero author stored!
                val updated = mp.tipsy.copy(
                    deckTab = 3,
                    anonQuestions = mp.tipsy.anonQuestions + q,
                )
                Result.success(state.copy(mp = mp.copy(tipsy = updated)) to "🎭 已秘密塞进匿名问题盒（盒内共 ${updated.anonQuestions.size} 题，不记名）")
            }
            "tipsy_draw" -> {
                val tab = action.n1.coerceIn(0, 3)
                if (tab == 3) {
                    val pool = mp.tipsy.anonQuestions
                    if (pool.isEmpty()) {
                        val updated = mp.tipsy.copy(deckTab = 3, currentCard = "", drawnByName = "")
                        return Result.success(state.copy(mp = mp.copy(tipsy = updated)) to "匿名问题盒还是空的，快来悄悄塞几道题！")
                    }
                    val pickIdx = rng.nextInt(pool.size)
                    val picked = pool[pickIdx]
                    val remaining = pool.filterIndexed { i, _ -> i != pickIdx }
                    val updated = mp.tipsy.copy(deckTab = 3, currentCard = "🎭 匿名问题：$picked", drawnByName = actor.name, anonQuestions = remaining)
                    return Result.success(state.copy(mp = mp.copy(tipsy = updated)) to "${actor.name} 从匿名问题盒抽出一道灵魂拷问！")
                }
                val names = state.allGamePlayers().map { it.name }.ifEmpty { listOf("小禾", "阿远") }
                val card = when (tab) {
                    0 -> {
                        val shuffled = names.shuffled(rng)
                        NAMED_CARD_TEMPLATES.random(rng)
                            .replace("{A}", shuffled.getOrElse(0) { "室友A" })
                            .replace("{B}", shuffled.getOrElse(1) { shuffled.first() })
                    }
                    1 -> NEVER_HAVE_I.random(rng)
                    else -> TRUTH_OR_DARE.random(rng)
                }
                val updated = mp.tipsy.copy(deckTab = tab, currentCard = card, drawnByName = actor.name)
                Result.success(state.copy(mp = mp.copy(tipsy = updated)) to "${actor.name} 抽出一张派对卡")
            }

            else -> Result.failure(IllegalArgumentException("未知联机动作：${action.type}"))
        }
    }

    private fun nextAliveZjhIndex(players: List<ZjhPlayerState>, fromIdx: Int): Int {
        for (step in 1..players.size) {
            val idx = (fromIdx + step) % players.size
            if (!players[idx].folded) return idx
        }
        return fromIdx
    }
}
