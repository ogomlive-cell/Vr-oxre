package com.example.engine

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)

    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )

    fun lengthSq(): Float = x * x + y * y + z * z
    fun length(): Float = sqrt(lengthSq())

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, -1f)
    }

    fun rotateAxisAngle(axis: Vec3, angleRad: Float): Vec3 {
        val k = axis.normalized()
        val c = cos(angleRad)
        val s = sin(angleRad)
        return this * c + k.cross(this) * s + k * (k.dot(this) * (1f - c))
    }

    fun rotateBy(q: Quat): Vec3 {
        val u = Vec3(q.x, q.y, q.z)
        val t = u.cross(this) * 2f
        return this + t * q.w + u.cross(t)
    }

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)
        val FORWARD = Vec3(0f, 0f, -1f)
        val RIGHT = Vec3(1f, 0f, 0f)
    }
}

data class Quat(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val w: Float = 1f
) {
    fun normalized(): Quat {
        val len = sqrt(x * x + y * y + z * z + w * w)
        return if (len > 1e-6f) Quat(x / len, y / len, z / len, w / len) else IDENTITY
    }

    fun conjugate(): Quat = Quat(-x, -y, -z, w)

    operator fun times(o: Quat): Quat = Quat(
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w,
        w * o.w - x * o.x - y * o.y - z * o.z
    )

    fun dot(o: Quat): Float = x * o.x + y * o.y + z * o.z + w * o.w

    fun angleTo(o: Quat): Float {
        val d = abs(dot(o)).coerceIn(0f, 1f)
        return 2f * acos(d)
    }

    fun slerp(target: Quat, t: Float): Quat {
        var bx = target.x
        var by = target.y
        var bz = target.z
        var bw = target.w
        var cosHalf = dot(target)
        if (cosHalf < 0f) {
            cosHalf = -cosHalf
            bx = -bx; by = -by; bz = -bz; bw = -bw
        }
        if (cosHalf > 0.9995f) {
            return Quat(
                x + t * (bx - x),
                y + t * (by - y),
                z + t * (bz - z),
                w + t * (bw - w)
            ).normalized()
        }
        val halfTheta = acos(cosHalf.coerceIn(-1f, 1f))
        val sinHalf = sqrt((1f - cosHalf * cosHalf).coerceAtLeast(1e-6f))
        val ratioA = sin((1f - t) * halfTheta) / sinHalf
        val ratioB = sin(t * halfTheta) / sinHalf
        return Quat(
            x * ratioA + bx * ratioB,
            y * ratioA + by * ratioB,
            z * ratioA + bz * ratioB,
            w * ratioA + bw * ratioB
        ).normalized()
    }

    companion object {
        val IDENTITY = Quat(0f, 0f, 0f, 1f)

        fun fromAxisAngle(axis: Vec3, angleRad: Float): Quat {
            val half = angleRad * 0.5f
            val s = sin(half)
            val a = axis.normalized()
            return Quat(a.x * s, a.y * s, a.z * s, cos(half)).normalized()
        }

        fun fromEulerYXZ(pitchX: Float, yawY: Float, rollZ: Float): Quat {
            val qy = fromAxisAngle(Vec3.UP, yawY)
            val qx = fromAxisAngle(Vec3.RIGHT, pitchX)
            val qz = fromAxisAngle(Vec3(0f, 0f, 1f), rollZ)
            return (qy * qx * qz).normalized()
        }

        fun lookAtOrigin(position: Vec3): Quat {
            // Panel +Z faces toward origin (0,0,0)
            val zAxis = (-position).normalized()
            val worldUp = if (abs(zAxis.y) > 0.98f) Vec3(0f, 0f, 1f) else Vec3.UP
            val xAxis = worldUp.cross(zAxis).normalized()
            val yAxis = zAxis.cross(xAxis).normalized()
            return fromBasis(xAxis, yAxis, zAxis)
        }

        fun fromBasis(xAxis: Vec3, yAxis: Vec3, zAxis: Vec3): Quat {
            val m00 = xAxis.x; val m01 = yAxis.x; val m02 = zAxis.x
            val m10 = xAxis.y; val m11 = yAxis.y; val m12 = zAxis.y
            val m20 = xAxis.z; val m21 = yAxis.z; val m22 = zAxis.z
            val trace = m00 + m11 + m22
            return if (trace > 0f) {
                val s = sqrt(trace + 1f) * 2f
                Quat((m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, 0.25f * s)
            } else if (m00 > m11 && m00 > m22) {
                val s = sqrt(1f + m00 - m11 - m22) * 2f
                Quat(0.25f * s, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s)
            } else if (m11 > m22) {
                val s = sqrt(1f + m11 - m00 - m22) * 2f
                Quat((m01 + m10) / s, 0.25f * s, (m12 + m21) / s, (m02 - m20) / s)
            } else {
                val s = sqrt(1f + m22 - m00 - m11) * 2f
                Quat((m02 + m20) / s, (m12 + m21) / s, 0.25f * s, (m10 - m01) / s)
            }.normalized()
        }
    }
}

data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val depth: Float, // positive = in front of camera
    val scale: Float
)

object Camera3D {
    const val FOV_DEG = 66f

    fun focalLength(screenHeight: Float): Float {
        val halfFovRad = Math.toRadians((FOV_DEG * 0.5f).toDouble()).toFloat()
        return (screenHeight * 0.5f) / tan(halfFovRad)
    }

    fun forward(camQuat: Quat): Vec3 = Vec3.FORWARD.rotateBy(camQuat).normalized()

    fun flatForward(camQuat: Quat): Vec3 {
        val f = forward(camQuat)
        return Vec3(f.x, f.y * 0.45f, f.z).normalized()
    }

    fun yawOf(dir: Vec3): Float = atan2(-dir.x, -dir.z)

    fun worldToCamera(world: Vec3, camQuat: Quat): Vec3 = world.rotateBy(camQuat.conjugate())

    fun project(world: Vec3, camQuat: Quat, width: Float, height: Float): ProjectedPoint? {
        val c = worldToCamera(world, camQuat)
        val depth = -c.z
        if (depth <= 10f) return null
        val f = focalLength(height)
        val scale = f / depth
        val sx = width * 0.5f + c.x * scale
        val sy = height * 0.5f - c.y * scale
        if (!sx.isFinite() || !sy.isFinite()) return null
        return ProjectedPoint(sx, sy, depth, scale)
    }

    fun rayDir(screenX: Float, screenY: Float, camQuat: Quat, width: Float, height: Float): Vec3 {
        val f = focalLength(height)
        val cx = screenX - width * 0.5f
        val cy = -(screenY - height * 0.5f)
        val camRay = Vec3(cx, cy, -f).normalized()
        return camRay.rotateBy(camQuat).normalized()
    }
}

fun pointInQuad(
    px: Float,
    py: Float,
    q0: Pair<Float, Float>,
    q1: Pair<Float, Float>,
    q2: Pair<Float, Float>,
    q3: Pair<Float, Float>
): Boolean {
    val pts = arrayOf(q0, q1, q2, q3)
    var sign = 0f
    for (i in 0 until 4) {
        val a = pts[i]
        val b = pts[(i + 1) % 4]
        val cross = (b.first - a.first) * (py - a.second) - (b.second - a.second) * (px - a.first)
        if (abs(cross) > 1e-4f) {
            val s = if (cross > 0f) 1f else -1f
            if (sign == 0f) sign = s else if (sign != s) return false
        }
    }
    return true
}

fun intersectPanelLocal(
    panelPos: Vec3,
    screenX: Float,
    screenY: Float,
    camQuat: Quat,
    width: Float,
    height: Float
): Vec3? {
    val ray = Camera3D.rayDir(screenX, screenY, camQuat, width, height)
    val panelQuat = Quat.lookAtOrigin(panelPos)
    val normal = Vec3(0f, 0f, 1f).rotateBy(panelQuat)
    val den = normal.dot(ray)
    if (abs(den) < 1e-4f) return null
    val t = normal.dot(panelPos) / den
    if (t <= 0f) return null
    val hitWorld = ray * t
    val local = (hitWorld - panelPos).rotateBy(panelQuat.conjugate())
    return Vec3(local.x, local.y, 4f)
}

fun localToWorldOnPanel(panelPos: Vec3, local: Vec3): Vec3 {
    val panelQuat = Quat.lookAtOrigin(panelPos)
    return panelPos + local.rotateBy(panelQuat)
}
