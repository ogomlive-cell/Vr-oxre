package com.example.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import com.example.engine.Camera3D
import com.example.engine.Mesh3DRenderer
import com.example.engine.Quat
import com.example.engine.localToWorldOnPanel
import com.example.model.Balloon3D
import com.example.model.DrawStroke
import com.example.model.InteractionMode
import com.example.model.Object3D
import com.example.model.PanelId
import com.example.model.PanelState
import com.example.model.Particle2D
import com.example.model.TrackedHand
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.PlasmaMagenta
import kotlin.math.hypot

private val HAND_BONES = listOf(
    0 to 1, 1 to 2, 2 to 3, 3 to 4,
    0 to 5, 5 to 6, 6 to 7, 7 to 8,
    5 to 9, 9 to 10, 10 to 11, 11 to 12,
    9 to 13, 13 to 14, 14 to 15, 15 to 16,
    13 to 17, 17 to 18, 18 to 19, 19 to 20, 0 to 17
)
private val PALM_INDICES = listOf(0, 1, 5, 9, 13, 17)

@Composable
fun SpaceBackdropCanvas(
    camQuat: Quat,
    timeSec: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        Mesh3DRenderer.drawSpaceBackground(this, camQuat, timeSec)
    }
}

@Composable
fun ObjectsAndBalloonsCanvas(
    objects: List<Object3D>,
    balloons: List<Balloon3D>,
    camQuat: Quat,
    timeSec: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        if (objects.isNotEmpty()) {
            Mesh3DRenderer.drawObjects(this, objects, camQuat, timeSec)
        }
        if (balloons.isNotEmpty()) {
            Mesh3DRenderer.drawBalloons(this, balloons, camQuat)
        }
    }
}

@Composable
fun EffectsCanvas(
    strokes: List<DrawStroke>,
    particles: List<Particle2D>,
    panels: Map<PanelId, PanelState>,
    camQuat: Quat,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val path = Path()
        for (s in strokes) {
            if (s.points.size < 2) continue
            val panelState = s.panelId?.let { panels[it] }
            if (s.panelId != null && (panelState == null || !panelState.visible)) continue
            val firstWorld = if (s.panelId != null && panelState != null) {
                localToWorldOnPanel(panelState.position, s.points.first())
            } else s.points.first()
            val baseDist = firstWorld.length().coerceAtLeast(300f)
            val lw = ((if (s.panelId != null) 7f else 10f) * 1000f / baseDist).coerceIn(3f, 22f)

            path.reset()
            var penDown = false
            for (pt in s.points) {
                val wp = if (s.panelId != null && panelState != null) {
                    localToWorldOnPanel(panelState.position, pt)
                } else pt
                val sp = Camera3D.project(wp, camQuat, w, h)
                if (sp == null) {
                    penDown = false
                    continue
                }
                if (!penDown) {
                    path.moveTo(sp.x, sp.y)
                    penDown = true
                } else {
                    path.lineTo(sp.x, sp.y)
                }
            }

            // 3-pass neon glow matching original SK Vision
            drawPath(
                path = path,
                color = s.color.copy(alpha = 0.25f),
                style = Stroke(width = lw * 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = path,
                color = s.color,
                style = Stroke(width = lw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.9f),
                style = Stroke(width = lw * 0.35f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        for (p in particles) {
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            drawCircle(
                color = p.color.copy(alpha = alpha),
                radius = 7f * (0.6f + 0.4f * alpha),
                center = Offset(p.x, p.y)
            )
        }
    }
}

@Composable
fun HandSkeletonCanvas(
    hands: List<TrackedHand>,
    showSkeleton: Boolean,
    cursorActive: Boolean,
    cursorX: Float,
    cursorY: Float,
    isPinching: Boolean,
    isPointing: Boolean,
    mode: InteractionMode,
    penColor: Color,
    aimedPanelId: PanelId?,
    hoveredRingIndex: Int?,
    dwellProgress: Float,
    palmProgress: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        if (hands.isEmpty()) return@Canvas

        if (showSkeleton) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#001018")
                textSize = 28f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            for (hand in hands) {
                val pts = hand.points
                if (pts.size < 21) continue
                val handSize = hypot(pts[0].first - pts[9].first, pts[0].second - pts[9].second).coerceAtLeast(24f)

                // Translucent palm silhouette
                val palmPath = Path()
                PALM_INDICES.forEachIndexed { idx, i ->
                    val pt = pts[i]
                    if (idx == 0) palmPath.moveTo(pt.first, pt.second) else palmPath.lineTo(pt.first, pt.second)
                }
                palmPath.close()
                drawPath(palmPath, Color(0x2ED2DCFF))

                // Soft glowing bones
                val boneGlow = (handSize * 0.16f).coerceIn(8f, 26f)
                for ((a, b) in HAND_BONES) {
                    val pa = pts[a]
                    val pb = pts[b]
                    drawLine(
                        color = Color(0x4AD2DCFF),
                        start = Offset(pa.first, pa.second),
                        end = Offset(pb.first, pb.second),
                        strokeWidth = boneGlow,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.85f),
                        start = Offset(pa.first, pa.second),
                        end = Offset(pb.first, pb.second),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                }

                // Joint dots
                for (pt in pts) {
                    drawCircle(Color.White, radius = 4.5f, center = Offset(pt.first, pt.second))
                }

                // Left / Right badge below wrist
                if (hand.side == "L" || hand.side == "R") {
                    val bx = pts[0].first
                    val by = pts[0].second + 42f
                    drawCircle(
                        color = if (hand.side == "R") CyanPrism else PlasmaMagenta,
                        radius = 22f,
                        center = Offset(bx, by)
                    )
                    drawContext.canvas.nativeCanvas.drawText(hand.side, bx, by + 10f, textPaint)
                }
            }
        }

        if (cursorActive) {
            val hot = hoveredRingIndex != null || isPinching || aimedPanelId != null
            val cursorColor = when {
                mode == InteractionMode.DRAW -> penColor
                hot -> CyanPrism
                else -> Color.White
            }

            val primaryWrist = hands.firstOrNull()?.points?.firstOrNull()
            if (!isPointing && primaryWrist != null) {
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, cursorColor.copy(alpha = 0.9f)),
                        start = Offset(primaryWrist.first, primaryWrist.second),
                        end = Offset(cursorX, cursorY)
                    ),
                    start = Offset(primaryWrist.first, primaryWrist.second),
                    end = Offset(cursorX, cursorY),
                    strokeWidth = 4.5f,
                    cap = StrokeCap.Round
                )
            }

            val r = if (isPinching) 15f else if (isPointing) 18f else 24f
            if (isPinching) {
                drawCircle(cursorColor.copy(alpha = 0.85f), radius = r, center = Offset(cursorX, cursorY))
            }
            drawCircle(
                color = cursorColor,
                radius = r,
                center = Offset(cursorX, cursorY),
                style = Stroke(width = 4.5f)
            )

            // Dwell click progress ring
            if (dwellProgress > 0.03f) {
                drawArc(
                    color = CyanPrism,
                    startAngle = -90f,
                    sweepAngle = 360f * dwellProgress,
                    useCenter = false,
                    topLeft = Offset(cursorX - 36f, cursorY - 36f),
                    size = Size(72f, 72f),
                    style = Stroke(width = 7f, cap = StrokeCap.Round)
                )
            }

            // Palm open ring progress
            if (palmProgress > 0.05f) {
                val anchor = hands.firstOrNull()?.points?.getOrNull(9)
                if (anchor != null) {
                    val rr = 82f
                    drawArc(
                        color = CyanPrism,
                        startAngle = -90f,
                        sweepAngle = 360f * palmProgress,
                        useCenter = false,
                        topLeft = Offset(anchor.first - rr, anchor.second - rr),
                        size = Size(rr * 2f, rr * 2f),
                        style = Stroke(width = 8f, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}
