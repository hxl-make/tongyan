package com.tongyan.app.model

import com.tongyan.app.domain.PlayingCard
import kotlinx.serialization.Serializable

@Serializable
data class CardDto(
    val rank: String,
    val value: Int,
    val suit: String,
    val symbol: String,
    val isRed: Boolean,
) {
    fun toPlayingCard(): PlayingCard = PlayingCard(rank, value, suit, symbol, isRed)

    companion object {
        fun from(c: PlayingCard): CardDto = CardDto(c.rank, c.value, c.suit, c.symbol, c.isRed)
    }
}

@Serializable
data class LadyRoomState(
    val phase: String = "lobby", // lobby | playing | finished
    val penalty: String = PenaltyMode.TIPSY.name,
    val playerIds: List<String> = emptyList(),
    val readyIds: List<String> = emptyList(),
    val deck: List<CardDto> = emptyList(),
    val turnIndex: Int = 0,
    val lastCard: CardDto? = null,
    val lastDrawerId: String = "",
    val lastDrawerName: String = "",
    val ladyHolderName: String = "暂无",
    val toiletHolderName: String = "暂无",
    val crazyHolderName: String = "暂无",
    val kingCount: Int = 0,
    val drawCount: Int = 0,
) {
    fun currentTurnId(): String? = playerIds.getOrNull(turnIndex)
}

@Serializable
data class ZjhPlayerState(
    val memberId: String,
    val name: String,
    val cards: List<CardDto> = emptyList(),
    val peeked: Boolean = false,
    val folded: Boolean = false,
    val bet: Int = 1,
)

@Serializable
data class ZjhRoomState(
    val phase: String = "lobby", // lobby | playing | finished
    val penalty: String = PenaltyMode.TIPSY.name,
    val rule235: Boolean = true,
    val joinedIds: List<String> = emptyList(),
    val readyIds: List<String> = emptyList(),
    val players: List<ZjhPlayerState> = emptyList(),
    val turnIndex: Int = 0,
    val pot: Int = 0,
    val baseBet: Int = 1,
    val log: String = "至少 2 位室友加入并全部点击准备即可开局，每人只在自己手机看自己的底牌。",
    val winnerText: String = "",
) {
    fun currentTurnMemberId(): String? = players.getOrNull(turnIndex)?.memberId
}

@Serializable
data class UndercoverRoomState(
    val phase: String = "lobby", // lobby | playing | finished
    val joinedIds: List<String> = emptyList(),
    val readyIds: List<String> = emptyList(),
    val customCivWord: String = "",
    val customSpyWord: String = "",
    val wordsByMember: Map<String, String> = emptyMap(),
    val spyId: String = "",
    val civWord: String = "",
    val spyWord: String = "",
    val eliminatedIds: List<String> = emptyList(),
    val votesByMember: Map<String, String> = emptyMap(),
    val roundNumber: Int = 1,
    val lastSummary: String = "",
    val winnerBanner: String = "",
)

@Serializable
data class DiceRoomState(
    val penalty: String = PenaltyMode.TIPSY.name,
    val liarHands: Map<String, List<Int>> = emptyMap(),
    val liarRevealed: Boolean = false,
    val liarRollTicks: Map<String, Int> = emptyMap(),
    val liarBidText: String = "",
    val liarBidderName: String = "",
    val dice789PlayerIds: List<String> = emptyList(),
    val dice789ReadyIds: List<String> = emptyList(),
    val dice789TurnIndex: Int = 0,
    val dice789: List<Int> = listOf(3, 4),
    val dice789LastBy: String = "",
    val pool789: Int = 1,
    val hlRolls: Map<String, List<Int>> = emptyMap(),
    val customFaces: List<String> = listOf("喝半杯", "指定下家", "说句真心话", "安全逃过", "干一杯", "夸夸全场"),
    val customResultIdx: Int = 0,
    val customLastBy: String = "",
) {
    fun without789Players(ids: Set<String>): DiceRoomState {
        val players = dice789PlayerIds
        val remaining = players - ids
        val turn = dice789TurnIndex % players.size.coerceAtLeast(1)
        // Keep the current seat, or its next clockwise neighbour if that seat left.
        val nextTurn = players.take(turn).count { it !in ids } % remaining.size.coerceAtLeast(1)
        return copy(dice789PlayerIds = remaining, dice789ReadyIds = dice789ReadyIds - ids, dice789TurnIndex = nextTurn)
    }
}

@Serializable
data class RouletteRoomState(
    val penalty: String = PenaltyMode.TIPSY.name,
    val phase: String = "lobby",
    val bullets: Int = 1,
    val playerIds: List<String> = emptyList(),
    val readyIds: List<String> = emptyList(),
    val turnIndex: Int = 0,
    val chambers: List<Boolean> = emptyList(),
    val shotIndex: Int = 0,
    val banged: Boolean = false,
    val lastActorName: String = "",
    val minePhase: String = "lobby",
    val mineCount: Int = 2,
    val minePlayerIds: List<String> = emptyList(),
    val mineReadyIds: List<String> = emptyList(),
    val mineTurnIndex: Int = 0,
    val mines: List<Int> = emptyList(),
    val revealedTiles: List<Int> = emptyList(),
    val mineHit: Boolean = false,
    val mineLastActor: String = "",
)

@Serializable
data class BombRoomState(
    val penalty: String = PenaltyMode.TIPSY.name,
    val phase: String = "lobby",
    val playerIds: List<String> = emptyList(),
    val readyIds: List<String> = emptyList(),
    val turnIndex: Int = 0,
    val low: Int = 1,
    val high: Int = 100,
    val secret: Int = 50,
    val attempts: Int = 0,
    val boom: Boolean = false,
    val lastLog: String = "",
)

@Serializable
data class MostLikelyRoomState(
    val prompt: String = "谁最可能早八前 5 分钟才睁开眼睛？",
    val isAnonPrompt: Boolean = false,
    val customPrompts: List<String> = emptyList(),
    val joinedIds: List<String> = emptyList(),
    val votesByMember: Map<String, String> = emptyMap(),
    val revealed: Boolean = false,
)

@Serializable
data class TipsyRoomState(
    val penalty: String = PenaltyMode.TIPSY.name,
    val deckTab: Int = 0, // 0 实名卡, 1 我从来没有, 2 真心话大冒险, 3 匿名问题盒
    val currentCard: String = "",
    val drawnByName: String = "",
    val anonQuestions: List<String> = emptyList(),
)

@Serializable
data class MultiplayerRooms(
    val lady: LadyRoomState = LadyRoomState(),
    val zjh: ZjhRoomState = ZjhRoomState(),
    val undercover: UndercoverRoomState = UndercoverRoomState(),
    val dice: DiceRoomState = DiceRoomState(),
    val roulette: RouletteRoomState = RouletteRoomState(),
    val bomb: BombRoomState = BombRoomState(),
    val mostLikely: MostLikelyRoomState = MostLikelyRoomState(),
    val tipsy: TipsyRoomState = TipsyRoomState(),
) {
    fun hasPlayingGuest(ids: Set<String>): Boolean =
        (lady.phase == "playing" && lady.playerIds.any { it in ids }) ||
            (zjh.phase == "playing" && zjh.joinedIds.any { it in ids }) ||
            (undercover.phase == "playing" && undercover.joinedIds.any { it in ids }) ||
            (roulette.phase == "playing" && roulette.playerIds.any { it in ids }) ||
            (roulette.minePhase == "playing" && roulette.minePlayerIds.any { it in ids }) ||
            (bomb.phase == "playing" && bomb.playerIds.any { it in ids })

    fun withoutGuests(ids: Set<String>) = copy(
        lady = lady.copy(playerIds = lady.playerIds - ids, readyIds = lady.readyIds - ids),
        zjh = zjh.copy(joinedIds = zjh.joinedIds - ids, readyIds = zjh.readyIds - ids),
        undercover = undercover.copy(joinedIds = undercover.joinedIds - ids, readyIds = undercover.readyIds - ids),
        roulette = roulette.copy(
            playerIds = roulette.playerIds - ids, readyIds = roulette.readyIds - ids,
            minePlayerIds = roulette.minePlayerIds - ids, mineReadyIds = roulette.mineReadyIds - ids,
        ),
        bomb = bomb.copy(playerIds = bomb.playerIds - ids, readyIds = bomb.readyIds - ids),
        dice = dice.without789Players(ids).copy(
            liarHands = dice.liarHands - ids, liarRollTicks = dice.liarRollTicks - ids, hlRolls = dice.hlRolls - ids,
        ),
        mostLikely = mostLikely.copy(
            joinedIds = mostLikely.joinedIds - ids,
            votesByMember = if (mostLikely.revealed) mostLikely.votesByMember else
                mostLikely.votesByMember.filter { (voter, target) -> voter !in ids && target !in ids },
        ),
    )
}

@Serializable
data class GameAction(
    val type: String,
    val actorId: String,
    val p1: String = "",
    val p2: String = "",
    val n1: Int = 0,
    val b1: Boolean = false,
)

@Serializable
data class ActionResponse(
    val ok: Boolean,
    val message: String = "",
    val state: DormState? = null,
)

@Serializable
data class GuestJoinRequest(
    val name: String,
    val fromDorm: String = "外寝好友",
    val reconnectId: String? = null,
)

@Serializable
data class GuestJoinResponse(
    val ok: Boolean,
    val message: String = "",
    val guest: GameGuest? = null,
    val state: DormState? = null,
)

@Serializable
data class MemberJoinRequest(
    val name: String = "",
)

@Serializable
data class MemberJoinResponse(
    val ok: Boolean,
    val message: String = "",
    val member: Roommate? = null,
    val state: DormState? = null,
)
