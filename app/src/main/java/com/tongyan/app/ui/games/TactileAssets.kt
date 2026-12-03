package com.tongyan.app.ui.games

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tongyan.app.domain.PlayingCard
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// =========================================================================
// 1. Luxury Velvet Felt + Walnut Wood Rail Tabletop Stage
// =========================================================================

@Composable
fun TabletopStage(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val railBrush = Brush.linearGradient(
        listOf(Color(0xFF6B4226), Color(0xFF3A2010), Color(0xFF5A361E), Color(0xFF2D170A)),
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(railBrush)
            .padding(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(1.2.dp, Color(0xFFE5B84B).copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF19684B), Color(0xFF0E4431), Color(0xFF072319)),
                        radius = 950f,
                    ),
                ),
        ) {
            // Subtle inner gold felt racetrack hairline
            Canvas(modifier = Modifier.matchParentSize()) {
                val inset = 10.dp.toPx()
                drawRoundRect(
                    color = Color(0xFFE5B84B).copy(alpha = 0.22f),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    cornerRadius = CornerRadius(14.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                content = content,
            )
        }
    }
}

// =========================================================================
// 2. Luxury Tactile Playing Card (3D Flip + Vector Suits + Royal Back)
// =========================================================================

@Composable
fun PokerCardView(
    card: PlayingCard?,
    faceUp: Boolean,
    compact: Boolean = false,
    tiltDeg: Float = 0f,
) {
    val w = if (compact) 58.dp else 124.dp
    val h = if (compact) 82.dp else 174.dp
    val corner = if (compact) 9.dp else 15.dp

    val showFront = faceUp && card != null
    val flipAnim by animateFloatAsState(
        targetValue = if (showFront) 0f else 180f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "cardFlip",
    )
    val showingFace = flipAnim <= 90f && card != null

    Box(
        modifier = Modifier
            .width(w)
            .height(h)
            .graphicsLayer {
                rotationY = flipAnim
                rotationZ = tiltDeg
                cameraDistance = 12f * density
            }
            .shadow(if (compact) 5.dp else 12.dp, RoundedCornerShape(corner), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(corner)),
    ) {
        if (showingFace && card != null) {
            LuxuryCardFront(card = card, compact = compact, corner = corner)
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationY = 180f },
            ) {
                LuxuryCardBack(compact = compact, corner = corner)
            }
        }
    }
}

@Composable
private fun LuxuryCardFront(card: PlayingCard, compact: Boolean, corner: androidx.compose.ui.unit.Dp) {
    val primaryInk = if (card.isRed) Color(0xFFD91E36) else Color(0xFF14181F)
    val deepInk = if (card.isRed) Color(0xFF9F1239) else Color(0xFF050709)
    val isCourt = card.rank in setOf("A", "K", "Q", "J")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFFAF8F2), Color(0xFFEEE8D8)),
                ),
            )
            .border(1.dp, Color(0xFFD5CEBC), RoundedCornerShape(corner)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pad = if (compact) 3.dp.toPx() else 7.dp.toPx()
            // Subtle inner linen frame
            drawRoundRect(
                color = if (isCourt) Color(0xFFD4AF37).copy(alpha = 0.45f) else Color(0xFFCBC3B0).copy(alpha = 0.4f),
                topLeft = Offset(pad, pad),
                size = Size(size.width - pad * 2, size.height - pad * 2),
                cornerRadius = CornerRadius((if (compact) 6 else 10).dp.toPx()),
                style = Stroke(width = if (compact) 0.8.dp.toPx() else 1.2.dp.toPx()),
            )

            // Glossy top-left sheen highlight
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(pad, pad),
                end = Offset(size.width - pad, pad),
                strokeWidth = 1.dp.toPx(),
            )

            val cx = size.width / 2f
            val cy = size.height / 2f

            // Royal medallion halo for A/K/Q/J
            if (isCourt && !compact) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFE5B84B).copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = size.width * 0.38f,
                    ),
                    radius = size.width * 0.38f,
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = Color(0xFFD4AF37).copy(alpha = 0.5f),
                    radius = size.width * 0.29f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }

            // Centerpiece glossy vector suit
            val mainSuitRadius = if (compact) size.width * 0.23f else size.width * (if (isCourt) 0.24f else 0.26f)
            drawSuitVector(
                suit = card.suit,
                center = Offset(cx, cy + if (compact) 3.dp.toPx() else 0f),
                radius = mainSuitRadius,
                topColor = primaryInk,
                bottomColor = deepInk,
            )

            // Mini vector suit under top-left rank
            val miniOffsetX = if (compact) 11.dp.toPx() else 18.dp.toPx()
            val miniOffsetY = if (compact) 23.dp.toPx() else 38.dp.toPx()
            val miniR = if (compact) 4.2.dp.toPx() else 7.dp.toPx()
            drawSuitVector(card.suit, Offset(miniOffsetX, miniOffsetY), miniR, primaryInk, deepInk)

            // Inverted bottom-right mini suit on full cards
            if (!compact) {
                withTransform({ rotate(180f, Offset(size.width - miniOffsetX, size.height - miniOffsetY)) }) {
                    drawSuitVector(card.suit, Offset(size.width - miniOffsetX, size.height - miniOffsetY), miniR, primaryInk, deepInk)
                }
            }
        }

        // Top-left crisp rank
        Text(
            text = card.rank,
            color = primaryInk,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (compact) 12.sp else 20.sp,
            fontFamily = FontFamily.SansSerif,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (compact) 6.dp else 11.dp, top = if (compact) 3.dp else 8.dp),
        )

        // Bottom-right inverted rank on full-size cards
        if (!compact) {
            Text(
                text = card.rank,
                color = primaryInk,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
                fontFamily = FontFamily.SansSerif,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 11.dp, bottom = 8.dp)
                    .graphicsLayer { rotationZ = 180f },
            )
        }
    }
}

@Composable
private fun LuxuryCardBack(compact: Boolean, corner: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF8F2))
            .border(1.dp, Color(0xFFD5CEBC), RoundedCornerShape(corner))
            .padding(if (compact) 3.dp else 6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(if (compact) 6.dp else 10.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF0A369D), Color(0xFF175CD3), Color(0xFF082873)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = if (compact) 9.dp.toPx() else 14.dp.toPx()
                val gold = Color(0xFFE8C56B)
                // Diagonal diamond guilloche lattice
                var x = -size.height
                while (x < size.width + size.height) {
                    drawLine(gold.copy(alpha = 0.22f), Offset(x, 0f), Offset(x + size.height, size.height), strokeWidth = 0.9.dp.toPx())
                    drawLine(gold.copy(alpha = 0.22f), Offset(x + size.height, 0f), Offset(x, size.height), strokeWidth = 0.9.dp.toPx())
                    x += step
                }
                val inset = if (compact) 3.dp.toPx() else 6.dp.toPx()
                drawRoundRect(
                    color = gold.copy(alpha = 0.78f),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    cornerRadius = CornerRadius((if (compact) 4 else 7).dp.toPx()),
                    style = Stroke(width = if (compact) 1.dp.toPx() else 1.5.dp.toPx()),
                )
                // Center gold medallion
                val r = size.minDimension * 0.28f
                drawCircle(Color(0xFF092872), radius = r, center = center)
                drawCircle(gold, radius = r, center = center, style = Stroke(width = 1.4.dp.toPx()))
            }
            Text(
                text = "同檐",
                color = Color(0xFFF3D786),
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 10.sp else 16.sp,
            )
        }
    }
}

private fun DrawScope.drawSuitVector(suit: String, center: Offset, radius: Float, topColor: Color, bottomColor: Color) {
    val brush = Brush.verticalGradient(
        colors = listOf(topColor, bottomColor),
        startY = center.y - radius,
        endY = center.y + radius,
    )
    val path = Path()
    when (suit) {
        "D" -> { // Diamond
            path.moveTo(center.x, center.y - radius)
            path.lineTo(center.x + radius * 0.78f, center.y)
            path.lineTo(center.x, center.y + radius)
            path.lineTo(center.x - radius * 0.78f, center.y)
            path.close()
            drawPath(path, brush)
        }
        "H" -> { // Heart
            val r = radius
            path.moveTo(center.x, center.y + r * 0.92f)
            path.cubicTo(
                center.x - r * 1.15f, center.y + r * 0.2f,
                center.x - r * 1.1f, center.y - r * 0.95f,
                center.x, center.y - r * 0.32f,
            )
            path.cubicTo(
                center.x + r * 1.1f, center.y - r * 0.95f,
                center.x + r * 1.15f, center.y + r * 0.2f,
                center.x, center.y + r * 0.92f,
            )
            path.close()
            drawPath(path, brush)
        }
        "S" -> { // Spade
            val r = radius
            path.moveTo(center.x, center.y - r * 0.95f)
            path.cubicTo(
                center.x + r * 1.1f, center.y - r * 0.1f,
                center.x + r * 1.05f, center.y + r * 0.65f,
                center.x, center.y + r * 0.28f,
            )
            path.cubicTo(
                center.x - r * 1.05f, center.y + r * 0.65f,
                center.x - r * 1.1f, center.y - r * 0.1f,
                center.x, center.y - r * 0.95f,
            )
            path.close()
            drawPath(path, brush)
            // Stem
            val stem = Path().apply {
                moveTo(center.x, center.y + r * 0.15f)
                lineTo(center.x + r * 0.34f, center.y + r * 0.92f)
                lineTo(center.x - r * 0.34f, center.y + r * 0.92f)
                close()
            }
            drawPath(stem, brush)
        }
        else -> { // Club
            val r = radius
            val lobe = r * 0.42f
            drawCircle(brush, radius = lobe, center = Offset(center.x, center.y - r * 0.38f))
            drawCircle(brush, radius = lobe, center = Offset(center.x - r * 0.42f, center.y + r * 0.12f))
            drawCircle(brush, radius = lobe, center = Offset(center.x + r * 0.42f, center.y + r * 0.12f))
            val stem = Path().apply {
                moveTo(center.x, center.y + r * 0.05f)
                lineTo(center.x + r * 0.32f, center.y + r * 0.92f)
                lineTo(center.x - r * 0.32f, center.y + r * 0.92f)
                close()
            }
            drawPath(stem, brush)
        }
    }
    // Specular micro-shine dot for glossy ink feel
    drawCircle(
        color = Color.White.copy(alpha = 0.28f),
        radius = radius * 0.16f,
        center = Offset(center.x - radius * 0.24f, center.y - radius * 0.24f),
    )
}

// =========================================================================
// 3. Tactile 3D Acrylic-Ivory Casino / Bar Die
// =========================================================================

@Composable
fun IvoryDieView(
    value: Int,
    sizeDp: Int = 60,
    tiltDeg: Float = 0f,
    rollTrigger: Int = 0,
) {
    val bounce by animateFloatAsState(
        targetValue = if (rollTrigger % 2 == 0) 1f else 1.001f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "dieBounce",
    )
    val spinOffset by animateFloatAsState(
        targetValue = tiltDeg + (rollTrigger % 3 - 1) * 4f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "dieTilt",
    )

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .graphicsLayer {
                rotationZ = spinOffset
                scaleX = bounce
                scaleY = bounce
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val corner = w * 0.24f

            // Ground shadow
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.38f),
                topLeft = Offset(w * 0.06f, h * 0.10f),
                size = Size(w * 0.92f, h * 0.92f),
                cornerRadius = CornerRadius(corner),
            )

            // Main 3D beveled ivory cube
            val bodySize = Size(w * 0.92f, h * 0.92f)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFEF9), Color(0xFFF4EDE0), Color(0xFFD5C9B0)),
                    start = Offset(0f, 0f),
                    end = Offset(bodySize.width, bodySize.height),
                ),
                topLeft = Offset(w * 0.02f, h * 0.02f),
                size = bodySize,
                cornerRadius = CornerRadius(corner),
            )

            // Crisp specular top-left rim + shaded outer edge
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.95f), Color(0xFFBBAE94)),
                    start = Offset(0f, 0f),
                    end = Offset(bodySize.width, bodySize.height),
                ),
                topLeft = Offset(w * 0.02f, h * 0.02f),
                size = bodySize,
                cornerRadius = CornerRadius(corner),
                style = Stroke(width = (w * 0.032f).coerceAtLeast(1.5f)),
            )

            // Subtle circular concave face dish (authentic acrylic dice highlight)
            val faceCenter = Offset(w * 0.48f, h * 0.48f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFAF6EC), Color(0xFFEDE4D2), Color(0xFFF6F1E5)),
                    center = faceCenter,
                    radius = w * 0.40f,
                ),
                radius = w * 0.38f,
                center = faceCenter,
            )

            // Pip layout
            val redPip = value == 1 || value == 4
            val l = w * 0.26f
            val m = w * 0.48f
            val r = w * 0.70f
            val t = h * 0.26f
            val c = h * 0.48f
            val b = h * 0.70f
            val rad = w * if (value == 1) 0.145f else 0.088f

            val pts = when (value) {
                1 -> listOf(Offset(m, c))
                2 -> listOf(Offset(l, t), Offset(r, b))
                3 -> listOf(Offset(l, t), Offset(m, c), Offset(r, b))
                4 -> listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b))
                5 -> listOf(Offset(l, t), Offset(r, t), Offset(m, c), Offset(l, b), Offset(r, b))
                else -> listOf(Offset(l, t), Offset(r, t), Offset(l, c), Offset(r, c), Offset(l, b), Offset(r, b))
            }

            pts.forEach { pt ->
                // Bottom-right bright catch-light (creates recessed carved crater illusion!)
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = rad,
                    center = Offset(pt.x + rad * 0.14f, pt.y + rad * 0.16f),
                )
                // Main carved lacquer pip
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = if (redPip) listOf(Color(0xFFE53935), Color(0xFF8E0000)) else listOf(Color(0xFF2D333D), Color(0xFF0A0D12)),
                        center = Offset(pt.x + rad * 0.25f, pt.y + rad * 0.25f),
                        radius = rad * 1.25f,
                    ),
                    radius = rad,
                    center = pt,
                )
                // Subtle glossy pinpoint
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = rad * 0.24f,
                    center = Offset(pt.x - rad * 0.28f, pt.y - rad * 0.28f),
                )
            }
        }
    }
}

// =========================================================================
// 4. Stitched Leather Dice Cup Graphic (for 大话骰 Cover)
// =========================================================================

@Composable
fun LeatherDiceCupGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(104.dp)) {
        val w = size.width
        val h = size.height
        // Soft shadow on felt
        drawOval(
            color = Color.Black.copy(alpha = 0.38f),
            topLeft = Offset(w * 0.10f, h * 0.78f),
            size = Size(w * 0.84f, h * 0.18f),
        )
        // Tapered leather shaker body
        val cup = Path().apply {
            moveTo(w * 0.22f, h * 0.16f)
            lineTo(w * 0.78f, h * 0.16f)
            lineTo(w * 0.86f, h * 0.84f)
            lineTo(w * 0.14f, h * 0.84f)
            close()
        }
        drawPath(
            cup,
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF2D1B12), Color(0xFF6A3F28), Color(0xFF422516), Color(0xFF1F110A)),
            ),
        )
        // Top rim oval
        drawOval(
            brush = Brush.horizontalGradient(listOf(Color(0xFF4B2B1A), Color(0xFF855236), Color(0xFF3E2315))),
            topLeft = Offset(w * 0.22f, h * 0.10f),
            size = Size(w * 0.56f, h * 0.13f),
        )
        // Metallic brass band & stitching
        drawLine(
            color = Color(0xFFE5B84B),
            start = Offset(w * 0.19f, h * 0.42f),
            end = Offset(w * 0.81f, h * 0.42f),
            strokeWidth = 3.dp.toPx(),
        )
        drawLine(
            color = Color(0xFFF3D786).copy(alpha = 0.7f),
            start = Offset(w * 0.17f, h * 0.74f),
            end = Offset(w * 0.83f, h * 0.74f),
            strokeWidth = 1.4.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
        )
    }
}

// =========================================================================
// 5. Casino Virtual Chip Badge (趣味炸金花)
// =========================================================================

@Composable
fun CasinoChipBadge(amount: Int, suffix: String = "分", gold: Boolean = true) {
    val chipColor = if (gold) Color(0xFFD97706) else Color(0xFF0866FF)
    val chipEdge = if (gold) Color(0xFFFDE68A) else Color(0xFF93C5FD)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .border(1.dp, chipEdge.copy(alpha = 0.55f), RoundedCornerShape(99.dp))
            .padding(start = 5.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            drawCircle(chipColor)
            drawCircle(
                color = chipEdge,
                radius = size.minDimension * 0.42f,
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))),
            )
            drawCircle(Color.White.copy(alpha = 0.25f), radius = size.minDimension * 0.22f)
        }
        Text(
            text = "$amount $suffix",
            color = Color(0xFFFFE082),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

// =========================================================================
// 6. 3D Rotating Steel Roulette Cylinder (俄罗斯轮盘)
// =========================================================================

@Composable
fun RouletteCylinderView(
    chambers: List<Boolean>,
    shotIndex: Int,
    banged: Boolean,
    modifier: Modifier = Modifier,
) {
    val rot by animateFloatAsState(
        targetValue = -shotIndex * 60f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "cylinderRot",
    )
    Box(modifier = modifier.size(196.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = size.minDimension * 0.44f

            // Drop shadow
            drawCircle(Color.Black.copy(alpha = 0.35f), radius = outerR, center = Offset(cx + 5f, cy + 8f))

            withTransform({ rotate(rot, Offset(cx, cy)) }) {
                // Brushed gunmetal steel cylinder body
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(Color(0xFF4B5563), Color(0xFF9CA3AF), Color(0xFF374151), Color(0xFF6B7280), Color(0xFF4B5563)),
                        center = Offset(cx, cy),
                    ),
                    radius = outerR,
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = Color(0xFFE5E7EB).copy(alpha = 0.55f),
                    radius = outerR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx()),
                )

                // 6 recessed chambers
                val ringR = outerR * 0.60f
                val holeR = outerR * 0.21f
                for (i in 0 until 6) {
                    val angle = (-90.0 + i * 60.0) * PI / 180.0
                    val hx = cx + (ringR * cos(angle)).toFloat()
                    val hy = cy + (ringR * sin(angle)).toFloat()
                    val fired = i < shotIndex
                    val isBoom = banged && i == shotIndex - 1

                    drawCircle(Color(0xFF111827), radius = holeR, center = Offset(hx, hy))
                    drawCircle(Color(0xFF9CA3AF).copy(alpha = 0.45f), radius = holeR, center = Offset(hx, hy), style = Stroke(width = 1.5.dp.toPx()))

                    when {
                        isBoom -> {
                            drawCircle(
                                brush = Brush.radialGradient(listOf(Color(0xFFFFD54F), Color(0xFFEF4444), Color(0xFF7F1D1D)), center = Offset(hx, hy), radius = holeR * 0.9f),
                                radius = holeR * 0.82f,
                                center = Offset(hx, hy),
                            )
                        }
                        fired -> {
                            // Empty spent brass rim
                            drawCircle(Color(0xFF34D399).copy(alpha = 0.78f), radius = holeR * 0.55f, center = Offset(hx, hy), style = Stroke(width = 2.5.dp.toPx()))
                        }
                        else -> {
                            // Unfired shadowy chamber
                            drawCircle(Color(0xFF1F2937), radius = holeR * 0.68f, center = Offset(hx, hy))
                        }
                    }
                }

                // Center steel spindle
                drawCircle(Color(0xFF1F2937), radius = outerR * 0.16f, center = Offset(cx, cy))
                drawCircle(Color(0xFFD1D5DB), radius = outerR * 0.09f, center = Offset(cx, cy))
            }

            // Top firing pin arrow marker
            val pin = Path().apply {
                moveTo(cx, cy - outerR - 2.dp.toPx())
                lineTo(cx - 8.dp.toPx(), cy - outerR - 14.dp.toPx())
                lineTo(cx + 8.dp.toPx(), cy - outerR - 14.dp.toPx())
                close()
            }
            drawPath(pin, color = if (banged) Color(0xFFEF4444) else Color(0xFFE5B84B))
        }
    }
}

// =========================================================================
// 7. Miniature Vector Art for Games Hub Cover Cards
// =========================================================================

@Composable
fun GameCoverGraphic(route: String, modifier: Modifier = Modifier) {
    when (route) {
        "lady" -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy((-18).dp), verticalAlignment = Alignment.CenterVertically) {
                PokerCardView(PlayingCard("2", 2, "H", "♥", true), faceUp = true, compact = true, tiltDeg = -10f)
                PokerCardView(PlayingCard("K", 13, "S", "♠", false), faceUp = true, compact = true, tiltDeg = 8f)
            }
        }
        "zhajinhua" -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy((-22).dp), verticalAlignment = Alignment.CenterVertically) {
                PokerCardView(PlayingCard("A", 14, "S", "♠", false), faceUp = true, compact = true, tiltDeg = -12f)
                PokerCardView(PlayingCard("A", 14, "H", "♥", true), faceUp = true, compact = true, tiltDeg = 0f)
                PokerCardView(PlayingCard("A", 14, "D", "♦", true), faceUp = true, compact = true, tiltDeg = 12f)
            }
        }
        "dice" -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IvoryDieView(value = 1, sizeDp = 46, tiltDeg = -10f)
                IvoryDieView(value = 6, sizeDp = 46, tiltDeg = 9f)
            }
        }
        "roulette" -> Canvas(modifier = modifier.size(64.dp)) {
            val r = size.minDimension * 0.42f
            drawCircle(Color.White.copy(alpha = 0.22f), radius = r)
            drawCircle(Color.White, radius = r, style = Stroke(width = 2.dp.toPx()))
            for (i in 0 until 6) {
                val a = i * 60.0 * PI / 180.0
                val pt = Offset(center.x + (r * 0.56f * cos(a)).toFloat(), center.y + (r * 0.56f * sin(a)).toFloat())
                drawCircle(if (i == 0) Color(0xFFFFD54F) else Color(0xFF1F2937).copy(alpha = 0.7f), radius = r * 0.22f, center = pt)
            }
            drawCircle(Color.White, radius = r * 0.14f)
        }
        "bomb" -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("💣", fontSize = 38.sp)
        }
        "tipsy" -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("🥂", fontSize = 38.sp)
        }
        "rhythm" -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("⏱️", fontSize = 38.sp)
        }
        "undercover" -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("🕵️", fontSize = 38.sp)
        }
        "mostlikely" -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("👑", fontSize = 38.sp)
        }
        else -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("🎯", fontSize = 38.sp)
        }
    }
}
