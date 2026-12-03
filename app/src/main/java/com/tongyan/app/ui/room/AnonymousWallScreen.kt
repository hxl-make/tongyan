package com.tongyan.app.ui.room

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tongyan.app.data.DormRepository
import com.tongyan.app.model.ANON_POST_TAGS
import com.tongyan.app.model.DormState
import com.tongyan.app.ui.components.SectionLabel
import com.tongyan.app.ui.components.TyCard
import com.tongyan.app.ui.components.TyPill
import com.tongyan.app.ui.theme.Ty

@Composable
fun AnonymousWallScreen(
    state: DormState,
    repo: DormRepository,
    onToast: (String) -> Unit,
    onOpenQuiet: () -> Unit,
) {
    val c = Ty.colors
    var selectedTag by remember { mutableStateOf(ANON_POST_TAGS.first()) }
    var draft by remember { mutableStateOf("") }
    var filterTag by remember { mutableStateOf("全部") }

    val visiblePosts = remember(state.anonymousPosts, filterTag) {
        if (filterTag == "全部") state.anonymousPosts else state.anonymousPosts.filter { it.tag == filterTag }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(c.ground),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Meta Gradient Banner explaining zero-identity safe anonymity
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(4.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF7C3AED), Color(0xFF0866FF))))
                    .padding(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TyPill("🎭 全程不记名 · 随机趣味代号", bg = Color.White.copy(alpha = 0.2f), fg = Color.White)
                        TextButton(onClick = onOpenQuiet, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("匿名提醒卡 →", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("寝室匿名树洞与夸夸墙", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text("不好意思当面开口的感谢、温和建议、聚餐提议或深夜碎碎念，戴上随机面具放心说。", color = Color.White.copy(alpha = 0.88f), fontSize = 12.5.sp)
                }
            }
        }

        // 2. Compose Anonymous Post Card
        item {
            TyCard {
                Text("发一条匿名留言", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ANON_POST_TAGS) { tag ->
                        val sel = tag == selectedTag
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (sel) c.primary else c.tonal)
                                .clickable { selectedTag = tag }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(tag, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else c.text)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(120) },
                    label = { Text("想匿名对寝室说点什么…") },
                    placeholder = { Text("例：谢谢昨晚顺手帮我关阳台灯的室友！") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val err = repo.addAnonymousPost(selectedTag, draft)
                        if (err != null) onToast(err)
                        else {
                            draft = ""
                            onToast("🎭 已匿名投入寝室树洞（不记录发送人）")
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                ) { Text("🎭 匿名发布到树洞", fontWeight = FontWeight.Bold) }
            }
        }

        // 3. Filter Pills + Posts List
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("树洞动态", "${visiblePosts.size} 条")
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("全部") + ANON_POST_TAGS) { f ->
                    val sel = filterTag == f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (sel) c.primary else c.surface)
                            .clickable { filterTag = f }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(f, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (sel) Color.White else c.textMuted)
                    }
                }
            }
        }

        if (visiblePosts.isEmpty()) {
            item {
                TyCard {
                    Text("树洞还很安静，发一条「匿名夸夸」或「聚餐提议」暖暖场吧！", fontSize = 13.5.sp, color = c.textMuted)
                }
            }
        } else {
            items(visiblePosts, key = { it.id }) { post ->
                TyCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier.size(32.dp).clip(CircleShape).background(c.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) { Text("🎭", fontSize = 15.sp) }
                            Column {
                                Text(post.alias, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = c.text)
                                Text("随机匿名身份", fontSize = 11.sp, color = c.textMuted)
                            }
                        }
                        TyPill(post.tag, bg = c.primaryContainer, fg = c.onPrimaryContainer)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(post.text, fontSize = 14.5.sp, color = c.text, lineHeight = 21.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(c.tonal)
                                    .clickable { repo.reactAnonymousPost(post.id, "hug"); onToast("已送出一个匿名抱抱 ❤️") }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                            ) {
                                Text("❤️ 同感/抱抱 ${if (post.hugs > 0) post.hugs else ""}".trim(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(c.tonal)
                                    .clickable { repo.reactAnonymousPost(post.id, "ack"); onToast("已标记收到 👍") }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                            ) {
                                Text("👍 收到 ${if (post.acks > 0) post.acks else ""}".trim(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            }
                        }
                        TextButton(
                            onClick = { repo.deleteAnonymousPost(post.id); onToast("已归档移除") },
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) { Text("归档", fontSize = 12.sp, color = c.textMuted) }
                    }
                }
            }
        }
    }
}
