package com.lumimascot.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotSuitStyle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class DeskActivity {
    TYPING,
    SIPPING_COFFEE,
    WAVING_CHEER
}

/**
 * Sân khấu Bàn Làm Việc Riêng 60fps của Trợ lý Lumi (v0.5):
 * - Phòng làm việc Giám đốc hiện đại với đèn bàn tỏa sáng ấm, Laptop Hologram chạy sóng dữ liệu,
 *   cốc cà phê bốc khói, đồng hồ bàn trực tiếp và đôi giày đung đưa phía dưới mặt bàn kính!
 * - Chuyển động cơ thể & khuôn mặt cực mượt (Spring + Multi-Harmonic 60fps):
 *   chớp mắt tự nhiên, lông mày biểu cảm, mắt liếc theo màn hình laptop/người dùng,
 *   miệng nói đồng bộ giọng nói, 2 cánh tay có khớp khuỷu gõ phím / vẫy chào / nâng cốc cà phê!
 */
@Composable
fun LumiExecutiveDeskStage(
    mood: MascotMood,
    suitStyle: MascotSuitStyle,
    isListening: Boolean,
    isSpeaking: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 215.dp,
    statusBadge: String = "",
    onPet: () -> Unit = {}
) {
    // Chu kỳ sinh hoạt tự nhiên tại bàn làm việc (gõ máy -> nhâm nhi cà phê -> vẫy chào)
    var idleActivityIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(8500L)
            idleActivityIndex = (idleActivityIndex + 1) % 3
        }
    }

    val activeDeskPose = when {
        isListening -> DeskActivity.WAVING_CHEER
        mood == MascotMood.WORKING -> DeskActivity.TYPING
        mood == MascotMood.HAPPY && idleActivityIndex == 2 -> DeskActivity.WAVING_CHEER
        idleActivityIndex == 1 && !isSpeaking && mood != MascotMood.ALERT -> DeskActivity.SIPPING_COFFEE
        else -> DeskActivity.TYPING
    }

    // Chuyển trạng thái tư thế tay/đầu mượt bằng Spring Physics (không giật khựng!)
    val waveBlend by animateFloatAsState(
        targetValue = if (activeDeskPose == DeskActivity.WAVING_CHEER || mood == MascotMood.HAPPY) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "wave_blend"
    )
    val coffeeBlend by animateFloatAsState(
        targetValue = if (activeDeskPose == DeskActivity.SIPPING_COFFEE) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessVeryLow),
        label = "coffee_blend"
    )
    val listenLean by animateFloatAsState(
        targetValue = if (isListening) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
        label = "listen_lean"
    )

    // Các nhịp 60fps liên tục
    val inf = rememberInfiniteTransition(label = "exec_desk_60fps")
    val masterPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "master_phase"
    )
    val fastPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fast_phase"
    )
    val blinkCycle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink_smooth"
    )
    val steamPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "steam_phase"
    )

    // Độ đóng mí mắt mượt (0f = mở to, 1f = nhắm khít)
    val eyelidClose = when {
        mood == MascotMood.SLEEPY -> 0.85f
        blinkCycle in 0.91f..0.95f -> ((blinkCycle - 0.91f) / 0.04f).coerceIn(0f, 1f)
        blinkCycle in 0.95f..0.99f -> ((0.99f - blinkCycle) / 0.04f).coerceIn(0f, 1f)
        else -> 0f
    }

    // Bảng màu bộ Vest
    val suitLight: Color
    val suitDark: Color
    val tieColor: Color
    val pocketColor: Color
    when (suitStyle) {
        MascotSuitStyle.NAVY_EXECUTIVE -> {
            suitLight = Color(0xFF2B4C8C)
            suitDark = Color(0xFF0F1E42)
            tieColor = Color(0xFFEF4444)
            pocketColor = Color(0xFFFDE047)
        }
        MascotSuitStyle.BLACK_AGENT -> {
            suitLight = Color(0xFF334155)
            suitDark = Color(0xFF090D16)
            tieColor = Color(0xFF38BDF8)
            pocketColor = Color(0xFF38BDF8)
        }
        MascotSuitStyle.ROYAL_WHITE -> {
            suitLight = Color(0xFFFFFFFF)
            suitDark = Color(0xFFCBD5E1)
            tieColor = Color(0xFFF59E0B)
            pocketColor = Color(0xFFEF4444)
        }
    }

    val accentGlow = when {
        isListening -> Color(0xFF10B981)
        mood == MascotMood.ALERT -> Color(0xFFEF4444)
        isSpeaking -> Color(0xFF818CF8)
        else -> Color(0xFF38BDF8)
    }

    val liveClock = remember(idleActivityIndex) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0B1120), Color(0xFF172554), Color(0xFF1E293B))
                )
            )
            .clickable { onPet() }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.50f

            // === 1. NỀN PHÒNG LÀM VIỆC & ÁNH SÁNG STUDIO ===
            // Vầng sáng công nghệ sau lưng Lumi
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentGlow.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(cx, h * 0.42f),
                    radius = w * 0.36f
                ),
                radius = w * 0.36f,
                center = Offset(cx, h * 0.42f)
            )

            // Cửa sổ phòng làm việc đêm với vài hạt sao / dữ liệu bay nhẹ
            for (i in 0..5) {
                val sx = w * (0.12f + i * 0.16f)
                val sy = h * (0.14f + sin(masterPhase + i * 1.3f) * 0.04f)
                drawCircle(
                    color = accentGlow.copy(alpha = 0.25f + 0.2f * sin(masterPhase + i)),
                    radius = 2.5f + (i % 2) * 1.5f,
                    center = Offset(sx, sy)
                )
            }

            // Ghế Giám đốc bọc da phía sau lưng Lumi
            val chairW = w * 0.27f
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))),
                topLeft = Offset(cx - chairW / 2f, h * 0.28f),
                size = Size(chairW, h * 0.48f),
                cornerRadius = CornerRadius(24f, 24f)
            )
            drawRoundRect(
                color = Color(0xFF475569).copy(alpha = 0.45f),
                topLeft = Offset(cx - chairW / 2f, h * 0.28f),
                size = Size(chairW, h * 0.48f),
                cornerRadius = CornerRadius(24f, 24f),
                style = Stroke(width = 2.2f)
            )

            // === 2. ĐÔI CHÂN ĐUNG ĐƯA DƯỚI GẦM BÀN KÍNH ===
            val footSwing = sin(masterPhase * 1.5f) * 10f
            val legBaseY = h * 0.78f
            drawLine(
                color = suitDark,
                start = Offset(cx - w * 0.055f, h * 0.66f),
                end = Offset(cx - w * 0.065f + footSwing * 0.4f, legBaseY + footSwing * 0.35f),
                strokeWidth = w * 0.036f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = suitDark,
                start = Offset(cx + w * 0.055f, h * 0.66f),
                end = Offset(cx + w * 0.065f - footSwing * 0.4f, legBaseY - footSwing * 0.35f),
                strokeWidth = w * 0.036f,
                cap = StrokeCap.Round
            )
            drawOval(
                color = Color(0xFF090D16),
                topLeft = Offset(cx - w * 0.095f + footSwing * 0.4f, legBaseY + footSwing * 0.35f - 6f),
                size = Size(w * 0.062f, h * 0.068f)
            )
            drawOval(
                color = Color(0xFF090D16),
                topLeft = Offset(cx + w * 0.032f - footSwing * 0.4f, legBaseY - footSwing * 0.35f - 6f),
                size = Size(w * 0.062f, h * 0.068f)
            )

            // === 3. CƠ THỂ LUMI MẶC VEST NGỒI SAU BÀN (NHỊP THỞ MƯỢT) ===
            val breatheY = sin(masterPhase) * 3.8f + listenLean * 5f
            val headCenter = Offset(cx, h * 0.365f + breatheY)
            val headR = h * 0.215f

            // Thân áo Vest
            val torsoTop = headCenter.y + headR * 0.76f
            val torsoW = headR * 1.56f
            val torsoH = h * 0.28f
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(suitLight, suitDark),
                    center = Offset(cx - torsoW * 0.2f, torsoTop + torsoH * 0.25f),
                    radius = torsoW
                ),
                topLeft = Offset(cx - torsoW / 2f, torsoTop),
                size = Size(torsoW, torsoH),
                cornerRadius = CornerRadius(headR * 0.45f, headR * 0.45f)
            )

            // Sơ mi trắng + Cà vạt + Khăn túi
            val shirtPath = Path().apply {
                moveTo(cx - headR * 0.36f, torsoTop)
                lineTo(cx + headR * 0.36f, torsoTop)
                lineTo(cx, torsoTop + torsoH * 0.65f)
                close()
            }
            drawPath(shirtPath, color = Color.White)

            val tiePath = Path().apply {
                moveTo(cx - headR * 0.11f, torsoTop + 3f)
                lineTo(cx + headR * 0.11f, torsoTop + 3f)
                lineTo(cx + headR * 0.15f, torsoTop + torsoH * 0.52f)
                lineTo(cx, torsoTop + torsoH * 0.70f)
                lineTo(cx - headR * 0.15f, torsoTop + torsoH * 0.52f)
                close()
            }
            drawPath(tiePath, color = tieColor)
            drawCircle(Color(0xFFFACC15), radius = 4.5f, center = Offset(cx, torsoTop + torsoH * 0.78f))
            val pocket = Path().apply {
                moveTo(cx + headR * 0.28f, torsoTop + torsoH * 0.40f)
                lineTo(cx + headR * 0.44f, torsoTop + torsoH * 0.30f)
                lineTo(cx + headR * 0.52f, torsoTop + torsoH * 0.40f)
                close()
            }
            drawPath(pocket, color = pocketColor)

            // === 4. ĐẦU & KHUÔN MẶT CỬ CHỈ CỰC MƯỢT ===
            val headTiltDeg = sin(masterPhase * 0.8f) * 3.8f + listenLean * (-7f) + coffeeBlend * 5f
            rotate(degrees = headTiltDeg, pivot = headCenter) {
                // Tai nghe Bluetooth + micro
                drawRoundRect(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(headCenter.x + headR * 0.88f, headCenter.y - headR * 0.22f),
                    size = Size(headR * 0.26f, headR * 0.44f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                drawCircle(accentGlow, radius = headR * 0.08f, center = Offset(headCenter.x + headR * 1.04f, headCenter.y))
                drawCircle(Color(0xFFCBD5E1), radius = headR * 0.16f, center = Offset(headCenter.x - headR * 0.96f, headCenter.y))

                // Chỏm ăng-ten cong bồng bềnh
                val antTip = Offset(headCenter.x + headR * 0.26f + sin(masterPhase) * 3f, headCenter.y - headR * 1.32f)
                drawLine(
                    color = accentGlow,
                    start = Offset(headCenter.x, headCenter.y - headR * 0.92f),
                    end = antTip,
                    strokeWidth = headR * 0.14f,
                    cap = StrokeCap.Round
                )
                drawCircle(Color(0xFFFDE047), radius = headR * 0.14f, center = antTip)

                // Khối đầu 3D trắng ngọc trai
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, Color(0xFFE0F2FE), Color(0xFF93C5FD)),
                        center = Offset(headCenter.x - headR * 0.30f, headCenter.y - headR * 0.34f),
                        radius = headR * 1.48f
                    ),
                    radius = headR,
                    center = headCenter
                )

                // Màn hình kính cong đen bóng
                val vW = headR * 1.56f
                val vH = headR * 1.08f
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF090D16))),
                    topLeft = Offset(headCenter.x - vW / 2f, headCenter.y - vH * 0.45f),
                    size = Size(vW, vH),
                    cornerRadius = CornerRadius(vH * 0.45f, vH * 0.45f)
                )
                // Bóng kính trên
                drawOval(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(headCenter.x - vW * 0.36f, headCenter.y - vH * 0.37f),
                    size = Size(vW * 0.42f, vH * 0.15f)
                )

                // Đôi mắt 2D chuyển động mượt (nhìn xuống laptop khi gõ, nhìn sếp khi nói/nghe!)
                val eyeSpacing = vW * 0.22f
                val eyeBaseY = headCenter.y - vH * 0.02f
                val gazeX = if (isListening || isSpeaking) 0f else sin(masterPhase * 1.2f) * headR * 0.10f
                val gazeY = if (activeDeskPose == DeskActivity.TYPING && !isListening && !isSpeaking) headR * 0.06f else -headR * 0.02f
                val eyeColor = if (isListening) Color(0xFF34D399) else if (mood == MascotMood.ALERT) Color(0xFFFDE047) else Color(0xFF38BDF8)

                // Gọng kính vàng tròn
                val glassR = headR * 0.27f
                drawCircle(Color(0xFFFACC15).copy(alpha = 0.78f), radius = glassR, center = Offset(headCenter.x - eyeSpacing, eyeBaseY), style = Stroke(width = 2.4f))
                drawCircle(Color(0xFFFACC15).copy(alpha = 0.78f), radius = glassR, center = Offset(headCenter.x + eyeSpacing, eyeBaseY), style = Stroke(width = 2.4f))
                drawLine(Color(0xFFFACC15).copy(alpha = 0.78f), Offset(headCenter.x - eyeSpacing + glassR, eyeBaseY), Offset(headCenter.x + eyeSpacing - glassR, eyeBaseY), strokeWidth = 2.4f)

                // Lông mày biểu cảm chuyển động theo tâm trạng
                val browLift = when {
                    isListening -> -headR * 0.06f
                    mood == MascotMood.HAPPY -> -headR * 0.05f
                    mood == MascotMood.ALERT -> -headR * 0.07f
                    else -> 0f
                }
                val browTilt = when (mood) {
                    MascotMood.WORKING -> 4f
                    MascotMood.ALERT -> -5f
                    else -> 0f
                }
                for (side in listOf(-1f, 1f)) {
                    val bx = headCenter.x + side * eyeSpacing
                    val by = eyeBaseY - headR * 0.26f + browLift
                    drawLine(
                        color = eyeColor.copy(alpha = 0.85f),
                        start = Offset(bx - headR * 0.13f, by - side * browTilt),
                        end = Offset(bx + headR * 0.13f, by + side * browTilt),
                        strokeWidth = 3.2f,
                        cap = StrokeCap.Round
                    )
                }

                // Mắt + mí chớp mượt (co theo eyelidClose!)
                val openRatio = (1f - eyelidClose).coerceIn(0.08f, 1f)
                for (side in listOf(-1f, 1f)) {
                    val ex = headCenter.x + side * eyeSpacing + gazeX
                    val ey = eyeBaseY + gazeY
                    val erX = headR * 0.165f
                    val erY = headR * 0.185f * openRatio
                    drawOval(
                        color = eyeColor,
                        topLeft = Offset(ex - erX, ey - erY),
                        size = Size(erX * 2f, erY * 2f)
                    )
                    if (openRatio > 0.35f) {
                        drawCircle(Color.White, radius = erX * 0.36f, center = Offset(ex + erX * 0.28f, ey - erY * 0.28f))
                    }
                }

                // Má hồng
                drawOval(
                    color = Color(0xFFF472B6).copy(alpha = 0.52f),
                    topLeft = Offset(headCenter.x - vW * 0.38f, headCenter.y + vH * 0.17f),
                    size = Size(headR * 0.24f, headR * 0.12f)
                )
                drawOval(
                    color = Color(0xFFF472B6).copy(alpha = 0.52f),
                    topLeft = Offset(headCenter.x + vW * 0.38f - headR * 0.24f, headCenter.y + vH * 0.17f),
                    size = Size(headR * 0.24f, headR * 0.12f)
                )

                // Miệng Lip-Sync cực mượt khi nói hoặc cười
                val mouthY = headCenter.y + vH * 0.25f
                val mouthW = vW * 0.27f
                if (isSpeaking) {
                    val talkOpen = (0.35f + 0.65f * ((sin(fastPhase * 2.2f) + 1f) * 0.5f)) * headR * 0.22f
                    drawOval(
                        color = eyeColor,
                        topLeft = Offset(headCenter.x - mouthW * 0.34f, mouthY - talkOpen / 2f),
                        size = Size(mouthW * 0.68f, talkOpen.coerceAtLeast(4f))
                    )
                } else {
                    drawArc(
                        color = eyeColor,
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(headCenter.x - mouthW / 2f, mouthY - headR * 0.10f),
                        size = Size(mouthW, headR * 0.20f),
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                    )
                }
            }

            // === 5. MẶT BÀN LÀM VIỆC GIÁM ĐỐC 3D (PHÍA TRƯỚC LUMI) ===
            val deskTopY = h * 0.67f
            val deskPath = Path().apply {
                moveTo(w * 0.08f, deskTopY)
                lineTo(w * 0.92f, deskTopY)
                lineTo(w * 0.98f, h * 0.85f)
                lineTo(w * 0.02f, h * 0.85f)
                close()
            }
            drawPath(
                path = deskPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF334155).copy(alpha = 0.92f), Color(0xFF0F172A).copy(alpha = 0.96f))
                )
            )
            // Viền LED xanh dương chạy dọc mép bàn làm việc tương lai
            drawLine(
                color = accentGlow.copy(alpha = 0.7f),
                start = Offset(w * 0.02f, h * 0.85f),
                end = Offset(w * 0.98f, h * 0.85f),
                strokeWidth = 3f
            )

            // === 6. ĐÈN BÀN LÀM VIỆC (TRÁI) ===
            val lampBase = Offset(w * 0.16f, deskTopY + h * 0.09f)
            drawOval(Color(0xFF475569), Offset(lampBase.x - 16f, lampBase.y - 5f), Size(32f, 10f))
            drawLine(Color(0xFF94A3B8), lampBase, Offset(w * 0.13f, deskTopY - h * 0.14f), strokeWidth = 4f, cap = StrokeCap.Round)
            drawLine(Color(0xFF94A3B8), Offset(w * 0.13f, deskTopY - h * 0.14f), Offset(w * 0.21f, deskTopY - h * 0.18f), strokeWidth = 4f, cap = StrokeCap.Round)
            // Luồng sáng ấm từ đèn bàn
            val lampCone = Path().apply {
                moveTo(w * 0.21f, deskTopY - h * 0.16f)
                lineTo(w * 0.30f, deskTopY + h * 0.11f)
                lineTo(w * 0.14f, deskTopY + h * 0.11f)
                close()
            }
            drawPath(lampCone, Color(0xFFFDE047).copy(alpha = 0.12f))
            drawCircle(Color(0xFFFDE047), radius = 8f, center = Offset(w * 0.21f, deskTopY - h * 0.16f))

            // === 7. LAPTOP HOLOGRAM AI CHÍNH GIỮA BÀN ===
            val laptopX = cx - w * 0.14f
            val laptopY = deskTopY + h * 0.01f
            val laptopW = w * 0.28f
            val laptopH = h * 0.13f
            // Đế laptop
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(laptopX, laptopY + laptopH * 0.65f),
                size = Size(laptopW, laptopH * 0.45f),
                cornerRadius = CornerRadius(8f, 8f)
            )
            // Màn hình hologram phát sáng trong suốt phía trên bàn phím
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(accentGlow.copy(alpha = 0.42f), Color(0xFF0F172A).copy(alpha = 0.85f))
                ),
                topLeft = Offset(laptopX + 6f, laptopY - laptopH * 0.60f),
                size = Size(laptopW - 12f, laptopH * 1.25f),
                cornerRadius = CornerRadius(10f, 10f)
            )
            drawRoundRect(
                color = accentGlow.copy(alpha = 0.85f),
                topLeft = Offset(laptopX + 6f, laptopY - laptopH * 0.60f),
                size = Size(laptopW - 12f, laptopH * 1.25f),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = 2f)
            )
            // Thanh sóng AI nhảy múa bên trong màn hình Laptop
            for (bar in 0..5) {
                val bx = laptopX + 18f + bar * ((laptopW - 36f) / 5f)
                val bh = (8f + 16f * ((sin(fastPhase + bar * 0.9f) + 1f) * 0.5f))
                drawLine(
                    color = Color.White.copy(alpha = 0.82f),
                    start = Offset(bx, laptopY + laptopH * 0.42f),
                    end = Offset(bx, laptopY + laptopH * 0.42f - bh),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round
                )
            }

            // === 8. HAI CÁNH TAY CÓ KHỚP KHUỶU CHUYỂN ĐỘNG CỰC MƯỢT ===
            val leftShoulder = Offset(cx - torsoW * 0.48f, torsoTop + torsoH * 0.24f)
            val rightShoulder = Offset(cx + torsoW * 0.48f, torsoTop + torsoH * 0.24f)

            // Tay trái: gõ bàn phím nhịp nhàng (xen kẽ với tay phải)
            val leftTapY = sin(fastPhase) * 6f
            val leftHand = Offset(cx - w * 0.08f, deskTopY + h * 0.08f + leftTapY)
            val leftElbow = Offset((leftShoulder.x + leftHand.x) / 2f - 14f, (leftShoulder.y + leftHand.y) / 2f + 4f)
            drawLine(suitLight, leftShoulder, leftElbow, strokeWidth = headR * 0.30f, cap = StrokeCap.Round)
            drawLine(suitLight, leftElbow, leftHand, strokeWidth = headR * 0.27f, cap = StrokeCap.Round)
            drawCircle(Color.White, radius = headR * 0.17f, center = leftHand)

            // Tay phải: pha trộn mượt giữa Gõ phím -> Vẫy chào -> Nâng cốc cà phê!
            val rightTypeHand = Offset(cx + w * 0.08f, deskTopY + h * 0.08f - leftTapY)
            val rightWaveHand = Offset(cx + w * 0.21f + sin(fastPhase) * 14f, headCenter.y - headR * 0.15f + cos(fastPhase) * 8f)
            val rightCoffeeHand = Offset(cx + w * 0.11f, headCenter.y + headR * 0.45f)

            val blend1X = rightTypeHand.x + (rightWaveHand.x - rightTypeHand.x) * waveBlend
            val blend1Y = rightTypeHand.y + (rightWaveHand.y - rightTypeHand.y) * waveBlend
            val rightHand = Offset(
                blend1X + (rightCoffeeHand.x - blend1X) * coffeeBlend,
                blend1Y + (rightCoffeeHand.y - blend1Y) * coffeeBlend
            )
            val rightElbow = Offset((rightShoulder.x + rightHand.x) / 2f + 16f, (rightShoulder.y + rightHand.y) / 2f + 8f)
            drawLine(suitLight, rightShoulder, rightElbow, strokeWidth = headR * 0.30f, cap = StrokeCap.Round)
            drawLine(suitLight, rightElbow, rightHand, strokeWidth = headR * 0.27f, cap = StrokeCap.Round)
            drawCircle(Color.White, radius = headR * 0.17f, center = rightHand)

            // === 9. CỐC CÀ PHÊ BỐC KHÓI (TỰ NÂNG LÊN KHI LUMI NHÂM NHI!) ===
            val deskMugPos = Offset(w * 0.80f, deskTopY + h * 0.04f)
            val mugPos = Offset(
                deskMugPos.x + (rightHand.x - 10f - deskMugPos.x) * coffeeBlend,
                deskMugPos.y + (rightHand.y - 4f - deskMugPos.y) * coffeeBlend
            )
            drawRoundRect(
                color = Color(0xFFF8FAFC),
                topLeft = Offset(mugPos.x - 12f, mugPos.y - 12f),
                size = Size(24f, 26f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawArc(
                color = Color(0xFFE2E8F0),
                startAngle = -80f,
                sweepAngle = 160f,
                useCenter = false,
                topLeft = Offset(mugPos.x + 8f, mugPos.y - 7f),
                size = Size(12f, 15f),
                style = Stroke(width = 3f)
            )
            // Khói cà phê bay lên lượn sóng
            for (s in 0..1) {
                val progress = (steamPhase + s * 0.5f) % 1f
                val steamY = mugPos.y - 16f - progress * 24f
                val steamX = mugPos.x - 4f + s * 8f + sin(progress * 6f) * 4f
                drawCircle(
                    color = Color.White.copy(alpha = (1f - progress) * 0.45f),
                    radius = 3.5f + progress * 4f,
                    center = Offset(steamX, steamY)
                )
            }
        }

        // Bảng đồng hồ kỹ thuật số & trạng thái trên góc bàn làm việc
        Text(
            text = "🕒 $liveClock",
            color = Color(0xFFBAE6FD),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .background(Color(0xFF0F172A).copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )

        if (statusBadge.isNotBlank()) {
            Text(
                text = statusBadge,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .background(accentGlow.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}
