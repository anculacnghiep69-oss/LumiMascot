package com.lumimascot.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumimascot.app.R
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotRenderMode
import com.lumimascot.app.model.MascotSuitStyle

/**
 * Thành phần hiển thị Linh vật 3D Lumi hỗ trợ 2 chế độ đỉnh cao:
 * 1. [MascotRenderMode.PIXAR_3D]: Hình 3D Pixar tách nền sắc nét kèm hiệu ứng nghiêng phối cảnh 3D,
 *    nhịp thở lơ lửng và vòng sóng âm phát sáng khi nghe/nói.
 * 2. [MascotRenderMode.TRUE_360_3D]: Mô hình 3D thật xoay tự do 360° mọi góc cạnh!
 */
@Composable
fun MascotAvatar(
    mood: MascotMood,
    modifier: Modifier = Modifier,
    size: Dp = 128.dp,
    isListening: Boolean = false,
    isSpeaking: Boolean = false,
    suitStyle: MascotSuitStyle = MascotSuitStyle.NAVY_EXECUTIVE,
    renderMode: MascotRenderMode = MascotRenderMode.PIXAR_3D,
    enableTouch360: Boolean = true,
    autoSpin360: Boolean = true
) {
    if (renderMode == MascotRenderMode.TRUE_360_3D) {
        Lumi3DSceneView(
            mood = mood,
            suitStyle = suitStyle,
            modifier = modifier,
            size = size,
            isListening = isListening,
            isSpeaking = isSpeaking,
            autoSpin = autoSpin360,
            enableTouchRotate = enableTouch360
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "lumi_pixar_3d")

    val bobY by transition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bob_y"
    )

    val tilt3DY by transition.animateFloat(
        initialValue = -14f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tilt_3d_y"
    )

    val voicePulse by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 440, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_pulse"
    )

    val speakBounce by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.055f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speak_bounce"
    )

    val drawableRes = when (suitStyle) {
        MascotSuitStyle.NAVY_EXECUTIVE -> R.drawable.lumi_suit_navy
        MascotSuitStyle.BLACK_AGENT -> R.drawable.lumi_suit_black
        MascotSuitStyle.ROYAL_WHITE -> R.drawable.lumi_suit_white
    }

    val auraColor = when {
        isListening -> Color(0xFF10B981)
        mood == MascotMood.ALERT -> Color(0xFFEF4444)
        isSpeaking -> Color(0xFF6366F1)
        mood == MascotMood.WORKING -> Color(0xFF0EA5E9)
        else -> Color(0xFF38BDF8)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        // Hào quang 3D + sóng âm phía sau linh vật
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension * 0.45f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val activeScale = if (isListening || isSpeaking || mood == MascotMood.ALERT) voicePulse else 1f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(auraColor.copy(alpha = 0.28f), Color.Transparent),
                    center = center,
                    radius = r * 1.15f * activeScale
                ),
                radius = r * 1.15f * activeScale,
                center = center
            )

            if (isListening || isSpeaking || mood == MascotMood.ALERT) {
                drawCircle(
                    color = auraColor.copy(alpha = 0.55f),
                    radius = r * 0.96f * activeScale,
                    center = center,
                    style = Stroke(width = this.size.minDimension * 0.024f)
                )
            }
        }

        // Ảnh 3D Pixar tách nền sắc nét với hiệu ứng nghiêng phối cảnh 3D & nhún nhịp thở
        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = "Trợ lý 3D Lumi (${suitStyle.labelVi})",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = bobY
                    rotationY = if (mood == MascotMood.SLEEPY) 0f else tilt3DY
                    rotationZ = if (mood == MascotMood.SLEEPY) -10f else (tilt3DY * 0.16f)
                    val s = if (isSpeaking) speakBounce else if (isListening) 1.04f else 1f
                    scaleX = s
                    scaleY = s
                    cameraDistance = 12f * density
                    alpha = if (mood == MascotMood.SLEEPY) 0.82f else 1f
                }
        )
    }
}
