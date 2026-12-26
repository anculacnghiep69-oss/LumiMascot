package com.lumimascot.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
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
 * Linh vật Lumi vẽ bằng Compose Canvas:
 * - Nhấp nhô nhẹ như đang thở / lơ lửng
 * - Chớp mắt tự nhiên
 * - Đổi màu hào quang & biểu cảm theo [MascotMood]
 */
@Composable
fun MascotAvatar(
    mood: MascotMood,
    modifier: Modifier = Modifier,
    size: Dp = 88.dp
) {
    val transition = rememberInfiniteTransition(label = "lumi_life")
    val bobOffset by transition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bob"
    )
    val blinkPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    val isBlinking = blinkPhase > 0.93f || mood == MascotMood.SLEEPY

    val bodyTopColor = when (mood) {
        MascotMood.HAPPY -> Color(0xFF60A5FA)
        MascotMood.WORKING -> Color(0xFF818CF8)
        MascotMood.ALERT -> Color(0xFFFBBF24)
        MascotMood.SLEEPY -> Color(0xFF94A3B8)
        MascotMood.LISTENING -> Color(0xFF34D399)
        MascotMood.IDLE -> Color(0xFF38BDF8)
    }

    val bodyBottomColor = when (mood) {
        MascotMood.ALERT -> Color(0xFFF97316)
        MascotMood.SLEEPY -> Color(0xFF64748B)
        else -> Color(0xFF4F46E5)
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val centerX = w / 2f
        val bodyCenterY = h * 0.54f + bobOffset
        val radius = w * 0.36f

        // Bóng mờ dưới chân linh vật
        drawOval(
            color = Color.Black.copy(alpha = 0.14f),
            topLeft = Offset(centerX - radius * 0.65f, h * 0.87f),
            size = Size(radius * 1.3f, h * 0.08f)
        )

        // Ăng-ten phát sáng trên đỉnh đầu
        val antennaBaseY = bodyCenterY - radius
        drawLine(
            color = bodyTopColor,
            start = Offset(centerX, antennaBaseY + 2f),
            end = Offset(centerX, antennaBaseY - h * 0.12f),
            strokeWidth = w * 0.045f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = if (mood == MascotMood.ALERT) Color(0xFFEF4444) else Color(0xFFFDE047),
            radius = w * 0.065f,
            center = Offset(centerX, antennaBaseY - h * 0.14f)
        )

        // Thân linh vật tròn mềm mại
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(bodyTopColor, bodyBottomColor)),
            topLeft = Offset(centerX - radius, bodyCenterY - radius * 0.92f),
            size = Size(radius * 2f, radius * 1.85f),
            cornerRadius = CornerRadius(radius * 0.85f, radius * 0.85f)
        )

        // Màn hình khuôn mặt bên trong
        val faceWidth = radius * 1.42f
        val faceHeight = radius * 0.96f
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(centerX - faceWidth / 2f, bodyCenterY - faceHeight / 2f),
            size = Size(faceWidth, faceHeight),
            cornerRadius = CornerRadius(faceHeight * 0.42f, faceHeight * 0.42f)
        )

        // Má hồng
        val cheekColor = Color(0xFFF472B6).copy(alpha = 0.45f)
        drawCircle(
            color = cheekColor,
            radius = w * 0.045f,
            center = Offset(centerX - faceWidth * 0.30f, bodyCenterY + faceHeight * 0.16f)
        )
        drawCircle(
            color = cheekColor,
            radius = w * 0.045f,
            center = Offset(centerX + faceWidth * 0.30f, bodyCenterY + faceHeight * 0.16f)
        )

        // Đôi mắt (chớp mắt hoặc mở to sáng)
        val eyeOffsetX = faceWidth * 0.21f
        val eyeY = bodyCenterY - faceHeight * 0.06f
        val eyeColor = if (mood == MascotMood.ALERT) Color(0xFFFDE047) else Color(0xFF38BDF8)

        if (isBlinking) {
            drawLine(
                color = eyeColor,
                start = Offset(centerX - eyeOffsetX - w * 0.05f, eyeY),
                end = Offset(centerX - eyeOffsetX + w * 0.05f, eyeY),
                strokeWidth = w * 0.032f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = eyeColor,
                start = Offset(centerX + eyeOffsetX - w * 0.05f, eyeY),
                end = Offset(centerX + eyeOffsetX + w * 0.05f, eyeY),
                strokeWidth = w * 0.032f,
                cap = StrokeCap.Round
            )
        } else {
            drawCircle(color = eyeColor, radius = w * 0.055f, center = Offset(centerX - eyeOffsetX, eyeY))
            drawCircle(color = eyeColor, radius = w * 0.055f, center = Offset(centerX + eyeOffsetX, eyeY))
            // Điểm sáng trong mắt
            drawCircle(
                color = Color.White,
                radius = w * 0.018f,
                center = Offset(centerX - eyeOffsetX + w * 0.018f, eyeY - w * 0.018f)
            )
            drawCircle(
                color = Color.White,
                radius = w * 0.018f,
                center = Offset(centerX + eyeOffsetX + w * 0.018f, eyeY - w * 0.018f)
            )
        }

        // Miệng biểu cảm theo tâm trạng
        val mouthWidth = faceWidth * 0.28f
        val mouthY = bodyCenterY + faceHeight * 0.14f
        when (mood) {
            MascotMood.HAPPY, MascotMood.IDLE -> {
                drawArc(
                    color = eyeColor,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(centerX - mouthWidth / 2f, mouthY - w * 0.04f),
                    size = Size(mouthWidth, w * 0.08f),
                    style = Stroke(width = w * 0.028f, cap = StrokeCap.Round)
                )
            }
            MascotMood.ALERT -> {
                drawCircle(
                    color = eyeColor,
                    radius = w * 0.038f,
                    center = Offset(centerX, mouthY + w * 0.01f),
                    style = Stroke(width = w * 0.025f)
                )
            }
            else -> {
                drawLine(
                    color = eyeColor,
                    start = Offset(centerX - mouthWidth * 0.35f, mouthY + w * 0.01f),
                    end = Offset(centerX + mouthWidth * 0.35f, mouthY + w * 0.01f),
                    strokeWidth = w * 0.028f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
