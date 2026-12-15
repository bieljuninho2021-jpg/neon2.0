package com.asfaltoneon.game.physics

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx; y = ny; z = nz
        return this
    }

    fun set(other: Vec3): Vec3 {
        x = other.x; y = other.y; z = other.z
        return this
    }

    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun lengthSq(): Float = x * x + y * y + z * z
    fun distanceTo(other: Vec3): Float {
        val dx = x - other.x
        val dy = y - other.y
        val dz = z - other.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-5f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, 0f)
    }

    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
}

object MathUtil {
    fun clamp(v: Float, min: Float, max: Float): Float = if (v < min) min else if (v > max) max else v
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    fun lerpAngle(a: Float, b: Float, t: Float): Float {
        var diff = (b - a) % (2f * Math.PI.toFloat())
        if (diff > Math.PI.toFloat()) diff -= 2f * Math.PI.toFloat()
        if (diff < -Math.PI.toFloat()) diff += 2f * Math.PI.toFloat()
        return a + diff * t
    }

    fun smoothStep(t: Float): Float {
        val c = clamp(t, 0f, 1f)
        return c * c * (3f - 2f * c)
    }
}

class Mat4 {
    val m = FloatArray(16)

    init {
        identity()
    }

    fun identity(): Mat4 {
        for (i in 0..15) m[i] = 0f
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
        return this
    }

    fun setPerspective(fovDeg: Float, aspect: Float, near: Float, far: Float): Mat4 {
        val f = 1f / kotlin.math.tan(Math.toRadians(fovDeg.toDouble()) / 2.0).toFloat()
        for (i in 0..15) m[i] = 0f
        m[0] = f / aspect
        m[5] = f
        m[10] = (far + near) / (near - far)
        m[11] = -1f
        m[14] = (2f * far * near) / (near - far)
        return this
    }

    fun setOrtho(left: Float, right: Float, bottom: Float, top: Float, near: Float, far: Float): Mat4 {
        for (i in 0..15) m[i] = 0f
        m[0] = 2f / (right - left)
        m[5] = 2f / (top - bottom)
        m[10] = -2f / (far - near)
        m[12] = -(right + left) / (right - left)
        m[13] = -(top + bottom) / (top - bottom)
        m[14] = -(far + near) / (far - near)
        m[15] = 1f
        return this
    }

    fun setLookAt(eye: Vec3, center: Vec3, up: Vec3): Mat4 {
        var fx = center.x - eye.x
        var fy = center.y - eye.y
        var fz = center.z - eye.z
        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-5f)
        fx /= fLen; fy /= fLen; fz /= fLen

        var sx = fy * up.z - fz * up.y
        var sy = fz * up.x - fx * up.z
        var sz = fx * up.y - fy * up.x
        val sLen = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-5f)
        sx /= sLen; sy /= sLen; sz /= sLen

        val ux = sy * fz - sz * fy
        val uy = sz * fx - sx * fz
        val uz = sx * fy - sy * fx

        m[0] = sx; m[4] = sy; m[8] = sz; m[12] = -(sx * eye.x + sy * eye.y + sz * eye.z)
        m[1] = ux; m[5] = uy; m[9] = uz; m[13] = -(ux * eye.x + uy * eye.y + uz * eye.z)
        m[2] = -fx; m[6] = -fy; m[10] = -fz; m[14] = (fx * eye.x + fy * eye.y + fz * eye.z)
        m[3] = 0f; m[7] = 0f; m[11] = 0f; m[15] = 1f
        return this
    }

    fun setTRS(x: Float, y: Float, z: Float, yawRad: Float, pitchRad: Float = 0f, rollRad: Float = 0f, sx: Float = 1f, sy: Float = 1f, sz: Float = 1f): Mat4 {
        val cy = cos(yawRad); val syaw = sin(yawRad)
        val cp = cos(pitchRad); val sp = sin(pitchRad)
        val cr = cos(rollRad); val sr = sin(rollRad)

        // Y * X * Z rotation
        val r00 = cy * cr + syaw * sp * sr
        val r01 = sr * cp
        val r02 = -syaw * cr + cy * sp * sr

        val r10 = -cy * sr + syaw * sp * cr
        val r11 = cr * cp
        val r12 = sr * syaw + cy * sp * cr

        val r20 = syaw * cp
        val r21 = -sp
        val r22 = cy * cp

        m[0] = r00 * sx; m[4] = r10 * sy; m[8] = r20 * sz; m[12] = x
        m[1] = r01 * sx; m[5] = r11 * sy; m[9] = r21 * sz; m[13] = y
        m[2] = r02 * sx; m[6] = r12 * sy; m[10] = r22 * sz; m[14] = z
        m[3] = 0f; m[7] = 0f; m[11] = 0f; m[15] = 1f
        return this
    }

    fun multiply(a: Mat4, b: Mat4): Mat4 {
        val am = a.m
        val bm = b.m
        for (col in 0..3) {
            val c4 = col * 4
            val b0 = bm[c4]
            val b1 = bm[c4 + 1]
            val b2 = bm[c4 + 2]
            val b3 = bm[c4 + 3]
            m[c4] = am[0] * b0 + am[4] * b1 + am[8] * b2 + am[12] * b3
            m[c4 + 1] = am[1] * b0 + am[5] * b1 + am[9] * b2 + am[13] * b3
            m[c4 + 2] = am[2] * b0 + am[6] * b1 + am[10] * b2 + am[14] * b3
            m[c4 + 3] = am[3] * b0 + am[7] * b1 + am[11] * b2 + am[15] * b3
        }
        return this
    }
}
