package com.asfaltoneon.game.systems

import com.asfaltoneon.game.physics.MathUtil
import com.asfaltoneon.game.physics.Vec3
import kotlin.math.cos
import kotlin.math.sin

data class LightingState(
    val sunDir: Vec3 = Vec3(0.4f, 0.8f, 0.4f),
    val sunColor: Vec3 = Vec3(1f, 0.96f, 0.9f),
    var sunIntensity: Float = 1.2f,
    val skyTop: Vec3 = Vec3(0.18f, 0.48f, 0.85f),
    val skyHorizon: Vec3 = Vec3(0.66f, 0.83f, 1.0f),
    val ambientColor: Vec3 = Vec3(0.35f, 0.38f, 0.45f),
    val fogColor: Vec3 = Vec3(0.66f, 0.83f, 1.0f),
    var fogDensity: Float = 0.0022f,
    var nightFactor: Float = 0f
)

class DayNightSystem {
    var timeOfDayHours: Float = 17.5f // Start near golden hour / dusk transition
    var fogEnabled: Boolean = true
    val state = LightingState()

    private data class Keyframe(
        val hour: Float,
        val lightCol: Vec3,
        val lightInt: Float,
        val skyTop: Vec3,
        val skyHorizon: Vec3,
        val ambient: Vec3,
        val nightFactor: Float
    )

    private fun hex(rgb: Int): Vec3 = Vec3(
        ((rgb shr 16) and 0xFF) / 255f,
        ((rgb shr 8) and 0xFF) / 255f,
        (rgb and 0xFF) / 255f
    )

    private val keyframes = listOf(
        Keyframe(5.0f, hex(0x1B2345), 0.05f, hex(0x1B2345), hex(0x5A3D5C), Vec3(0.12f, 0.14f, 0.24f), 0.85f),
        Keyframe(6.5f, hex(0xFF8A3D), 0.70f, hex(0x4A6FB0), hex(0xFFA25C), Vec3(0.32f, 0.28f, 0.32f), 0.15f),
        Keyframe(12.0f, hex(0xFFF6E5), 1.30f, hex(0x2F7BD8), hex(0xA9D3FF), Vec3(0.42f, 0.45f, 0.52f), 0.0f),
        Keyframe(17.75f, hex(0xFFB14A), 1.00f, hex(0x5B4B9A), hex(0xFF9E5E), Vec3(0.34f, 0.28f, 0.36f), 0.15f),
        Keyframe(19.0f, hex(0xB0608A), 0.25f, hex(0x24205A), hex(0x8A4A8F), Vec3(0.20f, 0.16f, 0.28f), 0.65f),
        Keyframe(22.0f, hex(0x7F9CFF), 0.15f, hex(0x070B1A), hex(0x2A1E3F), Vec3(0.10f, 0.12f, 0.22f), 1.0f)
    )

    fun update(dt: Float) {
        // 24h = 16 real minutes (960s)
        timeOfDayHours = (timeOfDayHours + dt * (24f / 960f)) % 24f
        if (timeOfDayHours < 0f) timeOfDayHours += 24f
        evaluate()
    }

    fun setHour(hour: Float) {
        timeOfDayHours = ((hour % 24f) + 24f) % 24f
        evaluate()
    }

    fun formattedClock(): String {
        val h = timeOfDayHours.toInt() % 24
        val m = ((timeOfDayHours - h) * 60f).toInt().coerceIn(0, 59)
        return "%02d:%02d".format(h, m)
    }

    private fun evaluate() {
        val h = timeOfDayHours
        var k0 = keyframes.last()
        var k1 = keyframes.first()
        var t = 0f

        if (h < keyframes.first().hour || h >= keyframes.last().hour) {
            k0 = keyframes.last()
            k1 = keyframes.first()
            val span = (24f - k0.hour) + k1.hour
            val elapsed = if (h >= k0.hour) h - k0.hour else (24f - k0.hour) + h
            t = elapsed / span
        } else {
            for (i in 0 until keyframes.size - 1) {
                if (h >= keyframes[i].hour && h < keyframes[i + 1].hour) {
                    k0 = keyframes[i]
                    k1 = keyframes[i + 1]
                    t = (h - k0.hour) / (k1.hour - k0.hour)
                    break
                }
            }
        }

        val s = MathUtil.smoothStep(t)
        lerpVec(state.sunColor, k0.lightCol, k1.lightCol, s)
        state.sunIntensity = MathUtil.lerp(k0.lightInt, k1.lightInt, s)
        lerpVec(state.skyTop, k0.skyTop, k1.skyTop, s)
        lerpVec(state.skyHorizon, k0.skyHorizon, k1.skyHorizon, s)
        lerpVec(state.ambientColor, k0.ambient, k1.ambient, s)
        state.fogColor.set(state.skyHorizon)
        state.nightFactor = MathUtil.lerp(k0.nightFactor, k1.nightFactor, s)
        state.fogDensity = if (fogEnabled) MathUtil.lerp(0.0020f, 0.0038f, state.nightFactor) else 0.0f

        // Sun/moon arc
        val angle = ((h - 6f) / 24f) * (2f * Math.PI.toFloat())
        val elev = sin(angle)
        val sunY = if (elev >= -0.05f) elev.coerceAtLeast(0.12f) else (-elev).coerceAtLeast(0.18f)
        state.sunDir.set(cos(angle) * 0.75f, sunY, 0.45f).normalized()
    }

    private fun lerpVec(out: Vec3, a: Vec3, b: Vec3, t: Float) {
        out.x = MathUtil.lerp(a.x, b.x, t)
        out.y = MathUtil.lerp(a.y, b.y, t)
        out.z = MathUtil.lerp(a.z, b.z, t)
    }
}
