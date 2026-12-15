package com.asfaltoneon.game.systems

import com.asfaltoneon.game.engine.Mesh
import com.asfaltoneon.game.engine.MeshBuilder
import com.asfaltoneon.game.entities.Vehicle
import com.asfaltoneon.game.entities.VehicleModel
import com.asfaltoneon.game.physics.SpatialGrid
import com.asfaltoneon.game.physics.Vec3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class PoliceUnit(val vehicle: Vehicle, var shootCooldown: Float = 0f)

class PoliceSystem {
    var wantedLevel: Int = 0
        private set
    var heat: Float = 0f
    var escapeTimer: Float = 0f
    var giroflexPhase: Float = 0f

    val units = ArrayList<PoliceUnit>()
    var heliPos: Vec3? = null
    var heliYaw: Float = 0f
    lateinit var heliMesh: Mesh
        private set

    private val rng = Random(911)

    fun buildMeshes() {
        val mb = MeshBuilder()
        // Helicopter fuselage
        mb.addBox(0f, 0f, 0f, 1.8f, 1.4f, 4.2f, 0.12f, 0.14f, 0.20f, 4f)
        // Tail boom
        mb.addBox(0f, 0.2f, -3.2f, 0.4f, 0.4f, 2.6f, 0.12f, 0.14f, 0.20f, 4f)
        // Main rotor
        mb.addBox(0f, 0.9f, 0f, 6.0f, 0.08f, 0.25f, 0.2f, 0.2f, 0.2f, 0f)
        // Searchlight
        mb.addBox(0f, -0.8f, 1.2f, 0.4f, 0.4f, 0.4f, 1f, 0.95f, 0.8f, 3f)
        heliMesh = mb.build().also { it.upload() }
    }

    fun setWantedLevel(level: Int) {
        wantedLevel = level.coerceIn(0, 5)
        if (wantedLevel == 0) {
            heat = 0f
            escapeTimer = 0f
            units.clear()
            heliPos = null
        } else {
            escapeTimer = 25f + wantedLevel * 6f
        }
    }

    fun addHeat(amount: Float) {
        heat += amount
        val target = when {
            heat >= 100f -> 5
            heat >= 70f -> 4
            heat >= 45f -> 3
            heat >= 25f -> 2
            heat >= 10f -> 1
            else -> 0
        }
        if (target > wantedLevel) setWantedLevel(target)
    }

    fun update(dt: Float, playerPos: Vec3, grid: SpatialGrid, onPlayerHit: (Float) -> Unit) {
        giroflexPhase += dt * 10f
        if (wantedLevel == 0) return

        val desiredUnits = when (wantedLevel) {
            1 -> 1
            2 -> 2
            3 -> 3
            else -> 4
        }

        units.removeAll { it.vehicle.pos.distanceTo(playerPos) > 160f }
        while (units.size < desiredUnits) {
            val angle = rng.nextFloat() * 6.28f
            val spawnPos = Vec3(playerPos.x + cos(angle) * 65f, 0f, playerPos.z + sin(angle) * 65f)
            val v = Vehicle(VehicleModel.SABIA, spawnPos, angle + 3.14f, Vec3(0.08f, 0.10f, 0.16f)).also { it.buildMesh() }
            units.add(PoliceUnit(v))
        }

        var anyHasLos = false
        for (u in units) {
            val v = u.vehicle
            val dx = playerPos.x - v.pos.x
            val dz = playerPos.z - v.pos.z
            val dist = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
            val targetYaw = atan2(dx, dz)
            var diff = (targetYaw - v.yaw) % 6.283f
            if (diff > 3.1415f) diff -= 6.283f
            if (diff < -3.1415f) diff += 6.283f

            val steer = (diff * 1.5f).coerceIn(-1f, 1f)
            val throttle = if (dist > 10f) 0.85f else 0.2f
            v.update(dt, throttle, 0f, steer, false, grid)

            // Line of sight check
            val hit = grid.raycast(v.pos.x, 1.5f, v.pos.z, dx / dist, 0f, dz / dist, dist)
            if (hit == null) {
                anyHasLos = true
                if (wantedLevel >= 3 && dist < 35f) {
                    u.shootCooldown -= dt
                    if (u.shootCooldown <= 0f) {
                        u.shootCooldown = 1.4f
                        onPlayerHit(6f)
                    }
                }
            }
        }

        // Level 5 Helicopter
        if (wantedLevel >= 5) {
            if (heliPos == null) heliPos = Vec3(playerPos.x + 40f, 28f, playerPos.z + 40f)
            val hp = heliPos!!
            hp.x += (playerPos.x - hp.x) * dt * 0.8f
            hp.z += (playerPos.z - hp.z) * dt * 0.8f
            heliYaw = atan2(playerPos.x - hp.x, playerPos.z - hp.z)
            anyHasLos = true
        } else {
            heliPos = null
        }

        if (anyHasLos) {
            escapeTimer = 25f + wantedLevel * 6f
        } else {
            escapeTimer -= dt
            if (escapeTimer <= 0f) {
                setWantedLevel(0)
            }
        }
    }
}
