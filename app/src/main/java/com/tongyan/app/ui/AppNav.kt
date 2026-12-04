package com.tongyan.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tongyan.app.data.DormRepository
import com.tongyan.app.model.DormState
import com.tongyan.app.sync.LanRole
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.ui.components.MetaActionIconButton
import com.tongyan.app.ui.components.MetaSnackbarHost
import com.tongyan.app.ui.components.NavTab
import com.tongyan.app.ui.components.TyBottomBar
import com.tongyan.app.ui.games.*
import com.tongyan.app.ui.home.HomeScreen
import com.tongyan.app.ui.meals.LedgerScreen
import com.tongyan.app.ui.meals.MealDetailScreen
import com.tongyan.app.ui.meals.NewMealScreen
import com.tongyan.app.ui.room.*
import com.tongyan.app.ui.theme.Ty
import com.tongyan.app.ui.theme.TyIcons
import kotlinx.coroutines.launch

private val MAIN_TABS = listOf(
    NavTab("home", "首页", TyIcons.Home),
    NavTab("ledger", "账本", TyIcons.Wallet),
    NavTab("games", "游戏", TyIcons.Game),
    NavTab("room", "寝室", TyIcons.Room),
)

private val MAIN_TAB_IDS = setOf("home", "ledger", "games", "room")

@Composable
fun AppNav(
    state: DormState,
    repo: DormRepository,
    syncManager: LanSyncManager,
    isDark: Boolean,
) {
    val c = Ty.colors
    var activeTab by rememberSaveable { mutableStateOf("home") }
    val subStack = rememberSaveable(saver = listSaver<SnapshotStateList<String>, String>(
        save = { it.toList() }, restore = { it.toMutableStateList() },
    )) { mutableStateListOf<String>() }
    var showIdentityDialog by remember { mutableStateOf(false) }
    var qrInviteTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val lanRole by syncManager.role.collectAsState()
    val inGuestMode by repo.inGuestMode.collectAsState()
    val needsOnboarding = !inGuestMode && (!state.onboarded || state.members.isEmpty())
    val currentRoute = subStack.lastOrNull() ?: activeTab
    val isMainTab = subStack.isEmpty()

    BackHandler(enabled = subStack.isNotEmpty() || (!needsOnboarding && activeTab != "home")) {
        if (subStack.isNotEmpty()) subStack.removeAt(subStack.lastIndex) else activeTab = "home"
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showToast: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }
    LaunchedEffect(repo) {
        repo.saveFailures.collect { showToast("本次更改未保存到本机，请检查存储空间") }
    }

    fun selectMainTab(tabId: String) {
        subStack.clear()
        activeTab = tabId
    }

    fun navigate(route: String) {
        if (route in MAIN_TAB_IDS) selectMainTab(route)
        else if (subStack.lastOrNull() != route) subStack.add(route)
    }

    fun popBack() {
        if (subStack.isNotEmpty()) subStack.removeAt(subStack.lastIndex)
    }

    val myDisplayName = state.playerNameOf(state.activeMemberId)

    val topTitle = when {
        currentRoute == "home" -> "同檐"
        currentRoute == "ledger" -> "寝室账本"
        currentRoute == "games" -> "休闲游戏"
        currentRoute == "room" -> "寝室管理"
        currentRoute == "meal_new" -> "发起顺路带饭"
        currentRoute.startsWith("meal/") -> "带饭详情"
        currentRoute == "chores" -> "卫生值日与血条"
        currentRoute == "quiet" -> "安静约定与提醒"
        currentRoute == "anon_wall" -> "寝室匿名树洞"
        currentRoute == "tools" -> "空调 · 借物 · 公告"
        currentRoute == "lan_sync" -> "Wi-Fi 多人联机房间"
        currentRoute == "qr_scan" -> "扫码加入游戏"
        currentRoute == "draw" -> "天选打工人"
        currentRoute == "lady" -> "小姐牌"
        currentRoute == "zhajinhua" -> "趣味炸金花"
        currentRoute == "dice" -> "摇骰子工具箱"
        currentRoute == "roulette" -> "轮盘与 16 宫格"
        currentRoute == "bomb" -> "数字炸弹"
        currentRoute == "tipsy" -> "实名派对卡"
        currentRoute == "rhythm" -> "逛三园与逢七过"
        currentRoute == "undercover" -> "谁是卧底"
        currentRoute == "mostlikely" -> "谁最可能…"
        else -> "同檐"
    }

    if (needsOnboarding) {
        Scaffold(
            containerColor = c.ground,
            snackbarHost = { MetaSnackbarHost(snackbarHostState) },
            topBar = {
                if (currentRoute == "qr_scan") {
                    Surface(color = c.surface, shadowElevation = if (c.isDark) 0.dp else 1.dp) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .height(56.dp)
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MetaActionIconButton(icon = TyIcons.Back, contentDescription = "返回", onClick = ::popBack)
                                Text(text = "扫码加入寝室 / 游戏", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                            HorizontalDivider(thickness = 0.75.dp, color = c.outline.copy(alpha = 0.7f))
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (currentRoute == "qr_scan") {
                    QrScanScreen(
                        state = state,
                        syncManager = syncManager,
                        onJoinedGame = { targetRoute ->
                            popBack()
                            navigate(targetRoute)
                        },
                        onToast = showToast,
                        onJoinedSameDorm = {
                            selectMainTab("home")
                        },
                    )
                } else {
                    OnboardingScreen(
                        repo = repo,
                        syncManager = syncManager,
                        isDark = isDark,
                        onCreated = { broadcastStarted ->
                            selectMainTab("home")
                            showToast(
                                if (broadcastStarted) "🎉 寝室创建成功，已开启局域网广播等待室友加入！"
                                else "🎉 寝室创建成功，欢迎入住！",
                            )
                        },
                        onJoinedDorm = { memberName ->
                            selectMainTab("home")
                            showToast("🎉 欢迎 $memberName 加入寝室！")
                        },
                        onOpenScan = { navigate("qr_scan") },
                        onToast = showToast,
                    )
                }
            }
        }
        return
    }

    Scaffold(
        containerColor = c.ground,
        snackbarHost = { MetaSnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = c.surface, shadowElevation = if (c.isDark) 0.dp else 1.dp) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(56.dp)
                            .padding(horizontal = if (isMainTab) 16.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isMainTab) {
                                MetaActionIconButton(icon = TyIcons.Back, contentDescription = "返回", onClick = ::popBack)
                            }
                            if (isMainTab && currentRoute == "home") {
                                Text(text = "同檐", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = c.primary)
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(c.primaryContainer).padding(horizontal = 9.dp, vertical = 3.dp),
                                ) {
                                    Text(state.dormName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
                                }
                            } else {
                                Text(text = topTitle, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = c.text)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (lanRole != LanRole.OFFLINE) c.okContainer else c.tonal)
                                    .clickable { showIdentityDialog = true }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (lanRole != LanRole.OFFLINE) {
                                    Box(Modifier.size(7.dp).clip(CircleShape).background(c.ok))
                                }
                                Text(
                                    text = (if (inGuestMode) "访客·" else "") + "$myDisplayName ▾",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lanRole != LanRole.OFFLINE) c.ok else c.text,
                                )
                            }
                            if (isMainTab) {
                                MetaActionIconButton(
                                    icon = if (isDark) TyIcons.Sun else TyIcons.Moon,
                                    contentDescription = "切换浅深色",
                                    onClick = { repo.toggleDarkMode(isDark) },
                                )
                            }
                        }
                    }

                    // Cross-dorm guest mode live strip (protects visitor's own dorm data!)
                    if (inGuestMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth().background(c.primary).padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("🎭 跨寝访客模式 · 已连入「${state.dormName}」游戏房", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .clickable {
                                        syncManager.disconnectClient()
                                        selectMainTab("games")
                                        showToast(if (repo.state.value.onboarded) "已退出跨寝访客房，恢复本机寝室数据" else "已退出跨寝访客房")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            ) {
                                Text("退出访客房", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.75.dp, color = c.outline.copy(alpha = 0.7f))
                }
            }
        },
        bottomBar = {
            if (isMainTab) {
                TyBottomBar(tabs = MAIN_TABS, currentTabId = activeTab, onSelect = ::selectMainTab)
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            val openLan: () -> Unit = { navigate("lan_sync") }
            val openScan: () -> Unit = { navigate("qr_scan") }
            val openSwitch: () -> Unit = { showIdentityDialog = true }
            val showQr: (String, String) -> Unit = { route, title -> qrInviteTarget = route to title }

            when {
                currentRoute == "home" -> HomeScreen(
                    state = state,
                    syncManager = syncManager,
                    inGuestMode = inGuestMode,
                    onSetStatus = { statusId -> repo.setMyStatus(statusId); showToast("状态已更新") },
                    onNavigate = ::navigate,
                    onOpenMeal = { id -> navigate("meal/$id") },
                    onShowInviteQr = { showQr("home", "邀请室友加入寝室") },
                    onToast = showToast,
                )
                currentRoute == "ledger" -> LedgerScreen(state, repo, showToast, { navigate("meal_new") }, { id -> navigate("meal/$id") })
                currentRoute == "meal_new" -> NewMealScreen(repo, { id -> popBack(); navigate("meal/$id") }, showToast)
                currentRoute.startsWith("meal/") -> MealDetailScreen(state, currentRoute.removePrefix("meal/"), repo, showToast)

                currentRoute == "games" -> GamesHubScreen(state, repo, syncManager, ::navigate, showToast, openSwitch, showQr)
                currentRoute == "qr_scan" -> QrScanScreen(
                    state = state,
                    syncManager = syncManager,
                    onJoinedGame = { targetRoute ->
                        popBack()
                        navigate(targetRoute)
                    },
                    onToast = showToast,
                )
                currentRoute == "draw" -> DrawScreen(state, repo, showToast)
                currentRoute == "lady" -> LadyCardScreen(state, syncManager, showToast, { selectMainTab("ledger") }, openLan, openSwitch, { showQr("lady", "小姐牌") }, openScan)
                currentRoute == "zhajinhua" -> ZhajinhuaScreen(state, syncManager, showToast, { selectMainTab("ledger") }, openLan, openSwitch, { showQr("zhajinhua", "趣味炸金花") }, openScan)
                currentRoute == "dice" -> DiceToolboxScreen(state, syncManager, showToast, { selectMainTab("ledger") }, openLan, openSwitch, { showQr("dice", "摇骰子工具箱") }, openScan)
                currentRoute == "roulette" -> RouletteMinesScreen(state, syncManager, showToast, { selectMainTab("ledger") }, openLan, openSwitch, { showQr("roulette", "轮盘与踩雷") }, openScan)
                currentRoute == "bomb" -> NumberBombScreen(state, syncManager, showToast, { selectMainTab("ledger") }, openLan, openSwitch, { showQr("bomb", "数字炸弹") }, openScan)
                currentRoute == "tipsy" -> TipsyCardsScreen(state, syncManager, showToast, { selectMainTab("ledger") }, openLan, openSwitch, { showQr("tipsy", "派对卡与匿名盒") }, openScan)
                currentRoute == "rhythm" -> RhythmRefereeScreen(onGoLedger = { selectMainTab("ledger") })
                currentRoute == "undercover" -> UndercoverScreen(state, syncManager, showToast, openLan, openSwitch, { showQr("undercover", "谁是卧底") }, openScan)
                currentRoute == "mostlikely" -> MostLikelyScreen(state, syncManager, showToast, openLan, openSwitch, { showQr("mostlikely", "谁最可能…") }, openScan)

                currentRoute == "room" -> RoomScreen(
                    state = state,
                    repo = repo,
                    syncManager = syncManager,
                    onToast = showToast,
                    onNavigate = ::navigate,
                    onShowInviteQr = { showQr("home", "邀请室友加入寝室") },
                )
                currentRoute == "chores" -> ChoresScreen(state, repo, showToast)
                currentRoute == "quiet" -> QuietScreen(state, repo, showToast)
                currentRoute == "anon_wall" -> AnonymousWallScreen(state, repo, showToast) { navigate("quiet") }
                currentRoute == "tools" -> ToolsScreen(state, repo, showToast)
                currentRoute == "lan_sync" -> LanSyncScreen(syncManager, showToast)
            }
        }
    }

    qrInviteTarget?.let { (route, title) ->
        GameQrInviteDialog(
            state = state,
            gameRoute = route,
            gameTitle = title,
            syncManager = syncManager,
            onClearGuests = { repo.clearGameGuests() },
            onDismiss = { qrInviteTarget = null },
            onToast = showToast,
        )
    }

    if (showIdentityDialog) {
        AlertDialog(
            onDismissRequest = { showIdentityDialog = false },
            containerColor = c.surface,
            titleContentColor = c.text,
            textContentColor = c.text,
            title = { Text("本机身份 & 跨寝扫码联机", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                ) {
                    Text("每部手机选定自己的名字，外寝好友可直接「扫码加入」以临时访客身份同玩。", fontSize = 12.sp, color = c.textMuted)
                    state.allGamePlayers().filter { !inGuestMode || it.id == state.activeMemberId }.forEach { p ->
                        val active = p.id == state.activeMemberId
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                repo.switchActiveMember(p.id)
                                showIdentityDialog = false
                                showToast("本机身份已切换为：${p.name}")
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary else c.tonal,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(p.name + if (p.isGuest) "（跨寝访客）" else "", fontWeight = FontWeight.Bold, color = if (active) Color.White else c.text)
                                Text(if (active) "✓ 当前本机" else "切换", fontSize = 12.sp, color = if (active) Color.White.copy(alpha = 0.9f) else c.textMuted)
                            }
                        }
                    }
                    HorizontalDivider(color = c.outline, modifier = Modifier.padding(vertical = 4.dp))
                    Button(
                        onClick = { showIdentityDialog = false; navigate("qr_scan") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("📷 扫码加入好友的游戏房间", fontWeight = FontWeight.Bold) }
                    FilledTonalButton(
                        onClick = { showIdentityDialog = false; navigate("lan_sync") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            when (lanRole) {
                                LanRole.HOST -> "📶 管理本机 Wi-Fi 联机主机"
                                LanRole.CLIENT -> "📶 查看当前联机连接"
                                LanRole.OFFLINE -> "📶 手动建房 / 同寝 Wi-Fi 联机"
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showIdentityDialog = false }) { Text("关闭") } },
        )
    }
}
