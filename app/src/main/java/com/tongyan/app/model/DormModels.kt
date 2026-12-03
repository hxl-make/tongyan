package com.tongyan.app.model

import kotlinx.serialization.Serializable
import java.util.UUID

const val MAX_DORM_MEMBERS = 20
const val MAX_GAME_GUESTS = 20

fun newId(): String = UUID.randomUUID().toString()

@Serializable
data class GameGuest(
    val id: String = "g-" + newId().take(8),
    val name: String,
    val fromDorm: String = "外寝好友",
    val joinedAt: Long = System.currentTimeMillis(),
)

data class GameParticipant(
    val id: String,
    val name: String,
    val isGuest: Boolean,
    val tag: String = "",
)

@Serializable
data class Roommate(
    val id: String = newId(),
    val name: String,
    val statusId: String = "in_dorm",
    val statusNote: String = "",
    val merit: Int = 20,
    val shields: Int = 0,
)

@Serializable
data class MealItem(
    val memberId: String,
    val memberName: String,
    val dish: String,
    val note: String = "",
    val bought: Boolean = true,
    val goodsCents: Long = 0,
    val discountCents: Long = 0,
    val deliveryCents: Long = 0,
    val finalCents: Long = 0,
    val payment: String = "self", // self | due | sent | done
)

@Serializable
data class MealOrder(
    val id: String = newId(),
    val title: String,
    val ownerId: String,
    val ownerName: String,
    val deadlineLabel: String = "20 分钟后",
    val phase: String = "open", // open | buying | billed
    val discountCents: Long = 0,
    val deliveryCents: Long = 0,
    val totalCents: Long = 0,
    val items: List<MealItem> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class ExpenseShare(
    val memberId: String,
    val memberName: String,
    val cents: Long,
    val status: String, // self | due | sent | done
)

@Serializable
data class SharedExpense(
    val id: String = newId(),
    val title: String,
    val category: String = "水电费",
    val payerId: String,
    val payerName: String,
    val totalCents: Long,
    val note: String = "",
    val shares: List<ExpenseShare> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

data class TransferSuggestion(
    val fromId: String,
    val fromName: String,
    val toId: String,
    val toName: String,
    val cents: Long,
)

@Serializable
data class HealthArea(
    val id: String,
    val name: String,
    val icon: String,
    val decayHours: Int = 48,
    val penalty: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
    val lastByName: String = "",
    val merit: Int = 10,
)

@Serializable
data class ChoreLog(
    val id: String = newId(),
    val byName: String,
    val helpedName: String = "",
    val at: Long = System.currentTimeMillis(),
)

@Serializable
data class ChoreState(
    val tasks: List<String> = listOf("倒垃圾", "扫地拖地", "清理洗手台"),
    val rotation: List<String> = emptyList(),
    val index: Int = 0,
    val logs: List<ChoreLog> = emptyList(),
)

@Serializable
data class QuietRule(
    val start: String = "23:30",
    val end: String = "07:00",
    val confirmedIds: List<String> = emptyList(),
    val lastRemindAt: Long = 0L,
)

@Serializable
data class SoftReminder(
    val id: String = newId(),
    val templateId: String,
    val icon: String,
    val title: String,
    val text: String,
    val at: Long = System.currentTimeMillis(),
)

@Serializable
data class AcVote(
    val memberId: String,
    val memberName: String,
    val minTemp: Int,
    val maxTemp: Int,
)

@Serializable
data class SharedItem(
    val id: String = newId(),
    val name: String,
    val note: String = "",
    val ownerId: String,
    val ownerName: String,
    val borrowerId: String? = null,
    val borrowerName: String = "",
)

@Serializable
data class DormNotice(
    val id: String = newId(),
    val text: String,
    val authorName: String,
    val at: Long = System.currentTimeMillis(),
)

@Serializable
data class ShieldLog(
    val byName: String,
    val replacementName: String,
    val at: Long = System.currentTimeMillis(),
)

@Serializable
data class DrawRound(
    val id: String = newId(),
    val name: String,
    val fairMode: Boolean = true,
    val count: Int = 1,
    val rewardMerit: Int = 20,
    val creatorName: String,
    val entrantIds: List<String> = emptyList(),
    val excuses: Map<String, String> = emptyMap(),
    val winnerIds: List<String> = emptyList(),
    val taskStatuses: Map<String, String> = emptyMap(), // offered | accepted | skipped | done
    val shieldLogs: List<ShieldLog> = emptyList(),
    val drawnAt: Long = System.currentTimeMillis(),
)

@Serializable
data class GameRecord(
    val id: String = newId(),
    val gameName: String,
    val summary: String,
    val at: Long = System.currentTimeMillis(),
)

@Serializable
data class LadyRuleItem(
    val rank: String,
    val title: String,
    val desc: String,
)

@Serializable
data class AnonymousPost(
    val id: String = newId(),
    val tag: String,
    val alias: String,
    val text: String,
    val hugs: Int = 0,
    val acks: Int = 0,
    val at: Long = System.currentTimeMillis(),
)

@Serializable
data class DormState(
    val version: Int = 1,
    val updatedAt: Long = System.currentTimeMillis(),
    val onboarded: Boolean = false,
    val darkMode: Boolean? = null, // null = follow system
    val dormName: String = "6栋402",
    val activeMemberId: String = "",
    val members: List<Roommate> = emptyList(),
    val mealOrders: List<MealOrder> = emptyList(),
    val expenses: List<SharedExpense> = emptyList(),
    val healthAreas: List<HealthArea> = defaultHealthAreas(),
    val chores: ChoreState = ChoreState(),
    val quietRule: QuietRule = QuietRule(),
    val reminders: List<SoftReminder> = emptyList(),
    val acVotes: List<AcVote> = emptyList(),
    val sharedItems: List<SharedItem> = emptyList(),
    val notices: List<DormNotice> = emptyList(),
    val drawRounds: List<DrawRound> = emptyList(),
    val gameHistory: List<GameRecord> = emptyList(),
    val ladyRules: Map<String, LadyRuleItem> = defaultLadyRules(),
    val anonymousPosts: List<AnonymousPost> = emptyList(),
    val gameGuests: List<GameGuest> = emptyList(),
    val mp: MultiplayerRooms = MultiplayerRooms(),
) {
    fun allGamePlayers(): List<GameParticipant> =
        members.map { GameParticipant(it.id, it.name, isGuest = false, tag = dormName) } +
            gameGuests.map { GameParticipant(it.id, it.name, isGuest = true, tag = it.fromDorm) }

    fun playerNameOf(id: String): String =
        members.find { it.id == id }?.name
            ?: gameGuests.find { it.id == id }?.name
            ?: "玩家"

    fun isGuestPlayer(id: String): Boolean = gameGuests.any { it.id == id }
}

data class StatusPreset(val id: String, val icon: String, val label: String)
data class ReminderTemplate(val id: String, val icon: String, val title: String, val text: String)

enum class PenaltyMode(val icon: String, val label: String, val sip: String, val half: String, val full: String) {
    TIPSY("🍺", "微醺小酌", "喝一口酒", "喝半杯酒", "干一杯酒"),
    SOFT("🥤", "饮料无酒精", "喝一大口饮料", "喝半杯饮料", "干一杯特调饮料"),
    DARE("🎭", "搞笑大冒险", "做5个深蹲或夸右边室友", "模仿室友口头禅", "清唱一段副歌"),
}

val STATUS_PRESETS = listOf(
    StatusPreset("in_dorm", "🟢", "在寝"),
    StatusPreset("headphones", "🎧", "勿扰"),
    StatusPreset("sleeping", "😴", "补觉"),
    StatusPreset("canteen", "🍜", "可带饭"),
    StatusPreset("library", "📚", "学习"),
    StatusPreset("parcel", "📦", "拿快递"),
    StatusPreset("out", "🚶", "外出"),
)

val SOFT_REMINDER_TEMPLATES = listOf(
    ReminderTemplate("quiet_night", "🌙", "夜间静音结界", "夜间静音模式开启，建议戴上耳机保护早八灵魂。"),
    ReminderTemplate("trash_full", "🗑️", "垃圾桶告急", "垃圾桶快满啦，急需一位顺手英雄拯救。"),
    ReminderTemplate("alarm_ring", "⏰", "闹钟呼唤", "有只勤劳的闹钟响很久啦，主人快醒醒呀。"),
    ReminderTemplate("laundry_done", "🧺", "洗衣机提醒", "洗衣机洗完啦，记得及时取出晾晒。"),
    ReminderTemplate("window_air", "🌬️", "开窗通风", "寝室空气有点闷，方便的话开窗透透气吧。"),
)

val EXPENSE_CATEGORIES = listOf("水电费", "日用耗材", "聚餐酒水", "网费/桶装水", "其他AA")

val DRAW_PRESETS = listOf("凑人头听讲座", "派寝室代表开会", "下楼拿外卖", "搬大件快递", "给饮水机换水", "留守等查寝")

val ANON_POST_TAGS = listOf("💛 匿名夸夸", "💡 温和建议", "🌙 深夜树洞", "🎉 聚餐提议")

val ANON_ALIASES = listOf("匿名小海豹", "匿名早八人", "匿名外卖侠", "匿名夜猫子", "匿名干饭王", "匿名小橘猫", "匿名考神", "匿名摸鱼侠")

fun defaultHealthAreas(now: Long = System.currentTimeMillis()): List<HealthArea> = listOf(
    HealthArea("trash", "寝室垃圾桶", "🗑️", decayHours = 36, updatedAt = now, merit = 10),
    HealthArea("floor", "寝室地板", "🧹", decayHours = 72, updatedAt = now, merit = 15),
    HealthArea("sink", "洗手台/卫生间", "🚰", decayHours = 60, updatedAt = now, merit = 15),
    HealthArea("water", "桶装饮用水", "💧", decayHours = 96, updatedAt = now, merit = 20),
)

fun defaultLadyRules(): Map<String, LadyRuleItem> = linkedMapOf(
    "A" to LadyRuleItem("A", "指定牌", "指定在座任意一人接受本轮惩罚"),
    "2" to LadyRuleItem("2", "小姐牌（陪喝）", "成为本局陪喝小姐并先自罚；此后任何人受罚都需叫TA陪喝，忘叫者翻倍！"),
    "3" to LadyRuleItem("3", "逛三园", "发起“逛三园”接龙，卡壳或重复者受罚"),
    "4" to LadyRuleItem("4", "摸鼻子", "暗牌：随时悄悄摸鼻子，最后发现跟着摸的人受罚"),
    "5" to LadyRuleItem("5", "照相机", "暗牌：随时喊“照相机！”，全场定格，先动或笑场者受罚"),
    "6" to LadyRuleItem("6", "扭一扭", "“一棵柳树扭一扭”递增接龙，出错者受罚"),
    "7" to LadyRuleItem("7", "逢七过", "轮流报数，逢含 7 或 7 的倍数拍手喊“过”，喊错受罚"),
    "8" to LadyRuleItem("8", "厕所牌", "全场硬通货！只有持牌人可离席去洗手间，他人需征得同意"),
    "9" to LadyRuleItem("9", "自罚牌", "最干脆的牌——抽中者爽快自罚一份"),
    "10" to LadyRuleItem("10", "神经病牌", "大喊“我是神经病”！下一张 10 出现前谁搭理TA谁受罚"),
    "J" to LadyRuleItem("J", "左边喝", "抽牌者左手边的室友接受惩罚"),
    "Q" to LadyRuleItem("Q", "右边喝", "抽牌者右手边的室友接受惩罚"),
    "K" to LadyRuleItem("K", "埋地雷（公杯）", "前 3 张 K 往公杯加料或定规矩，第 4 张 K 一锅端！"),
)
