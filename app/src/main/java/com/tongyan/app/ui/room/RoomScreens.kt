package com.tongyan.app.ui.room

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.tongyan.app.data.DormRepository
import com.tongyan.app.domain.DormLogic
import com.tongyan.app.model.DormState
import com.tongyan.app.model.SOFT_REMINDER_TEMPLATES
import com.tongyan.app.model.STATUS_PRESETS
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.ui.components.*
import com.tongyan.app.ui.theme.Ty
import kotlinx.coroutines.launch

@Composable
fun RoomScreen(
    state: DormState,
    repo: DormRepository,
    syncManager: LanSyncManager,
    onToast: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onShowInviteQr: () -> Unit,
) {
    val c = Ty.colors
    val inGuestMode by repo.inGuestMode.collectAsState()
    val lanRole by syncManager.role.collectAsState()
    val inviting by syncManager.invitingRoommates.collectAsState()
    val hostAddr by syncManager.hostAddress.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    val rotation = state.chores.rotation.ifEmpty { state.members.map { it.id } }
    val curDutyId = rotation.getOrNull(((state.chores.index % rotation.size.coerceAtLeast(1)) + rotation.size) % rotation.size.coerceAtLeast(1))
    val curDutyName = state.members.find { it.id == curDutyId }?.name ?: "未排班"
    val acRes = remember(state.acVotes) { DormLogic.computeAcConsensus(state.acVotes) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Dorm Members & 1-Tap LAN Broadcast Invite
        item {
            TyCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(state.dormName, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Text("共 ${state.members.size} / ${com.tongyan.app.model.MAX_DORM_MEMBERS} 位室友 · 点头像切换当前身份", fontSize = 12.sp, color = c.textMuted)
                    }
                    FilledTonalButton(
                        onClick = { showAddDialog = true },
                        enabled = !inGuestMode && state.members.size < com.tongyan.app.model.MAX_DORM_MEMBERS,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp),
                    ) { Text("+ 手动添加", fontSize = 12.sp) }
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(state.members) { idx, m ->
                        val st = STATUS_PRESETS.find { it.id == m.statusId }
                        val active = m.id == state.activeMemberId
                        Column(
                            modifier = Modifier.clickable(enabled = !inGuestMode) {
                                repo.switchActiveMember(m.id)
                                onToast("当前身份切换为：${m.name}")
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            AvatarCircle(name = m.name, index = idx, badge = st?.icon, highlighted = active)
                            Text(if (active) "${m.name}·我" else m.name, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, color = if (active) c.primary else c.text)
                            Text("功德 ${m.merit}" + if (m.shields > 0) " 🛡️${m.shields}" else "", fontSize = 11.sp, color = c.textMuted)
                        }
                    }
                }
                if (!inGuestMode) {
                    Spacer(Modifier.height(12.dp))
                    if (lanRole == com.tongyan.app.sync.LanRole.HOST && inviting) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.okContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("🟢 正在局域网广播邀请室友加入（已有 ${state.members.size} 人）", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c.ok)
                                Text("让室友连同一 Wi-Fi 打开同檐，点一下即可加入 · $hostAddr", fontSize = 11.5.sp, color = c.ok.copy(alpha = 0.85f))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onShowInviteQr,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.weight(1f).height(36.dp),
                                    ) { Text("📷 邀请二维码", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                                    OutlinedButton(
                                        onClick = {
                                            syncManager.stopInviteBroadcast()
                                            onToast("已停止广播邀请")
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(36.dp),
                                    ) { Text("停止广播", fontSize = 12.5.sp) }
                                }
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    syncManager.startInviteBroadcast()
                                        .onSuccess { onToast("📡 已开启局域网广播！室友打开同檐点「一键加入」即可") }
                                        .onFailure { onToast(it.message ?: "开启广播失败") }
                                },
                                enabled = state.members.size < com.tongyan.app.model.MAX_DORM_MEMBERS,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(42.dp),
                            ) { Text("📡 局域网广播邀请室友", fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
                            FilledTonalButton(
                                onClick = onShowInviteQr,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(42.dp),
                            ) { Text("📷 二维码", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
            }
        }

        // 2. Android Settings-Style Management List
        item { SectionLabel("寝室管理") }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.outline),
            ) {
                Column {
                    SettingListRow("🧹", "卫生值日与血条", "今日当值：$curDutyName · 清理赚功德分", { onNavigate("chores") }, iconBg = if (c.isDark) c.tonal else androidx.compose.ui.graphics.Color(0xFFE7F8EC))
                    SettingListRow("🎭", "寝室匿名树洞与夸夸墙", "共 ${state.anonymousPosts.size} 条匿名留言 · 随机面具代号", { onNavigate("anon_wall") }, iconBg = if (c.isDark) c.tonal else androidx.compose.ui.graphics.Color(0xFFEDE9FE))
                    SettingListRow("🌙", "安静约定与匿名提醒", "${state.quietRule.start}–${state.quietRule.end} · 预设温和提醒卡", { onNavigate("quiet") }, iconBg = if (c.isDark) c.tonal else androidx.compose.ui.graphics.Color(0xFFF3E8FF))
                    SettingListRow(
                        "❄️",
                        "空调折中 · 借物 · 公告",
                        (if (acRes.suggested != null) "建议 ${acRes.suggested}℃ · " else "") + "${state.sharedItems.size} 件共享物 · ${state.notices.size} 条公告",
                        { onNavigate("tools") },
                        iconBg = if (c.isDark) c.tonal else androidx.compose.ui.graphics.Color(0xFFE7F3FF),
                    )
                    SettingListRow("🎯", "天选打工人抽签", "防连黑随机抽人 · 免死金牌重抽", { onNavigate("draw") }, iconBg = if (c.isDark) c.tonal else androidx.compose.ui.graphics.Color(0xFFFFF4E0))
                    SettingListRow("📶", "Wi-Fi 局域网同步", "同 Wi-Fi 手机间一键同步寝室数据", { onNavigate("lan_sync") }, showDivider = false, iconBg = if (c.isDark) c.tonal else androidx.compose.ui.graphics.Color(0xFFE0F2FE))
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = c.surface,
            titleContentColor = c.text,
            textContentColor = c.text,
            title = { Text("添加寝室室友", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("室友昵称") },
                    placeholder = { Text("例如：阿明") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val err = repo.addMember(newName)
                    if (err != null) onToast(err)
                    else {
                        newName = ""
                        showAddDialog = false
                        onToast("已添加室友")
                    }
                }) { Text("添加") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("取消") } },
        )
    }
}

@Composable
fun ChoresScreen(state: DormState, repo: DormRepository, onToast: (String) -> Unit) {
    val c = Ty.colors
    val rotation = state.chores.rotation.ifEmpty { state.members.map { it.id } }
    val curIdx = ((state.chores.index % rotation.size.coerceAtLeast(1)) + rotation.size) % rotation.size.coerceAtLeast(1)
    val curDutyId = rotation.getOrNull(curIdx)
    val curDutyName = state.members.find { it.id == curDutyId }?.name ?: "待安排"
    val others = state.members.filter { it.id != state.activeMemberId }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TyCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("洁净度血条", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    TyPill("清理赚功德分", bg = c.warmContainer, fg = c.onWarmContainer)
                }
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.healthAreas.forEach { area ->
                        val hp = DormLogic.computeHealthHp(area)
                        val barColor = when {
                            hp <= 30 -> c.danger
                            hp <= 65 -> c.warm
                            else -> c.ok
                        }
                        Surface(shape = RoundedCornerShape(14.dp), color = c.ground, border = BorderStroke(1.dp, c.outline)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${area.icon} ${area.name}", fontWeight = FontWeight.SemiBold, color = c.text)
                                    TyPill("$hp%", bg = if (hp <= 30) c.dangerContainer else c.primaryContainer, fg = if (hp <= 30) c.onDangerContainer else c.onPrimaryContainer)
                                }
                                LinearProgressIndicator(
                                    progress = { hp / 100f },
                                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                                    color = barColor,
                                    trackColor = c.tonal,
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (area.lastByName.isNotEmpty()) "${area.lastByName} 清理过" else "待清理记录", fontSize = 12.sp, color = c.textMuted)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilledTonalButton(
                                            onClick = { repo.reportHealthLow(area.id); onToast("已标记告急") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(32.dp),
                                        ) { Text("告急", fontSize = 12.sp) }
                                        Button(
                                            onClick = {
                                                val earned = repo.cleanHealthArea(area.id)
                                                onToast(if (earned > 0) "回血 100%！功德 +$earned" else "已回血 100%")
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(32.dp),
                                        ) { Text("已清理 +${area.merit}", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            TyCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("值日轮换", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    TyPill("当值：$curDutyName", bg = c.primaryContainer, fg = c.onPrimaryContainer)
                }
                Text("职责：${state.chores.tasks.joinToString("、")}", fontSize = 12.5.sp, color = c.textMuted, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(8.dp))
                rotation.forEachIndexed { idx, id ->
                    val name = state.members.find { it.id == id }?.name ?: "室友"
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${idx + 1}. $name" + if (id == state.activeMemberId) "（我）" else "", color = c.text, fontSize = 14.sp)
                        Text(if (id == curDutyId) "今日当值" else "顺位", color = if (id == curDutyId) c.ok else c.textMuted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    if (idx < rotation.lastIndex) HorizontalDivider(color = c.outline)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val earned = repo.completeChore()
                        onToast("值日打卡成功！功德 +$earned")
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(99.dp),
                ) {
                    Text(if (curDutyId == state.activeMemberId) "完成今日值日 (+15 功德)" else "热心代劳值日 (+20 功德)")
                }
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("临时有事？点室友互换排班顺位", fontSize = 12.sp, color = c.textMuted)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(others) { o ->
                            AssistChip(
                                onClick = { repo.swapChoreWith(o.id); onToast("已与 ${o.name} 互换值日顺位") },
                                label = { Text("与 ${o.name} 互换") },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuietScreen(state: DormState, repo: DormRepository, onToast: (String) -> Unit) {
    val c = Ty.colors
    val q = state.quietRule
    var start by remember(q.start) { mutableStateOf(q.start) }
    var end by remember(q.end) { mutableStateOf(q.end) }
    val allConfirmed = state.members.isNotEmpty() && state.members.all { it.id in q.confirmedIds }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = c.primary, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("每日安静时段", color = c.onPrimary.copy(alpha = 0.85f), fontSize = 13.sp)
                        TyPill(if (allConfirmed) "全员已生效" else "已确认 ${q.confirmedIds.size}/${state.members.size}", bg = c.onPrimary.copy(alpha = 0.18f), fg = c.onPrimary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("${q.start}  至  ${q.end}", fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.onPrimary)
                    Text("轻声交谈，外放改用耳机。", fontSize = 13.sp, color = c.onPrimary.copy(alpha = 0.85f), modifier = Modifier.padding(top = 4.dp))
                    if (state.activeMemberId !in q.confirmedIds) {
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { repo.confirmQuietRule(); onToast("已确认安静时段") },
                            colors = ButtonDefaults.buttonColors(containerColor = c.onPrimary, contentColor = c.primary),
                            shape = RoundedCornerShape(99.dp),
                        ) { Text("我同意这个时段", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        item {
            TyCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("匿名温和提醒卡", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Text("不显示发送人", fontSize = 12.sp, color = c.textMuted)
                }
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SOFT_REMINDER_TEMPLATES.forEach { tpl ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                repo.sendSoftReminder(tpl)
                                onToast("已匿名广播：${tpl.title}")
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = c.ground,
                            border = BorderStroke(1.dp, c.outline),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${tpl.icon} ${tpl.title}", fontWeight = FontWeight.SemiBold, color = c.text, fontSize = 14.sp)
                                Text(tpl.text, fontSize = 12.5.sp, color = c.textMuted)
                            }
                        }
                    }
                }
            }
        }

        item {
            TyCard {
                Text("调整安静时段", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = start, onValueChange = { start = it }, label = { Text("开始") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = end, onValueChange = { end = it }, label = { Text("结束") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = { onToast(repo.saveQuietRule(start.trim(), end.trim()) ?: "新安静时段已提交") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("更新时段") }
            }
        }
    }
}

@Composable
fun ToolsScreen(state: DormState, repo: DormRepository, onToast: (String) -> Unit) {
    val c = Ty.colors
    val consensus = remember(state.acVotes) { DormLogic.computeAcConsensus(state.acVotes) }
    var minT by remember { mutableIntStateOf(24) }
    var maxT by remember { mutableIntStateOf(27) }
    var itemName by remember { mutableStateOf("") }
    var itemNote by remember { mutableStateOf("") }
    var noticeText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. AC Consensus
        item {
            TyCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("空调温度盲选折中器", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Text("${state.acVotes.size} 人表态", fontSize = 12.sp, color = c.textMuted)
                }
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(14.dp), color = c.primary, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(if (consensus.suggested != null) (if (consensus.overlap) "舒适区完美重叠" else "中位数折中建议") else "等待室友表态", color = c.onPrimary, fontWeight = FontWeight.Bold)
                            Text(
                                if (state.acVotes.isNotEmpty()) state.acVotes.joinToString("、") { it.memberName } else "各自提交最低与最高舒适温度",
                                color = c.onPrimary.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                            )
                        }
                        Text(if (consensus.suggested != null) "${consensus.suggested}℃" else "--", fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.onPrimary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("最低 $minT℃", fontWeight = FontWeight.SemiBold, color = c.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(onClick = { if (minT > 16) minT-- }, modifier = Modifier.height(34.dp), contentPadding = PaddingValues(horizontal = 12.dp)) { Text("−") }
                        FilledTonalButton(onClick = { if (minT < maxT) minT++ }, modifier = Modifier.height(34.dp), contentPadding = PaddingValues(horizontal = 12.dp)) { Text("+") }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("最高 $maxT℃", fontWeight = FontWeight.SemiBold, color = c.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(onClick = { if (maxT > minT) maxT-- }, modifier = Modifier.height(34.dp), contentPadding = PaddingValues(horizontal = 12.dp)) { Text("−") }
                        FilledTonalButton(onClick = { if (maxT < 30) maxT++ }, modifier = Modifier.height(34.dp), contentPadding = PaddingValues(horizontal = 12.dp)) { Text("+") }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { repo.voteAc(minT, maxT); onToast("已提交我的温度偏好") }, modifier = Modifier.weight(1f)) { Text("提交我的温度") }
                    if (state.acVotes.isNotEmpty()) {
                        FilledTonalButton(onClick = { repo.clearAcVotes(); onToast("已清空投票") }) { Text("重置") }
                    }
                }
            }
        }

        // 2. Shared Items
        item {
            TyCard {
                Text("公共共享物与借还登记", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = itemName, onValueChange = { itemName = it }, label = { Text("物品名") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = itemNote, onValueChange = { itemNote = it }, label = { Text("位置") }, singleLine = true, modifier = Modifier.width(100.dp))
                    Button(onClick = {
                        if (itemName.isBlank()) return@Button
                        repo.addSharedItem(itemName, itemNote)
                        itemName = ""
                        itemNote = ""
                        onToast("已登记共享")
                    }) { Text("登记") }
                }
                Spacer(Modifier.height(8.dp))
                state.sharedItems.forEach { it ->
                    HorizontalDivider(color = c.outline)
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(it.name, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text(
                                if (it.borrowerId != null) "借用中：${it.borrowerName}" else "${it.ownerName} 提供 · 空闲可借",
                                fontSize = 12.sp,
                                color = if (it.borrowerId != null) c.danger else c.ok,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = { repo.toggleBorrowItem(it.id); onToast(if (it.borrowerId == null) "已登记借用" else "已登记归还") },
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.height(32.dp),
                            ) { Text(if (it.borrowerId == null) "借用" else "归还", fontSize = 12.sp) }
                            TextButton(onClick = { repo.removeSharedItem(it.id) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text("删", fontSize = 12.sp, color = c.danger)
                            }
                        }
                    }
                }
            }
        }

        // 3. Pinned Notices
        item {
            TyCard {
                Text("置顶公告栏", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = noticeText, onValueChange = { noticeText = it }, label = { Text("公告内容") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = {
                        if (noticeText.isBlank()) return@Button
                        repo.addNotice(noticeText)
                        noticeText = ""
                        onToast("公告已发布")
                    }) { Text("发布") }
                }
                state.notices.forEach { n ->
                    HorizontalDivider(color = c.outline, modifier = Modifier.padding(top = 8.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("📌 ${n.text}", fontWeight = FontWeight.SemiBold, color = c.text)
                            Text(n.authorName, fontSize = 12.sp, color = c.textMuted)
                        }
                        TextButton(onClick = { repo.removeNotice(n.id) }) { Text("撤下", fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

@Composable
fun LanSyncScreen(syncManager: LanSyncManager, onToast: (String) -> Unit) {
    val c = Ty.colors
    val role by syncManager.role.collectAsState()
    val hostAddr by syncManager.hostAddress.collectAsState()
    val connectedPeer by syncManager.connectedPeer.collectAsState()
    val discovered by syncManager.discoveredRooms.collectAsState()
    var peerAddress by remember { mutableStateOf("") }
    var joinName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LifecycleStartEffect(syncManager) {
        syncManager.startDiscovery()
        onStopOrDispose { syncManager.stopDiscovery() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Host a Real-Time Multiplayer Room
        item {
            TyCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("方式一：本机当房主（创建联机房间）", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text)
                    if (role == com.tongyan.app.sync.LanRole.HOST) {
                        TyPill("运行中", bg = c.okContainer, fg = c.ok)
                    }
                }
                Text("同一 Wi-Fi 下由一位室友开启主机，其他室友打开 App 自动发现加入，小姐牌 / 谁是卧底 / 炸金花 / 摇骰子实时同步。", fontSize = 12.5.sp, color = c.textMuted, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(12.dp))
                if (role == com.tongyan.app.sync.LanRole.HOST) {
                    Surface(shape = RoundedCornerShape(12.dp), color = c.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("室友可在同 Wi-Fi 下自动发现，或手动输入：", fontSize = 12.sp, color = c.onPrimaryContainer)
                            Text(hostAddr, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, color = c.onPrimaryContainer)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(onClick = { syncManager.stopHost(); onToast("已关闭本机联机主机") }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("停止联机主机", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            syncManager.startHost()
                                .onSuccess { onToast("联机房间已开启：$it") }
                                .onFailure { onToast("开启失败：${it.message}") }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) { Text("📶 创建寝室 Wi-Fi 联机房间", fontWeight = FontWeight.Bold) }
                }
            }
        }

        // 2. Auto-discovered LAN Rooms + Manual Join
        item {
            TyCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("方式二：加入室友的联机房间", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text)
                    if (role == com.tongyan.app.sync.LanRole.CLIENT) {
                        TyPill("已实时联机", bg = c.okContainer, fg = c.ok)
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (role == com.tongyan.app.sync.LanRole.CLIENT) {
                    Surface(shape = RoundedCornerShape(12.dp), color = c.okContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("🟢 已连入室友主机（每 0.7 秒自动同步牌局）", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = c.ok)
                            Text(connectedPeer, fontSize = 14.sp, fontFamily = FontFamily.Monospace, color = c.ok)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(onClick = { syncManager.disconnectClient(); onToast("已断开联机") }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("断开当前联机", fontWeight = FontWeight.Bold)
                    }
                } else {
                    if (discovered.isNotEmpty()) {
                        Text("同 Wi-Fi 自动发现附近房间：", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.primary)
                        Spacer(Modifier.height(6.dp))
                        discovered.forEach { rm ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.primaryContainer,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            ) {
                                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${rm.dormName} · ${rm.hostName} 的房间（${rm.memberCount}人）", fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
                                        Text(rm.address, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.onPrimaryContainer.copy(alpha = 0.8f))
                                    }
                                    Button(
                                        enabled = !busy,
                                        onClick = {
                                            busy = true
                                            scope.launch {
                                                syncManager.joinDormAsMember(rm.address, joinName)
                                                    .onSuccess { member -> onToast("🎉 已以「${member.name}」加入 ${rm.dormName}！") }
                                                    .onFailure { onToast(it.message ?: "加入失败") }
                                                busy = false
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                    ) { Text("一键加入") }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    } else {
                        Text("正在扫描同一 Wi-Fi 下的寝室房间…（如校园网屏蔽广播，可直接在下方填房主 IP）", fontSize = 12.sp, color = c.textMuted)
                        Spacer(Modifier.height(8.dp))
                    }

                    OutlinedTextField(
                        value = joinName,
                        onValueChange = { joinName = it.take(12) },
                        label = { Text("我的昵称（选填，新加入自动注册）") },
                        placeholder = { Text("例如：阿远") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = peerAddress,
                        onValueChange = { peerAddress = it },
                        label = { Text("房主手机地址") },
                        placeholder = { Text("例如 192.168.1.20:8765") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                syncManager.joinDormAsMember(peerAddress, joinName)
                                    .onSuccess { member -> onToast("🎉 已以「${member.name}」加入实时联机房间！") }
                                    .onFailure { onToast(it.message ?: "加入失败") }
                                busy = false
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) { Text("一键加入实时联机房间", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
