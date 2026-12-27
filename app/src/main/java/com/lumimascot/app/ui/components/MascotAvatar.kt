package com.lumimascot.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotSuitStyle

/**
 * Linh vật Trợ lý Lumi phong cách 3D Chibi ngộ nghĩnh mặc đồ Vest (v0.3):
 * - Đổ bóng khối 3D (Radial Gradient + Specular Highlight + Rim Light)
 * - Trang phục Vest lịch lãm (ve áo, sơ mi trắng, cà vạt đung đưa, khuy vàng, khăn túi áo, tai nghe điệp viên)
 * - Tay cầm bảng điều khiển hologram mini & vẫy tay sinh động
 * - 3 bộ trang phục Vest thay đổi tức thì theo [MascotSuitStyle]
 * - Biểu cảm khuôn mặt ngộ nghĩnh, chớp mắt, liếc mắt, miệng nói đồng bộ giọng nói
 */
@Composable
fun MascotAvatar(
    mood: MascotMood,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    isListening: Boolean = false,
    isSpeaking: Boolean = false,
    suitStyle: MascotSuitStyle = MascotSuitStyle.NAVY_EXECUTIVE
) {
    val transition = rememberInfiniteTransition(label = "lumi_3d_life")

    val bobOffset by transition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bob"
    )

    val headTilt by transition.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "head_tilt"
    )

    val blinkPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    val gazeOffset by transition.animateFloat(
        initialValue = -2.4f,
        targetValue = 2.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gaze"
    )

    val voicePulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_pulse"
    )

    val talkMouth by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 175, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "talk_mouth"
    )

    val isBlinking = (blinkPhase > 0.93f && !isListening && !isSpeaking) || mood == MascotMood.SLEEPY

    // Bảng màu 3D theo bộ Vest đã chọn
    val suitLight: Color
    val suitDark: Color
    val lapelColor: Color
    val tieTop: Color
    val tieBottom: Color
    val pocketSquare: Color

    when (suitStyle) {
        MascotSuitStyle.NAVY_EXECUTIVE -> {
            suitLight = Color(0xFF2B4C8C)
            suitDark = Color(0xFF0F1E42)
            lapelColor = Color(0xFF172B59)
            tieTop = Color(0xFFEF4444)
            tieBottom = Color(0xFFB91C1C)
            pocketSquare = Color(0xFFFDE047)
        }
        MascotSuitStyle.BLACK_AGENT -> {
            suitLight = Color(0xFF334155)
            suitDark = Color(0xFF090D16)
            lapelColor = Color(0xFF1E293B)
            tieTop = Color(0xFF38BDF8)
            tieBottom = Color(0xFF0284C7)
            pocketSquare = Color(0xFF38BDF8)
        }
        MascotSuitStyle.ROYAL_WHITE -> {
            suitLight = Color(0xFFFFFFFF)
            suitDark = Color(0xFFCBD5E1)
            lapelColor = Color(0xFFE2E8F0)
            tieTop = Color(0xFFF59E0B)
            tieBottom = Color(0xFFD97706)
            pocketSquare = Color(0xFFEF4444)
        }
    }

    val accentGlow = when {
        isListening -> Color(0xFF10B981)
        mood == MascotMood.ALERT -> Color(0xFFF59E0B)
        isSpeaking -> Color(0xFF818CF8)
        else -> Color(0xFF38BDF8)
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val floatY = bobOffset * (h / 260f)

        // 1. Vòng hào quang 3D khi nghe / nói
        if (isListening || isSpeaking) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentGlow.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(cx, h * 0.45f + floatY),
                    radius = w * 0.52f * voicePulse
                ),
                radius = w * 0.52f * voicePulse,
                center = Offset(cx, h * 0.45f + floatY)
            )
            drawCircle(
                color = accentGlow.copy(alpha = 0.45f),
                radius = w * 0.44f * voicePulse,
                center = Offset(cx, h * 0.45f + floatY),
                style = Stroke(width = w * 0.018f)
            )
        }

        // 2. Bóng đổ 3D mềm dưới mặt đất (co giãn theo độ bay)
        val shadowScale = 1f - (bobOffset / 40f)
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color.Black.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(cx, h * 0.92f),
                radius = w * 0.28f * shadowScale
            ),
            topLeft = Offset(cx - w * 0.26f * shadowScale, h * 0.875f),
            size = Size(w * 0.52f * shadowScale, h * 0.09f)
        )

        // 3. Đôi giày da bóng nhỏ xinh đung đưa
        val shoeY = h * 0.80f + floatY * 0.9f
        val shoeKick = bobOffset * (h / 420f)
        drawOval(
            brush = Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))),
            topLeft = Offset(cx - w * 0.16f, shoeY + shoeKick),
            size = Size(w * 0.13f, h * 0.075f)
        )
        drawOval(
            brush = Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))),
            topLeft = Offset(cx + w * 0.03f, shoeY - shoeKick),
            size = Size(w * 0.13f, h * 0.075f)
        )
        // Điểm bóng trên mũi giày
        drawCircle(Color.White.copy(alpha = 0.45f), radius = w * 0.014f, center = Offset(cx - w * 0.12f, shoeY + shoeKick + h * 0.02f))
        drawCircle(Color.White.copy(alpha = 0.45f), radius = w * 0.014f, center = Offset(cx + w * 0.07f, shoeY - shoeKick + h * 0.02f))

        // 4. Thân áo Vest 3D (Dapper Suit Torso)
        val torsoTop = h * 0.54f + floatY
        val torsoWidth = w * 0.42f
        val torsoHeight = h * 0.29f

        // Khối áo vest bo tròn 3D với RadialGradient
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(suitLight, suitDark),
                center = Offset(cx - torsoWidth * 0.22f, torsoTop + torsoHeight * 0.25f),
                radius = torsoWidth * 0.95f
            ),
            topLeft = Offset(cx - torsoWidth / 2f, torsoTop),
            size = Size(torsoWidth, torsoHeight),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )

        // Áo sơ mi trắng cổ chữ V bên trong
        val shirtPath = Path().apply {
            moveTo(cx - w * 0.095f, torsoTop)
            lineTo(cx + w * 0.095f, torsoTop)
            lineTo(cx, torsoTop + torsoHeight * 0.62f)
            close()
        }
        drawPath(
            path = shirtPath,
            brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFE2E8F0)))
        )

        // Ve áo Vest 2 bên (Lapels) tạo chiều sâu
        val leftLapel = Path().apply {
            moveTo(cx - w * 0.095f, torsoTop)
            lineTo(cx - w * 0.155f, torsoTop + torsoHeight * 0.28f)
            lineTo(cx - w * 0.025f, torsoTop + torsoHeight * 0.56f)
            close()
        }
        val rightLapel = Path().apply {
            moveTo(cx + w * 0.095f, torsoTop)
            lineTo(cx + w * 0.155f, torsoTop + torsoHeight * 0.28f)
            lineTo(cx + w * 0.025f, torsoTop + torsoHeight * 0.56f)
            close()
        }
        drawPath(leftLapel, color = lapelColor)
        drawPath(rightLapel, color = lapelColor)

        // Cà vạt 3D đung đưa ngộ nghĩnh theo nhịp thở
        val tieSwing = headTilt * 0.7f
        rotate(degrees = tieSwing, pivot = Offset(cx, torsoTop + h * 0.02f)) {
            val tiePath = Path().apply {
                moveTo(cx - w * 0.028f, torsoTop + h * 0.02f)
                lineTo(cx + w * 0.028f, torsoTop + h * 0.02f)
                lineTo(cx + w * 0.042f, torsoTop + torsoHeight * 0.52f)
                lineTo(cx, torsoTop + torsoHeight * 0.68f)
                lineTo(cx - w * 0.042f, torsoTop + torsoHeight * 0.52f)
                close()
            }
            drawPath(
                path = tiePath,
                brush = Brush.verticalGradient(listOf(tieTop, tieBottom))
            )
            // Nút thắt cà vạt
            drawRoundRect(
                color = tieTop,
                topLeft = Offset(cx - w * 0.032f, torsoTop + h * 0.01f),
                size = Size(w * 0.064f, h * 0.036f),
                cornerRadius = CornerRadius(w * 0.016f, w * 0.016f)
            )
        }

        // Khuy áo vàng & khăn túi áo Vest (Pocket square)
        drawCircle(
            color = Color(0xFFFACC15),
            radius = w * 0.017f,
            center = Offset(cx, torsoTop + torsoHeight * 0.76f)
        )
        val pocketPath = Path().apply {
            moveTo(cx + w * 0.075f, torsoTop + torsoHeight * 0.42f)
            lineTo(cx + w * 0.115f, torsoTop + torsoHeight * 0.34f)
            lineTo(cx + w * 0.145f, torsoTop + torsoHeight * 0.42f)
            close()
        }
        drawPath(pocketPath, color = pocketSquare)

        // 5. Hai tay mặc tay áo vest + găng trắng (Tay trái vẫy chào, tay phải cầm bảng hologram mini)
        val armWave = if (isSpeaking || mood == MascotMood.HAPPY) bobOffset * (h / 110f) else bobOffset * (h / 260f)
        val leftHandPos = Offset(cx - torsoWidth * 0.64f, torsoTop + torsoHeight * 0.35f - armWave)
        val rightHandPos = Offset(cx + torsoWidth * 0.66f, torsoTop + torsoHeight * 0.42f + armWave * 0.4f)

        // Tay áo vest 2 bên
        drawLine(
            color = suitLight,
            start = Offset(cx - torsoWidth * 0.44f, torsoTop + torsoHeight * 0.25f),
            end = leftHandPos,
            strokeWidth = w * 0.095f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = suitLight,
            start = Offset(cx + torsoWidth * 0.44f, torsoTop + torsoHeight * 0.25f),
            end = rightHandPos,
            strokeWidth = w * 0.095f,
            cap = StrokeCap.Round
        )

        // Bàn tay tròn 3D màu trắng ngà
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color(0xFFCBD5E1)),
                center = leftHandPos - Offset(w * 0.015f, w * 0.015f),
                radius = w * 0.07f
            ),
            radius = w * 0.056f,
            center = leftHandPos
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color(0xFFCBD5E1)),
                center = rightHandPos - Offset(w * 0.015f, w * 0.015f),
                radius = w * 0.07f
            ),
            radius = w * 0.056f,
            center = rightHandPos
        )

        // Máy tính bảng Hologram mini trên tay phải
        drawRoundRect(
            color = Color(0xFF0EA5E9).copy(alpha = 0.85f),
            topLeft = Offset(rightHandPos.x - w * 0.02f, rightHandPos.y - h * 0.09f),
            size = Size(w * 0.12f, h * 0.11f),
            cornerRadius = CornerRadius(w * 0.022f, w * 0.022f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.7f),
            topLeft = Offset(rightHandPos.x, rightHandPos.y - h * 0.068f),
            size = Size(w * 0.08f, h * 0.012f),
            cornerRadius = CornerRadius(w * 0.008f, w * 0.008f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.5f),
            topLeft = Offset(rightHandPos.x, rightHandPos.y - h * 0.044f),
            size = Size(w * 0.06f, h * 0.012f),
            cornerRadius = CornerRadius(w * 0.008f, w * 0.008f)
        )

        // 6. Đầu Chibi 3D tròn bóng bẩy nghiêng nhẹ ngộ nghĩnh
        val headCenter = Offset(cx, h * 0.35f + floatY)
        val headRadius = w * 0.275f

        rotate(degrees = if (isListening) -6f else headTilt, pivot = headCenter) {
            // Tai nghe trợ lý / Bluetooth phát sáng bên tai phải
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(headCenter.x + headRadius * 0.88f, headCenter.y - headRadius * 0.18f),
                size = Size(w * 0.068f, h * 0.105f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
            )
            drawCircle(
                color = accentGlow,
                radius = w * 0.022f,
                center = Offset(headCenter.x + headRadius * 1.02f, headCenter.y)
            )
            // Micro nhỏ uốn cong từ tai nghe
            drawArc(
                color = Color(0xFF334155),
                startAngle = 20f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(headCenter.x + headRadius * 0.3f, headCenter.y - headRadius * 0.05f),
                size = Size(headRadius * 0.72f, headRadius * 0.52f),
                style = Stroke(width = w * 0.018f, cap = StrokeCap.Round)
            )

            // Tai trái
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFF94A3B8)),
                    center = Offset(headCenter.x - headRadius * 0.96f, headCenter.y - headRadius * 0.04f),
                    radius = w * 0.08f
                ),
                radius = w * 0.048f,
                center = Offset(headCenter.x - headRadius * 0.96f, headCenter.y)
            )

            // Khối đầu 3D trắng ngọc trai (Glossy 3D Sphere)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFE0F2FE),
                        Color(0xFFBAE6FD),
                        Color(0xFF7DD3FC)
                    ),
                    center = Offset(headCenter.x - headRadius * 0.32f, headCenter.y - headRadius * 0.35f),
                    radius = headRadius * 1.48f
                ),
                radius = headRadius,
                center = headCenter
            )

            // Chỏm tóc / ăng-ten bồng bềnh ngộ nghĩnh trên đỉnh đầu
            val tuftPath = Path().apply {
                moveTo(headCenter.x - w * 0.05f, headCenter.y - headRadius * 0.92f)
                quadraticTo(
                    headCenter.x - w * 0.01f,
                    headCenter.y - headRadius * 1.48f,
                    headCenter.x + w * 0.09f,
                    headCenter.y - headRadius * 1.18f
                )
                quadraticTo(
                    headCenter.x + w * 0.03f,
                    headCenter.y - headRadius * 1.05f,
                    headCenter.x + w * 0.04f,
                    headCenter.y - headRadius * 0.92f
                )
                close()
            }
            drawPath(
                path = tuftPath,
                brush = Brush.verticalGradient(listOf(accentGlow, Color(0xFF4F46E5)))
            )
            // Hạt sáng trên đỉnh chỏm
            drawCircle(
                color = if (mood == MascotMood.ALERT) Color(0xFFEF4444) else Color(0xFFFDE047),
                radius = w * 0.034f,
                center = Offset(headCenter.x + w * 0.085f, headCenter.y - headRadius * 1.2f)
            )

            // Màn hình kính cong 3D trên khuôn mặt (Visor)
            val visorW = headRadius * 1.56f
            val visorH = headRadius * 1.06f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF1E293B), Color(0xFF090D16))
                ),
                topLeft = Offset(headCenter.x - visorW / 2f, headCenter.y - visorH * 0.46f),
                size = Size(visorW, visorH),
                cornerRadius = CornerRadius(visorH * 0.46f, visorH * 0.46f)
            )

            // Vệt bóng phản chiếu kính 3D góc trên trái
            drawOval(
                color = Color.White.copy(alpha = 0.24f),
                topLeft = Offset(headCenter.x - visorW * 0.38f, headCenter.y - visorH * 0.38f),
                size = Size(visorW * 0.42f, visorH * 0.16f)
            )

            // Gọng kính cận tròn tri thức ngộ nghĩnh (viền vàng mảnh)
            val eyeSpacing = visorW * 0.22f
            val eyeCenterY = headCenter.y - visorH * 0.01f
            val glassR = w * 0.072f
            drawCircle(
                color = Color(0xFFFDE047).copy(alpha = 0.72f),
                radius = glassR,
                center = Offset(headCenter.x - eyeSpacing, eyeCenterY),
                style = Stroke(width = w * 0.012f)
            )
            drawCircle(
                color = Color(0xFFFDE047).copy(alpha = 0.72f),
                radius = glassR,
                center = Offset(headCenter.x + eyeSpacing, eyeCenterY),
                style = Stroke(width = w * 0.012f)
            )
            drawLine(
                color = Color(0xFFFDE047).copy(alpha = 0.72f),
                start = Offset(headCenter.x - eyeSpacing + glassR, eyeCenterY),
                end = Offset(headCenter.x + eyeSpacing - glassR, eyeCenterY),
                strokeWidth = w * 0.012f
            )

            // Má hồng dễ thương
            val cheekAlpha = if (mood == MascotMood.HAPPY) 0.58f else 0.35f
            drawOval(
                color = Color(0xFFF472B6).copy(alpha = cheekAlpha),
                topLeft = Offset(headCenter.x - visorW * 0.39f, headCenter.y + visorH * 0.16f),
                size = Size(w * 0.075f, h * 0.036f)
            )
            drawOval(
                color = Color(0xFFF472B6).copy(alpha = cheekAlpha),
                topLeft = Offset(headCenter.x + visorW * 0.39f - w * 0.075f, headCenter.y + visorH * 0.16f),
                size = Size(w * 0.075f, h * 0.036f)
            )

            // Đôi mắt 3D long lanh
            val lookX = if (isListening) 0f else gazeOffset * (w / 120f)
            val eyeColor = when {
                isListening -> Color(0xFF34D399)
                mood == MascotMood.ALERT -> Color(0xFFFDE047)
                else -> Color(0xFF38BDF8)
            }

            if (isBlinking) {
                // Mắt cười / nhắm ngủ
                for (side in listOf(-1f, 1f)) {
                    val ex = headCenter.x + side * eyeSpacing
                    drawArc(
                        color = eyeColor,
                        startAngle = if (mood == MascotMood.SLEEPY) 10f else 190f,
                        sweepAngle = 160f,
                        useCenter = false,
                        topLeft = Offset(ex - w * 0.042f, eyeCenterY - w * 0.025f),
                        size = Size(w * 0.084f, w * 0.05f),
                        style = Stroke(width = w * 0.024f, cap = StrokeCap.Round)
                    )
                }
            } else {
                for (side in listOf(-1f, 1f)) {
                    val ex = headCenter.x + side * eyeSpacing + lookX
                    val er = if (mood == MascotMood.ALERT) w * 0.052f else w * 0.046f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFE0F2FE), eyeColor),
                            center = Offset(ex - er * 0.2f, eyeCenterY - er * 0.2f),
                            radius = er * 1.2f
                        ),
                        radius = er,
                        center = Offset(ex, eyeCenterY)
                    )
                    // 2 đốm sáng lấp lánh kiểu Pixar 3D
                    drawCircle(
                        color = Color.White,
                        radius = er * 0.36f,
                        center = Offset(ex + er * 0.28f, eyeCenterY - er * 0.28f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = er * 0.16f,
                        center = Offset(ex - er * 0.28f, eyeCenterY + er * 0.26f)
                    )
                }
            }

            // Miệng biểu cảm sinh động
            val mouthY = headCenter.y + visorH * 0.23f
            val mouthW = visorW * 0.26f
            when {
                isSpeaking -> {
                    val openH = (w * 0.064f * talkMouth).coerceAtLeast(w * 0.018f)
                    drawOval(
                        color = eyeColor,
                        topLeft = Offset(headCenter.x - mouthW * 0.32f, mouthY - openH / 2f),
                        size = Size(mouthW * 0.64f, openH)
                    )
                }
                isListening -> {
                    val barH = w * 0.054f * voicePulse
                    for (idx in -1..1) {
                        val bx = headCenter.x + idx * w * 0.036f
                        val mult = if (idx == 0) 1f else 0.6f
                        drawLine(
                            color = eyeColor,
                            start = Offset(bx, mouthY - barH * mult * 0.5f),
                            end = Offset(bx, mouthY + barH * mult * 0.5f),
                            strokeWidth = w * 0.02f,
                            cap = StrokeCap.Round
                        )
                    }
                }
                mood == MascotMood.HAPPY || mood == MascotMood.IDLE -> {
                    drawArc(
                        color = eyeColor,
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(headCenter.x - mouthW / 2f, mouthY - w * 0.034f),
                        size = Size(mouthW, w * 0.068f),
                        style = Stroke(width = w * 0.024f, cap = StrokeCap.Round)
                    )
                }
                mood == MascotMood.ALERT -> {
                    drawCircle(
                        color = eyeColor,
                        radius = w * 0.032f,
                        center = Offset(headCenter.x, mouthY),
                        style = Stroke(width = w * 0.022f)
                    )
                }
                else -> {
                    drawLine(
                        color = eyeColor,
                        start = Offset(headCenter.x - mouthW * 0.3f, mouthY),
                        end = Offset(headCenter.x + mouthW * 0.3f, mouthY),
                        strokeWidth = w * 0.024f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}
