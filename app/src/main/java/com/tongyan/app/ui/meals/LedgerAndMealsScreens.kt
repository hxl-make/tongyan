package com.tongyan.app.ui.meals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tongyan.app.data.DormRepository
import com.tongyan.app.domain.DormLogic
import com.tongyan.app.model.*
import com.tongyan.app.ui.components.SectionLabel
import com.tongyan.app.ui.components.TyCard
import com.tongyan.app.ui.components.TyPill
import com.tongyan.app.ui.theme.Ty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LedgerScreen(
    state: DormState,
    repo: DormRepository,
    onToast: (String) -> Unit,
    onNewMeal: () -> Unit,
    onOpenMeal: (String) -> Unit,
) {
    val c = Ty.colors
    val meId = state.activeMemberId
    val (incoming, outgoing) = DormLogic.myLedgerTotals(meId, state.mealOrders, state.expenses)
    val transfers by key(state.members.map { it.id to it.name }, state.mealOrders, state.expenses) {
        produceState<List<TransferSuggestion>>(emptyList()) {
            value = withContext(Dispatchers.Default) {
                DormLogic.simplifyDebts(state.members, state.mealOrders, state.expenses)
            }
        }
    }

    var expandAa by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(EXPENSE_CATEGORIES.first()) }
    var amountText by remember { mutableStateOf("") }
    var payerId by remember(meId) { mutableStateOf(meId) }
    var selectedParticipants by remember(state.members) { mutableStateOf(state.members.map { it.id }.toSet()) }
    var note by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Two-column Balance Cards
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = c.primaryContainer,
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("我待收", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimaryContainer.copy(alpha = 0.78f))
                        Text(DormLogic.formatYuan(incoming), fontSize = 23.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.onPrimaryContainer)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("我待付", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textMuted)
                        Text(DormLogic.formatYuan(outgoing), fontSize = 23.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.text)
                    }
                }
            }
        }

        // 2. Minimum Transfers (Debt Simplification)
        if (transfers.isNotEmpty()) {
            item {
                TyCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("最少转账清账方案", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        TyPill("自动抵消互欠", bg = c.primaryContainer, fg = c.onPrimaryContainer)
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        transfers.forEach { t ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.tonal)
                                    .padding(horizontal = 13.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${t.fromName}  →  ${t.toName}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                Text(DormLogic.formatYuan(t.cents), fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.danger)
                            }
                        }
                    }
                }
            }
        }

        // 3. Collapsible Add AA Drawer
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.outline),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandAa = !expandAa }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("+ 记一笔公共 AA（水电 / 日用 / 聚餐）", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = c.primary)
                        Text(if (expandAa) "收起 ▴" else "展开 ▾", fontSize = 13.sp, color = c.textMuted)
                    }
                    if (expandAa) {
                        HorizontalDivider(color = c.outline)
                        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                label = { Text("支出名称") },
                                placeholder = { Text("如：12月电费 / 烧烤聚餐 / 卷纸") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(EXPENSE_CATEGORIES) { cat ->
                                    FilterChip(
                                        selected = category == cat,
                                        onClick = { category = cat },
                                        label = { Text(cat, fontSize = 12.5.sp) },
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = amountText,
                                onValueChange = { amountText = it },
                                label = { Text("总金额（元）") },
                                placeholder = { Text("例如 60.00") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text("谁垫付的", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.textMuted)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(state.members) { m ->
                                    FilterChip(
                                        selected = payerId == m.id,
                                        onClick = { payerId = m.id },
                                        label = { Text(if (m.id == meId) "${m.name}(我)" else m.name) },
                                    )
                                }
                            }
                            Text("参与分摊的室友", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.textMuted)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(state.members) { m ->
                                    val checked = m.id in selectedParticipants
                                    FilterChip(
                                        selected = checked,
                                        onClick = {
                                            selectedParticipants = if (checked) selectedParticipants - m.id else selectedParticipants + m.id
                                        },
                                        label = { Text(m.name) },
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("备注（选填）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    val cents = DormLogic.parseYuanToCents(amountText)
                                    when {
                                        title.isBlank() -> onToast("请填写支出名称")
                                        cents == null || cents <= 0L -> onToast("请输入大于 0 的有效金额")
                                        state.members.none { it.id == payerId } -> onToast("请选择垫付的室友")
                                        selectedParticipants.isEmpty() -> onToast("至少勾选一位分摊室友")
                                        else -> {
                                            repo.addExpense(title, category, cents, payerId, selectedParticipants.toList(), note)
                                            title = ""
                                            amountText = ""
                                            note = ""
                                            expandAa = false
                                            onToast("AA 账单已保存")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(99.dp),
                            ) {
                                Text("保存这笔 AA", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // 4. Shared AA Expenses List
        item { SectionLabel("公共 AA 账单", "${state.expenses.size} 笔") }
        if (state.expenses.isEmpty()) {
            item {
                TyCard {
                    Text("暂无公共 AA 记录，水电费和聚餐小票点上方即可添加。", fontSize = 13.5.sp, color = c.textMuted)
                }
            }
        } else {
            items(state.expenses, key = { it.id }) { exp ->
                TyCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TyPill(exp.category, bg = c.warmContainer, fg = c.onWarmContainer)
                            Text(exp.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        }
                        Text(DormLogic.formatYuan(exp.totalCents), fontSize = 15.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.text)
                    }
                    Text("${exp.payerName} 垫付 · ${exp.shares.size} 人分摊" + if (exp.note.isNotEmpty()) " · ${exp.note}" else "", fontSize = 12.sp, color = c.textMuted, modifier = Modifier.padding(top = 4.dp))
                    val activeShares = exp.shares.filter { it.status != "self" && it.cents > 0L }
                    if (activeShares.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        activeShares.forEach { sh ->
                            val label = when (sh.status) {
                                "due" -> "待转账"
                                "sent" -> "待确认"
                                "done" -> "已结清"
                                else -> "无需转"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${sh.memberName} ${DormLogic.formatYuan(sh.cents)}", fontSize = 13.5.sp, color = c.text)
                                    TyPill(label, bg = if (sh.status == "done") c.okContainer else c.tonal, fg = if (sh.status == "done") c.ok else c.textMuted)
                                }
                                when {
                                    sh.status == "due" && sh.memberId == meId -> {
                                        FilledTonalButton(
                                            onClick = { repo.updateExpenseShare(exp.id, sh.memberId, "sent"); onToast("已标记转账") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(30.dp),
                                        ) { Text("我已转账", fontSize = 12.sp) }
                                    }
                                    sh.status == "sent" && exp.payerId == meId -> {
                                        Button(
                                            onClick = { repo.updateExpenseShare(exp.id, sh.memberId, "done"); onToast("已确认到账") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(30.dp),
                                        ) { Text("确认到账", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }
                    }
                    if (exp.shares.none { it.status == "done" }) {
                        TextButton(
                            onClick = { repo.deleteExpense(exp.id); onToast("已撤销账单") },
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Text("撤销这笔", fontSize = 12.5.sp, color = c.danger)
                        }
                    }
                }
            }
        }

        // 5. Meal Orders List
        item {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("带饭记录", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textMuted, modifier = Modifier.padding(start = 4.dp))
                FilledTonalButton(
                    onClick = onNewMeal,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                ) { Text("+ 发起带饭", fontSize = 12.5.sp) }
            }
        }
        if (state.mealOrders.isEmpty()) {
            item { TyCard { Text("暂无带饭记录。", fontSize = 13.5.sp, color = c.textMuted) } }
        } else {
            items(state.mealOrders, key = { it.id }) { order ->
                val phaseTxt = when (order.phase) {
                    "open" -> "接单中"
                    "buying" -> "已截单"
                    else -> "已分账 ${DormLogic.formatYuan(order.totalCents)}"
                }
                TyCard(modifier = Modifier.clickable { onOpenMeal(order.id) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(order.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text("${order.ownerName} 代买 · ${order.items.size} 份 · ${order.deadlineLabel}", fontSize = 12.sp, color = c.textMuted)
                        }
                        TyPill(phaseTxt, bg = if (order.phase == "open") c.primaryContainer else c.tonal, fg = if (order.phase == "open") c.onPrimaryContainer else c.text)
                    }
                }
            }
        }
    }
}

@Composable
fun NewMealScreen(
    repo: DormRepository,
    onCreated: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    var title by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf("20 分钟后") }
    val presets = listOf("二食堂二楼", "一食堂午饭", "校门口奶茶", "菜鸟驿站顺路")

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TyCard {
                Text("快速填入", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textMuted)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(presets) { p ->
                        AssistChip(onClick = { title = p }, label = { Text(p, fontSize = 12.5.sp) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("带饭地点或标题") },
                    placeholder = { Text("例如：二食堂二楼") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = deadline,
                    onValueChange = { deadline = it },
                    label = { Text("截单时间说明") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        if (title.isBlank()) { onToast("请填写地点或标题"); return@Button }
                        val created = repo.createMealOrder(title, deadline)
                        onToast("带饭卡已创建")
                        onCreated(created.id)
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(99.dp),
                ) {
                    Text("创建带饭卡", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun MealDetailScreen(
    state: DormState,
    orderId: String,
    repo: DormRepository,
    onToast: (String) -> Unit,
) {
    val c = Ty.colors
    val order = state.mealOrders.find { it.id == orderId }
    if (order == null) {
        Box(Modifier.fillMaxSize().background(c.ground), contentAlignment = Alignment.Center) {
            Text("找不到这张带饭卡", color = c.textMuted)
        }
        return
    }
    val meId = state.activeMemberId
    var selectedMemberId by remember(orderId, meId) { mutableStateOf(meId) }
    val selectedDish = order.items.find { it.memberId == selectedMemberId }
    var dish by remember(orderId, selectedMemberId) { mutableStateOf(selectedDish?.dish.orEmpty()) }
    var note by remember(orderId, selectedMemberId) { mutableStateOf(selectedDish?.note.orEmpty()) }

    // Billing inputs when phase == "buying"
    val goodsInputs = remember(order.id, order.items.size) {
        mutableStateMapOf<String, String>().apply {
            order.items.forEach { put(it.memberId, "") }
        }
    }
    var discountInput by remember(order.id) { mutableStateOf("") }
    var deliveryInput by remember(order.id) { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TyCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(order.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text)
                    TyPill(
                        when (order.phase) { "open" -> "接单中"; "buying" -> "已截单核价"; else -> "已分账" },
                        bg = c.primaryContainer,
                        fg = c.onPrimaryContainer,
                    )
                }
                Text("${order.ownerName} 代买 · 共 ${order.items.size} 份 · ${order.deadlineLabel}", fontSize = 13.sp, color = c.textMuted, modifier = Modifier.padding(top = 4.dp))
                if (order.items.isNotEmpty() && order.phase != "billed") {
                    Spacer(Modifier.height(10.dp))
                    order.items.forEach { item ->
                        HorizontalDivider(color = c.outline)
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text("${item.memberName} · ${item.dish}", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            if (item.note.isNotEmpty()) Text(item.note, fontSize = 12.sp, color = c.textMuted)
                        }
                    }
                }
            }
        }

        if (order.phase == "open") {
            item {
                TyCard {
                    Text("添加 / 修改点单", fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.members) { m ->
                            FilterChip(
                                selected = selectedMemberId == m.id,
                                onClick = { selectedMemberId = m.id },
                                label = { Text(m.name) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = dish, onValueChange = { dish = it }, label = { Text("想带的菜品") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("口味备注（选填）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (dish.isBlank()) { onToast("请填写菜品"); return@Button }
                                if (state.members.none { it.id == selectedMemberId }) { onToast("请选择点单的室友"); return@Button }
                                repo.upsertMealDish(order.id, selectedMemberId, dish, note)
                                onToast("点单已保存")
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("保存点单") }
                        FilledTonalButton(
                            onClick = {
                                if (order.items.isEmpty()) { onToast("还没有室友点单"); return@FilledTonalButton }
                                repo.closeMealOrder(order.id)
                                onToast("已截单，请录入实付金额")
                            },
                        ) { Text("立即截单") }
                    }
                }
            }
        }

        if (order.phase == "buying") {
            item {
                TyCard {
                    Text("核实采购与比例分摊", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Text("填写每份实际商品价（缺货填 0），优惠和配送费自动按原价比例精确到分。", fontSize = 12.5.sp, color = c.textMuted, modifier = Modifier.padding(top = 2.dp))
                    Spacer(Modifier.height(10.dp))
                    order.items.forEach { it ->
                        OutlinedTextField(
                            value = goodsInputs[it.memberId] ?: "",
                            onValueChange = { v -> goodsInputs[it.memberId] = v },
                            label = { Text("${it.memberName} · ${it.dish}（元）") },
                            placeholder = { Text("例如 12.00，缺货填 0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = discountInput,
                            onValueChange = { discountInput = it },
                            label = { Text("整单优惠（元）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = deliveryInput,
                            onValueChange = { deliveryInput = it },
                            label = { Text("配送费（元）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val parsed = mutableMapOf<String, Long>()
                            for (item in order.items) {
                                val input = goodsInputs[item.memberId].orEmpty()
                                if (input.isBlank()) { onToast("请填写 ${item.memberName} 的商品价，缺货填 0"); return@Button }
                                val v = DormLogic.parseYuanToCents(input)
                                if (v == null) { onToast("${item.memberName} 金额格式有误"); return@Button }
                                parsed[item.memberId] = v
                            }
                            val disc = DormLogic.parseYuanToCents(discountInput) ?: return@Button onToast("优惠金额格式有误")
                            val deliv = DormLogic.parseYuanToCents(deliveryInput) ?: return@Button onToast("配送费格式有误")
                            repo.billMealOrder(order.id, parsed, disc, deliv)
                            onToast(if (parsed.values.any { it > 0L }) "分账完成！代买人 +5 功德分" else "分账完成，全单缺货")
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(99.dp),
                    ) { Text("确认生成精准分账", fontWeight = FontWeight.Bold) }
                }
            }
        }

        if (order.phase == "billed") {
            item {
                TyCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("全单实付", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text(DormLogic.formatYuan(order.totalCents), fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    order.items.forEach { it ->
                        HorizontalDivider(color = c.outline)
                        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${it.memberName} · ${it.dish}", fontWeight = FontWeight.SemiBold, color = c.text)
                                Text(if (it.bought) DormLogic.formatYuan(it.finalCents) else "缺货", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = c.text)
                            }
                            if (it.bought) {
                                Text(
                                    "商品 ${DormLogic.formatYuan(it.goodsCents)} − 优惠 ${DormLogic.formatYuan(it.discountCents)} + 配送 ${DormLogic.formatYuan(it.deliveryCents)}",
                                    fontSize = 12.sp,
                                    color = c.textMuted,
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    TyPill(
                                        when (it.payment) { "self" -> "代买本人"; "due" -> "待转账"; "sent" -> "待确认"; else -> "已结清" },
                                        bg = if (it.payment == "done" || it.payment == "self") c.okContainer else c.tonal,
                                        fg = if (it.payment == "done" || it.payment == "self") c.ok else c.textMuted,
                                    )
                                    if (it.payment == "due") {
                                        FilledTonalButton(
                                            onClick = { repo.updateMealPayment(order.id, it.memberId, "sent"); onToast("已标为已转账") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(30.dp),
                                        ) { Text("标为已转", fontSize = 12.sp) }
                                    } else if (it.payment == "sent") {
                                        Button(
                                            onClick = { repo.updateMealPayment(order.id, it.memberId, "done"); onToast("已确认到账") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(30.dp),
                                        ) { Text("确认到账", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
