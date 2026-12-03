package com.tongyan.app.ui.games

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tongyan.app.model.DormState
import com.tongyan.app.sync.LanRole
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.sync.ParsedGameInvite
import com.tongyan.app.sync.QrCodeUtils
import com.tongyan.app.ui.components.TyCard
import com.tongyan.app.ui.components.TyPill
import com.tongyan.app.ui.theme.Ty
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Meta-styled QR Code Invite Dialog shown inside any game room:
 * - Auto-starts Host Wi-Fi LAN server if not running yet
 * - Renders scannable ZXing QR code pointing to http://<ip>:8765/play?game=<route>&dorm=<dorm>
 * - Works BOTH for friends with Tongyan App AND friends scanning with phone camera/browser!
 */
@Composable
fun GameQrInviteDialog(
    state: DormState,
    gameRoute: String,
    gameTitle: String,
    syncManager: LanSyncManager,
    onClearGuests: () -> Unit,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    val role by syncManager.role.collectAsState()
    val hostAddr by syncManager.hostAddress.collectAsState()

    LaunchedEffect(role) {
        if (role == LanRole.OFFLINE) {
            syncManager.startHost()
                .onFailure { onToast("启动联机主机失败：${it.message}") }
        }
    }

    val effectiveBase = when (role) {
        LanRole.HOST -> hostAddr
        LanRole.CLIENT -> syncManager.connectedPeer.value
        LanRole.OFFLINE -> "http://${syncManager.localLanIp()}:8765"
    }
    val inviteUrl = remember(effectiveBase, gameRoute, state.dormName) {
        QrCodeUtils.buildInviteUrl(effectiveBase, gameRoute, state.dormName)
    }
    val qrBitmap = remember(inviteUrl) {
        runCatching { QrCodeUtils.encodeQrBitmap(inviteUrl, 520) }.getOrNull()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.text,
        textContentColor = c.text,
        title = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("📷 扫码加入「$gameTitle」", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                TyPill("跨寝可进", bg = c.primaryContainer, fg = c.onPrimaryContainer)
            }
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "同 Wi-Fi 下任意好友（非本寝室也可！）用「同檐 App 扫一扫」或「手机自带相机」扫码即可直接进房，不改动双方寝室名单。",
                    fontSize = 12.sp,
                    color = c.textMuted,
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .size(216.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.5.dp, c.outline, RoundedCornerShape(16.dp))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "游戏房间二维码",
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text("二维码生成中…", color = Color.Black, fontSize = 13.sp)
                    }
                }
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.ground).padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(
                        inviteUrl,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.gameGuests.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("已扫码跨寝访客（${state.gameGuests.size} 人）：${state.gameGuests.joinToString("、") { it.name }}", fontSize = 12.sp, color = c.ok, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onClearGuests(); onToast("已清空临时跨寝访客") }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Text("清空", fontSize = 12.sp, color = c.danger)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) { Text("完成") } },
    )
}

/**
 * Full CameraX + Gallery + Manual Link QR Scanner for joining another dorm's game room as a Guest.
 */
@Composable
fun QrScanScreen(
    state: DormState,
    syncManager: LanSyncManager,
    onJoinedGame: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val defaultName = state.members.find { it.id == state.activeMemberId }?.name ?: "外寝好友"
    var guestName by remember { mutableStateOf(defaultName) }
    var fromDorm by remember { mutableStateOf(state.dormName) }
    var manualUrl by remember { mutableStateOf("") }
    var parsedInvite by remember { mutableStateOf<ParsedGameInvite?>(null) }
    var busy by remember { mutableStateOf(false) }

    var hasCameraPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
        if (!granted) onToast("未开启相机权限，可点下方从相册识码或粘贴地址")
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bmp = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { dec, _, _ ->
                    dec.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            val decoded = QrCodeUtils.decodeQrFromBitmap(bmp)
            val parsed = decoded?.let { QrCodeUtils.parseInvitePayload(it) }
            if (parsed != null) {
                parsedInvite = parsed
                onToast("识别成功！房间：${parsed.dormLabel.ifEmpty { parsed.baseUrl }}")
            } else {
                onToast("图片中未识别到有效「同檐」游戏二维码")
            }
        }.onFailure { onToast("读取图片失败") }
    }

    fun executeJoin(invite: ParsedGameInvite) {
        if (guestName.isBlank()) {
            onToast("请填写你在本局游戏中的昵称")
            return
        }
        busy = true
        scope.launch {
            syncManager.joinGameAsGuest(invite.baseUrl, guestName, fromDorm)
                .onSuccess { g ->
                    onToast("🎉 已以跨寝访客「${g.name}」加入房间！")
                    onJoinedGame(invite.gameRoute)
                }
                .onFailure { err -> onToast(err.message ?: "连接房间失败，请确认连在同一 Wi-Fi") }
            busy = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Live CameraX QR Scanner Viewfinder
        item {
            TyCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("📷 扫描好友游戏二维码", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text)
                    TyPill("跨寝直连", bg = c.primaryContainer, fg = c.onPrimaryContainer)
                }
                Text("不是同一个寝室也能加入一起玩！退出后你的本机寝室数据毫发无损。", fontSize = 12.sp, color = c.textMuted, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(10.dp))

                if (hasCameraPerm && parsedInvite == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                        DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }

                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                val pv = PreviewView(ctx)
                                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                providerFuture.addListener({
                                    runCatching {
                                        val provider = providerFuture.get()
                                        val preview = Preview.Builder().build().also { it.surfaceProvider = pv.surfaceProvider }
                                        val analysis = ImageAnalysis.Builder()
                                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                            .build()
                                            .also { ia ->
                                                ia.setAnalyzer(analysisExecutor) { proxy ->
                                                    try {
                                                        val plane = proxy.planes.firstOrNull()
                                                        if (plane != null) {
                                                            val buf = plane.buffer
                                                            val bytes = ByteArray(buf.remaining())
                                                            buf.get(bytes)
                                                            val text = QrCodeUtils.decodeQrFromYuv(bytes, proxy.width, proxy.height)
                                                            val parsed = text?.let { QrCodeUtils.parseInvitePayload(it) }
                                                            if (parsed != null) {
                                                                pv.post { parsedInvite = parsed }
                                                            }
                                                        }
                                                    } finally {
                                                        proxy.close()
                                                    }
                                                }
                                            }
                                        provider.unbindAll()
                                        provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                pv
                            },
                        )
                        Box(
                            modifier = Modifier
                                .size(156.dp)
                                .border(2.5.dp, c.primary, RoundedCornerShape(16.dp)),
                        )
                    }
                } else if (parsedInvite == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.ground),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("开启相机即可对准房主二维码自动识别", fontSize = 13.sp, color = c.textMuted)
                            Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }, shape = RoundedCornerShape(10.dp)) {
                                Text("📷 开启相机扫码", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { galleryLauncher.launch("image/*") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text("🖼️ 从相册选二维码", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    if (parsedInvite != null) {
                        OutlinedButton(onClick = { parsedInvite = null }, shape = RoundedCornerShape(10.dp)) { Text("重新扫码") }
                    }
                }
            }
        }

        // 2. Scanned Room Confirm Card OR Manual Paste Fallback
        if (parsedInvite != null) {
            val inv = parsedInvite!!
            item {
                TyCard {
                    Text("✅ 已识别到跨寝游戏房间", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = c.ok)
                    Text("房主：${inv.dormLabel.ifEmpty { inv.baseUrl }} · ${inv.baseUrl}", fontSize = 12.5.sp, color = c.textMuted, modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(value = guestName, onValueChange = { guestName = it.take(12) }, label = { Text("我在本局游戏的昵称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = fromDorm, onValueChange = { fromDorm = it.take(16) }, label = { Text("我的寝室（展示为跨寝标签）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    Button(
                        enabled = !busy,
                        onClick = { executeJoin(inv) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) { Text(if (busy) "正在加入房间…" else "🚀 立即跨寝加入游戏", fontWeight = FontWeight.ExtraBold) }
                }
            }
        } else {
            item {
                TyCard {
                    Text("或手动输入 / 粘贴房主二维码链接", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = guestName,
                        onValueChange = { guestName = it.take(12) },
                        label = { Text("我的游戏昵称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = manualUrl,
                        onValueChange = { manualUrl = it },
                        label = { Text("二维码链接或房主 IP:8765") },
                        placeholder = { Text("http://192.168.1.20:8765/play?game=lady") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        enabled = !busy,
                        onClick = {
                            val parsed = QrCodeUtils.parseInvitePayload(manualUrl)
                            if (parsed == null) onToast("链接或地址格式有误") else executeJoin(parsed)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) { Text("加入跨寝游戏房间", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
