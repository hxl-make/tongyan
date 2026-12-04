package com.tongyan.app.ui.room

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.tongyan.app.R
import com.tongyan.app.data.DormRepository
import com.tongyan.app.model.MAX_DORM_MEMBERS
import com.tongyan.app.sync.DiscoveredRoom
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.ui.components.MetaActionIconButton
import com.tongyan.app.ui.components.MetaSegmentedTabs
import com.tongyan.app.ui.components.TyCard
import com.tongyan.app.ui.components.TyPill
import com.tongyan.app.ui.theme.Ty
import com.tongyan.app.ui.theme.TyIcons
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    repo: DormRepository,
    syncManager: LanSyncManager,
    isDark: Boolean,
    onCreated: (broadcastStarted: Boolean) -> Unit,
    onJoinedDorm: (memberName: String) -> Unit,
    onOpenScan: () -> Unit,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    val scope = rememberCoroutineScope()
    val discovered by syncManager.discoveredRooms.collectAsState()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var dormName by rememberSaveable { mutableStateOf("") }
    var leaderName by rememberSaveable { mutableStateOf("") }
    var extraDraft by rememberSaveable { mutableStateOf("") }
    var autoBroadcast by rememberSaveable { mutableStateOf(true) }
    val extraMembers = rememberSaveable(
        saver = listSaver<SnapshotStateList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() },
        ),
    ) { mutableStateListOf<String>() }

    var quickJoinName by rememberSaveable { mutableStateOf("") }
    var peerAddress by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    // Always listen for leader's LAN broadcast as soon as the app opens so roommates can join with 1 tap!
    LifecycleStartEffect(syncManager) {
        syncManager.startDiscovery()
        onStopOrDispose { syncManager.stopDiscovery() }
    }

    fun addExtraDraft() {
        val clean = extraDraft.trim().take(12)
        if (clean.isEmpty()) return
        if (clean == leaderName.trim().take(12) || clean in extraMembers) {
            onToast("室友昵称「$clean」重复了")
            return
        }
        if (1 + extraMembers.size >= MAX_DORM_MEMBERS) {
            onToast("寝室最多支持 $MAX_DORM_MEMBERS 位成员")
            return
        }
        extraMembers.add(clean)
        extraDraft = ""
    }

    fun joinRoomOneTap(address: String) {
        if (busy) return
        busy = true
        scope.launch {
            syncManager.joinDormAsMember(address, quickJoinName)
                .onSuccess { member -> onJoinedDorm(member.name) }
                .onFailure { onToast(it.message ?: "加入失败，请确认连在同一 Wi-Fi") }
            busy = false
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.ground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Brand Hero Banner
        item {
            val heroBrush = Brush.linearGradient(
                colors = listOf(Color(0xFF3578FF), Color(0xFF5E46FF), Color(0xFF8C36FF)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(heroBrush)
                    .padding(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_background),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_foreground),
                                    contentDescription = "同檐图标",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Column {
                                Text("欢迎来到同檐", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                Text("寝室带饭 · AA 清账 · 卫生值日 · 团建联机", fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
                            }
                        }
                        MetaActionIconButton(
                            icon = if (isDark) TyIcons.Sun else TyIcons.Moon,
                            contentDescription = "切换浅深色",
                            onClick = { repo.toggleDarkMode(isDark) },
                        )
                    }
                    Text(
                        "室长建寝后可在局域网广播邀请，同 Wi-Fi 下的室友打开 App 直接点一下就能加入！",
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.92f),
                        lineHeight = 19.sp,
                    )
                }
            }
        }

        // Auto-appearing LAN Broadcast Invite Banner (pops up automatically on ANY tab!)
        if (discovered.isNotEmpty()) {
            item {
                DiscoveredInviteCard(
                    rooms = discovered,
                    nickname = quickJoinName,
                    onNicknameChange = { quickJoinName = it.take(12) },
                    busy = busy,
                    onJoin = ::joinRoomOneTap,
                )
            }
        }

        // Mode Switcher
        item {
            MetaSegmentedTabs(
                tabs = listOf("🏠 室长创建寝室", "📶 室友加入寝室"),
                selectedIndex = tab,
                onSelect = { tab = it },
            )
        }

        if (tab == 0) {
            item {
                TyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("创建你们的寝室", fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                        TyPill("室长建寝", bg = c.primaryContainer, fg = c.onPrimaryContainer)
                    }
                    Text(
                        "数据离线保存在本机，创建时自动开启局域网广播，室友打开 App 点一下就能加入。",
                        fontSize = 12.5.sp,
                        color = c.textMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.height(14.dp))

                    OutlinedTextField(
                        value = dormName,
                        onValueChange = { dormName = it.take(24) },
                        label = { Text("寝室名称 *") },
                        placeholder = { Text("例如：6栋402") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = leaderName,
                        onValueChange = { leaderName = it.take(12) },
                        label = { Text("室长昵称（你的名字）*") },
                        placeholder = { Text("例如：小禾") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (autoBroadcast) c.okContainer else c.tonal,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "📡 创建后自动局域网广播邀请",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (autoBroadcast) c.ok else c.text,
                                )
                                Text(
                                    "同 Wi-Fi 室友打开同檐即弹出加入卡片，点一下秒入寝室",
                                    fontSize = 11.5.sp,
                                    color = if (autoBroadcast) c.ok.copy(alpha = 0.85f) else c.textMuted,
                                )
                            }
                            Switch(checked = autoBroadcast, onCheckedChange = { autoBroadcast = it })
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        "也可顺手提前录入室友（选填，不填则由室友加入时自动注册）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.textMuted,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = extraDraft,
                            onValueChange = { extraDraft = it.take(12) },
                            label = { Text("室友昵称") },
                            placeholder = { Text("如：阿远") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = ::addExtraDraft,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(52.dp),
                        ) { Text("添加", fontWeight = FontWeight.Bold) }
                    }

                    if (extraMembers.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(extraMembers, key = { it }) { name ->
                                InputChip(
                                    selected = false,
                                    onClick = { extraMembers.remove(name) },
                                    label = { Text("$name ×", fontSize = 12.5.sp) },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val pending = extraDraft.trim().take(12)
                            val allExtras = if (pending.isNotEmpty()) extraMembers + pending else extraMembers.toList()
                            val err = repo.setupDorm(dormName, leaderName, allExtras)
                            if (err != null) {
                                onToast(err)
                            } else {
                                val started = if (autoBroadcast) syncManager.startInviteBroadcast().isSuccess else false
                                onCreated(started)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text(
                            if (autoBroadcast) "🏠 创建寝室并开始广播邀请" else "🏠 创建寝室并进入",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        } else {
            item {
                TyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("加入室长的寝室", fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                        TyPill("同寝直连", bg = c.okContainer, fg = c.ok)
                    }
                    Text(
                        if (discovered.isNotEmpty()) {
                            "已在上方发现室长的局域网广播！也可在下方手动输入房主地址。"
                        } else {
                            "正在自动搜索同一 Wi-Fi 下室长的广播邀请…请室长点「广播邀请室友」，或手动输入房主地址。"
                        },
                        fontSize = 12.5.sp,
                        color = c.textMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = quickJoinName,
                        onValueChange = { quickJoinName = it.take(12) },
                        label = { Text("我的昵称（选填，不填自动分配）") },
                        placeholder = { Text("例如：阿远") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = peerAddress,
                        onValueChange = { peerAddress = it },
                        label = { Text("房主手机地址（校园网屏蔽广播时使用）") },
                        placeholder = { Text("例如 192.168.1.20:8765") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        enabled = !busy,
                        onClick = { joinRoomOneTap(peerAddress) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) { Text(if (busy) "正在加入寝室…" else "✨ 一键加入寝室", fontWeight = FontWeight.Bold) }
                }
            }

            item {
                TyCard {
                    Text("📷 扫描室长二维码加入", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Text(
                        "校园网隔离广播时，直接扫室长手机上的邀请码即可一键同寝加入，或免建寝临时跨寝玩一局。",
                        fontSize = 12.5.sp,
                        color = c.textMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = onOpenScan,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) { Text("📷 打开扫码 / 相册识码", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredInviteCard(
    rooms: List<DiscoveredRoom>,
    nickname: String,
    onNicknameChange: (String) -> Unit,
    busy: Boolean,
    onJoin: (String) -> Unit,
) {
    val c = Ty.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = c.surface,
        border = BorderStroke(1.5.dp, c.ok),
        shadowElevation = if (c.isDark) 0.dp else 3.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("📡 发现室长的局域网邀请！", fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, color = c.ok)
                TyPill("点一下即加入", bg = c.okContainer, fg = c.ok)
            }

            OutlinedTextField(
                value = nickname,
                onValueChange = onNicknameChange,
                label = { Text("你的昵称（选填，不填自动分配）") },
                placeholder = { Text("填个室友认得的名字，如：阿远") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            rooms.forEach { rm ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (rm.inviting) c.okContainer else c.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "🏠 ${rm.dormName}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (rm.inviting) c.ok else c.onPrimaryContainer,
                            )
                            Text(
                                text = "室长 ${rm.hostName} 邀请加入 · 当前 ${rm.memberCount} 人",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (rm.inviting) c.ok.copy(alpha = 0.85f) else c.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                            Text(
                                text = rm.address,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (rm.inviting) c.ok.copy(alpha = 0.7f) else c.onPrimaryContainer.copy(alpha = 0.7f),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            enabled = !busy,
                            onClick = { onJoin(rm.address) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(if (busy) "加入中…" else "✨ 一键加入", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}
