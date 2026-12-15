package com.asfaltoneon.game.physics

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class AABB(
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float
) {
    fun intersectsXZ(x: Float, z: Float, radius: Float): Boolean {
        val cx = MathUtil.clamp(x, minX, maxX)
        val cz = MathUtil.clamp(z, minZ, maxZ)
        val dx = x - cx
        val dz = z - cz
        return dx * dx + dz * dz < radius * radius
    }

    fun resolveCircleXZ(pos: Vec3, radius: Float): Boolean {
        val cx = MathUtil.clamp(pos.x, minX, maxX)
        val cz = MathUtil.clamp(pos.z, minZ, maxZ)
        val dx = pos.x - cx
        val dz = pos.z - cz
        val distSq = dx * dx + dz * dz
        if (distSq >= radius * radius) return false

        if (distSq > 1e-6f) {
            val dist = kotlin.math.sqrt(distSq)
            val push = radius - dist
            pos.x += (dx / dist) * push
            pos.z += (dz / dist) * push
        } else {
            // Inside AABB: push out along shallowest axis
            val left = abs(pos.x - minX)
            val right = abs(maxX - pos.x)
            val top = abs(pos.z - minZ)
            val bottom = abs(maxZ - pos.z)
            val m = min(min(left, right), min(top, bottom))
            when (m) {
                left -> pos.x = minX - radius
                right -> pos.x = maxX + radius
                top -> pos.z = minZ - radius
                else -> pos.z = maxZ + radius
            }
        }
        return true
    }

    fun rayIntersect(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxDist: Float): Float? {
        var tMin = 0f
        var tMax = maxDist

        val invDx = if (abs(dx) > 1e-6f) 1f / dx else 1e6f
        val t1x = (minX - ox) * invDx
        val t2x = (maxX - ox) * invDx
        tMin = max(tMin, min(t1x, t2x))
        tMax = min(tMax, max(t1x, t2x))
        if (tMax < tMin) return null

        val invDy = if (abs(dy) > 1e-6f) 1f / dy else 1e6f
        val t1y = (minY - oy) * invDy
        val t2y = (maxY - oy) * invDy
        tMin = max(tMin, min(t1y, t2y))
        tMax = min(tMax, max(t1y, t2y))
        if (tMax < tMin) return null

        val invDz = if (abs(dz) > 1e-6f) 1f / dz else 1e6f
        val t1z = (minZ - oz) * invDz
        val t2z = (maxZ - oz) * invDz
        tMin = max(tMin, min(t1z, t2z))
        tMax = min(tMax, max(t1z, t2z))
        if (tMax < tMin) return null

        return tMin
    }
}

class SpatialGrid(private val cellSize: Float = 24f) {
    private val cells = HashMap<Long, MutableList<AABB>>()

    private fun key(cx: Int, cz: Int): Long = (cx.toLong() shl 32) or (cz.toLong() and 0xffffffffL)

    fun clear() {
        cells.clear()
    }

    fun insert(box: AABB) {
        val minCx = floor(box.minX / cellSize).toInt()
        val maxCx = floor(box.maxX / cellSize).toInt()
        val minCz = floor(box.minZ / cellSize).toInt()
        val maxCz = floor(box.maxZ / cellSize).toInt()
        for (cx in minCx..maxCx) {
            for (cz in minCz..maxCz) {
                val k = key(cx, cz)
                cells.getOrPut(k) { mutableListOf() }.add(box)
            }
        }
    }

    fun query(x: Float, z: Float, radius: Float, out: MutableList<AABB>) {
        out.clear()
        val minCx = floor((x - radius) / cellSize).toInt()
        val maxCx = floor((x + radius) / cellSize).toInt()
        val minCz = floor((z - radius) / cellSize).toInt()
        val maxCz = floor((z + radius) / cellSize).toInt()
        for (cx in minCx..maxCx) {
            for (cz in minCz..maxCz) {
                cells[key(cx, cz)]?.let { list ->
                    for (i in list.indices) {
                        val b = list[i]
                        if (!out.contains(b)) out.add(b)
                    }
                }
            }
        }
    }

    fun raycast(ox: Float, oy: Float, oz: Float, dx: Float, dy: Float, dz: Float, maxDist: Float): Float? {
        val midX = ox + dx * (maxDist * 0.5f)
        val midZ = oz + dz * (maxDist * 0.5f)
        val candidates = ArrayList<AABB>(16)
        query(midX, midZ, maxDist * 0.5f + 10f, candidates)
        var best: Float? = null
        for (i in candidates.indices) {
            val t = candidates[i].rayIntersect(ox, oy, oz, dx, dy, dz, maxDist)
            if (t != null && (best == null || t < best)) {
                best = t
            }
        }
        return best
    }
}
