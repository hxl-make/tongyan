package com.tongyan.app.ui.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tongyan.app.model.DormState
import com.tongyan.app.model.GameAction
import com.tongyan.app.model.PenaltyMode
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.ui.components.MetaSegmentedTabs
import com.tongyan.app.ui.components.TyCard
import com.tongyan.app.ui.components.TyPill
import com.tongyan.app.ui.theme.Ty
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =========================================================================
// 4. 俄罗斯轮盘 & 16宫格踩雷 (Multi-Phone Strict Turn >=2 Players)
// =========================================================================

@Composable
fun RouletteMinesScreen(
    state: DormState,
    syncManager: LanSyncManager,
    onToast: (String) -> Unit,
    onGoLedger: () -> Unit,
    onOpenLan: () -> Unit,
    onSwitchIdentity: () -> Unit,
    onInviteQr: () -> Unit,
    onScanQr: () -> Unit,
) {
    val c = Ty.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val meId = state.activeMemberId
    val meName = state.playerNameOf(meId)
    val room = state.mp.roulette
    val penalty = PenaltyMode.entries.find { it.name == room.penalty } ?: PenaltyMode.TIPSY
    var tab by remember { mutableIntStateOf(0) }

    fun send(type: String, p1: String = "", n1: Int = 0) {
        scope.launch {
            syncManager.dispatchAction(GameAction(type, meId, p1 = p1, n1 = n1))
                .onSuccess { msg -> if (msg.isNotEmpty()) onToast(msg) }
                .onFailure { err -> onToast(err.message ?: "操作失败") }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MultiplayerStatusBar(state, syncManager, onOpenLan, onSwitchIdentity, onInviteQr, onScanQr) }
        item { PenaltyModeBar(penalty) { send("rl_penalty", p1 = it.name) } }
        item { MetaSegmentedTabs(listOf("🔫 俄罗斯轮盘", "💥 16宫格踩雷"), tab, onSelect = { tab = it }) }

        if (tab == 0) {
            val turnId = room.playerIds.getOrNull(room.turnIndex)
            val turnName = turnId?.let { state.playerNameOf(it) } ?: "玩家"
            val isMyTurn = room.phase == "playing" && turnId == meId

            if (room.phase == "lobby") {
                item {
                    MatchReadyLobbyCard(
                        title = "俄罗斯轮盘 · 匹配准备大厅",
                        subtitle = "至少 2 人入座且全员确认准备后旋转弹巢开局。",
                        minPlayers = 2,
                        state = state,
                        joinedIds = room.playerIds,
                        readyIds = room.readyIds,
                        startLabel = "装弹开局（${room.playerIds.size} 人）",
                        onJoin = { send("rl_join") },
                        onToggleReady = { send("rl_ready") },
                        onLeave = { send("rl_leave") },
                        onStart = { send("rl_start") },
                        extraSettings = {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("装弹数（6 弹槽）", fontSize = 13.sp, color = c.textMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(1, 2, 3).forEach { n ->
                                        FilterChip(selected = room.bullets == n, onClick = { send("rl_bullets", n1 = n) }, label = { Text("$n 发") })
                                    }
                                }
                            }
                        },
                    )
                }
            } else {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(6.dp, RoundedCornerShape(22.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.radialGradient(listOf(Color(0xFF263042), Color(0xFF111827))))
                            .padding(18.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (room.banged) "💥 ${room.lastActorName} 第 ${room.shotIndex} 枪中弹！"
                                else if (isMyTurn) "✨ 轮到你扣扳机（$meName）"
                                else "⏳ 等待 $turnName 在 TA 自己手机扣扳机",
                                color = if (room.banged) Color(0xFFFDE68A) else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                            )

                            RouletteCylinderView(chambers = room.chambers, shotIndex = room.shotIndex, banged = room.banged)

                            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (room.banged) Color(0xFF991B1B) else Color.Black.copy(alpha = 0.35f)).padding(12.dp)) {
                                Text(
                                    when {
                                        room.banged -> "💥 ${room.lastActorName} 接受惩罚：${penalty.full}"
                                        room.shotIndex == 0 -> "金属转轮已就绪（${room.bullets}/6 发实弹），仅当前回合手机可操作"
                                        else -> "😮‍💨 ${room.lastActorName} 空弹过关！剩 ${6 - room.shotIndex} 槽"
                                    },
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = isMyTurn && !room.banged,
                                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); send("rl_pull") },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(46.dp),
                                ) {
                                    Text(
                                        if (room.banged) "本局结束" else if (isMyTurn) "扣动扳机（$meName）" else "等 $turnName…",
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { send("rl_reset") },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                    modifier = Modifier.height(46.dp),
                                ) { Text("重置", color = Color.White) }
                            }
                        }
                    }
                }
            }
        } else {
            val mineTurnId = room.minePlayerIds.getOrNull(room.mineTurnIndex)
            val mineTurnName = mineTurnId?.let { state.playerNameOf(it) } ?: "玩家"
            val isMyMineTurn = room.minePhase == "playing" && mineTurnId == meId

            if (room.minePhase == "lobby") {
                item {
                    MatchReadyLobbyCard(
                        title = "16 宫格踩雷 · 匹配准备大厅",
                        subtitle = "至少 2 人入座且全员确认准备后埋雷开局。",
                        minPlayers = 2,
                        state = state,
                        joinedIds = room.minePlayerIds,
                        readyIds = room.mineReadyIds,
                        startLabel = "埋雷开局（${room.minePlayerIds.size} 人）",
                        onJoin = { send("mine_join") },
                        onToggleReady = { send("mine_ready") },
                        onLeave = { send("mine_leave") },
                        onStart = { send("mine_start") },
                        extraSettings = {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("暗雷数", fontSize = 13.sp, color = c.textMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(1, 2, 3, 4).forEach { n ->
                                        FilterChip(selected = room.mineCount == n, onClick = { send("mine_count", n1 = n) }, label = { Text("$n 雷") })
                                    }
                                }
                            }
                        },
                    )
                }
            } else {
                item {
                    TyCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (room.mineHit) "💥 ${room.mineLastActor} 踩雷！受罚：${penalty.half}"
                                else if (isMyMineTurn) "✨ 轮到你点一格（$meName）"
                                else "⏳ 等待 $mineTurnName 在自己手机翻格",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (room.mineHit) c.danger else c.text,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (row in 0 until 4) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (col in 0 until 4) {
                                        val idx = row * 4 + col
                                        val open = idx in room.revealedTiles
                                        val isMine = idx in room.mines
                                        val tileBrush = when {
                                            open && isMine -> Brush.linearGradient(listOf(Color(0xFFEF4444), Color(0xFF991B1B)))
                                            open -> Brush.linearGradient(listOf(Color(0xFF22C55E), Color(0xFF15803D)))
                                            else -> Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF1E293B)))
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .shadow(if (open) 1.dp else 4.dp, RoundedCornerShape(12.dp))
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(tileBrush)
                                                .border(1.dp, Color.White.copy(alpha = if (open) 0.35f else 0.16f), RoundedCornerShape(12.dp))
                                                .clickable(enabled = !open && !room.mineHit && isMyMineTurn) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    send("mine_tap", n1 = idx)
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                when { open && isMine -> "💣"; open -> "🍀"; else -> "${idx + 1}" },
                                                fontSize = if (open) 24.sp else 16.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = { send("mine_reset") }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().height(42.dp)) {
                            Text("重置回大厅", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item { DinnerSplitBanner(onGoLedger) }
    }
}

// =========================================================================
// 5. 数字炸弹 (Multi-Phone Turn-Based >=2 Players)
// =========================================================================

@Composable
fun NumberBombScreen(
    state: DormState,
    syncManager: LanSyncManager,
    onToast: (String) -> Unit,
    onGoLedger: () -> Unit,
    onOpenLan: () -> Unit,
    onSwitchIdentity: () -> Unit,
    onInviteQr: () -> Unit,
    onScanQr: () -> Unit,
) {
    val c = Ty.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val meId = state.activeMemberId
    val room = state.mp.bomb
    val penalty = PenaltyMode.entries.find { it.name == room.penalty } ?: PenaltyMode.TIPSY
    var input by remember { mutableStateOf("") }

    fun send(type: String, p1: String = "", n1: Int = 0) {
        scope.launch {
            syncManager.dispatchAction(GameAction(type, meId, p1 = p1, n1 = n1))
                .onSuccess { msg -> if (msg.isNotEmpty()) onToast(msg) }
                .onFailure { err -> onToast(err.message ?: "操作失败") }
        }
    }

    val turnId = room.playerIds.getOrNull(room.turnIndex)
    val turnName = turnId?.let { state.playerNameOf(it) } ?: "玩家"
    val isMyTurn = room.phase == "playing" && turnId == meId

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MultiplayerStatusBar(state, syncManager, onOpenLan, onSwitchIdentity, onInviteQr, onScanQr) }
        item { PenaltyModeBar(penalty) { send("bomb_penalty", p1 = it.name) } }

        if (room.phase == "lobby") {
            item {
                MatchReadyLobbyCard(
                    title = "数字炸弹 · 匹配准备大厅",
                    subtitle = "至少 2 人入座且全员确认准备后随机藏好炸弹（1–100）。",
                    minPlayers = 2,
                    state = state,
                    joinedIds = room.playerIds,
                    readyIds = room.readyIds,
                    startLabel = "埋下炸弹开局",
                    onJoin = { send("bomb_join") },
                    onToggleReady = { send("bomb_ready") },
                    onLeave = { send("bomb_leave") },
                    onStart = { send("bomb_start") },
                )
            }
        } else {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(5.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(if (room.boom) listOf(Color(0xFFDC2626), Color(0xFF7F1D1D)) else listOf(Color(0xFF4C1D95), Color(0xFF0866FF))))
                        .padding(22.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(if (room.boom) "💥 引爆炸弹" else "安全区间 · 第 ${room.attempts} 轮", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (room.boom) "${room.secret}" else "${room.low}  —  ${room.high}", fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, color = Color.White)
                        Text(room.lastLog.ifEmpty { "轮到 $turnName 报数" }, color = Color(0xFFFDE68A), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                }
            }
            item {
                TyCard {
                    if (!room.boom) {
                        if (isMyTurn) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it.filter(Char::isDigit).take(3) },
                                    label = { Text("轮到你报数 (${room.low}~${room.high})") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = {
                                        val g = input.toIntOrNull() ?: return@Button onToast("请输入整数")
                                        input = ""
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        send("bomb_guess", n1 = g)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(54.dp),
                                ) { Text("提交", fontWeight = FontWeight.Bold) }
                            }
                            val mid = (room.low + room.high) / 2
                            if (mid > room.low && mid < room.high) {
                                Spacer(Modifier.height(8.dp))
                                FilledTonalButton(onClick = { send("bomb_guess", n1 = mid) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text("直接折半报 $mid")
                                }
                            }
                        } else {
                            Text("⏳ 等待 $turnName 在 TA 自己手机上输入数字…", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                        }
                    } else {
                        Button(onClick = { send("bomb_reset") }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(10.dp)) {
                            Text("返回大厅再来一局", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item { DinnerSplitBanner(onGoLedger) }
    }
}

// =========================================================================
// 6. 室友实名派对卡 (Synced across all phones)
// =========================================================================

@Composable
private fun questionSubmitAction(
    draft: MutableState<String>,
    onToast: (String) -> Unit,
    submit: suspend (String) -> Result<String>,
): () -> Unit {
    val scope = rememberCoroutineScope()
    var submitting by remember { mutableStateOf(false) }
    return {
        val question = draft.value
        if (question.isNotBlank() && !submitting) {
            submitting = true
            scope.launch {
                try {
                    submit(question).onSuccess { message ->
                        if (draft.value == question) draft.value = ""
                        if (message.isNotEmpty()) onToast(message)
                    }.onFailure { onToast(it.message ?: "操作失败") }
                } finally {
                    submitting = false
                }
            }
        }
    }
}

@Composable
fun TipsyCardsScreen(
    state: DormState,
    syncManager: LanSyncManager,
    onToast: (String) -> Unit,
    onGoLedger: () -> Unit,
    onOpenLan: () -> Unit,
    onSwitchIdentity: () -> Unit,
    onInviteQr: () -> Unit,
    onScanQr: () -> Unit,
) {
    val c = Ty.colors
    val scope = rememberCoroutineScope()
    val meId = state.activeMemberId
    val room = state.mp.tipsy
    val penalty = PenaltyMode.entries.find { it.name == room.penalty } ?: PenaltyMode.TIPSY

    fun send(type: String, p1: String = "", n1: Int = 0) {
        scope.launch {
            syncManager.dispatchAction(GameAction(type, meId, p1 = p1, n1 = n1))
                .onSuccess { msg -> if (msg.isNotEmpty()) onToast(msg) }
                .onFailure { err -> onToast(err.message ?: "操作失败") }
        }
    }

    val cardGrad = when (room.deckTab) {
        0 -> listOf(Color(0xFF0866FF), Color(0xFF7C3AED))
        1 -> listOf(Color(0xFFBE185D), Color(0xFFF43F5E))
        2 -> listOf(Color(0xFF0F766E), Color(0xFF0866FF))
        else -> listOf(Color(0xFF312E81), Color(0xFF6D28D9))
    }
    val anonInput = rememberSaveable(meId) { mutableStateOf("") }
    val submitQuestion = questionSubmitAction(anonInput, onToast) { question ->
        syncManager.dispatchAction(GameAction("tipsy_add_anon", meId, p1 = question))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MultiplayerStatusBar(state, syncManager, onOpenLan, onSwitchIdentity, onInviteQr, onScanQr) }
        item { PenaltyModeBar(penalty) { send("tipsy_penalty", p1 = it.name) } }
        item {
            MetaSegmentedTabs(
                listOf("实名卡", "从来没有", "真心话", "🎭匿名盒(${room.anonQuestions.size})"),
                room.deckTab.coerceIn(0, 3),
                onSelect = { send("tipsy_draw", n1 = it) },
            )
        }
        if (room.deckTab == 3) {
            item {
                TyCard {
                    Text("🎭 悄悄往盒子塞一道匿名真心话问题", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Text("不记录出题人姓名，所有人轮流随机抽题回答。", fontSize = 12.sp, color = c.textMuted, modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = anonInput.value,
                            onValueChange = { anonInput.value = it.take(80) },
                            label = { Text("输入匿名真心话问题") },
                            placeholder = { Text("例：大学最尴尬的一次社死经历？") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = submitQuestion,
                            shape = RoundedCornerShape(10.dp),
                        ) { Text("匿名投入") }
                    }
                }
            }
        }
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(cardGrad))
                    .padding(24.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                    TyPill(
                        if (room.deckTab == 3) "🎭 盒内剩余 ${room.anonQuestions.size} 道匿名题"
                        else if (room.drawnByName.isNotEmpty()) "${room.drawnByName} 抽出的全员同步卡"
                        else "点击下方抽取全员同步派对卡",
                        bg = Color.White.copy(alpha = 0.2f),
                        fg = Color.White,
                    )
                    Text(
                        text = room.currentCard.ifEmpty {
                            if (room.deckTab == 3) "先在上方各自悄悄往盒子里投入匿名问题，再点击下方随机抽题！"
                            else "点击下方「抽下一张」，所有室友手机同步看到同一张派对题！"
                        },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        lineHeight = 29.sp,
                    )
                    Text("惩罚参考：${penalty.sip}", fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.85f))
                    Button(
                        onClick = { send("tipsy_draw", n1 = room.deckTab) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0866FF)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) { Text(if (room.deckTab == 3) "🎭 从匿名盒随机抽 1 题" else "🃏 抽下一张同步派对卡", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
                }
            }
        }
        item { DinnerSplitBanner(onGoLedger) }
    }
}

// =========================================================================
// 7. 逛三园 & 逢七过 3秒裁判器
// =========================================================================

private val GARDEN_THEMES = listOf("动物园", "水果园", "蔬菜园", "校园食堂菜", "常见奶茶品牌", "宿舍日用品", "中国省份/城市", "热门手游/动漫")

@Composable
fun RhythmRefereeScreen(onGoLedger: () -> Unit) {
    val c = Ty.colors
    val haptic = LocalHapticFeedback.current
    var penalty by remember { mutableStateOf(PenaltyMode.TIPSY) }
    var tab by remember { mutableIntStateOf(0) }
    var theme by remember { mutableStateOf(GARDEN_THEMES.first()) }
    var running by remember { mutableStateOf(false) }
    var remainingMs by remember { mutableLongStateOf(3000L) }
    var streak by remember { mutableIntStateOf(0) }
    var timedOut by remember { mutableStateOf(false) }
    var curNum by remember { mutableIntStateOf(1) }
    var sevenErr by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(running, streak) {
        if (!running) return@LaunchedEffect
        remainingMs = 3000L
        timedOut = false
        while (running && remainingMs > 0L) {
            delay(50L)
            remainingMs = (remainingMs - 50L).coerceAtLeast(0L)
        }
        if (running && remainingMs == 0L) {
            running = false
            timedOut = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PenaltyModeBar(penalty) { penalty = it } }
        item { MetaSegmentedTabs(listOf("🌸 逛三园 3秒裁判", "7️⃣ 逢七过拍手"), tab, onSelect = { tab = it }) }

        if (tab == 0) {
            item {
                TyCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("当前主题：$theme", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.text)
                        TextButton(onClick = { theme = GARDEN_THEMES.random(); running = false; timedOut = false; streak = 0; remainingMs = 3000L }) { Text("换主题") }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(if (timedOut) "⏰ 超时出局！" else "%.1f s".format(remainingMs / 1000f), fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, color = if (timedOut || remainingMs < 1000L) c.danger else c.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { remainingMs / 3000f }, modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(99.dp)), color = if (remainingMs < 1000L) c.danger else c.primary, trackColor = c.tonal)
                    Text(if (timedOut) "卡壳啦！本轮已连击 $streak 次，受罚：${penalty.sip}" else "已连击 $streak 次 · 轮流说出一个不重复的词", fontSize = 13.sp, color = if (timedOut) c.danger else c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = { if (!running) { streak = 1; running = true } else streak++ }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp)) {
                        Text(if (running) "✅ 接上了！下一个人（重置 3 秒）" else "▶ 开始 3 秒接龙", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            item {
                val shouldPass = curNum % 7 == 0 || curNum.toString().contains('7')
                TyCard {
                    Text("逢含 7 或 7 的倍数拍手喊“过”", fontSize = 14.sp, color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Text("$curNum", fontSize = 52.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, color = if (sevenErr != null) c.danger else c.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    if (sevenErr != null) Text(sevenErr!!, color = c.danger, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    Spacer(Modifier.height(14.dp))
                    if (sevenErr == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { if (shouldPass) { sevenErr = "💥 $curNum 应该拍手喊过！受罚：${penalty.sip}"; haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else curNum++ }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(48.dp)) { Text("直接喊 $curNum", fontWeight = FontWeight.Bold) }
                            FilledTonalButton(onClick = { if (!shouldPass) { sevenErr = "💥 $curNum 不是 7 的倍数也不含 7！受罚：${penalty.sip}"; haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else curNum++ }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(48.dp)) { Text("👏 拍手喊过", fontWeight = FontWeight.Bold) }
                        }
                    } else {
                        Button(onClick = { curNum = 1; sevenErr = null }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(46.dp)) { Text("从 1 重新开始", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        item { DinnerSplitBanner(onGoLedger) }
    }
}

// =========================================================================
// 8. 谁是卧底 (Multi-Phone: Own Ready + Own Secret Word + Own Vote, ZERO Phone Passing!)
// =========================================================================

@Composable
fun UndercoverScreen(
    state: DormState,
    syncManager: LanSyncManager,
    onToast: (String) -> Unit,
    onOpenLan: () -> Unit,
    onSwitchIdentity: () -> Unit,
    onInviteQr: () -> Unit,
    onScanQr: () -> Unit,
) {
    val c = Ty.colors
    val scope = rememberCoroutineScope()
    val meId = state.activeMemberId
    val meName = state.playerNameOf(meId)
    val room = state.mp.undercover

    var customCiv by remember(room.customCivWord) { mutableStateOf(room.customCivWord) }
    var customSpy by remember(room.customSpyWord) { mutableStateOf(room.customSpyWord) }
    var showMyWord by remember(room.phase, meId) { mutableStateOf(false) }

    fun send(type: String, p1: String = "", p2: String = "", b1: Boolean = false) {
        scope.launch {
            syncManager.dispatchAction(GameAction(type, meId, p1 = p1, p2 = p2, b1 = b1))
                .onSuccess { msg -> if (msg.isNotEmpty()) onToast(msg) }
                .onFailure { err -> onToast(err.message ?: "操作失败") }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MultiplayerStatusBar(state, syncManager, onOpenLan, onSwitchIdentity, onInviteQr, onScanQr) }

        when (room.phase) {
            "lobby" -> item {
                MatchReadyLobbyCard(
                    title = "谁是卧底 · 匹配准备大厅",
                    subtitle = "至少 3 人入座且每人确认准备后独立发词到各自手机，绝不传手机！",
                    minPlayers = 3,
                    state = state,
                    joinedIds = room.joinedIds,
                    readyIds = room.readyIds,
                    startLabel = "独立发词开局（${room.joinedIds.size} 人）",
                    onJoin = { send("uc_join") },
                    onToggleReady = { send("uc_ready") },
                    onLeave = { send("uc_leave") },
                    onStart = { send("uc_start", customCiv, customSpy, b1 = true) },
                    extraSettings = {
                        Text("可选：自定义本局词语（留空则自动抽取校园词库）", fontSize = 12.sp, color = c.textMuted)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = customCiv, onValueChange = { customCiv = it }, label = { Text("平民词") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = customSpy, onValueChange = { customSpy = it }, label = { Text("卧底词") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    },
                )
            }

            "playing", "finished" -> {
                val mySecretWord = room.wordsByMember[meId]
                val aliveIds = room.joinedIds.filterNot { it in room.eliminatedIds }
                val amAlive = meId in aliveIds
                val myVoteTarget = room.votesByMember[meId]

                // 1. Private Own-Phone Secret Word Card (NEVER shows other people's words!)
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(6.dp, RoundedCornerShape(22.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A))))
                            .padding(20.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("$meName 的专属词卡", color = Color(0xFF93C5FD), fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                TyPill("第 ${room.roundNumber} 轮 · 仅本机可见", bg = Color.White.copy(alpha = 0.14f), fg = Color.White)
                            }
                            if (mySecretWord == null) {
                                Text("你不在本局玩家名单中（观战模式）", color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .clickable { showMyWord = !showMyWord }
                                        .padding(22.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (showMyWord) mySecretWord else "🔒 点击查看我的专属词语",
                                        color = if (showMyWord) Color(0xFFFFE082) else Color.White.copy(alpha = 0.85f),
                                        fontSize = if (showMyWord) 30.sp else 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Button(
                                    onClick = { showMyWord = !showMyWord },
                                    colors = ButtonDefaults.buttonColors(containerColor = if (showMyWord) Color.White.copy(alpha = 0.2f) else Color(0xFFE5B84B), contentColor = if (showMyWord) Color.White else Color(0xFF1F1600)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().height(42.dp),
                                ) { Text(if (showMyWord) "🙈 隐藏我的词语（防偷窥）" else "👀 查看我的词语", fontWeight = FontWeight.ExtraBold) }
                            }
                        }
                    }
                }

                // 2. Own-Phone Secret Voting & Game Reveal
                item {
                    TyCard {
                        if (room.phase == "finished") {
                            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.primaryContainer).padding(12.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(room.winnerBanner, fontWeight = FontWeight.ExtraBold, color = c.onPrimaryContainer)
                                    val spyName = state.playerNameOf(room.spyId)
                                    Text("平民词：${room.civWord} · 卧底词：${room.spyWord}（卧底：$spyName）", fontSize = 13.sp, color = c.onPrimaryContainer)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        } else if (room.lastSummary.isNotEmpty()) {
                            Text(room.lastSummary, fontSize = 13.sp, color = c.primary, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("各自手机秘密投票", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                            TyPill("已投 ${room.votesByMember.size}/${aliveIds.size} 人", bg = c.tonal, fg = c.text)
                        }
                        Spacer(Modifier.height(8.dp))

                        room.joinedIds.forEach { pid ->
                            val pName = state.playerNameOf(pid)
                            val isGuest = state.isGuestPlayer(pid)
                            val out = pid in room.eliminatedIds
                            val votedThis = myVoteTarget == pid
                            val hasVoted = pid in room.votesByMember
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        pName + (if (pid == meId) "（本机）" else if (isGuest) "（访客）" else "") + (if (out) " · 已出局" else ""),
                                        color = if (out) c.textMuted else c.text,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (!out && room.phase == "playing") {
                                        Text(if (hasVoted) "✅ 已完成投票" else "⏳ 思考投票中…", fontSize = 11.5.sp, color = if (hasVoted) c.ok else c.textMuted)
                                    }
                                }
                                if (room.phase == "playing" && !out && amAlive) {
                                    Button(
                                        onClick = { send("uc_vote", p1 = pid) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (votedThis) c.ok else c.primary,
                                            contentColor = Color.White,
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(34.dp),
                                    ) { Text(if (votedThis) "✓ 已投TA" else "投给TA", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                }
                            }
                            HorizontalDivider(color = c.outline.copy(alpha = 0.6f))
                        }

                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = { send("uc_reset") }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().height(42.dp)) {
                            Text("返回准备大厅开新局", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 9. “谁最可能…” (Multi-Phone Simultaneous Blind Vote, ZERO Phone Passing!)
// =========================================================================

@Composable
fun MostLikelyScreen(
    state: DormState,
    syncManager: LanSyncManager,
    onToast: (String) -> Unit,
    onOpenLan: () -> Unit,
    onSwitchIdentity: () -> Unit,
    onInviteQr: () -> Unit,
    onScanQr: () -> Unit,
) {
    val c = Ty.colors
    val scope = rememberCoroutineScope()
    val meId = state.activeMemberId
    val meName = state.playerNameOf(meId)
    val room = state.mp.mostLikely
    val myChoice = room.votesByMember[meId]
    val anonPromptDraft = rememberSaveable(meId) { mutableStateOf("") }
    val submitQuestion = questionSubmitAction(anonPromptDraft, onToast) { question ->
        syncManager.dispatchAction(GameAction("ml_add_prompt", meId, p1 = question))
    }

    fun send(type: String, p1: String = "") {
        scope.launch {
            syncManager.dispatchAction(GameAction(type, meId, p1 = p1))
                .onSuccess { msg -> if (msg.isNotEmpty()) onToast(msg) }
                .onFailure { err -> onToast(err.message ?: "操作失败") }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MultiplayerStatusBar(state, syncManager, onOpenLan, onSwitchIdentity, onInviteQr, onScanQr) }
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(5.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF0866FF), Color(0xFF6366F1))))
                    .padding(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TyPill(
                            (if (room.isAnonPrompt) "🎭 室友匿名投稿 · " else "") + "盲投 ${room.votesByMember.size} 人",
                            bg = Color.White.copy(alpha = 0.2f),
                            fg = Color.White,
                        )
                        TextButton(onClick = { send("ml_next") }) { Text("换一题", color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                    Text(room.prompt, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, lineHeight = 28.sp)
                }
            }
        }
        item {
            TyCard {
                Text("🎭 匿名投稿一道「谁最可能…」题目", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = anonPromptDraft.value,
                        onValueChange = { anonPromptDraft.value = it.take(48) },
                        label = { Text("输入题目（不显示出题人）") },
                        placeholder = { Text("例：今年脱单成功？") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = submitQuestion,
                        shape = RoundedCornerShape(10.dp),
                    ) { Text("匿名出题") }
                }
            }
        }

        item {
            TyCard {
                if (!room.revealed) {
                    Text(
                        if (myChoice != null) "✅ 你（$meName）已完成秘密投票，等待其他室友在各自手机投票"
                        else "请在你的手机上秘密选择 1 位室友（全员投完自动开奖）：",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.text,
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.allGamePlayers().forEach { m ->
                            val picked = myChoice == m.id
                            Button(
                                onClick = { send("ml_vote", p1 = m.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (picked) c.primary else c.tonal,
                                    contentColor = if (picked) Color.White else c.text,
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                            ) {
                                val label = m.name + if (m.isGuest) "（访客）" else ""
                                Text(if (picked) "✓ 我投给了 $label" else "秘密投给 $label", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (room.votesByMember.size >= 2) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { send("ml_reveal") }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().height(42.dp)) {
                            Text("立即提前揭晓（当前已投 ${room.votesByMember.size} 人）", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    val counts = room.votesByMember.values.groupingBy { it }.eachCount()
                    val total = room.votesByMember.size.coerceAtLeast(1)
                    val sorted = state.allGamePlayers().sortedByDescending { counts[it.id] ?: 0 }
                    Text("👑 全员票选结果同步揭晓", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Spacer(Modifier.height(10.dp))
                    sorted.forEachIndexed { idx, m ->
                        val v = counts[m.id] ?: 0
                        Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text((if (idx == 0 && v > 0) "👑 " else "") + m.name, fontWeight = FontWeight.Bold, color = c.text)
                                Text("$v 票", fontWeight = FontWeight.Bold, color = c.primary)
                            }
                            LinearProgressIndicator(
                                progress = { v.toFloat() / total },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                                color = if (idx == 0) c.primary else c.textMuted,
                                trackColor = c.tonal,
                            )
                        }
                    }
                    Button(onClick = { send("ml_next") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(46.dp)) {
                        Text("下一题", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
