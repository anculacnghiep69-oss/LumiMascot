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
import com.lumimascot.app.model.MascotSuitStyle

/**
 * Linh vật 3D mặc Vest tinh gọn, mượt mà (dùng cho Floating Overlay và chế độ 3D thu gọn).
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
    val transition = rememberInfiniteTransition(label = "lumi_work_avatar")

    val bobY by transition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bob_y"
    )

    val tilt3DY by transition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tilt_3d_y"
    )

    val voicePulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_pulse"
    )

    val drawableRes = when (suitStyle) {
        MascotSuitStyle.NAVY_EXECUTIVE -> R.drawable.lumi_suit_navy
        MascotSuitStyle.BLACK_AGENT -> R.drawable.lumi_suit_black
        MascotSuitStyle.ROYAL_WHITE -> R.drawable.lumi_suit_white
    }

    val auraColor = when {
        isListening -> Color(0xFF10B981)
        mood == MascotMood.ALERT -> Color(0xFFEF4444)
        isSpeaking -> Color(0xFF4F46E5)
        mood == MascotMood.WORKING -> Color(0xFF0EA5E9)
        else -> Color(0xFF38BDF8)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension * 0.44f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val activeScale = if (isListening || isSpeaking) voicePulse else 1f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(auraColor.copy(alpha = 0.24f), Color.Transparent),
                    center = center,
                    radius = r * 1.12f * activeScale
                ),
                radius = r * 1.12f * activeScale,
                center = center
            )

            if (isListening || isSpeaking) {
                drawCircle(
                    color = auraColor.copy(alpha = 0.55f),
                    radius = r * 0.94f * activeScale,
                    center = center,
                    style = Stroke(width = this.size.minDimension * 0.022f)
                )
            }
        }

        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = "Trợ lý công việc Lumi",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = bobY
                    rotationY = tilt3DY
                    val s = if (isSpeaking || isListening) 1.04f else 1f
                    scaleX = s
                    scaleY = s
                    cameraDistance = 12f * density
                }
        )
    }
}
