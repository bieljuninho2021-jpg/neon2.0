package com.asfaltoneon.game.entities

import com.asfaltoneon.game.engine.Mesh
import com.asfaltoneon.game.engine.MeshBuilder
import com.asfaltoneon.game.physics.AABB
import com.asfaltoneon.game.physics.MathUtil
import com.asfaltoneon.game.physics.SpatialGrid
import com.asfaltoneon.game.physics.Vec3
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class VehicleModel(
    val displayName: String,
    val maxSpeed: Float,
    val accel: Float,
    val turnRate: Float,
    val grip: Float,
    val length: Float,
    val width: Float,
    val height: Float,
    val isMoto: Boolean = false,
    val isBoat: Boolean = false
) {
    MICO_1_0("Mico 1.0", 26f, 15f, 2.5f, 7.5f, 3.6f, 1.75f, 1.45f),
    SABIA("Sabiá", 30f, 16f, 2.3f, 7.0f, 4.4f, 1.82f, 1.42f),
    CORISCO_GT("Corisco GT", 38f, 22f, 2.2f, 5.2f, 4.3f, 1.95f, 1.25f),
    BRUTUS("Brutus", 28f, 13f, 1.9f, 6.8f, 4.9f, 2.10f, 1.85f),
    BALEIA("Baleia", 23f, 10f, 1.7f, 6.2f, 5.2f, 2.15f, 2.25f),
    ZUMBIDO_160("Zumbido 160", 29f, 18f, 3.0f, 7.8f, 2.1f, 0.75f, 1.10f, isMoto = true),
    MARIMBONDO_RR("Marimbondo RR", 41f, 25f, 2.7f, 6.5f, 2.15f, 0.78f, 1.05f, isMoto = true),
    BOTO_220("Boto 220", 32f, 14f, 1.8f, 3.0f, 5.4f, 2.10f, 1.20f, isBoat = true),
    PIRANHA("Piranha", 36f, 20f, 2.8f, 4.0f, 2.7f, 1.10f, 0.90f, isBoat = true)
}

class Vehicle(
    val model: VehicleModel,
    startPos: Vec3,
    var yaw: Float = 0f,
    var paintColor: Vec3 = Vec3(0.85f, 0.15f, 0.25f)
) {
    val pos = Vec3().set(startPos)
    var forwardSpeed = 0f
    var lateralSpeed = 0f
    var rollAngle = 0f
    var pitchAngle = 0f
    var health = 100f
    var hornActive = false

    var mesh: Mesh? = null
        private set

    fun buildMesh() {
        mesh?.release()
        val mb = MeshBuilder()
        val w = model.width
        val h = model.height
        val l = model.length
        val r = paintColor.x; val g = paintColor.y; val b = paintColor.z

        // Lower chassis
        mb.addBox(0f, 0.55f, 0f, w, h * 0.45f, l, r, g, b, 4f)
        // Cabin
        mb.addBox(0f, 0.55f + h * 0.35f, -l * 0.08f, w * 0.84f, h * 0.38f, l * 0.52f, r * 0.85f, g * 0.85f, b * 0.85f, 4f)
        // Windshield & rear glass
        mb.addBox(0f, 0.55f + h * 0.36f, l * 0.19f, w * 0.78f, h * 0.28f, 0.08f, 0.12f, 0.18f, 0.24f, 4f)
        // Headlights
        mb.addBox(-w * 0.32f, 0.55f, l * 0.505f, 0.32f, 0.16f, 0.05f, 1f, 0.96f, 0.82f, 3f)
        mb.addBox(w * 0.32f, 0.55f, l * 0.505f, 0.32f, 0.16f, 0.05f, 1f, 0.96f, 0.82f, 3f)
        // Taillights
        mb.addBox(-w * 0.32f, 0.55f, -l * 0.505f, 0.34f, 0.14f, 0.05f, 1f, 0.12f, 0.12f, 3f)
        mb.addBox(w * 0.32f, 0.55f, -l * 0.505f, 0.34f, 0.14f, 0.05f, 1f, 0.12f, 0.12f, 3f)

        // 4 Wheels
        val wx = w * 0.48f
        val wz = l * 0.32f
        mb.addBox(-wx, 0.30f, wz, 0.24f, 0.60f, 0.60f, 0.08f, 0.08f, 0.09f, 0f)
        mb.addBox(wx, 0.30f, wz, 0.24f, 0.60f, 0.60f, 0.08f, 0.08f, 0.09f, 0f)
        mb.addBox(-wx, 0.30f, -wz, 0.24f, 0.60f, 0.60f, 0.08f, 0.08f, 0.09f, 0f)
        mb.addBox(wx, 0.30f, -wz, 0.24f, 0.60f, 0.60f, 0.08f, 0.08f, 0.09f, 0f)

        mesh = mb.build().also { it.upload() }
    }

    fun repaint(newColor: Vec3) {
        paintColor.set(newColor)
        buildMesh()
    }

    fun update(dt: Float, throttle: Float, brake: Float, steer: Float, handbrake: Boolean, grid: SpatialGrid, wetness: Float = 0f) {
        if (throttle > 0.05f) {
            forwardSpeed += model.accel * throttle * dt
        } else if (brake > 0.05f) {
            if (forwardSpeed > 1f) {
                forwardSpeed -= model.accel * 1.6f * brake * dt
            } else {
                forwardSpeed -= model.accel * 0.65f * brake * dt
            }
        } else {
            // Rolling drag
            forwardSpeed *= (1f - dt * 1.4f).coerceAtLeast(0f)
        }

        forwardSpeed = MathUtil.clamp(forwardSpeed, -model.maxSpeed * 0.35f, model.maxSpeed)

        // Steering decreases at high speed
        val speedFactor = MathUtil.clamp(abs(forwardSpeed) / 8f, 0f, 1f)
        val highSpeedDamp = 1f - 0.45f * (abs(forwardSpeed) / model.maxSpeed)
        val dirSign = if (forwardSpeed >= -0.2f) 1f else -1f
        val turn = steer * model.turnRate * speedFactor * highSpeedDamp * dirSign
        yaw += turn * dt

        // Lateral grip (reduced on handbrake for drift, and ~25% reduced in rain)
        val rainFactor = 1f - 0.25f * wetness
        val grip = (if (handbrake) model.grip * 0.25f else model.grip) * rainFactor
        lateralSpeed += turn * forwardSpeed * 0.18f * dt
        lateralSpeed *= (1f - grip * dt).coerceAtLeast(0f)

        val fx = sin(yaw); val fz = cos(yaw)
        val rx = cos(yaw); val rz = -sin(yaw)

        pos.x += (fx * forwardSpeed + rx * lateralSpeed) * dt
        pos.z += (fz * forwardSpeed + rz * lateralSpeed) * dt

        // Body roll & pitch (boats bob on waves)
        rollAngle = MathUtil.lerp(rollAngle, -steer * speedFactor * 0.08f, dt * 8f)
        pitchAngle = MathUtil.lerp(pitchAngle, (brake - throttle) * 0.04f, dt * 8f)
        if (model.isBoat) {
            pos.y = kotlin.math.sin(pos.x * 0.3f + pos.z * 0.3f) * 0.12f
        }

        // Building collisions
        val candidates = ArrayList<AABB>(8)
        grid.query(pos.x, pos.z, 3.0f, candidates)
        val prevX = pos.x; val prevZ = pos.z
        var hit = false
        for (i in candidates.indices) {
            if (candidates[i].resolveCircleXZ(pos, model.width * 0.55f)) {
                hit = true
            }
        }
        if (hit) {
            val impact = abs(forwardSpeed)
            if (impact > 8f) {
                health = (health - impact * 0.6f).coerceAtLeast(10f)
            }
            forwardSpeed *= -0.25f
            lateralSpeed *= 0.2f
        }
    }
}
