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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumimascot.app.model.MascotMood

/**
 * Linh vật Lumi phiên bản sống động (v0.2):
 * - Lơ lửng thở nhẹ & vẫy tay nhỏ 2 bên
 * - Chớp mắt tự nhiên & liếc mắt linh hoạt
 * - Miệng mấp máy đồng bộ khi đang nói [isSpeaking]
 * - Vòng sóng âm phát sáng khi đang nghe [isListening]
 * - Đổi màu hào quang và biểu cảm theo [MascotMood]
 */
@Composable
fun MascotAvatar(
    mood: MascotMood,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    isListening: Boolean = false,
    isSpeaking: Boolean = false
) {
    val transition = rememberInfiniteTransition(label = "lumi_life_v2")

    val bobOffset by transition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bob"
    )

    val blinkPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    val gazeOffset by transition.animateFloat(
        initialValue = -2.2f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gaze"
    )

    val voicePulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_pulse"
    )

    val talkMouth by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 190, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "talk_mouth"
    )

    val isBlinking = (blinkPhase > 0.93f && !isListening && !isSpeaking) || mood == MascotMood.SLEEPY

    val bodyTopColor = when {
        isListening -> Color(0xFF34D399)
        mood == MascotMood.HAPPY -> Color(0xFF60A5FA)
        mood == MascotMood.WORKING -> Color(0xFF818CF8)
        mood == MascotMood.ALERT -> Color(0xFFFBBF24)
        mood == MascotMood.SLEEPY -> Color(0xFF94A3B8)
        else -> Color(0xFF38BDF8)
    }

    val bodyBottomColor = when {
        isListening -> Color(0xFF059669)
        mood == MascotMood.ALERT -> Color(0xFFF97316)
        mood == MascotMood.SLEEPY -> Color(0xFF64748B)
        else -> Color(0xFF4F46E5)
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val centerX = w / 2f
        val bodyCenterY = h * 0.54f + bobOffset
        val radius = w * 0.34f

        // Vòng sóng âm hào quang khi đang nghe hoặc đang nói
        if (isListening || isSpeaking) {
            val auraColor = if (isListening) Color(0xFF10B981) else Color(0xFF6366F1)
            drawCircle(
                color = auraColor.copy(alpha = 0.18f),
                radius = radius * 1.25f * voicePulse,
                center = Offset(centerX, bodyCenterY)
            )
            drawCircle(
                color = auraColor.copy(alpha = 0.42f),
                radius = radius * 1.12f * voicePulse,
                center = Offset(centerX, bodyCenterY),
                style = Stroke(width = w * 0.022f)
            )
        }

        // Bóng mờ dưới chân
        drawOval(
            color = Color.Black.copy(alpha = 0.14f),
            topLeft = Offset(centerX - radius * 0.65f, h * 0.88f),
            size = Size(radius * 1.3f, h * 0.075f)
        )

        // Hai cánh tay nhỏ vẫy nhẹ 2 bên
        val handWave = if (isSpeaking || mood == MascotMood.HAPPY) bobOffset * 1.5f else bobOffset * 0.5f
        drawCircle(
            color = bodyTopColor,
            radius = w * 0.068f,
            center = Offset(centerX - radius * 1.08f, bodyCenterY + h * 0.05f - handWave)
        )
        drawCircle(
            color = bodyTopColor,
            radius = w * 0.068f,
            center = Offset(centerX + radius * 1.08f, bodyCenterY + h * 0.05f + handWave)
        )

        // Ăng-ten phát sáng trên đỉnh đầu
        val antennaBaseY = bodyCenterY - radius * 0.92f
        drawLine(
            color = bodyTopColor,
            start = Offset(centerX, antennaBaseY + 2f),
            end = Offset(centerX, antennaBaseY - h * 0.11f),
            strokeWidth = w * 0.042f,
            cap = StrokeCap.Round
        )
        val orbColor = when {
            isListening -> Color(0xFF34D399)
            mood == MascotMood.ALERT -> Color(0xFFEF4444)
            isSpeaking -> Color(0xFFA78BFA)
            else -> Color(0xFFFDE047)
        }
        drawCircle(
            color = orbColor.copy(alpha = 0.35f),
            radius = w * 0.095f * if (isListening || isSpeaking) voicePulse else 1f,
            center = Offset(centerX, antennaBaseY - h * 0.13f)
        )
        drawCircle(
            color = orbColor,
            radius = w * 0.06f,
            center = Offset(centerX, antennaBaseY - h * 0.13f)
        )

        // Thân linh vật
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(bodyTopColor, bodyBottomColor)),
            topLeft = Offset(centerX - radius, bodyCenterY - radius * 0.92f),
            size = Size(radius * 2f, radius * 1.84f),
            cornerRadius = CornerRadius(radius * 0.85f, radius * 0.85f)
        )

        // Màn hình khuôn mặt
        val faceWidth = radius * 1.44f
        val faceHeight = radius * 0.98f
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(centerX - faceWidth / 2f, bodyCenterY - faceHeight / 2f),
            size = Size(faceWidth, faceHeight),
            cornerRadius = CornerRadius(faceHeight * 0.42f, faceHeight * 0.42f)
        )

        // Má hồng
        val cheekColor = Color(0xFFF472B6).copy(alpha = if (mood == MascotMood.HAPPY) 0.55f else 0.35f)
        drawCircle(
            color = cheekColor,
            radius = w * 0.042f,
            center = Offset(centerX - faceWidth * 0.30f, bodyCenterY + faceHeight * 0.16f)
        )
        drawCircle(
            color = cheekColor,
            radius = w * 0.042f,
            center = Offset(centerX + faceWidth * 0.30f, bodyCenterY + faceHeight * 0.16f)
        )

        // Đôi mắt linh hoạt
        val eyeOffsetX = faceWidth * 0.21f
        val eyeY = bodyCenterY - faceHeight * 0.06f
        val eyeColor = when {
            isListening -> Color(0xFF34D399)
            mood == MascotMood.ALERT -> Color(0xFFFDE047)
            else -> Color(0xFF38BDF8)
        }
        val lookX = if (isListening) 0f else gazeOffset

        if (isBlinking) {
            drawLine(
                color = eyeColor,
                start = Offset(centerX - eyeOffsetX - w * 0.048f, eyeY),
                end = Offset(centerX - eyeOffsetX + w * 0.048f, eyeY),
                strokeWidth = w * 0.03f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = eyeColor,
                start = Offset(centerX + eyeOffsetX - w * 0.048f, eyeY),
                end = Offset(centerX + eyeOffsetX + w * 0.048f, eyeY),
                strokeWidth = w * 0.03f,
                cap = StrokeCap.Round
            )
        } else {
            drawCircle(color = eyeColor, radius = w * 0.052f, center = Offset(centerX - eyeOffsetX + lookX, eyeY))
            drawCircle(color = eyeColor, radius = w * 0.052f, center = Offset(centerX + eyeOffsetX + lookX, eyeY))
            drawCircle(
                color = Color.White,
                radius = w * 0.017f,
                center = Offset(centerX - eyeOffsetX + lookX + w * 0.016f, eyeY - w * 0.016f)
            )
            drawCircle(
                color = Color.White,
                radius = w * 0.017f,
                center = Offset(centerX + eyeOffsetX + lookX + w * 0.016f, eyeY - w * 0.016f)
            )
        }

        // Miệng (mấp máy khi đang nói hoặc biểu cảm theo tâm trạng)
        val mouthWidth = faceWidth * 0.28f
        val mouthY = bodyCenterY + faceHeight * 0.14f
        when {
            isSpeaking -> {
                val hOpen = (w * 0.068f * talkMouth).coerceAtLeast(w * 0.018f)
                drawOval(
                    color = eyeColor,
                    topLeft = Offset(centerX - mouthWidth * 0.34f, mouthY - hOpen / 2f),
                    size = Size(mouthWidth * 0.68f, hOpen)
                )
            }
            isListening -> {
                // Thanh sóng âm mini trên miệng khi đang nghe
                val barH = w * 0.055f * voicePulse
                for (idx in -1..1) {
                    val bx = centerX + idx * w * 0.045f
                    val mult = if (idx == 0) 1f else 0.6f
                    drawLine(
                        color = eyeColor,
                        start = Offset(bx, mouthY - barH * mult * 0.5f),
                        end = Offset(bx, mouthY + barH * mult * 0.5f),
                        strokeWidth = w * 0.022f,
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
                    topLeft = Offset(centerX - mouthWidth / 2f, mouthY - w * 0.038f),
                    size = Size(mouthWidth, w * 0.076f),
                    style = Stroke(width = w * 0.026f, cap = StrokeCap.Round)
                )
            }
            mood == MascotMood.ALERT -> {
                drawCircle(
                    color = eyeColor,
                    radius = w * 0.035f,
                    center = Offset(centerX, mouthY + w * 0.01f),
                    style = Stroke(width = w * 0.024f)
                )
            }
            else -> {
                drawLine(
                    color = eyeColor,
                    start = Offset(centerX - mouthWidth * 0.32f, mouthY + w * 0.01f),
                    end = Offset(centerX + mouthWidth * 0.32f, mouthY + w * 0.01f),
                    strokeWidth = w * 0.026f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
