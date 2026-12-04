package com.tongyan.app.ui.games

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.tongyan.app.domain.PokerEngine
import com.tongyan.app.model.DormState
import com.tongyan.app.model.GameAction
import com.tongyan.app.model.PenaltyMode
import com.tongyan.app.sync.LanRole
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.ui.components.MetaSegmentedTabs
import com.tongyan.app.ui.components.TyCard
import com.tongyan.app.ui.components.TyPill
import com.tongyan.app.ui.theme.Ty
import kotlinx.coroutines.launch
import kotlin.math.sqrt

@Composable
internal fun MultiplayerStatusBar(
    state: DormState,
    syncManager: LanSyncManager,
    onOpenLan: () -> Unit,
    onSwitchIdentity: () -> Unit,
    onInviteQr: () -> Unit = {},
    onScanQr: () -> Unit = {},
) {
    val c = Ty.colors
    val role by syncManager.role.collectAsState()
    val hostAddr by syncManager.hostAddress.collectAsState()
    val meName = state.playerNameOf(state.activeMemberId)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = c.surface,
        shadowElevation = if (c.isDark) 0.dp else 1.5.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).clickable(onClick = onOpenLan),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(if (role == LanRole.OFFLINE) c.warm else c.ok))
                    Column {
                        Text(
                            text = when (role) {
                                LanRole.HOST -> "Wi-Fi 主机 · $hostAddr"
                                LanRole.CLIENT -> "已连入实时联机房"
                                LanRole.OFFLINE -> "同 Wi-Fi 多机联机 · 跨寝可扫"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (role == LanRole.OFFLINE) c.primary else c.ok,
                        )
                        Text(
                            if (state.gameGuests.isNotEmpty()) "本寝 ${state.members.size} 人 + 跨寝访客 ${state.gameGuests.size} 人"
                            else "外寝好友点右侧扫码直接入局，不改寝室名单",
                            fontSize = 11.sp,
                            color = c.textMuted,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(c.tonal)
                        .clickable(onClick = onSwitchIdentity)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                ) {
                    Text("$meName ▾", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.primary)
                        .clickable(onClick = onInviteQr)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("📷 亮出二维码邀人", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.primaryContainer)
                        .clickable(onClick = onScanQr)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("🔍 扫码加入外寝房", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
internal fun PenaltyModeBar(mode: PenaltyMode, onSelect: (PenaltyMode) -> Unit) {
    val c = Ty.colors
    TyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PenaltyMode.entries.forEach { item ->
                val sel = item == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) c.primary else c.tonal)
                        .clickable { onSelect(item) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${item.icon} ${item.label}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sel) Color.White else c.text,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            text = "轻罚：${mode.sip} · 中罚：${mode.half} · 重罚：${mode.full}",
            fontSize = 12.sp,
            color = c.textMuted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
internal fun MatchReadyLobbyCard(
    title: String,
    subtitle: String,
    minPlayers: Int,
    state: DormState,
    joinedIds: List<String>,
    readyIds: List<String>,
    startLabel: String,
    onJoin: () -> Unit,
    onToggleReady: () -> Unit,
    onLeave: () -> Unit,
    onStart: () -> Unit,
    extraSettings: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = Ty.colors
    val meId = state.activeMemberId
    val meName = state.playerNameOf(meId)
    val isJoined = meId in joinedIds
    val isReady = meId in readyIds
    val readyCount = joinedIds.count { it in readyIds }
    val targetCount = maxOf(minPlayers, joinedIds.size)
    val allReady = joinedIds.size >= minPlayers && joinedIds.all { it in readyIds }
    val notReadyNames = joinedIds.filterNot { it in readyIds }.map { state.playerNameOf(it) }

    TyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text)
                Text(subtitle, fontSize = 12.sp, color = c.textMuted)
            }
            TyPill(
                text = if (allReady) "✅ $readyCount/$targetCount 全员就绪" else "$readyCount/$targetCount 已准备",
                bg = if (allReady) c.okContainer else c.primaryContainer,
                fg = if (allReady) c.ok else c.onPrimaryContainer,
            )
        }

        Spacer(Modifier.height(14.dp))

        // Honor-of-Kings style Circular Ready Avatar Strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(joinedIds) { pid ->
                val name = state.playerNameOf(pid)
                val isGuest = state.isGuestPlayer(pid)
                val ready = pid in readyIds
                val isMe = pid == meId
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (ready) 3.dp else 2.dp,
                                    color = if (ready) c.ok else c.warm,
                                    shape = CircleShape,
                                )
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(if (ready) c.okContainer else c.tonal),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = name.takeLast(1),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (ready) c.ok else c.text,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (ready) c.ok else c.warm)
                                .border(1.5.dp, c.surface, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (ready) "✓" else "…", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Text(
                        text = if (isMe) "$name(我)" else if (isGuest) "$name·访" else name,
                        fontSize = 12.sp,
                        fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                        color = c.text,
                    )
                    Text(
                        text = if (ready) "已准备" else "未准备",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (ready) c.ok else c.warm,
                    )
                }
            }
            val missingSlots = (minPlayers - joinedIds.size).coerceAtLeast(0)
            items(missingSlots) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, c.outline, CircleShape)
                            .background(c.ground),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+", fontSize = 20.sp, color = c.textMuted, fontWeight = FontWeight.Bold)
                    }
                    Text("空位", fontSize = 12.sp, color = c.textMuted)
                    Text("待入座", fontSize = 10.5.sp, color = c.textMuted)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { (readyCount.toFloat() / targetCount.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
            color = if (allReady) c.ok else c.primary,
            trackColor = c.tonal,
        )

        if (extraSettings != null) {
            Spacer(Modifier.height(10.dp))
            extraSettings()
        }

        Spacer(Modifier.height(14.dp))
        // Step 1: Join & Personal Ready Confirmation
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isJoined) {
                OutlinedButton(
                    onClick = onJoin,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(44.dp),
                ) { Text("先入座", fontWeight = FontWeight.SemiBold) }
                Button(
                    onClick = onToggleReady,
                    colors = ButtonDefaults.buttonColors(containerColor = c.ok, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(44.dp),
                ) { Text("✅ 确认准备（$meName）", fontWeight = FontWeight.Bold) }
            } else {
                Button(
                    onClick = onToggleReady,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isReady) c.tonal else c.ok,
                        contentColor = if (isReady) c.text else Color.White,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(44.dp),
                ) {
                    Text(
                        if (isReady) "取消准备（$meName）" else "✅ 确认准备（$meName）",
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedButton(
                    onClick = onLeave,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(44.dp),
                ) { Text("退出") }
            }
        }

        Spacer(Modifier.height(8.dp))
        // Step 2: Match Start (UNLOCKS ONLY WHEN ALL SEATED PLAYERS >= minPlayers ARE READY!)
        Button(
            enabled = allReady,
            onClick = onStart,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(46.dp),
        ) {
            Text(
                text = when {
                    allReady -> "🚀 全员已准备 · $startLabel"
                    joinedIds.size < minPlayers -> "还差 ${minPlayers - joinedIds.size} 位室友加入并准备"
                    else -> "⏳ 等待 ${notReadyNames.joinToString("、")} 点击确认准备…"
                },
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
internal fun DinnerSplitBanner(onGoLedger: () -> Unit) {
    val c = Ty.colors
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onGoLedger),
        shape = RoundedCornerShape(14.dp),
        color = c.surface,
        shadowElevation = if (c.isDark) 0.dp else 1.5.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("🍻 聚餐散场了？一键去记寝室聚餐 AA", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Text("去账本 →", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.primary)
        }
    }
}

// =========================================================================
// 1. 小姐牌 (Strict Multi-Phone Turn-Based: >=2 Players, Own Phone Draws Only)
// =========================================================================

@Composable
fun LadyCardScreen(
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
    val room = state.mp.lady
    val penalty = PenaltyMode.entries.find { it.name == room.penalty } ?: PenaltyMode.TIPSY
    var editingRank by remember { mutableStateOf<String?>(null) }

    fun send(type: String, p1: String = "", p2: String = "", n1: Int = 0, b1: Boolean = false, onSaved: () -> Unit = {}) =
        scope.launch {
            syncManager.dispatchAction(GameAction(type, meId, p1, p2, n1, b1))
                .onSuccess { msg ->
                    onSaved()
                    if (msg.isNotEmpty()) onToast(msg)
                }
                .onFailure { err -> onToast(err.message ?: "操作失败") }
        }

    val currentTurnId = room.currentTurnId()
    val currentTurnName = currentTurnId?.let { state.playerNameOf(it) } ?: "玩家"
    val isMyTurn = room.phase == "playing" && currentTurnId == meId
    val lastCard = room.lastCard?.toPlayingCard()
    val rule = lastCard?.let { state.ladyRules[it.rank] }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MultiplayerStatusBar(state, syncManager, onOpenLan, onSwitchIdentity, onInviteQr, onScanQr) }
        item { PenaltyModeBar(penalty) { send("lady_penalty", p1 = it.name) } }

        if (room.phase == "lobby") {
            item {
                MatchReadyLobbyCard(
                    title = "小姐牌 · 匹配准备大厅",
                    subtitle = "至少 2 人入座且每人确认准备后开局，仅本人回合可翻牌。",
                    minPlayers = 2,
                    state = state,
                    joinedIds = room.playerIds,
                    readyIds = room.readyIds,
                    startLabel = "洗牌开局（${room.playerIds.size} 人）",
                    onJoin = { send("lady_join") },
                    onToggleReady = { send("lady_ready") },
                    onLeave = { send("lady_leave") },
                    onStart = { send("lady_start") },
                )
            }
        } else {
            // Luxury Velvet Card Table (Live Synced)
            item {
                TabletopStage {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (room.phase == "finished") "本局 52 张牌已抽完"
                                else if (isMyTurn) "✨ 轮到你抽牌了（$meName）"
                                else "⏳ 等待 $currentTurnName 在 TA 手机抽牌",
                                color = if (isMyTurn) Color(0xFFFFE082) else Color.White.copy(alpha = 0.9f),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            TyPill("余牌 ${room.deck.size}/52", bg = Color.Black.copy(alpha = 0.35f), fg = Color.White)
                        }

                        // Live player turn order strip
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(room.playerIds) { pid ->
                                val pName = state.playerNameOf(pid)
                                val active = pid == currentTurnId && room.phase == "playing"
                                TyPill(
                                    text = (if (active) "👉 " else "") + pName + if (pid == meId) "(我)" else "",
                                    bg = if (active) Color(0xFFE5B84B) else Color.White.copy(alpha = 0.14f),
                                    fg = if (active) Color(0xFF1F1600) else Color.White,
                                )
                            }
                        }

                        // Stacked deck + Live 3D flipped card visible to all roommates
                        Box(
                            modifier = Modifier
                                .padding(vertical = 4.dp)
                                .clickable(enabled = isMyTurn) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    send("lady_draw")
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(modifier = Modifier.offset(x = (-4).dp, y = 4.dp)) {
                                PokerCardView(card = null, faceUp = false, compact = false, tiltDeg = -5f)
                            }
                            PokerCardView(
                                card = lastCard,
                                faceUp = lastCard != null,
                                compact = false,
                                tiltDeg = if (lastCard != null) 2f else 0f,
                            )
                        }

                        if (lastCard != null && rule != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.Black.copy(alpha = 0.34f))
                                    .border(1.dp, Color(0xFFE5B84B).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "${room.lastDrawerName} 抽到 ${lastCard.symbol}${lastCard.rank} · ${rule.title}",
                                        color = Color(0xFFFFE082),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.5.sp,
                                    )
                                    Text(rule.desc, color = Color.White.copy(alpha = 0.92f), fontSize = 13.sp)
                                    Text(
                                        "本轮惩罚参考：${if (lastCard.rank == "K" && room.kingCount == 4) penalty.full else penalty.sip}",
                                        color = Color(0xFF93C5FD),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        } else {
                            Text(
                                if (isMyTurn) "你是第一位！点击下方按钮翻出你的第一张牌" else "等待 $currentTurnName 翻牌，结果会实时同步到你的手机",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                            )
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = isMyTurn,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    send("lady_draw")
                                },
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFE5B84B),
                                    contentColor = Color(0xFF1F1600),
                                    disabledContainerColor = Color.White.copy(alpha = 0.16f),
                                    disabledContentColor = Color.White.copy(alpha = 0.65f),
                                ),
                            ) {
                                Text(
                                    if (room.phase == "finished") "已抽完"
                                    else if (isMyTurn) "🃏 翻我的牌（$meName）"
                                    else "等待 $currentTurnName 抽牌…",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.5.sp,
                                )
                            }
                            OutlinedButton(
                                onClick = { send("lady_reset") },
                                modifier = Modifier.height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFE5B84B).copy(alpha = 0.7f)),
                            ) { Text("重置", color = Color(0xFFFFE082), fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }

        // 2x2 Live Identity Tracker
        item {
            TyCard {
                Text("本局实时身份牌追踪（全员同步）", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusMiniBox("👑 陪喝小姐(2)", room.ladyHolderName, Modifier.weight(1f))
                    StatusMiniBox("🚻 厕所牌(8)", room.toiletHolderName, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusMiniBox("🤪 神经病(10)", room.crazyHolderName, Modifier.weight(1f))
                    StatusMiniBox("💣 公杯 K 进度", "${room.kingCount} / 4" + if (room.kingCount == 4) " 爆杯!" else "", Modifier.weight(1f))
                }
            }
        }

        // Custom A-K Rules
        item {
            TyCard {
                Text("自定义 A–K 寝室牌规", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PokerEngine.RANKS) { r ->
                        val item = state.ladyRules[r]
                        AssistChip(onClick = { editingRank = r }, label = { Text("$r ${item?.title?.take(4) ?: ""}", fontSize = 12.sp) })
                    }
                }
            }
        }

        item { DinnerSplitBanner(onGoLedger) }
    }

    editingRank?.let { r ->
        val cur = state.ladyRules[r]
        var rTitle by remember(r) { mutableStateOf(cur?.title ?: "") }
        var rDesc by remember(r) { mutableStateOf(cur?.desc ?: "") }
        var saving by remember(r) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { editingRank = null },
            containerColor = c.surface,
            titleContentColor = c.text,
            textContentColor = c.text,
            title = { Text("自定义牌面 [$r] 规则", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = rTitle, onValueChange = { rTitle = it }, label = { Text("规则名") }, singleLine = true)
                    OutlinedTextField(value = rDesc, onValueChange = { rDesc = it }, label = { Text("规则说明") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(enabled = !saving && rTitle.isNotBlank(), onClick = {
                    if (saving) return@Button
                    saving = true
                    val title = rTitle
                    val desc = rDesc
                    send("lady_rule", title, desc, PokerEngine.RANKS.indexOf(r)) {
                        if (editingRank == r && rTitle == title && rDesc == desc) editingRank = null
                    }.invokeOnCompletion { saving = false }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editingRank = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun StatusMiniBox(label: String, value: String, modifier: Modifier = Modifier) {
    val c = Ty.colors
    Box(modifier = modifier.clip(RoundedCornerShape(12.dp)).background(c.ground).padding(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 11.5.sp, color = c.textMuted)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.text)
        }
    }
}

// =========================================================================
// 2. 趣味炸金花 (Real Multi-Phone Poker: Private Own Hand + Turn Enforcement)
// =========================================================================

@Composable
fun ZhajinhuaScreen(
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
    val room = state.mp.zjh
    val penalty = PenaltyMode.entries.find { it.name == room.penalty } ?: PenaltyMode.TIPSY

    fun send(type: String, p1: String = "", b1: Boolean = false) {
        scope.launch {
            syncManager.dispatchAction(GameAction(type, meId, p1 = p1, b1 = b1))
                .onSuccess { msg -> if (msg.isNotEmpty()) onToast(msg) }
                .onFailure { err -> onToast(err.message ?: "操作失败") }
        }
    }

    val mySeat = room.players.find { it.memberId == meId }
    val curTurnId = room.currentTurnMemberId()
    val curTurnName = room.players.find { it.memberId == curTurnId }?.name ?: "玩家"
    val isMyTurn = room.phase == "playing" && curTurnId == meId

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { MultiplayerStatusBar(state, syncManager, onOpenLan, onSwitchIdentity, onInviteQr, onScanQr) }
        item {
            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.warmContainer).padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text("🎭 纯寝室饮品/大冒险积分娱乐 · 每人仅可在自己手机偷看自己的底牌", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.onWarmContainer)
            }
        }
        item { PenaltyModeBar(penalty) { send("zjh_penalty", p1 = it.name) } }

        if (room.phase == "lobby") {
            item {
                MatchReadyLobbyCard(
                    title = "趣味炸金花 · 匹配准备大厅",
                    subtitle = "至少 2 人入座并全员确认准备后发牌，对手底牌全程加密。",
                    minPlayers = 2,
                    state = state,
                    joinedIds = room.joinedIds,
                    readyIds = room.readyIds,
                    startLabel = "发牌开局（${room.joinedIds.size} 人）",
                    onJoin = { send("zjh_join") },
                    onToggleReady = { send("zjh_ready") },
                    onLeave = { send("zjh_leave") },
                    onStart = { send("zjh_start") },
                    extraSettings = {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("开启 235 压豹子", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Switch(checked = room.rule235, onCheckedChange = { send("zjh_rule235", b1 = it) })
                        }
                    },
                )
            }
        } else {
            item {
                TabletopStage {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            CasinoChipBadge(amount = room.pot, suffix = "奖池分", gold = true)
                            TyPill(
                                text = if (room.phase == "finished") "已分出胜负" else if (isMyTurn) "✨ 轮到你操作" else "等待 $curTurnName",
                                bg = if (isMyTurn) Color(0xFFE5B84B) else Color.Black.copy(alpha = 0.35f),
                                fg = if (isMyTurn) Color(0xFF1F1600) else Color.White,
                            )
                        }

                        // Strictly private seat rendering: ONLY meId sees own peeked cards until showdown!
                        room.players.forEach { seat ->
                            val isMe = seat.memberId == meId
                            val isSeatTurn = room.phase == "playing" && seat.memberId == curTurnId
                            val revealCards = room.phase == "finished" || (isMe && seat.peeked)
                            val badge = when {
                                seat.folded -> "已弃牌"
                                revealCards -> PokerEngine.evaluateZjh(seat.cards.map { it.toPlayingCard() }).label
                                seat.peeked -> "已看牌"
                                else -> "暗牌"
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.Black.copy(alpha = if (seat.folded) 0.16f else 0.30f))
                                    .border(
                                        width = if (isSeatTurn) 1.8.dp else 1.dp,
                                        color = if (isSeatTurn) Color(0xFFE5B84B) else Color.White.copy(alpha = if (isMe) 0.25f else 0.12f),
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .padding(10.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            (if (isSeatTurn) "👉 " else "") + seat.name + if (isMe) "（本机）" else "",
                                            color = if (isSeatTurn) Color(0xFFFFE082) else Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            TyPill(badge, bg = if (revealCards) Color(0xFFE5B84B) else Color.White.copy(alpha = 0.16f), fg = if (revealCards) Color(0xFF1F1600) else Color.White)
                                            CasinoChipBadge(amount = seat.bet, suffix = "分", gold = false)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            val tilts = listOf(-4f, 0f, 4f)
                                            seat.cards.forEachIndexed { idx, cardDto ->
                                                PokerCardView(cardDto.toPlayingCard(), faceUp = revealCards, compact = true, tiltDeg = tilts[idx])
                                            }
                                        }
                                        if (isMyTurn && !isMe && !seat.folded) {
                                            Button(
                                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); send("zjh_compare", p1 = seat.memberId) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0A369D)),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                modifier = Modifier.height(34.dp),
                                            ) { Text("⚔️ 比牌", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                }
                            }
                        }

                        // Live table log
                        Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.34f)).padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text(
                                room.winnerText.ifEmpty { room.log },
                                color = if (room.winnerText.isNotEmpty()) Color(0xFFFFE082) else Color.White.copy(alpha = 0.9f),
                                fontSize = 12.5.sp,
                                fontWeight = if (room.winnerText.isNotEmpty()) FontWeight.Bold else FontWeight.Medium,
                            )
                        }

                        // Controls strictly bound to THIS phone's player
                        if (room.phase == "playing") {
                            if (mySeat != null && !mySeat.folded) {
                                val callCost = if (mySeat.peeked) room.baseBet * 2 else room.baseBet
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!mySeat.peeked) {
                                        Button(
                                            onClick = { send("zjh_peek") },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0866FF)),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(42.dp),
                                        ) { Text("👀 看我的牌", fontWeight = FontWeight.Bold) }
                                    }
                                    Button(
                                        enabled = isMyTurn,
                                        onClick = { send("zjh_call") },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFE5B84B),
                                            contentColor = Color(0xFF1F1600),
                                            disabledContainerColor = Color.White.copy(alpha = 0.15f),
                                            disabledContentColor = Color.White.copy(alpha = 0.6f),
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(42.dp),
                                    ) {
                                        Text(
                                            if (!isMyTurn) "等 $curTurnName…" else if (mySeat.peeked) "跟注 +$callCost" else "闷跟 +$callCost",
                                            fontWeight = FontWeight.ExtraBold,
                                        )
                                    }
                                    if (isMyTurn) {
                                        OutlinedButton(
                                            onClick = { send("zjh_raise") },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, Color(0xFFE5B84B)),
                                            modifier = Modifier.height(42.dp),
                                        ) { Text("加注", color = Color(0xFFFFE082), fontWeight = FontWeight.Bold) }
                                    }
                                }
                                if (isMyTurn) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { send("zjh_fold") },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, Color(0xFFFF8A9B)),
                                            modifier = Modifier.weight(1f).height(38.dp),
                                        ) { Text("弃牌认输", color = Color(0xFFFFB4BE), fontSize = 12.5.sp) }
                                        OutlinedButton(
                                            onClick = { send("zjh_showdown") },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                            modifier = Modifier.weight(1f).height(38.dp),
                                        ) { Text("全员摊牌", color = Color.White, fontSize = 12.5.sp) }
                                    }
                                }
                            } else {
                                Text("你当前在观战或已弃牌，实时同步牌桌进展中…", color = Color.White.copy(alpha = 0.75f), fontSize = 12.5.sp)
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { send("zjh_start") },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE5B84B), contentColor = Color(0xFF1F1600)),
                                ) { Text("原班人马再来一局", fontWeight = FontWeight.ExtraBold) }
                                OutlinedButton(
                                    onClick = { send("zjh_reset") },
                                    modifier = Modifier.height(44.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                ) { Text("回大厅", color = Color.White) }
                            }
                        }
                    }
                }
            }
        }

        item { DinnerSplitBanner(onGoLedger) }
    }
}

// =========================================================================
// 3. 摇骰子工具箱 (Own-Phone Private Liar's Cup + Synced 789 / High-Low)
// =========================================================================

@Composable
fun DiceToolboxScreen(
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
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val meId = state.activeMemberId
    val meName = state.playerNameOf(meId)
    val room = state.mp.dice
    val penalty = PenaltyMode.entries.find { it.name == room.penalty } ?: PenaltyMode.TIPSY

    var subMode by remember { mutableIntStateOf(0) }
    val tabs = listOf("大话骰", "789", "比大小", "自定义骰")
    var peeking by remember(subMode, meId) { mutableStateOf(false) }
    var bidInput by remember { mutableStateOf("") }
    var editingFaces by remember { mutableStateOf(false) }

    fun send(type: String, p1: String = "", n1: Int = 0, b1: Boolean = false) {
        scope.launch {
            syncManager.dispatchAction(GameAction(type, meId, p1 = p1, n1 = n1, b1 = b1))
                .onSuccess { msg -> if (msg.isNotEmpty()) onToast(msg) }
                .onFailure { err -> onToast(err.message ?: "操作失败") }
        }
    }

    val myLiarDice = room.liarHands[meId]
    val myRollTick = room.liarRollTicks[meId] ?: 0

    // Accelerometer shake-to-roll YOUR OWN dice cup
    LifecycleResumeEffect(subMode, meId) {
        if (subMode != 0) return@LifecycleResumeEffect onPauseOrDispose {}
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var lastShake = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]; val y = event.values[1]; val z = event.values[2]
                val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                if (g > 2.3f && now - lastShake > 1000L) {
                    lastShake = now
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    send("dice_liar_roll")
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (accel != null) sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose { sm?.unregisterListener(listener) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { MultiplayerStatusBar(state, syncManager, onOpenLan, onSwitchIdentity, onInviteQr, onScanQr) }
        item { PenaltyModeBar(penalty) { send("dice_penalty", p1 = it.name) } }
        item { MetaSegmentedTabs(tabs = tabs, selectedIndex = subMode, onSelect = { subMode = it }) }

        when (subMode) {
            0 -> item {
                TabletopStage {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("$meName 的私人骰盅", color = Color(0xFFFFE082), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            TyPill("已摇骰 ${room.liarHands.size} 人", bg = Color.Black.copy(alpha = 0.35f), fg = Color.White)
                        }

                        if (room.liarBidText.isNotEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.34f)).padding(10.dp)) {
                                Text("📣 最新叫点：${room.liarBidderName} 叫「${room.liarBidText}」", color = Color(0xFFFFE082), fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black.copy(alpha = 0.24f))
                                .border(1.dp, Color(0xFFE5B84B).copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                                .pointerInput(meId) {
                                    detectTapGestures(onPress = {
                                        peeking = true
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            peeking = false
                                        }
                                    })
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (myLiarDice == null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LeatherDiceCupGraphic()
                                    Text("摇晃手机或点下方摇你的 5 颗骰子", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                    Text("别人看不到你的点数，直到全场开蛊", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                                }
                            } else if (peeking || room.liarRevealed) {
                                val tilts = listOf(-7f, 4f, -3f, 6f, -5f)
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        myLiarDice.take(3).forEachIndexed { i, v -> IvoryDieView(value = v, sizeDp = 60, tiltDeg = tilts[i], rollTrigger = myRollTick) }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        myLiarDice.drop(3).forEachIndexed { i, v -> IvoryDieView(value = v, sizeDp = 60, tiltDeg = tilts[i + 3], rollTrigger = myRollTick) }
                                    }
                                    Text(if (room.liarRevealed) "全场已开蛊亮骰！" else "仅本机可见，松手即合盖保密", color = Color(0xFFFFE082), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LeatherDiceCupGraphic()
                                    Text("长按骰盅偷看 $meName 的点数", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text("松手自动盖好，防室友偷瞄", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                                }
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); send("dice_liar_roll") },
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE5B84B), contentColor = Color(0xFF1F1600)),
                            ) { Text("🎲 摇我的骰盅", fontWeight = FontWeight.ExtraBold) }
                            OutlinedButton(
                                onClick = { send("dice_liar_reveal", b1 = !room.liarRevealed) },
                                modifier = Modifier.height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFE5B84B).copy(alpha = 0.7f)),
                            ) { Text(if (room.liarRevealed) "合盖新轮" else "全场开蛊", color = Color(0xFFFFE082), fontWeight = FontWeight.Bold) }
                        }

                        // When revealed, show everyone's 5 dice on all phones!
                        if (room.liarRevealed && room.liarHands.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("全场亮骰汇总", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                room.liarHands.forEach { (pid, hand) ->
                                    val n = state.playerNameOf(pid)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.28f)).padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(n, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            hand.forEach { IvoryDieView(it, sizeDp = 34) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                TyCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = bidInput, onValueChange = { bidInput = it }, label = { Text("叫点数广播（如 4个6）") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = { send("dice_liar_bid", p1 = bidInput); bidInput = "" }, shape = RoundedCornerShape(10.dp)) { Text("叫点") }
                    }
                }
            }

            1 -> item {
                val sum = room.dice789.sum()
                val players = room.dice789PlayerIds
                val ready789 = room.dice789ReadyIds
                val allReady789 = players.size >= 2 && players.all { it in ready789 }
                val turnId = players.getOrNull(room.dice789TurnIndex % players.size.coerceAtLeast(1))
                val turnName = turnId?.let { state.playerNameOf(it) } ?: "玩家"
                val isMyTurn789 = allReady789 && turnId == meId
                val outcome = when (sum) {
                    7 -> "🎯 7 点加料！往公杯再加一份（当前公杯 ${room.pool789} 份）"
                    8 -> "🍺 8 点受罚！${penalty.half}"
                    9 -> "💥 9 点满堂红！清空公杯（${penalty.full}）"
                    else -> "✅ $sum 点安全通过！"
                }
                if (!allReady789) {
                    MatchReadyLobbyCard(
                        title = "多人 7 · 8 · 9 匹配准备",
                        subtitle = "需至少 2 位室友各自点击确认准备后开启轮流掷骰。",
                        minPlayers = 2,
                        state = state,
                        joinedIds = players,
                        readyIds = ready789,
                        startLabel = "自动进入掷骰",
                        onJoin = { send("dice_789_join") },
                        onToggleReady = { send("dice_789_ready") },
                        onLeave = { send("dice_789_leave") },
                        onStart = {},
                    )
                } else {
                    TabletopStage {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("多人 7 · 8 · 9（全员 ${players.size} 人就绪）", color = Color(0xFFFFE082), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                                TextButton(onClick = { send("dice_789_ready") }) { Text("取消准备", color = Color.White, fontSize = 12.sp) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                                IvoryDieView(room.dice789.getOrElse(0) { 3 }, sizeDp = 74, tiltDeg = -8f)
                                IvoryDieView(room.dice789.getOrElse(1) { 4 }, sizeDp = 74, tiltDeg = 7f)
                            }
                            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.34f)).padding(12.dp)) {
                                Text(
                                    (if (room.dice789LastBy.isNotEmpty()) "${room.dice789LastBy} 掷出：" else "") + outcome,
                                    color = if (sum in 7..9) Color(0xFFFFE082) else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Button(
                                enabled = isMyTurn789,
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); send("dice_789_roll") },
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFE5B84B),
                                    contentColor = Color(0xFF1F1600),
                                    disabledContainerColor = Color.White.copy(alpha = 0.16f),
                                    disabledContentColor = Color.White.copy(alpha = 0.65f),
                                ),
                            ) {
                                Text(
                                    if (isMyTurn789) "🎲 轮到你掷 789 双骰（$meName）" else "⏳ 等待 $turnName 在自己手机掷骰…",
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }
            }

            2 -> item {
                val minSum = room.hlRolls.values.minOfOrNull { it.sum() }
                val maxSum = room.hlRolls.values.maxOfOrNull { it.sum() }
                val alreadyRolled = meId in room.hlRolls
                TyCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("室友摇骰比大小（各自手机摇 3 颗）", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                        if (room.hlRolls.isNotEmpty()) {
                            TextButton(onClick = { send("dice_hl_reset") }) { Text("新一轮") }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        enabled = !alreadyRolled,
                        onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); send("dice_hl_roll") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) { Text(if (alreadyRolled) "✅ 你（$meName）本轮已摇，等待室友摇骰" else "🎲 摇我的 3 颗骰子（$meName）", fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(10.dp))
                    state.allGamePlayers().forEach { m ->
                        val rolled = room.hlRolls[m.id]
                        val sum = rolled?.sum()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(m.name + (if (m.id == meId) "（本机）" else if (m.isGuest) "（访客）" else ""), fontWeight = FontWeight.Bold, color = c.text)
                                if (rolled != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        rolled.forEach { d -> IvoryDieView(d, sizeDp = 34) }
                                        Text("= $sum", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.textMuted, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                            if (rolled == null) {
                                Text("等待TA摇骰", fontSize = 12.sp, color = c.textMuted)
                            } else {
                                val badge = when {
                                    room.hlRolls.size >= 2 && sum == minSum -> "垫底·${penalty.sip}"
                                    room.hlRolls.size >= 2 && sum == maxSum -> "🏆 最高点"
                                    else -> "$sum 点"
                                }
                                TyPill(badge, bg = if (room.hlRolls.size >= 2 && sum == minSum) c.dangerContainer else c.primaryContainer, fg = if (room.hlRolls.size >= 2 && sum == minSum) c.onDangerContainer else c.onPrimaryContainer)
                            }
                        }
                        HorizontalDivider(color = c.outline.copy(alpha = 0.6f))
                    }
                }
            }

            3 -> item {
                TabletopStage {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("自定义 6 面惩罚骰", color = Color(0xFFFFE082), fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { editingFaces = !editingFaces }) { Text(if (editingFaces) "完成" else "改文案", color = Color.White) }
                        }
                        IvoryDieView(room.customResultIdx + 1, sizeDp = 76, tiltDeg = -5f)
                        Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.34f)).padding(14.dp)) {
                            Text(
                                (if (room.customLastBy.isNotEmpty()) "${room.customLastBy} 掷出：" else "") + room.customFaces.getOrElse(room.customResultIdx) { "" },
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFFE082),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Button(
                            onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); send("dice_custom_roll") },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE5B84B), contentColor = Color(0xFF1F1600)),
                        ) { Text("🎲 掷惩罚骰", fontWeight = FontWeight.ExtraBold) }
                    }
                }
                if (editingFaces) {
                    Spacer(Modifier.height(10.dp))
                    TyCard {
                        room.customFaces.forEachIndexed { idx, txt ->
                            OutlinedTextField(
                                value = txt,
                                onValueChange = { v -> send("dice_custom_face", p1 = v.take(14), n1 = idx) },
                                label = { Text("第 ${idx + 1} 面") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        item { DinnerSplitBanner(onGoLedger) }
    }
}
