package com.tongyan.app.ui.games

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tongyan.app.data.DormRepository
import com.tongyan.app.domain.DormLogic
import com.tongyan.app.model.DRAW_PRESETS
import com.tongyan.app.model.DormState
import com.tongyan.app.ui.components.SectionLabel
import com.tongyan.app.ui.components.TyCard
import com.tongyan.app.ui.components.TyPill
import com.tongyan.app.ui.theme.Ty
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun DrawScreen(
    state: DormState,
    repo: DormRepository,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    var mode by remember { mutableIntStateOf(0) } // 0 = 公平抽签, 1 = 命运转盘, 2 = 指尖锁人
    val tabs = listOf("🎯 公平抽签", "🎡 命运转盘", "👆 指尖锁人")

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            com.tongyan.app.ui.components.MetaSegmentedTabs(
                tabs = tabs,
                selectedIndex = mode,
                onSelect = { mode = it },
            )
        }

        when (mode) {
            0 -> item { FairDrawSection(state, repo, onToast) }
            1 -> item {
                val names = state.members.map { it.name }
                key(names) { WheelSection(names, repo, onToast) }
            }
            2 -> item { FingerLockSection(repo, onToast) }
        }
    }
}

@Composable
private fun FairDrawSection(
    state: DormState,
    repo: DormRepository,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    val haptic = LocalHapticFeedback.current
    var activity by remember { mutableStateOf("凑人头听讲座") }
    var count by remember { mutableIntStateOf(1) }
    var fairMode by remember { mutableStateOf(true) }
    val memberIds = state.members.map { it.id }.toSet()
    var selectedIds by remember(memberIds) { mutableStateOf(memberIds) }
    val excuses = remember { mutableStateMapOf<String, String>() }

    val weights = remember(selectedIds, state.drawRounds, fairMode) {
        DormLogic.computeFairWeights(selectedIds.toList(), state.drawRounds, fairMode)
    }
    val totalWeight = weights.values.sum().coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TyCard {
            Text("不想去的活动，交给公平随机", fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(DRAW_PRESETS) { preset ->
                    AssistChip(onClick = { activity = preset }, label = { Text(preset, fontSize = 12.sp) })
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = activity,
                onValueChange = { activity = it },
                label = { Text("活动 / 苦差事名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("抽取人数", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3).forEach { n ->
                        FilterChip(selected = count == n, onClick = { count = n }, label = { Text("$n 人") })
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("防连黑公平权重", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Text("最近中签过的室友概率自动减半", fontSize = 12.sp, color = c.textMuted)
                }
                Switch(checked = fairMode, onCheckedChange = { fairMode = it })
            }

            HorizontalDivider(color = c.outline, modifier = Modifier.padding(vertical = 8.dp))
            Text("参与抽签候选人（点击可请假免抽）", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.textMuted)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.members) { m ->
                    val included = m.id in selectedIds
                    val pct = if (included) ((weights[m.id] ?: 100) * 100 / totalWeight) else 0
                    FilterChip(
                        selected = included,
                        onClick = {
                            selectedIds = if (included) selectedIds - m.id else selectedIds + m.id
                        },
                        label = {
                            Text(if (included) "${m.name} $pct%" else "${m.name}(请假)", fontSize = 12.5.sp)
                        },
                    )
                }
            }

            // Show excuse inputs for excluded members
            val excluded = state.members.filter { it.id !in selectedIds }
            if (excluded.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                excluded.forEach { ex ->
                    OutlinedTextField(
                        value = excuses[ex.id] ?: "",
                        onValueChange = { excuses[ex.id] = it },
                        label = { Text("${ex.name} 请假理由（记入防赖账留档）") },
                        placeholder = { Text("如：有实验课 / 不在校") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (activity.isBlank()) {
                        onToast("请填写活动名称")
                        return@Button
                    }
                    val excMap = excluded.associate { it.name to (excuses[it.id]?.trim()?.ifEmpty { "请假未参抽" } ?: "请假未参抽") }
                    repo.runFairDraw(activity, count, fairMode, selectedIds.toList(), excMap)
                        .onSuccess { round ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val names = round.winnerIds.mapNotNull { id -> state.members.find { it.id == id }?.name }.joinToString("、")
                            onToast("🎯 天选打工人：$names！")
                        }
                        .onFailure { onToast(it.message ?: "抽签失败") }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(99.dp),
            ) {
                Text("🎲 立即抽取天选打工人", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Draw History & Shield Redraw
        SectionLabel("防赖账抽签留档", "${state.drawRounds.size} 条")
        if (state.drawRounds.isEmpty()) {
            TyCard {
                Text("暂无抽签记录。每次抽签自动留档，完成任务可得 +20 功德分，30 分即可换免死金牌重抽！", fontSize = 13.sp, color = c.textMuted)
            }
        } else {
            state.drawRounds.take(8).forEach { round ->
                TyCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(round.name, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                        TyPill(if (round.fairMode) "防连黑" else "纯随机", bg = c.primaryContainer, fg = c.onPrimaryContainer)
                    }
                    Text("${round.creatorName} 发起 · 候选 ${round.entrantIds.size} 人", fontSize = 12.sp, color = c.textMuted, modifier = Modifier.padding(top = 2.dp))
                    if (round.excuses.isNotEmpty()) {
                        Text(
                            "请假：${round.excuses.entries.joinToString("；") { "${it.key}(${it.value})" }}",
                            fontSize = 12.sp,
                            color = c.warm,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    round.winnerIds.forEach { wId ->
                        val member = state.members.find { it.id == wId }
                        val wName = member?.name ?: "室友"
                        val taskStatus = round.taskStatuses[wId] ?: "offered"
                        val hasBackup = round.entrantIds.any { it !in round.winnerIds }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.ground,
                            border = BorderStroke(1.dp, c.outline),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("🎯 $wName", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                                    TyPill(
                                        when (taskStatus) {
                                            "accepted" -> "已接单"
                                            "done" -> "已完成 +${round.rewardMerit}"
                                            else -> "天选待回应"
                                        },
                                        bg = if (taskStatus == "done") c.okContainer else c.warmContainer,
                                        fg = if (taskStatus == "done") c.ok else c.onWarmContainer,
                                    )
                                }
                                if (taskStatus != "done") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (taskStatus == "offered") {
                                            FilledTonalButton(
                                                onClick = { repo.updateDrawTask(round.id, wId, "accepted"); onToast("$wName 已接下任务") },
                                                contentPadding = PaddingValues(horizontal = 10.dp),
                                                modifier = Modifier.height(32.dp),
                                            ) { Text("认命接单", fontSize = 12.sp) }
                                        }
                                        Button(
                                            onClick = {
                                                val earned = repo.updateDrawTask(round.id, wId, "done")
                                                onToast("$wName 完成任务！功德 +$earned")
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier.height(32.dp),
                                        ) { Text("已完成 +20", fontSize = 12.sp) }
                                        if ((member?.shields ?: 0) > 0 && hasBackup) {
                                            OutlinedButton(
                                                onClick = {
                                                    val err = repo.useShieldOnDraw(round.id, wId)
                                                    onToast(err ?: "🛡️ $wName 亮出免死金牌，已重抽替补！")
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp),
                                                modifier = Modifier.height(32.dp),
                                            ) { Text("🛡️ 金牌重抽", fontSize = 12.sp) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (round.shieldLogs.isNotEmpty()) {
                        round.shieldLogs.forEach { sl ->
                            Text("🛡️ ${sl.byName} 使用免死金牌 → 替补 ${sl.replacementName}", fontSize = 12.sp, color = c.primary)
                        }
                    }
                }
            }
        }
    }
}

private val WHEEL_PALETTE = listOf(
    Color(0xFF0866FF),
    Color(0xFF7C3AED),
    Color(0xFFEC4899),
    Color(0xFFF97316),
    Color(0xFF10B981),
    Color(0xFF0EA5E9),
    Color(0xFFEAB308),
    Color(0xFFEF4444),
)

@Composable
private fun WheelSection(
    memberNames: List<String>,
    repo: DormRepository,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var entries by remember { mutableStateOf(memberNames) }
    var newEntry by remember { mutableStateOf("") }
    var spinning by remember { mutableStateOf(false) }
    var winner by remember { mutableStateOf<String?>(null) }
    var winnerRecorded by remember { mutableStateOf(false) }
    val rotation = remember { Animatable(0f) }

    TyCard {
        Text("命运大转盘", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
        Text("点候选标签可移除，也可加“都不去/点外卖”等自定义项。", fontSize = 12.5.sp, color = c.textMuted, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newEntry,
                onValueChange = { newEntry = it },
                label = { Text("添加选项或室友") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(enabled = !spinning, onClick = {
                val clean = newEntry.trim().take(10)
                if (clean.isNotEmpty() && entries.size < 8) {
                    entries = entries + clean
                    newEntry = ""
                }
            }) { Text("添加") }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(entries) { item ->
                InputChip(
                    selected = false,
                    enabled = !spinning,
                    onClick = { if (entries.size > 2) entries = entries - item },
                    label = { Text("$item ×", fontSize = 12.5.sp) },
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier.fillMaxWidth().height(260.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(240.dp)) {
                val n = entries.size.coerceAtLeast(1)
                val sweep = 360f / n
                val radius = size.minDimension / 2f - 10f
                val center = Offset(size.width / 2f, size.height / 2f)
                val topLeft = Offset(center.x - radius, center.y - radius)
                val arcSize = Size(radius * 2, radius * 2)

                val textPaint = Paint().apply {
                    isAntiAlias = true
                    color = android.graphics.Color.WHITE
                    textSize = 36f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }

                for (i in 0 until n) {
                    val startAngle = rotation.value + i * sweep - 90f
                    drawArc(
                        color = WHEEL_PALETTE[i % WHEEL_PALETTE.size],
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = true,
                        topLeft = topLeft,
                        size = arcSize,
                    )
                    val midRad = ((startAngle + sweep / 2f) * PI / 180.0)
                    val tx = center.x + (radius * 0.62f * cos(midRad)).toFloat()
                    val ty = center.y + (radius * 0.62f * sin(midRad)).toFloat() + 12f
                    drawContext.canvas.nativeCanvas.drawText(entries[i].take(6), tx, ty, textPaint)
                }
                drawCircle(color = Color.White, radius = 22f, center = center)
                drawCircle(color = c.primary, radius = 12f, center = center)

                // Top pointer triangle pointing down
                val ptr = Path().apply {
                    moveTo(center.x, 18f)
                    lineTo(center.x - 14f, 0f)
                    lineTo(center.x + 14f, 0f)
                    close()
                }
                drawPath(ptr, color = c.danger)
            }
        }

        if (winner != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = c.primaryContainer,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🎯 命中：$winner", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
                    TextButton(enabled = !winnerRecorded, onClick = {
                        if (winnerRecorded || winner == null) return@TextButton
                        winnerRecorded = true
                        repo.recordGame("命运转盘", "转盘命中：$winner")
                        onToast("已记录战绩 +5 功德")
                    }) { Text("记战绩") }
                }
            }
        }

        Button(
            enabled = !spinning && entries.size >= 2,
            onClick = {
                if (spinning) return@Button
                spinning = true
                winner = null
                winnerRecorded = false
                scope.launch {
                    val extra = 1440f + Random.nextFloat() * 1080f
                    val target = rotation.value + extra
                    rotation.animateTo(target, animationSpec = tween(durationMillis = 3000, easing = FastOutSlowInEasing))
                    val norm = ((360f - (rotation.value % 360f)) + 360f) % 360f
                    val idx = ((norm / (360f / entries.size)).toInt()) % entries.size
                    winner = entries[idx]
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    spinning = false
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(99.dp),
        ) {
            Text(if (spinning) "转动中..." else "🎡 转动命运转盘", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

@Composable
private fun FingerLockSection(
    repo: DormRepository,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    val haptic = LocalHapticFeedback.current
    val realTouches = remember { mutableStateMapOf<Long, Offset>() }
    var simTouches by remember { mutableStateOf<Map<Long, Offset>>(emptyMap()) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    var lockedId by remember { mutableStateOf<Long?>(null) }

    val allTouches: Map<Long, Offset> = realTouches + simTouches
    val touchCount = allTouches.size

    LaunchedEffect(allTouches.keys, lockedId) {
        if (lockedId != null && lockedId in allTouches) return@LaunchedEffect
        lockedId = null
        if (touchCount < 2) {
            countdown = null
            return@LaunchedEffect
        }
        for (sec in 3 downTo 1) {
            countdown = sec
            delay(1000L)
        }
        countdown = 0
        val keys = realTouches.keys + simTouches.keys
        if (keys == allTouches.keys) {
            lockedId = keys.random()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            repo.recordGame("指尖锁人", "共 ${keys.size} 根手指参与，已锁定天选者")
        }
    }

    TyCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("多指按屏锁人", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Text("2–6 位室友同时按住下方暗色区域，3 秒锁定 1 人", fontSize = 12.sp, color = c.textMuted)
            }
        }
        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.tabletop)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { ch ->
                                if (ch.pressed) {
                                    realTouches[ch.id.value] = ch.position
                                } else {
                                    realTouches.remove(ch.id.value)
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                allTouches.entries.forEachIndexed { idx, (id, pos) ->
                    val isWinner = lockedId == id
                    val col = if (isWinner) Color(0xFFFFD54F) else WHEEL_PALETTE[idx % WHEEL_PALETTE.size]
                    val r = if (isWinner) 78f else 56f
                    drawCircle(color = col.copy(alpha = if (isWinner) 0.42f else 0.25f), radius = r + 20f, center = pos)
                    drawCircle(color = col, radius = r, center = pos)
                    drawCircle(color = Color.White, radius = r, center = pos, style = Stroke(width = if (isWinner) 6f else 3f))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val msg = when {
                    lockedId != null -> "🎯 已锁定天选手指！"
                    countdown != null && countdown!! > 0 -> "稳住别松手… $countdown"
                    touchCount == 1 -> "已有 1 根手指，再来 1 位室友按住"
                    else -> "多人同时把手指按在这里"
                }
                Text(msg, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (touchCount > 0) {
                    Text("当前感应：$touchCount 指", color = Color.White.copy(alpha = 0.72f), fontSize = 12.5.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    val nextIdx = simTouches.size
                    if (nextIdx >= 6) {
                        onToast("最多支持 6 根手指")
                        return@FilledTonalButton
                    }
                    val id = -100L - nextIdx
                    val spots = listOf(
                        Offset(200f, 180f), Offset(620f, 200f), Offset(410f, 480f),
                        Offset(210f, 520f), Offset(630f, 520f), Offset(410f, 220f),
                    )
                    simTouches = simTouches + (id to spots[nextIdx % spots.size])
                },
                modifier = Modifier.weight(1f),
            ) { Text("+ 模拟按指（单手测试）", fontSize = 12.5.sp) }
            if (simTouches.isNotEmpty() || lockedId != null) {
                OutlinedButton(onClick = {
                    simTouches = emptyMap()
                    lockedId = null
                    countdown = null
                }) { Text("重置", fontSize = 12.5.sp) }
            }
        }
    }
}
