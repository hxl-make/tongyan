package com.tongyan.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tongyan.app.ui.theme.Ty
import com.tongyan.app.ui.theme.TyIcons

@Composable
fun TyCard(
    modifier: Modifier = Modifier,
    containerColor: Color = Ty.colors.surface,
    bordered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Ty.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        shadowElevation = if (c.isDark) 0.dp else 1.5.dp,
        border = if (bordered || c.isDark) BorderStroke(0.75.dp, c.outline.copy(alpha = 0.75f)) else null,
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun SectionLabel(text: String, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Ty.colors.text)
        if (!trailing.isNullOrEmpty()) {
            Text(trailing, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = Ty.colors.textMuted)
        }
    }
}

@Composable
fun TyPill(
    text: String,
    bg: Color = Ty.colors.tonal,
    fg: Color = Ty.colors.text,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MetaActionIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val c = Ty.colors
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(c.tonal)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = c.text, modifier = Modifier.size(19.dp))
    }
}

@Composable
fun MetaSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Ty.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.tonal)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        tabs.forEachIndexed { idx, label ->
            val sel = idx == selectedIndex
            Surface(
                modifier = Modifier.weight(1f).clickable { onSelect(idx) },
                shape = RoundedCornerShape(9.dp),
                color = if (sel) c.surface else Color.Transparent,
                shadowElevation = if (sel && !c.isDark) 1.dp else 0.dp,
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) c.primary else c.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun SettingListRow(
    icon: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean = true,
    iconBg: Color = Ty.colors.primaryContainer,
) {
    val c = Ty.colors
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(icon, fontSize = 19.sp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, fontSize = 12.5.sp, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(TyIcons.Chevron, contentDescription = null, modifier = Modifier.size(18.dp), tint = c.textMuted)
        }
        if (showDivider) HorizontalDivider(thickness = 0.75.dp, color = c.outline.copy(alpha = 0.65f), modifier = Modifier.padding(start = 68.dp))
    }
}

@Composable
fun AlertBanner(icon: String, title: String, text: String, warm: Boolean = false, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val c = Ty.colors
    val bg = if (warm) c.warmContainer else c.primaryContainer
    val fg = if (warm) c.onWarmContainer else c.onPrimaryContainer
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(icon, fontSize = 18.sp)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg)
            Text(text, fontSize = 12.5.sp, color = fg.copy(alpha = 0.88f))
        }
        if (actionLabel != null && onAction != null) {
            Button(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(32.dp),
            ) {
                Text(actionLabel, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun MetaSnackbarHost(hostState: SnackbarHostState) {
    val c = Ty.colors
    SnackbarHost(hostState = hostState) { data ->
        Surface(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = if (c.isDark) Color(0xFF2C2D2E) else Color(0xFFFFFFFF),
            shadowElevation = if (c.isDark) 4.dp else 8.dp,
            border = BorderStroke(
                width = 1.dp,
                color = if (c.isDark) c.primary.copy(alpha = 0.55f) else c.primary.copy(alpha = 0.28f),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(c.primary),
                )
                Text(
                    text = data.visuals.message,
                    color = c.text,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

data class NavTab(val id: String, val label: String, val icon: ImageVector)

/**
 * Meta-style crisp docked bottom bar:
 * - Clean top active blue bar indicator + Meta Blue icon & bold label
 * - Large full-cell tap target so clicks ALWAYS register immediately
 */
@Composable
fun TyBottomBar(tabs: List<NavTab>, currentTabId: String, onSelect: (String) -> Unit) {
    val c = Ty.colors
    Surface(
        color = c.surface,
        shadowElevation = if (c.isDark) 0.dp else 6.dp,
    ) {
        Column {
            HorizontalDivider(thickness = 0.75.dp, color = c.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val selected = tab.id == currentTabId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelect(tab.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .width(44.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                                    .background(c.primary),
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(23.dp),
                                tint = if (selected) c.primary else c.textMuted,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) c.primary else c.textMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val META_AVATAR_GRADIENTS = listOf(
    listOf(Color(0xFF0866FF), Color(0xFF00A3FF)),
    listOf(Color(0xFF7C3AED), Color(0xFFEC4899)),
    listOf(Color(0xFF0EA5E9), Color(0xFF10B981)),
    listOf(Color(0xFFF97316), Color(0xFFEF4444)),
)

/**
 * Meta Messenger / Stories style avatar with optional active ring & status badge.
 */
@Composable
fun AvatarCircle(name: String, index: Int, badge: String? = null, highlighted: Boolean = false) {
    val c = Ty.colors
    val grad = META_AVATAR_GRADIENTS[index % META_AVATAR_GRADIENTS.size]
    val ringBrush = Brush.linearGradient(listOf(Color(0xFF0866FF), Color(0xFF00C6FF), Color(0xFF7C3AED)))
    Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .then(
                    if (highlighted) Modifier.border(2.5.dp, ringBrush, CircleShape).padding(3.5.dp)
                    else Modifier.border(1.2.dp, c.outline, CircleShape).padding(2.5.dp),
                )
                .clip(CircleShape)
                .background(Brush.linearGradient(grad)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.takeLast(1).ifEmpty { "友" },
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
        if (!badge.isNullOrEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(21.dp)
                    .clip(CircleShape)
                    .background(c.surface)
                    .border(1.dp, c.outline.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(badge, fontSize = 11.sp)
            }
        }
    }
}
