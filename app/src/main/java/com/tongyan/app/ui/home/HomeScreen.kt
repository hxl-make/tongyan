package com.tongyan.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tongyan.app.domain.DormLogic
import com.tongyan.app.model.DormState
import com.tongyan.app.model.STATUS_PRESETS
import com.tongyan.app.sync.LanRole
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.ui.components.AlertBanner
import com.tongyan.app.ui.components.AvatarCircle
import com.tongyan.app.ui.components.SectionLabel
import com.tongyan.app.ui.components.TyCard
import com.tongyan.app.ui.components.TyPill
import com.tongyan.app.ui.theme.Ty

@Composable
fun HomeScreen(
    state: DormState,
    syncManager: LanSyncManager,
    inGuestMode: Boolean,
    onSetStatus: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onOpenMeal: (String) -> Unit,
    onShowInviteQr: () -> Unit,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    val lanRole by syncManager.role.collectAsState()
    val inviting by syncManager.invitingRoommates.collectAsState()
    val hostAddr by syncManager.hostAddress.collectAsState()
    val me = state.members.find { it.id == state.activeMemberId } ?: state.members.firstOrNull()
    val activeMeal = state.mealOrders.firstOrNull { it.phase == "open" || it.phase == "buying" }
    val (incoming, outgoing) = if (me != null) DormLogic.myLedgerTotals(me.id, state.mealOrders, state.expenses) else (0L to 0L)
    val ledgerSummary = if (incoming > 0L || outgoing > 0L) {
        "收 ${DormLogic.formatYuan(incoming)} · 付 ${DormLogic.formatYuan(outgoing)}"
    } else "账目已两清"

    val rotation = state.chores.rotation.ifEmpty { state.members.map { it.id } }
    val dutyId = rotation.getOrNull(((state.chores.index % rotation.size.coerceAtLeast(1)) + rotation.size) % rotation.size.coerceAtLeast(1))
    val dutyName = state.members.find { it.id == dutyId }?.name ?: "待安排"

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Active LAN Roommate Invite Broadcast Card (1-tap roommate onboarding!)
        if (!inGuestMode && lanRole == LanRole.HOST && inviting) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = c.okContainer,
                    border = BorderStroke(1.dp, c.ok.copy(alpha = 0.5f)),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("📡 正在局域网广播邀请室友", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = c.ok)
                            TyPill("已入寝 ${state.members.size} 人", bg = c.surface, fg = c.ok)
                        }
                        Text(
                            "同 Wi-Fi 下的室友打开同檐，顶部会自动弹出「${state.dormName}」卡片，点一下即可加入！",
                            fontSize = 12.5.sp,
                            color = c.ok.copy(alpha = 0.9f),
                            lineHeight = 18.sp,
                        )
                        Text(
                            "房主地址：$hostAddr",
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.ok.copy(alpha = 0.8f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onShowInviteQr,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text("📷 展示邀请二维码", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                            OutlinedButton(
                                onClick = {
                                    syncManager.stopInviteBroadcast()
                                    onToast("已收起邀请广播（仍可随时在寝室页再次开启）")
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) { Text("结束邀请", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
            }
        } else if (!inGuestMode && lanRole == LanRole.OFFLINE && state.members.size <= 1) {
            item {
                TyCard(containerColor = c.primaryContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("👥 邀请同寝室友一键加入", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
                            Text("开启局域网广播，室友打开 App 点一下就能进寝室", fontSize = 12.sp, color = c.onPrimaryContainer.copy(alpha = 0.85f))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                syncManager.startInviteBroadcast()
                                    .onSuccess { onToast("📡 已开启局域网广播，让室友打开同檐点加入即可！") }
                                    .onFailure { onToast(it.message ?: "开启广播失败") }
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) { Text("📡 广播邀请", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // Active notifications (only when present)
        state.reminders.firstOrNull()?.let { rem ->
            item { AlertBanner(icon = rem.icon, title = "匿名提醒 · ${rem.title}", text = rem.text, warm = true) }
        }
        state.notices.firstOrNull()?.let { notice ->
            item { AlertBanner(icon = "📌", title = "寝室公告", text = notice.text) }
        }

        // 1. Meta Messenger/Stories style Roommate Status Card
        item {
            val myPreset = STATUS_PRESETS.find { it.id == me?.statusId } ?: STATUS_PRESETS.first()
            TyCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("室友在线状态", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(c.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("${myPreset.icon} 我：${myPreset.label}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimaryContainer)
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    itemsIndexed(state.members) { idx, m ->
                        val st = STATUS_PRESETS.find { it.id == m.statusId } ?: STATUS_PRESETS.first()
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AvatarCircle(name = m.name, index = idx, badge = st.icon, highlighted = m.id == me?.id)
                            Text(m.name, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text(st.label, fontSize = 11.sp, color = c.textMuted)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(STATUS_PRESETS) { preset ->
                        val selected = preset.id == me?.statusId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (selected) c.primary else c.tonal)
                                .clickable { onSetStatus(preset.id) }
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "${preset.icon} ${preset.label}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else c.text,
                            )
                        }
                    }
                }
            }
        }

        // 2. Meta Blue Gradient Hero Card (顺路带饭)
        item {
            val heroBrush = Brush.linearGradient(
                colors = listOf(Color(0xFF0866FF), Color(0xFF1D64F2), Color(0xFF4F46E5)),
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                shadowElevation = if (c.isDark) 0.dp else 3.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(heroBrush)
                        .padding(18.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.White.copy(alpha = 0.2f))
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = if (activeMeal != null) "顺路带饭 · ${if (activeMeal.phase == "open") "接单中" else "已截单"}" else "顺路带饭",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                            Text(
                                text = activeMeal?.title ?: "今天谁去食堂？",
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                            )
                            Text(
                                text = if (activeMeal != null) "${activeMeal.ownerName} 代买 · 已点 ${activeMeal.items.size} 份 · ${activeMeal.deadlineLabel}"
                                else "发起带饭卡，自动按比例分摊满减与配送费。",
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = {
                                    if (activeMeal != null) onOpenMeal(activeMeal.id) else onNavigate("meal_new")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0866FF)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.height(38.dp),
                            ) {
                                Text(if (activeMeal != null) "打开带饭卡" else "+ 发起带饭", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (activeMeal != null) "🥡" else "🍱", fontSize = 30.sp)
                        }
                    }
                }
            }
        }

        // 3. Meta Style 2x2 Shortcut Tiles
        item { SectionLabel("寝室快捷入口") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetaQuickTile("🎯", "天选打工人", "公平抽签 · 转盘 · 指尖", Color(0xFFE7F3FF), Modifier.weight(1f)) { onNavigate("draw") }
                    MetaQuickTile("🃏", "酒局与团建", "小姐牌 · 炸金花 · 骰子", Color(0xFFF3E8FF), Modifier.weight(1f)) { onNavigate("games") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetaQuickTile("🧹", "卫生值日", "今日当值：$dutyName", Color(0xFFE7F8EC), Modifier.weight(1f)) { onNavigate("chores") }
                    MetaQuickTile("🎭", "匿名树洞", if (state.anonymousPosts.isNotEmpty()) "${state.anonymousPosts.size} 条树洞留言" else "夸夸 · 建议 · 吐槽", Color(0xFFEDE9FE), Modifier.weight(1f)) { onNavigate("anon_wall") }
                }
            }
        }
    }
}

@Composable
private fun MetaQuickTile(
    icon: String,
    title: String,
    subtitle: String,
    badgeBg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = Ty.colors
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        shadowElevation = if (c.isDark) 0.dp else 1.5.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (c.isDark) c.tonal else badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(icon, fontSize = 21.sp)
            }
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 12.sp, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
