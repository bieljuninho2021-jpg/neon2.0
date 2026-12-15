package com.asfaltoneon.game.systems

import com.asfaltoneon.game.engine.Mesh
import com.asfaltoneon.game.engine.MeshBuilder
import com.asfaltoneon.game.entities.Vehicle
import com.asfaltoneon.game.entities.VehicleModel
import com.asfaltoneon.game.physics.Vec3
import com.asfaltoneon.game.world.CityWorld
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class Pedestrian(val pos: Vec3, var yaw: Float, val speed: Float)

class TrafficSystem {
    val trafficVehicles = ArrayList<Vehicle>()
    val pedestrians = ArrayList<Pedestrian>()
    lateinit var pedMesh: Mesh
        private set

    private var lightTimer = 0f
    private var greenNS = true
    private val rng = Random(1010)
    private val maxTraffic = 18
    private val maxPeds = 30

    fun buildPedMesh() {
        val mb = MeshBuilder()
        mb.addBox(-0.12f, 0.42f, 0f, 0.18f, 0.84f, 0.18f, 0.2f, 0.22f, 0.28f)
        mb.addBox(0.12f, 0.42f, 0f, 0.18f, 0.84f, 0.18f, 0.2f, 0.22f, 0.28f)
        mb.addBox(0f, 1.12f, 0f, 0.46f, 0.62f, 0.26f, 0.35f, 0.50f, 0.65f)
        mb.addBox(0f, 1.60f, 0f, 0.28f, 0.30f, 0.28f, 0.82f, 0.66f, 0.54f)
        pedMesh = mb.build().also { it.upload() }
    }

    fun update(dt: Float, playerPos: Vec3, world: CityWorld, wetness: Float) {
        lightTimer += dt
        if (lightTimer >= 12f) {
            lightTimer = 0f
            greenNS = !greenNS
            for (tl in world.trafficLights) tl.isGreenNS = greenNS
        }

        // Spawn/despawn traffic
        trafficVehicles.removeAll { it.pos.distanceTo(playerPos) > 190f }
        if (trafficVehicles.size < maxTraffic) {
            spawnTrafficCar(playerPos, world)
        }

        // Update traffic AI
        for (v in trafficVehicles) {
            val fx = sin(v.yaw)
            val fz = cos(v.yaw)
            var shouldStop = false

            // Check traffic lights ahead
            val movingNS = abs(fz) > abs(fx)
            for (tl in world.trafficLights) {
                val dx = tl.x - v.pos.x
                val dz = tl.z - v.pos.z
                val ahead = dx * fx + dz * fz
                if (ahead in 4f..14f && abs(dx * fz - dz * fx) < 6f) {
                    if ((movingNS && !tl.isGreenNS) || (!movingNS && tl.isGreenNS)) {
                        shouldStop = true
                        break
                    }
                }
            }

            // Check player or other cars ahead
            if (!shouldStop && v.pos.distanceTo(playerPos) < 10f) {
                val dx = playerPos.x - v.pos.x
                val dz = playerPos.z - v.pos.z
                if (dx * fx + dz * fz > 0f) shouldStop = true
            }

            val throttle = if (shouldStop) 0f else 0.45f
            val brake = if (shouldStop) 0.9f else 0f
            v.update(dt, throttle, brake, 0f, false, world.grid, wetness)
        }

        // Spawn/despawn pedestrians
        pedestrians.removeAll { it.pos.distanceTo(playerPos) > 120f }
        if (pedestrians.size < maxPeds) {
            val rx = world.roadXs[rng.nextInt(world.roadXs.size)] + (if (rng.nextBoolean()) 7.5f else -7.5f)
            val rz = playerPos.z + (rng.nextFloat() - 0.5f) * 140f
            pedestrians.add(Pedestrian(Vec3(rx, 0f, rz), if (rng.nextBoolean()) 0f else Math.PI.toFloat(), 1.6f + rng.nextFloat() * 0.6f))
        }

        for (p in pedestrians) {
            val distToPlayer = p.pos.distanceTo(playerPos)
            val spd = if (distToPlayer < 8f) p.speed * 2.5f else p.speed
            p.pos.x += sin(p.yaw) * spd * dt
            p.pos.z += cos(p.yaw) * spd * dt
        }
    }

    private fun spawnTrafficCar(playerPos: Vec3, world: CityWorld) {
        val models = VehicleModel.entries
        val model = models[rng.nextInt(models.size)]
        val onNS = rng.nextBoolean()
        val pos: Vec3
        val yaw: Float
        if (onNS) {
            val rx = world.roadXs[rng.nextInt(world.roadXs.size)]
            val dir = if (rng.nextBoolean()) 1f else -1f
            pos = Vec3(rx + dir * 2.8f, 0f, playerPos.z + (rng.nextFloat() - 0.5f) * 160f)
            yaw = if (dir > 0f) 0f else Math.PI.toFloat()
        } else {
            val rz = world.roadZs[rng.nextInt(world.roadZs.size)]
            val dir = if (rng.nextBoolean()) 1f else -1f
            pos = Vec3(playerPos.x + (rng.nextFloat() - 0.5f) * 160f, 0f, rz + dir * 2.8f)
            yaw = if (dir > 0f) Math.PI.toFloat() * 0.5f else -Math.PI.toFloat() * 0.5f
        }
        if (pos.distanceTo(playerPos) < 35f) return
        val col = Vec3(0.2f + rng.nextFloat() * 0.7f, 0.2f + rng.nextFloat() * 0.7f, 0.2f + rng.nextFloat() * 0.7f)
        trafficVehicles.add(Vehicle(model, pos, yaw, col).also { it.buildMesh() })
    }
}
