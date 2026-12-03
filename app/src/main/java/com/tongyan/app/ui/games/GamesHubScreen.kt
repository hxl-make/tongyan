package com.tongyan.app.ui.games

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tongyan.app.data.DormRepository
import com.tongyan.app.domain.DormLogic
import com.tongyan.app.model.DormState
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.ui.components.SectionLabel
import com.tongyan.app.ui.components.TyCard
import com.tongyan.app.ui.theme.Ty

private data class GameCardSpec(
    val route: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val badge: String?,
    val gradient: List<Color>,
)

private val PARTY_GAMES = listOf(
    GameCardSpec("lady", "小姐牌", "52张A-K酒局规则", "酒局", "热玩", listOf(Color(0xFF9F1239), Color(0xFFDC2626))),
    GameCardSpec("zhajinhua", "趣味炸金花", "看牌比牌·饮品积分", "酒局", "经典", listOf(Color(0xFF0F5132), Color(0xFF198754))),
    GameCardSpec("dice", "摇骰子工具箱", "大话骰·789·比大小", "酒局", "摇一摇", listOf(Color(0xFF1E3A8A), Color(0xFF0866FF))),
    GameCardSpec("roulette", "轮盘与踩雷", "6弹槽转轮·16宫格", "酒局", null, listOf(Color(0xFF7C2D12), Color(0xFFEA580C))),
    GameCardSpec("bomb", "数字炸弹", "1-100自动缩范围", "酒局", null, listOf(Color(0xFF4C1D95), Color(0xFF7C3AED))),
    GameCardSpec("tipsy", "实名派对卡", "真心话·我从来没有", "酒局", null, listOf(Color(0xFF9D174D), Color(0xFFEC4899))),
    GameCardSpec("rhythm", "逛三园与逢七过", "3秒倒计时裁判器", "酒局", null, listOf(Color(0xFF0F766E), Color(0xFF0EA5E9))),
    GameCardSpec("undercover", "谁是卧底", "校园词库·单机传阅", "卧谈", null, listOf(Color(0xFF1E293B), Color(0xFF475569))),
    GameCardSpec("mostlikely", "谁最可能…", "匿名盲投室友评比", "卧谈", null, listOf(Color(0xFFB45309), Color(0xFFF59E0B))),
)

private val GAME_FILTERS = listOf("全部", "酒局", "卧谈")

@Composable
fun GamesHubScreen(
    state: DormState,
    repo: DormRepository,
    syncManager: LanSyncManager,
    onNavigate: (String) -> Unit,
    onToast: (String) -> Unit,
    onSwitchIdentity: () -> Unit,
    onShowQrInvite: (String, String) -> Unit,
) {
    val c = Ty.colors
    val me = state.members.find { it.id == state.activeMemberId } ?: state.members.firstOrNull()
    var filter by remember { mutableStateOf("全部") }

    val visibleGames = remember(filter) {
        if (filter == "全部") PARTY_GAMES else PARTY_GAMES.filter { it.category == filter }
    }
    val rows = remember(visibleGames) { visibleGames.chunked(2) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            MultiplayerStatusBar(
                state = state,
                syncManager = syncManager,
                onOpenLan = { onNavigate("lan_sync") },
                onSwitchIdentity = onSwitchIdentity,
                onInviteQr = { onShowQrInvite("lady", "跨寝联机游戏") },
                onScanQr = { onNavigate("qr_scan") },
            )
        }
        // 1. Meta Gaming Hero Card: 「天选打工人」 + Merit/Shield wallet
        item {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onNavigate("draw") },
                shape = RoundedCornerShape(20.dp),
                shadowElevation = if (c.isDark) 0.dp else 4.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Color(0xFF0866FF), Color(0xFF3B5BFF), Color(0xFF7C3AED))))
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.White.copy(alpha = 0.2f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text("🎯 寝室随机抽人神器", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("⭐ ${me?.merit ?: 0}", color = Color(0xFFFFE082), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("🛡️ ${me?.shields ?: 0}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("天选打工人", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                            Text("都不想去的活动？防连黑公平抽签 · 命运转盘 · 指尖锁人", color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onNavigate("draw") },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0866FF)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.height(38.dp),
                            ) {
                                Text("立即抽人 →", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            }
                            Surface(
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val err = repo.buyShield()
                                        onToast(err ?: "兑换成功！获得 1 枚免死金牌 🛡️")
                                    },
                                color = Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                    Text("${DormLogic.SHIELD_COST}功德换金牌", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Meta Filter Pills
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("酒局与团建小游戏", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GAME_FILTERS) { tab ->
                        val selected = filter == tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (selected) c.primary else c.tonal)
                                .clickable { filter = tab }
                                .padding(horizontal = 13.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = tab,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else c.text,
                            )
                        }
                    }
                }
            }
        }

        // 3. Visual Cover 2-Column Grid
        items(rows) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { spec ->
                    VisualGameCard(spec = spec, modifier = Modifier.weight(1f)) {
                        onNavigate(spec.route)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // 4. Recent Records
        if (state.gameHistory.isNotEmpty()) {
            item { SectionLabel("最近战绩", "${state.gameHistory.size} 场") }
            item {
                TyCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.gameHistory.take(6).forEachIndexed { idx, rec ->
                            Column {
                                Text(rec.gameName, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                                Text(rec.summary, fontSize = 12.sp, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (idx < minOf(5, state.gameHistory.lastIndex)) HorizontalDivider(color = c.outline.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualGameCard(spec: GameCardSpec, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Ty.colors
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        shadowElevation = if (c.isDark) 0.dp else 2.dp,
    ) {
        Column {
            // Vibrant cover art header with real tactile cards / dice / graphics
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(98.dp)
                    .background(Brush.linearGradient(spec.gradient)),
                contentAlignment = Alignment.Center,
            ) {
                GameCoverGraphic(route = spec.route)
                if (spec.badge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(spec.badge, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(spec.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(spec.subtitle, fontSize = 11.5.sp, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
