package com.tongyan.app.ui.room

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
    onCreated: () -> Unit,
    onJoinedDorm: () -> Unit,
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
    val extraMembers = rememberSaveable(
        saver = listSaver<SnapshotStateList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() },
        ),
    ) { mutableStateListOf<String>() }

    var peerAddress by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LifecycleStartEffect(syncManager, tab) {
        if (tab == 1) syncManager.startDiscovery() else syncManager.stopDiscovery()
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
                        "先由室长创建你们的寝室，建好后其他室友可同 Wi-Fi 一键加入或扫码同步。",
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.92f),
                        lineHeight = 19.sp,
                    )
                }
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
                        "数据离线保存在本机，建好后随时可开启 Wi-Fi 联机房间同步给全寝室。",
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
                    Spacer(Modifier.height(14.dp))

                    Text(
                        "提前添加其他室友（选填，之后也可在「寝室」页随时增补）",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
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
                                onCreated()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("🏠 创建寝室并进入", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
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
                        Text("加入室长建好的寝室", fontSize = 16.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                        TyPill("同寝同步", bg = c.okContainer, fg = c.ok)
                    }
                    Text(
                        "请室长在「寝室 → Wi-Fi 多人实时联机」开启房间，同 Wi-Fi 下会自动发现，也可手动输入地址。",
                        fontSize = 12.5.sp,
                        color = c.textMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Spacer(Modifier.height(12.dp))

                    if (discovered.isNotEmpty()) {
                        Text("已发现附近寝室房间：", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.primary)
                        Spacer(Modifier.height(6.dp))
                        discovered.forEach { rm ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.primaryContainer,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${rm.dormName} · ${rm.hostName} 的房间", fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
                                        Text(rm.address, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = c.onPrimaryContainer.copy(alpha = 0.8f))
                                    }
                                    Button(
                                        enabled = !busy,
                                        onClick = {
                                            busy = true
                                            scope.launch {
                                                syncManager.joinHost(rm.address)
                                                    .onSuccess { onJoinedDorm() }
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
                        Text("正在扫描同一 Wi-Fi 下的寝室房间…（校园网若屏蔽广播，请在下方输入房主地址）", fontSize = 12.sp, color = c.textMuted)
                        Spacer(Modifier.height(10.dp))
                    }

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
                                syncManager.joinHost(peerAddress)
                                    .onSuccess { onJoinedDorm() }
                                    .onFailure { onToast(it.message ?: "连接失败，请确认连在同一 Wi-Fi") }
                                busy = false
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) { Text(if (busy) "正在同步寝室数据…" else "📶 连接房主并加入寝室", fontWeight = FontWeight.Bold) }
                }
            }

            item {
                TyCard {
                    Text("📷 扫描二维码加入", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Text(
                        "扫描室长或外寝好友展示的二维码，支持直接同寝同步加入，或免建寝临时跨寝开玩一局。",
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
