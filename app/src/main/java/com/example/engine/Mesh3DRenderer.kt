package com.example.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.model.Balloon3D
import com.example.model.ObjKind
import com.example.model.Object3D
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private data class Tri3D(val a: Vec3, val b: Vec3, val c: Vec3, val color: Color, val alpha: Float = 1f)
private data class Star3D(val dir: Vec3, val size: Float, val alpha: Float)
private data class Nebula3D(val dir: Vec3, val color: Color)

object Mesh3DRenderer {
    private val sunDir = Vec3(0.45f, 0.85f, 0.55f).normalized()
    private val rng = Random(42)

    private val stars: List<Star3D> = List(700) {
        val u = rng.nextFloat() * 2f - 1f
        val theta = rng.nextFloat() * 2f * PI.toFloat()
        val r = sqrt((1f - u * u).coerceAtLeast(0f))
        Star3D(
            dir = Vec3(r * cos(theta), u, r * sin(theta)) * 8000f,
            size = rng.nextFloat() * 2.1f + 0.7f,
            alpha = rng.nextFloat() * 0.65f + 0.3f
        )
    }

    private val nebulas = listOf(
        Nebula3D(Vec3(0.6f, 0.2f, -1f).normalized() * 8000f, Color(0xFF5EE0FF)),
        Nebula3D(Vec3(-1f, 0.4f, 0.2f).normalized() * 8000f, Color(0xFFBE6EFF)),
        Nebula3D(Vec3(0.2f, -0.3f, 1f).normalized() * 8000f, Color(0xFFFF78AA)),
        Nebula3D(Vec3(0.3f, 1f, 0.2f).normalized() * 8000f, Color(0xFF508CFF))
    )

    // Pre-built meshes for silky-smooth 60fps performance
    private val sphereMesh = buildSphere(100f, 14, 10, Color(0xFF3D7CFF))
    private val moonMesh = buildSphere(22f, 10, 7, Color(0xFFDDDDDD))
    private val ringMesh = buildRing(140f, 205f, 28, Color(0xFFFFC46B), alpha = 0.78f)
    private val rocketMesh = buildRocket()
    private val knotMesh = buildTorusKnot(82f, 24f, 52, 9, Color(0xFFFF4FD8))
    private val crystalMesh = buildCrystal(112f, Color(0xFF5EE0FF))
    private val donutMesh = buildDonut()
    private val balloonBase = buildSphere(58f, 12, 9, Color.White, yStretch = 1.18f)

    fun drawSpaceBackground(scope: DrawScope, camQuat: Quat, timeSec: Float) {
        val w = scope.size.width
        val h = scope.size.height
        scope.drawRect(Color(0xFF03050B))
        val maxDim = maxOf(w, h)
        for (n in nebulas) {
            val p = Camera3D.project(n.dir, camQuat, w, h) ?: continue
            if (p.x < -maxDim * 2f || p.x > maxDim * 3f || p.y < -maxDim * 2f || p.y > maxDim * 3f) continue
            scope.drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(n.color.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(p.x, p.y),
                    radius = maxDim * 0.85f
                )
            )
        }
        for (i in stars.indices) {
            val s = stars[i]
            val p = Camera3D.project(s.dir, camQuat, w, h) ?: continue
            if (p.x < -4f || p.x > w + 4f || p.y < -4f || p.y > h + 4f) continue
            val twinkle = 0.8f + 0.2f * sin(timeSec * 1.8f + i * 0.7f)
            scope.drawCircle(
                color = Color.White.copy(alpha = (s.alpha * twinkle).coerceIn(0f, 1f)),
                radius = s.size,
                center = Offset(p.x, p.y)
            )
        }
    }

    fun drawObjects(scope: DrawScope, objects: List<Object3D>, camQuat: Quat, timeSec: Float) {
        val sorted = objects.sortedByDescending { Camera3D.worldToCamera(it.position, camQuat).lengthSq() }
        for (obj in sorted) {
            drawObject(scope, obj, camQuat, timeSec)
        }
    }

    private fun drawObject(scope: DrawScope, obj: Object3D, camQuat: Quat, timeSec: Float) {
        val qObj = Quat.fromEulerYXZ(obj.rotX, obj.rotY, 0f)
        val tris = when (obj.kind) {
            ObjKind.PLANET -> {
                val list = ArrayList<Tri3D>(sphereMesh.size + ringMesh.size + moonMesh.size)
                list.addAll(sphereMesh)
                list.addAll(ringMesh)
                val moonOff = Vec3(cos(timeSec * 0.8f) * 260f, sin(timeSec * 0.8f) * 40f, sin(timeSec * 0.8f) * 260f)
                for (t in moonMesh) list.add(Tri3D(t.a + moonOff, t.b + moonOff, t.c + moonOff, t.color))
                list
            }
            ObjKind.ROCKET -> {
                val fScale = 0.82f + sin(timeSec * 28f) * 0.18f
                val list = ArrayList<Tri3D>(rocketMesh.size + 12)
                list.addAll(rocketMesh)
                list.addAll(buildFlame(fScale))
                list
            }
            ObjKind.KNOT -> knotMesh
            ObjKind.CRYSTAL -> crystalMesh
            ObjKind.DONUT -> donutMesh
        }
        renderTris(
            scope = scope,
            tris = tris,
            worldPos = obj.position,
            worldQuat = qObj,
            scale = obj.scale,
            camQuat = camQuat,
            doubleSided = obj.kind == ObjKind.PLANET || obj.kind == ObjKind.CRYSTAL
        )
    }

    fun drawBalloons(scope: DrawScope, balloons: List<Balloon3D>, camQuat: Quat) {
        val sorted = balloons.sortedByDescending { Camera3D.worldToCamera(it.position, camQuat).lengthSq() }
        val w = scope.size.width
        val h = scope.size.height
        for (b in sorted) {
            // Draw waving string first
            val s0 = Camera3D.project(b.position + Vec3(0f, -68f, 0f), camQuat, w, h)
            val s1 = Camera3D.project(b.position + Vec3(10f * sin(b.life * 3f + b.phase), -135f, 0f), camQuat, w, h)
            val s2 = Camera3D.project(b.position + Vec3(-12f * sin(b.life * 2.5f + b.phase), -205f, 0f), camQuat, w, h)
            if (s0 != null && s1 != null && s2 != null) {
                val path = Path().apply {
                    moveTo(s0.x, s0.y)
                    quadraticTo(s1.x, s1.y, s2.x, s2.y)
                }
                scope.drawPath(path, Color.White.copy(alpha = 0.72f), style = Stroke(width = 2.2f, cap = StrokeCap.Round))
            }
            val tinted = balloonBase.map { it.copy(color = b.color) }
            renderTris(
                scope = scope,
                tris = tinted,
                worldPos = b.position,
                worldQuat = Quat.IDENTITY,
                scale = 1f,
                camQuat = camQuat,
                doubleSided = false
            )
            // Specular highlight dot
            val spec = Camera3D.project(b.position + Vec3(-18f, 24f, 45f), camQuat, w, h)
            if (spec != null) {
                scope.drawCircle(
                    color = Color.White.copy(alpha = 0.45f),
                    radius = (11f * spec.scale).coerceIn(3f, 22f),
                    center = Offset(spec.x, spec.y)
                )
            }
        }
    }

    fun hitTestObject(
        objects: List<Object3D>,
        screenX: Float,
        screenY: Float,
        camQuat: Quat,
        width: Float,
        height: Float
    ): Object3D? {
        var best: Object3D? = null
        var bestDepth = Float.MAX_VALUE
        for (obj in objects) {
            val p = Camera3D.project(obj.position, camQuat, width, height) ?: continue
            val hitRadius = (135f * obj.scale * p.scale).coerceIn(48f, 240f)
            val dx = screenX - p.x
            val dy = screenY - p.y
            if (dx * dx + dy * dy <= hitRadius * hitRadius && p.depth < bestDepth) {
                bestDepth = p.depth
                best = obj
            }
        }
        return best
    }

    private fun renderTris(
        scope: DrawScope,
        tris: List<Tri3D>,
        worldPos: Vec3,
        worldQuat: Quat,
        scale: Float,
        camQuat: Quat,
        doubleSided: Boolean
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val invCam = camQuat.conjugate()

        data class DrawableTri(
            val p0: ProjectedPoint,
            val p1: ProjectedPoint,
            val p2: ProjectedPoint,
            val avgDepth: Float,
            val shadeColor: Color
        )

        val drawList = ArrayList<DrawableTri>(tris.size)
        for (tri in tris) {
            val wa = worldPos + (tri.a * scale).rotateBy(worldQuat)
            val wb = worldPos + (tri.b * scale).rotateBy(worldQuat)
            val wc = worldPos + (tri.c * scale).rotateBy(worldQuat)

            val normal = (wb - wa).cross(wc - wa).normalized()
            val viewDir = (-wa).normalized()
            val facing = normal.dot(viewDir)
            if (!doubleSided && facing < -0.05f) continue

            val ca = wa.rotateBy(invCam)
            val cb = wb.rotateBy(invCam)
            val cc = wc.rotateBy(invCam)
            val avgZ = -(ca.z + cb.z + cc.z) / 3f
            if (avgZ <= 20f) continue

            val pa = Camera3D.project(wa, camQuat, w, h) ?: continue
            val pb = Camera3D.project(wb, camQuat, w, h) ?: continue
            val pc = Camera3D.project(wc, camQuat, w, h) ?: continue

            val nLight = if (facing < 0f && doubleSided) -normal else normal
            val diff = nLight.dot(sunDir).coerceIn(0f, 1f)
            val hemi = 0.36f + 0.14f * nLight.y
            val light = (hemi + diff * 0.65f).coerceIn(0.25f, 1.15f)
            val shaded = Color(
                red = (tri.color.red * light).coerceIn(0f, 1f),
                green = (tri.color.green * light).coerceIn(0f, 1f),
                blue = (tri.color.blue * light).coerceIn(0f, 1f),
                alpha = tri.alpha
            )
            drawList.add(DrawableTri(pa, pb, pc, avgZ, shaded))
        }

        drawList.sortByDescending { it.avgDepth }
        val path = Path()
        for (dt in drawList) {
            path.reset()
            path.moveTo(dt.p0.x, dt.p0.y)
            path.lineTo(dt.p1.x, dt.p1.y)
            path.lineTo(dt.p2.x, dt.p2.y)
            path.close()
            scope.drawPath(path, dt.shadeColor)
            scope.drawPath(
                path,
                dt.shadeColor.copy(alpha = (dt.shadeColor.alpha * 0.45f).coerceIn(0f, 1f)),
                style = Stroke(width = 0.8f, join = StrokeJoin.Round)
            )
        }
    }

    private fun buildSphere(
        radius: Float,
        slices: Int,
        stacks: Int,
        color: Color,
        yStretch: Float = 1f
    ): List<Tri3D> {
        val list = ArrayList<Tri3D>()
        for (i in 0 until stacks) {
            val phi1 = -PI / 2.0 + PI * i / stacks
            val phi2 = -PI / 2.0 + PI * (i + 1) / stacks
            for (j in 0 until slices) {
                val th1 = 2.0 * PI * j / slices
                val th2 = 2.0 * PI * (j + 1) / slices
                val p00 = Vec3(
                    (radius * cos(phi1) * cos(th1)).toFloat(),
                    (radius * sin(phi1) * yStretch).toFloat(),
                    (radius * cos(phi1) * sin(th1)).toFloat()
                )
                val p10 = Vec3(
                    (radius * cos(phi2) * cos(th1)).toFloat(),
                    (radius * sin(phi2) * yStretch).toFloat(),
                    (radius * cos(phi2) * sin(th1)).toFloat()
                )
                val p11 = Vec3(
                    (radius * cos(phi2) * cos(th2)).toFloat(),
                    (radius * sin(phi2) * yStretch).toFloat(),
                    (radius * cos(phi2) * sin(th2)).toFloat()
                )
                val p01 = Vec3(
                    (radius * cos(phi1) * cos(th2)).toFloat(),
                    (radius * sin(phi1) * yStretch).toFloat(),
                    (radius * cos(phi1) * sin(th2)).toFloat()
                )
                list.add(Tri3D(p00, p01, p11, color))
                list.add(Tri3D(p00, p11, p10, color))
            }
        }
        return list
    }

    private fun buildRing(innerR: Float, outerR: Float, segs: Int, color: Color, alpha: Float): List<Tri3D> {
        val list = ArrayList<Tri3D>()
        val tilt = Quat.fromAxisAngle(Vec3.RIGHT, 0.36f)
        for (i in 0 until segs) {
            val a1 = 2.0 * PI * i / segs
            val a2 = 2.0 * PI * (i + 1) / segs
            val i1 = Vec3((innerR * cos(a1)).toFloat(), 0f, (innerR * sin(a1)).toFloat()).rotateBy(tilt)
            val o1 = Vec3((outerR * cos(a1)).toFloat(), 0f, (outerR * sin(a1)).toFloat()).rotateBy(tilt)
            val o2 = Vec3((outerR * cos(a2)).toFloat(), 0f, (outerR * sin(a2)).toFloat()).rotateBy(tilt)
            val i2 = Vec3((innerR * cos(a2)).toFloat(), 0f, (innerR * sin(a2)).toFloat()).rotateBy(tilt)
            list.add(Tri3D(i1, o1, o2, color, alpha))
            list.add(Tri3D(i1, o2, i2, color, alpha))
        }
        return list
    }

    private fun buildRocket(): List<Tri3D> {
        val list = ArrayList<Tri3D>()
        val bodyCol = Color(0xFFF2F4F8)
        val redCol = Color(0xFFFF3B4E)
        val winCol = Color(0xFF5EE0FF)
        val segs = 12
        val r = 42f
        val y0 = -95f
        val y1 = 95f
        // Body cylinder
        for (i in 0 until segs) {
            val a1 = 2.0 * PI * i / segs
            val a2 = 2.0 * PI * (i + 1) / segs
            val b1 = Vec3((r * cos(a1)).toFloat(), y0, (r * sin(a1)).toFloat())
            val b2 = Vec3((r * cos(a2)).toFloat(), y0, (r * sin(a2)).toFloat())
            val t2 = Vec3((r * cos(a2)).toFloat(), y1, (r * sin(a2)).toFloat())
            val t1 = Vec3((r * cos(a1)).toFloat(), y1, (r * sin(a1)).toFloat())
            list.add(Tri3D(b1, b2, t2, bodyCol))
            list.add(Tri3D(b1, t2, t1, bodyCol))
            // Nose cone
            val apex = Vec3(0f, 185f, 0f)
            list.add(Tri3D(t1, t2, apex, redCol))
        }
        // 3 fins
        for (k in 0 until 3) {
            val a = (k * 2.0 * PI / 3.0).toFloat()
            val rot = Quat.fromAxisAngle(Vec3.UP, a)
            val p0 = Vec3(0f, -25f, 38f).rotateBy(rot)
            val p1 = Vec3(0f, -95f, 38f).rotateBy(rot)
            val p2 = Vec3(0f, -108f, 88f).rotateBy(rot)
            list.add(Tri3D(p0, p1, p2, redCol))
            list.add(Tri3D(p0, p2, p1, redCol))
        }
        // Porthole window
        val winCenter = Vec3(0f, 38f, 39f)
        for (i in 0 until 8) {
            val a1 = 2.0 * PI * i / 8
            val a2 = 2.0 * PI * (i + 1) / 8
            val p1 = winCenter + Vec3((18f * cos(a1)).toFloat(), (18f * sin(a1)).toFloat(), 6f)
            val p2 = winCenter + Vec3((18f * cos(a2)).toFloat(), (18f * sin(a2)).toFloat(), 6f)
            list.add(Tri3D(winCenter + Vec3(0f, 0f, 10f), p1, p2, winCol))
        }
        return list
    }

    private fun buildFlame(scaleY: Float): List<Tri3D> {
        val list = ArrayList<Tri3D>()
        val tip = Vec3(0f, -95f - 85f * scaleY, 0f)
        val segs = 8
        for (i in 0 until segs) {
            val a1 = 2.0 * PI * i / segs
            val a2 = 2.0 * PI * (i + 1) / segs
            val p1 = Vec3((26f * cos(a1)).toFloat(), -95f, (26f * sin(a1)).toFloat())
            val p2 = Vec3((26f * cos(a2)).toFloat(), -95f, (26f * sin(a2)).toFloat())
            list.add(Tri3D(p2, p1, tip, Color(0xFFFFA531)))
        }
        return list
    }

    private fun buildTorusKnot(R: Float, tube: Float, uSegs: Int, vSegs: Int, color: Color): List<Tri3D> {
        fun knotPt(t: Float): Vec3 {
            val p = 2f
            val q = 3f
            val r = (2f + cos(q * t)) * (R * 0.42f)
            return Vec3(r * cos(p * t), r * sin(p * t), (R * 0.42f) * sin(q * t))
        }

        val list = ArrayList<Tri3D>()
        val rings = List(uSegs) { i ->
            val t = (2.0 * PI * i / uSegs).toFloat()
            val c = knotPt(t)
            val next = knotPt(t + 0.05f)
            val tangent = (next - c).normalized()
            val ref = if (kotlin.math.abs(tangent.y) > 0.9f) Vec3.RIGHT else Vec3.UP
            val n = tangent.cross(ref).normalized()
            val b = tangent.cross(n).normalized()
            List(vSegs) { j ->
                val a = (2.0 * PI * j / vSegs).toFloat()
                c + (n * cos(a) + b * sin(a)) * tube
            }
        }
        for (i in 0 until uSegs) {
            val ni = (i + 1) % uSegs
            for (j in 0 until vSegs) {
                val nj = (j + 1) % vSegs
                list.add(Tri3D(rings[i][j], rings[ni][j], rings[ni][nj], color))
                list.add(Tri3D(rings[i][j], rings[ni][nj], rings[i][nj], color))
            }
        }
        return list
    }

    private fun buildCrystal(radius: Float, color: Color): List<Tri3D> {
        val phi = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
        val raw = listOf(
            Vec3(-1f, phi, 0f), Vec3(1f, phi, 0f), Vec3(-1f, -phi, 0f), Vec3(1f, -phi, 0f),
            Vec3(0f, -1f, phi), Vec3(0f, 1f, phi), Vec3(0f, -1f, -phi), Vec3(0f, 1f, -phi),
            Vec3(phi, 0f, -1f), Vec3(phi, 0f, 1f), Vec3(-phi, 0f, -1f), Vec3(-phi, 0f, 1f)
        ).map { it.normalized() * radius }
        val faces = listOf(
            Triple(0, 11, 5), Triple(0, 5, 1), Triple(0, 1, 7), Triple(0, 7, 10), Triple(0, 10, 11),
            Triple(1, 5, 9), Triple(5, 11, 4), Triple(11, 10, 2), Triple(10, 7, 6), Triple(7, 1, 8),
            Triple(3, 9, 4), Triple(3, 4, 2), Triple(3, 2, 6), Triple(3, 6, 8), Triple(3, 8, 9),
            Triple(4, 9, 5), Triple(2, 4, 11), Triple(6, 2, 10), Triple(8, 6, 7), Triple(9, 8, 1)
        )
        return faces.map { (a, b, c) -> Tri3D(raw[a], raw[b], raw[c], color, alpha = 0.86f) }
    }

    private fun buildDonut(): List<Tri3D> {
        val list = ArrayList<Tri3D>()
        val dough = Color(0xFFC98A4B)
        val icing = Color(0xFFFF7EB8)
        val uSegs = 22
        val vSegs = 10
        val R = 86f
        val r = 42f
        for (i in 0 until uSegs) {
            val u1 = (2.0 * PI * i / uSegs).toFloat()
            val u2 = (2.0 * PI * (i + 1) / uSegs).toFloat()
            for (j in 0 until vSegs) {
                val v1 = (2.0 * PI * j / vSegs).toFloat()
                val v2 = (2.0 * PI * (j + 1) / vSegs).toFloat()
                fun pt(u: Float, v: Float): Vec3 {
                    val rr = R + r * cos(v)
                    return Vec3(rr * cos(u), rr * sin(u), r * sin(v))
                }
                val col = if (sin((v1 + v2) * 0.5f) > 0.08f) icing else dough
                list.add(Tri3D(pt(u1, v1), pt(u2, v1), pt(u2, v2), col))
                list.add(Tri3D(pt(u1, v1), pt(u2, v2), pt(u1, v2), col))
            }
        }
        return list
    }
}
