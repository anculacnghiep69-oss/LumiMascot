package com.lumimascot.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lumimascot.app.model.MascotMood
import com.lumimascot.app.model.MascotSuitStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class Vec3(val x: Float, val y: Float, val z: Float)

private sealed class RenderPrimitive(val depthZ: Float) {
    class Sphere(
        depthZ: Float,
        val screenPos: Offset,
        val radius: Float,
        val baseColor: Color,
        val highlightColor: Color = Color.White,
        val outlineColor: Color? = null,
        val lightDir: Vec3 = Vec3(-0.45f, -0.55f, 0.7f)
    ) : RenderPrimitive(depthZ)

    class Capsule(
        depthZ: Float,
        val p1: Offset,
        val p2: Offset,
        val thickness: Float,
        val color: Color
    ) : RenderPrimitive(depthZ)

    class Poly(
        depthZ: Float,
        val points: List<Offset>,
        val fillColor: Color,
        val strokeColor: Color? = null,
        val strokeWidth: Float = 1.5f
    ) : RenderPrimitive(depthZ)

    class Ring(
        depthZ: Float,
        val center: Offset,
        val radius: Float,
        val color: Color,
        val strokeWidth: Float
    ) : RenderPrimitive(depthZ)
}

/**
 * Engine 3D thật (Real-Time 360° Depth-Sorted 3D Renderer) viết thuần bằng Kotlin + Compose:
 * - Xoay tự do 360° theo trục ngang (Yaw) và nghiêng dọc (Pitch) bằng cử chỉ vuốt ngón tay
 * - Hỗ trợ tự xoay 360° (turntable) hoặc xoay mượt theo tương tác
 * - Đầy đủ cấu trúc 3D cả mặt trước (màn kính, mắt sáng, kính tròn vàng, cà vạt, ve áo vest, bảng hologram)
 *   và mặt sau (lưng áo vest xẻ tà + lõi năng lượng AI phát sáng sau lưng!)
 * - Vòng quỹ đạo Hologram 3D thật (phần trước cắt qua mặt trước, phần sau lùi ra sau lưng theo chiều sâu Z!)
 */
@Composable
fun Lumi3DSceneView(
    mood: MascotMood,
    suitStyle: MascotSuitStyle,
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    isListening: Boolean = false,
    isSpeaking: Boolean = false,
    autoSpin: Boolean = true,
    enableTouchRotate: Boolean = true,
    onTap: (() -> Unit)? = null
) {
    val transition = rememberInfiniteTransition(label = "lumi_true_3d")

    val autoYaw by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auto_yaw"
    )

    val bobPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bob_3d"
    )

    val orbitPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_3d"
    )

    val voicePulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_pulse_3d"
    )

    var manualYaw by remember { mutableFloatStateOf(18f) }
    var manualPitch by remember { mutableFloatStateOf(-8f) }

    val activeYawDeg = if (autoSpin) (manualYaw + autoYaw) % 360f else manualYaw
    val activePitchDeg = manualPitch.coerceIn(-38f, 38f)

    // Màu sắc 3D theo bộ Vest
    val suitBase: Color
    val suitAccent: Color
    val tieColor: Color
    val pocketColor: Color
    when (suitStyle) {
        MascotSuitStyle.NAVY_EXECUTIVE -> {
            suitBase = Color(0xFF1E3A7A)
            suitAccent = Color(0xFF10224E)
            tieColor = Color(0xFFDC2626)
            pocketColor = Color(0xFFFACC15)
        }
        MascotSuitStyle.BLACK_AGENT -> {
            suitBase = Color(0xFF1E293B)
            suitAccent = Color(0xFF090D16)
            tieColor = Color(0xFF0EA5E9)
            pocketColor = Color(0xFF38BDF8)
        }
        MascotSuitStyle.ROYAL_WHITE -> {
            suitBase = Color(0xFFF1F5F9)
            suitAccent = Color(0xFFCBD5E1)
            tieColor = Color(0xFFEAB308)
            pocketColor = Color(0xFFEF4444)
        }
    }

    val glowColor = when {
        isListening -> Color(0xFF10B981)
        mood == MascotMood.ALERT -> Color(0xFFEF4444)
        isSpeaking -> Color(0xFF818CF8)
        else -> Color(0xFF38BDF8)
    }

    val gestureMod = if (enableTouchRotate) {
        Modifier.pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                manualYaw = (manualYaw + dragAmount.x * 0.9f) % 360f
                manualPitch = (manualPitch - dragAmount.y * 0.45f).coerceIn(-38f, 38f)
            }
        }
    } else {
        Modifier
    }

    Canvas(modifier = modifier.size(size).then(gestureMod)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.50f
        val scale = w * 0.42f
        val cameraZ = 4.6f

        val yawRad = activeYawDeg * (PI.toFloat() / 180f)
        val pitchRad = activePitchDeg * (PI.toFloat() / 180f)
        val cosY = cos(yawRad)
        val sinY = sin(yawRad)
        val cosP = cos(pitchRad)
        val sinP = sin(pitchRad)

        val bobY = sin(bobPhase) * 0.065f
        val waveAngle = sin(bobPhase * 1.4f) * if (isSpeaking || mood == MascotMood.HAPPY) 0.24f else 0.09f

        fun transform(v: Vec3): Vec3 {
            // 1. Xoay quanh trục Y (360° ngang)
            val rx = v.x * cosY + v.z * sinY
            val rz1 = -v.x * sinY + v.z * cosY
            // 2. Xoay quanh trục X (nghiêng dọc)
            val ry = (v.y + bobY) * cosP - rz1 * sinP
            val rz = (v.y + bobY) * sinP + rz1 * cosP
            return Vec3(rx, ry, rz)
        }

        fun project(tv: Vec3): Pair<Offset, Float> {
            val persp = cameraZ / (cameraZ - tv.z).coerceAtLeast(1.2f)
            return Offset(cx + tv.x * scale * persp, cy + tv.y * scale * persp) to persp
        }

        val primitives = mutableListOf<RenderPrimitive>()

        fun addSphere(
            pos: Vec3,
            radius: Float,
            color: Color,
            highlight: Color = Color.White,
            outline: Color? = null
        ) {
            val tv = transform(pos)
            val (sp, persp) = project(tv)
            primitives.add(
                RenderPrimitive.Sphere(
                    depthZ = tv.z,
                    screenPos = sp,
                    radius = radius * scale * persp,
                    baseColor = color,
                    highlightColor = highlight,
                    outlineColor = outline
                )
            )
        }

        fun addCapsule(a: Vec3, b: Vec3, radius: Float, color: Color) {
            val ta = transform(a)
            val tb = transform(b)
            val (pa, paScale) = project(ta)
            val (pb, pbScale) = project(tb)
            val avgZ = (ta.z + tb.z) * 0.5f
            val avgP = (paScale + pbScale) * 0.5f
            primitives.add(RenderPrimitive.Capsule(avgZ, pa, pb, radius * 2f * scale * avgP, color))
        }

        fun addPoly(vertices: List<Vec3>, fill: Color, stroke: Color? = null, strokeW: Float = 1.5f) {
            val tvs = vertices.map { transform(it) }
            val avgZ = tvs.map { it.z }.average().toFloat()
            val pts = tvs.map { project(it).first }
            primitives.add(RenderPrimitive.Poly(avgZ, pts, fill, stroke, strokeW))
        }

        // Hướng nhìn mặt trước (dương khi nhìn phía trước, âm khi xoay nhìn sau lưng!)
        val frontNormalZ = transform(Vec3(0f, 0f, 1f)).z - transform(Vec3(0f, 0f, 0f)).z

        // === BÓNG ĐỔ 3D DƯỚI CHÂN ===
        val shadowScale = 1f - bobY * 1.4f
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent),
                center = Offset(cx, h * 0.90f),
                radius = w * 0.30f * shadowScale
            ),
            topLeft = Offset(cx - w * 0.28f * shadowScale, h * 0.855f),
            size = androidx.compose.ui.geometry.Size(w * 0.56f * shadowScale, h * 0.09f)
        )

        // === 1. ĐẦU CHIBI 3D NGỌC TRAI ===
        addSphere(Vec3(0f, -0.42f, 0f), 0.44f, Color(0xFFE0F2FE), Color.White)

        // Chỏm ăng-ten cong 3D trên đỉnh đầu
        addCapsule(Vec3(0f, -0.84f, 0f), Vec3(0.06f, -1.06f, 0.03f), 0.042f, glowColor)
        addSphere(Vec3(0.08f, -1.10f, 0.04f), 0.075f, Color(0xFFFACC15), Color(0xFFFEF9C3))

        // Tai nghe Bluetooth 3D hai bên đầu
        addSphere(Vec3(-0.44f, -0.42f, 0f), 0.105f, Color(0xFF334155), Color(0xFF94A3B8))
        addSphere(Vec3(0.44f, -0.42f, 0f), 0.11f, Color(0xFF1E293B), glowColor)
        addSphere(Vec3(0.49f, -0.42f, 0.03f), 0.042f, glowColor, Color.White)
        // Micro tai nghe uốn về phía trước mặt
        addCapsule(Vec3(0.44f, -0.39f, 0.08f), Vec3(0.24f, -0.27f, 0.34f), 0.022f, Color(0xFF475569))

        // === 2. MẶT TRƯỚC: KÍNH CONG VISOR + MẮT SÁNG + GỌNG KÍNH VÀNG ===
        if (frontNormalZ > -0.25f) {
            // Khối visor tối nhô nhẹ phía trước đầu
            addSphere(Vec3(0f, -0.40f, 0.17f), 0.345f, Color(0xFF0F172A), Color(0xFF334155))

            // Đôi mắt phát sáng 3D
            val eyeColor = if (isListening) Color(0xFF34D399) else if (mood == MascotMood.ALERT) Color(0xFFFDE047) else Color(0xFF38BDF8)
            val eyeR = if (mood == MascotMood.SLEEPY) 0.045f else 0.082f
            addSphere(Vec3(-0.14f, -0.41f, 0.44f), eyeR, eyeColor, Color.White)
            addSphere(Vec3(0.14f, -0.41f, 0.44f), eyeR, eyeColor, Color.White)

            // Má hồng 3D
            addSphere(Vec3(-0.22f, -0.32f, 0.41f), 0.045f, Color(0xFFF472B6).copy(alpha = 0.7f), Color(0xFFFBCFE8))
            addSphere(Vec3(0.22f, -0.32f, 0.41f), 0.045f, Color(0xFFF472B6).copy(alpha = 0.7f), Color(0xFFFBCFE8))

            // Miệng cười / nói 3D
            val mouthR = if (isSpeaking) 0.055f * voicePulse else 0.045f
            addSphere(Vec3(0f, -0.27f, 0.46f), mouthR, eyeColor, Color.White)

            // Gọng kính vàng tròn 3D (2 vòng kính + cầu kính)
            val leftGlassCenter = transform(Vec3(-0.14f, -0.41f, 0.48f))
            val rightGlassCenter = transform(Vec3(0.14f, -0.41f, 0.48f))
            val (lgPos, lgScale) = project(leftGlassCenter)
            val (rgPos, rgScale) = project(rightGlassCenter)
            primitives.add(RenderPrimitive.Ring(leftGlassCenter.z + 0.02f, lgPos, 0.125f * scale * lgScale, Color(0xFFFACC15), w * 0.015f))
            primitives.add(RenderPrimitive.Ring(rightGlassCenter.z + 0.02f, rgPos, 0.125f * scale * rgScale, Color(0xFFFACC15), w * 0.015f))
            addCapsule(Vec3(-0.02f, -0.41f, 0.49f), Vec3(0.02f, -0.41f, 0.49f), 0.014f, Color(0xFFFACC15))
        }

        // === 3. MẶT SAU: LÕI NĂNG LƯỢNG AI PHÁT SÁNG SAU GÁY & LƯNG VEST ===
        if (frontNormalZ < 0.25f) {
            // Huy hiệu lõi năng lượng tròn sau đầu
            addSphere(Vec3(0f, -0.42f, -0.40f), 0.12f, Color(0xFF1E293B), Color(0xFF475569))
            addSphere(Vec3(0f, -0.42f, -0.45f), 0.07f, glowColor, Color.White)
            // Lõi phản lực AI sau lưng áo vest
            addSphere(Vec3(0f, 0.24f, -0.28f), 0.11f, Color(0xFF0F172A), Color(0xFF475569))
            addSphere(Vec3(0f, 0.24f, -0.33f), 0.065f * voicePulse, glowColor, Color.White)
            // Đường xẻ tà sau áo vest lịch lãm
            addCapsule(Vec3(0f, 0.36f, -0.26f), Vec3(0f, 0.56f, -0.24f), 0.016f, suitAccent)
        }

        // === 4. THÂN ÁO VEST 3D (Khối vai, ngực, bụng) ===
        addSphere(Vec3(0f, 0.18f, 0f), 0.32f, suitBase, suitAccent)
        addSphere(Vec3(0f, 0.42f, 0f), 0.29f, suitBase, suitAccent)
        // Cầu vai vest nam tính 3D
        addSphere(Vec3(-0.26f, 0.10f, 0f), 0.14f, suitBase, suitAccent)
        addSphere(Vec3(0.26f, 0.10f, 0f), 0.14f, suitBase, suitAccent)

        // Chi tiết mặt trước áo Vest (Sơ mi trắng, Cà vạt, Khuy vàng, Khăn túi áo)
        if (frontNormalZ > -0.35f) {
            // Sơ mi trắng cổ chữ V
            addPoly(
                listOf(
                    Vec3(-0.12f, 0.01f, 0.27f),
                    Vec3(0.12f, 0.01f, 0.27f),
                    Vec3(0f, 0.34f, 0.33f)
                ),
                fill = Color.White
            )
            // Cà vạt 3D nổi
            addPoly(
                listOf(
                    Vec3(-0.04f, 0.05f, 0.31f),
                    Vec3(0.04f, 0.05f, 0.31f),
                    Vec3(0.055f, 0.32f, 0.36f),
                    Vec3(0f, 0.42f, 0.35f),
                    Vec3(-0.055f, 0.32f, 0.36f)
                ),
                fill = tieColor
            )
            // Khuy áo vàng
            addSphere(Vec3(0f, 0.47f, 0.31f), 0.036f, Color(0xFFFACC15), Color(0xFFFEF9C3))
            // Khăn túi áo vest (Pocket square)
            addPoly(
                listOf(
                    Vec3(0.12f, 0.22f, 0.31f),
                    Vec3(0.21f, 0.16f, 0.29f),
                    Vec3(0.23f, 0.23f, 0.28f)
                ),
                fill = pocketColor
            )
        }

        // === 5. HAI CÁNH TAY VEST 3D + BẢNG HOLOGRAM 3D ===
        // Tay phải vẫy chào vui vẻ
        val rightElbow = Vec3(0.44f, 0.18f - waveAngle * 0.4f, 0.06f)
        val rightHand = Vec3(0.56f, 0.02f - waveAngle, 0.16f)
        addCapsule(Vec3(0.27f, 0.12f, 0f), rightElbow, 0.095f, suitBase)
        addCapsule(rightElbow, rightHand, 0.085f, suitBase)
        addSphere(rightHand, 0.10f, Color.White, Color(0xFFE2E8F0))

        // Tay trái cầm máy tính bảng Hologram 3D phát sáng
        val leftElbow = Vec3(-0.42f, 0.24f, 0.12f)
        val leftHand = Vec3(-0.48f, 0.28f + waveAngle * 0.25f, 0.30f)
        addCapsule(Vec3(-0.27f, 0.12f, 0f), leftElbow, 0.095f, suitBase)
        addCapsule(leftElbow, leftHand, 0.085f, suitBase)
        addSphere(leftHand, 0.10f, Color.White, Color(0xFFE2E8F0))

        // Bảng kính Hologram 3D nổi phía trước tay trái
        addPoly(
            listOf(
                Vec3(-0.62f, 0.08f, 0.36f),
                Vec3(-0.34f, 0.12f, 0.44f),
                Vec3(-0.36f, 0.38f, 0.42f),
                Vec3(-0.64f, 0.34f, 0.34f)
            ),
            fill = Color(0xFF38BDF8).copy(alpha = 0.55f),
            stroke = Color(0xFFBAE6FD),
            strokeW = 2.2f
        )

        // === 6. ĐÔI CHÂN QUẦN VEST & GIÀY DA BÓNG 3D ===
        val legKick = sin(bobPhase) * 0.05f
        addCapsule(Vec3(-0.13f, 0.52f, 0f), Vec3(-0.14f, 0.78f + legKick, 0.02f), 0.105f, suitAccent)
        addCapsule(Vec3(0.13f, 0.52f, 0f), Vec3(0.14f, 0.78f - legKick, 0.02f), 0.105f, suitAccent)
        addSphere(Vec3(-0.14f, 0.84f + legKick, 0.08f), 0.11f, Color(0xFF1E293B), Color(0xFF64748B))
        addSphere(Vec3(0.14f, 0.84f - legKick, 0.08f), 0.11f, Color(0xFF1E293B), Color(0xFF64748B))

        // === 7. VÒNG QUỸ ĐẠO HOLOGRAM 3D XUNG QUANH LUMI (SẮP XẾP ĐÚNG ĐỘ SÂU Z!) ===
        val ringSegments = 20
        val ringR = if (isListening || isSpeaking) 0.78f * voicePulse else 0.74f
        for (i in 0 until ringSegments) {
            val a1 = orbitPhase + (i.toFloat() / ringSegments) * (2f * PI.toFloat())
            val a2 = orbitPhase + ((i + 1).toFloat() / ringSegments) * (2f * PI.toFloat())
            val p1 = Vec3(cos(a1) * ringR, 0.16f + sin(a1) * 0.14f, sin(a1) * ringR)
            val p2 = Vec3(cos(a2) * ringR, 0.16f + sin(a2) * 0.14f, sin(a2) * ringR)
            addCapsule(p1, p2, 0.015f, glowColor.copy(alpha = if (i % 2 == 0) 0.65f else 0.25f))
        }
        // Hạt vệ tinh năng lượng quay quanh quỹ đạo
        val satPos = Vec3(cos(orbitPhase) * ringR, 0.16f + sin(orbitPhase) * 0.14f, sin(orbitPhase) * ringR)
        addSphere(satPos, 0.05f, Color(0xFFFDE047), Color.White)

        // === SẮP XẾP THEO TRỤC Z (XA -> GẦN) VÀ VẼ TẠO KHỐI 3D THẬT ===
        primitives.sortBy { it.depthZ }
        for (prim in primitives) {
            drawPrimitive3D(prim)
        }
    }
}

private fun DrawScope.drawPrimitive3D(prim: RenderPrimitive) {
    when (prim) {
        is RenderPrimitive.Sphere -> {
            val r = prim.radius.coerceAtLeast(1f)
            val hlCenter = Offset(
                prim.screenPos.x - r * 0.32f,
                prim.screenPos.y - r * 0.34f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(prim.highlightColor, prim.baseColor, darken(prim.baseColor, 0.62f)),
                    center = hlCenter,
                    radius = r * 1.45f
                ),
                radius = r,
                center = prim.screenPos
            )
            prim.outlineColor?.let {
                drawCircle(color = it, radius = r, center = prim.screenPos, style = Stroke(width = 1.5f))
            }
        }
        is RenderPrimitive.Capsule -> {
            drawLine(
                color = prim.color,
                start = prim.p1,
                end = prim.p2,
                strokeWidth = prim.thickness.coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
        }
        is RenderPrimitive.Poly -> {
            if (prim.points.size < 3) return
            val path = Path().apply {
                moveTo(prim.points[0].x, prim.points[0].y)
                for (i in 1 until prim.points.size) {
                    lineTo(prim.points[i].x, prim.points[i].y)
                }
                close()
            }
            drawPath(path = path, color = prim.fillColor)
            prim.strokeColor?.let {
                drawPath(path = path, color = it, style = Stroke(width = prim.strokeWidth))
            }
        }
        is RenderPrimitive.Ring -> {
            drawCircle(
                color = prim.color,
                radius = prim.radius.coerceAtLeast(2f),
                center = prim.center,
                style = Stroke(width = prim.strokeWidth)
            )
        }
    }
}

private fun darken(color: Color, factor: Float): Color {
    return Color(
        red = (color.red * factor).coerceIn(0f, 1f),
        green = (color.green * factor).coerceIn(0f, 1f),
        blue = (color.blue * factor).coerceIn(0f, 1f),
        alpha = color.alpha
    )
}
