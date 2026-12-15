package com.asfaltoneon.game.world

import com.asfaltoneon.game.engine.Mesh
import com.asfaltoneon.game.engine.MeshBuilder
import com.asfaltoneon.game.physics.AABB
import com.asfaltoneon.game.physics.SpatialGrid
import com.asfaltoneon.game.physics.Vec3
import kotlin.random.Random

data class PointLight(
    val pos: Vec3,
    val color: Vec3,
    val range: Float,
    val intensity: Float
)

data class TrafficLightNode(
    val x: Float,
    val z: Float,
    var isGreenNS: Boolean = true
)

class CityWorld {
    lateinit var staticMesh: Mesh
        private set
    val grid = SpatialGrid(24f)
    val pointLights = ArrayList<PointLight>()
    val trafficLights = ArrayList<TrafficLightNode>()

    val tonhoOficinaPos = Vec3(-60f, 0f, -40f)
    val gabrielOfficePos = Vec3(-100f, 0f, 40f)
    val centroPlazaPos = Vec3(80f, 0f, 0f)
    val celesteHqPos = Vec3(-100f, 0f, -140f)
    val anaAptPos = Vec3(140f, 0f, -140f)

    val roadXs = listOf(-200f, -160f, -120f, -80f, -40f, 0f, 40f, 80f, 120f, 160f, 200f)
    val roadZs = listOf(-160f, -120f, -80f, -40f, 0f, 40f, 80f, 120f, 160f)
    val roadSegments = ArrayList<FloatArray>()

    fun build() {
        grid.clear()
        pointLights.clear()
        trafficLights.clear()
        roadSegments.clear()

        val mb = MeshBuilder()
        val rng = Random(42069)

        // Ground base (1.2 x 1.2 km feel)
        mb.addBox(0f, -0.5f, 0f, 700f, 1f, 700f, 0.14f, 0.15f, 0.17f, 0f)

        // Orla da Maré: Sand beach & Bay water on the East/South-East (x > 220 or z < -185)
        mb.addBox(245f, -0.15f, 0f, 50f, 0.3f, 500f, 0.76f, 0.68f, 0.50f, 0f) // Beach sand
        mb.addBox(340f, -0.35f, 0f, 160f, 0.2f, 600f, 0.05f, 0.22f, 0.38f, 5f) // Bay water

        // Roads grid
        for (rx in roadXs) {
            mb.addBox(rx, 0.02f, 0f, 12f, 0.04f, 380f, 0.10f, 0.10f, 0.12f, 1f)
            roadSegments.add(floatArrayOf(rx, -180f, rx, 180f))
        }
        for (rz in roadZs) {
            mb.addBox(0f, 0.03f, rz, 440f, 0.04f, 12f, 0.10f, 0.10f, 0.12f, 1f)
            roadSegments.add(floatArrayOf(-210f, rz, 210f, rz))
        }

        // Traffic light intersections
        for (ix in roadXs.indices step 2) {
            for (iz in roadZs.indices step 2) {
                trafficLights.add(TrafficLightNode(roadXs[ix], roadZs[iz], (ix + iz) % 2 == 0))
            }
        }

        val neonColors = arrayOf(
            Vec3(1.0f, 0.18f, 0.58f),
            Vec3(0.10f, 0.90f, 1.0f),
            Vec3(0.22f, 1.0f, 0.42f),
            Vec3(0.69f, 0.30f, 1.0f)
        )

        // Generate 5 districts
        for (ix in 0 until roadXs.size - 1) {
            for (iz in 0 until roadZs.size - 1) {
                val cx = (roadXs[ix] + roadXs[ix + 1]) * 0.5f
                val cz = (roadZs[iz] + roadZs[iz + 1]) * 0.5f

                if (kotlin.math.abs(cx - tonhoOficinaPos.x) < 15f && kotlin.math.abs(cz - tonhoOficinaPos.z) < 15f) {
                    buildOficina(mb, cx, cz)
                    continue
                }

                mb.addBox(cx, 0.08f, cz, 26f, 0.16f, 26f, 0.24f, 0.24f, 0.26f, 0f)

                when {
                    // Baixa do Porto (South-West: x < -40, z < -80)
                    cx < -40f && cz < -80f -> {
                        val isCrane = rng.nextFloat() > 0.7f
                        if (isCrane) {
                            mb.addBox(cx, 8f, cz, 3f, 16f, 3f, 0.75f, 0.55f, 0.12f, 0f)
                            mb.addBox(cx + 5f, 15f, cz, 14f, 1.5f, 2f, 0.75f, 0.55f, 0.12f, 0f)
                            grid.insert(AABB(cx - 2f, 0f, cz - 2f, cx + 2f, 16f, cz + 2f))
                        } else {
                            // Shipping containers
                            val cc = neonColors[rng.nextInt(neonColors.size)]
                            mb.addBox(cx - 4f, 1.8f, cz, 4f, 3.6f, 10f, cc.x * 0.6f, cc.y * 0.6f, cc.z * 0.6f, 0f)
                            mb.addBox(cx + 4f, 1.8f, cz, 4f, 3.6f, 10f, 0.25f, 0.35f, 0.45f, 0f)
                            grid.insert(AABB(cx - 6f, 0f, cz - 5f, cx + 6f, 3.6f, cz + 5f))
                        }
                    }
                    // Distrito Industrial (North-West: x < -40, z > 80)
                    cx < -40f && cz > 80f -> {
                        mb.addBox(cx, 4.5f, cz, 18f, 9f, 16f, 0.26f, 0.24f, 0.22f, 2f)
                        mb.addCylinderY(cx + 5f, 11f, cz - 4f, 1.5f, 14f, 8, 0.35f, 0.32f, 0.30f, 0f)
                        grid.insert(AABB(cx - 9f, 0f, cz - 8f, cx + 9f, 9f, cz + 8f))
                    }
                    // Orla da Maré (East: x >= 120)
                    cx >= 120f -> {
                        val h = 10f + rng.nextFloat() * 14f
                        mb.addBox(cx, h * 0.5f, cz, 15f, h, 15f, 0.72f, 0.68f, 0.62f, 2f)
                        grid.insert(AABB(cx - 7.5f, 0f, cz - 7.5f, cx + 7.5f, h, cz + 7.5f))
                    }
                    // Centro Espelhado (x >= 0)
                    cx >= 0f -> {
                        val h = 18f + rng.nextFloat() * 34f
                        val w = 16f + rng.nextFloat() * 6f
                        val d = 16f + rng.nextFloat() * 6f
                        mb.addBox(cx, h * 0.5f, cz, w, h, d, 0.18f, 0.22f, 0.28f, 2f)
                        grid.insert(AABB(cx - w * 0.5f, 0f, cz - d * 0.5f, cx + w * 0.5f, h, cz + d * 0.5f))

                        val nc = neonColors[rng.nextInt(neonColors.size)]
                        val stripY = 5f + rng.nextFloat() * 8f
                        mb.addBox(cx, stripY, cz + d * 0.5f + 0.2f, w * 0.7f, 0.7f, 0.3f, nc.x, nc.y, nc.z, 3f)
                        pointLights.add(PointLight(Vec3(cx, stripY, cz + d * 0.5f + 2f), nc, 20f, 1.3f))
                    }
                    // Vila Garoa (x < 0)
                    else -> {
                        val h = 6f + rng.nextFloat() * 8f
                        val w = 14f + rng.nextFloat() * 6f
                        val d = 14f + rng.nextFloat() * 6f
                        val tint = 0.22f + rng.nextFloat() * 0.10f
                        mb.addBox(cx, h * 0.5f, cz, w, h, d, tint, tint * 0.9f, tint * 0.85f, 2f)
                        grid.insert(AABB(cx - w * 0.5f, 0f, cz - d * 0.5f, cx + w * 0.5f, h, cz + d * 0.5f))
                    }
                }

                if ((ix + iz) % 2 == 0) {
                    val lx = roadXs[ix] + 6.5f
                    val lz = roadZs[iz] + 6.5f
                    mb.addBox(lx, 3.0f, lz, 0.25f, 6.0f, 0.25f, 0.2f, 0.2f, 0.22f, 0f)
                    mb.addBox(lx, 6.0f, lz, 0.8f, 0.3f, 0.8f, 1.0f, 0.71f, 0.35f, 3f)
                    pointLights.add(PointLight(Vec3(lx, 5.5f, lz), Vec3(1.0f, 0.71f, 0.35f), 22f, 1.4f))
                }
            }
        }

        staticMesh = mb.build()
    }

    private fun buildOficina(mb: MeshBuilder, cx: Float, cz: Float) {
        mb.addBox(cx, 0.08f, cz, 26f, 0.16f, 26f, 0.22f, 0.24f, 0.22f, 0f)
        mb.addBox(cx, 3.5f, cz - 7f, 18f, 7f, 8f, 0.28f, 0.30f, 0.32f, 2f)
        grid.insert(AABB(cx - 9f, 0f, cz - 11f, cx + 9f, 7f, cz - 3f))
        mb.addBox(cx, 6.2f, cz - 2.8f, 10f, 1.1f, 0.3f, 0.22f, 1.0f, 0.42f, 3f)
        mb.addBox(cx, 0.18f, cz + 4f, 7f, 0.05f, 9f, 0.10f, 0.90f, 1.0f, 3f)
        pointLights.add(PointLight(Vec3(cx, 5f, cz + 3f), Vec3(0.22f, 1.0f, 0.42f), 24f, 1.6f))
    }
}
