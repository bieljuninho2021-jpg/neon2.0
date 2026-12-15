package com.asfaltoneon.game.engine

import com.asfaltoneon.game.physics.MathUtil
import com.asfaltoneon.game.physics.SpatialGrid
import com.asfaltoneon.game.physics.Vec3
import kotlin.math.cos
import kotlin.math.sin

class Camera3D {
    val position = Vec3(0f, 5f, -10f)
    val target = Vec3(0f, 1.5f, 0f)
    var orbitYaw = 0f
    var orbitPitch = 0.35f
    var distancePreset = 0 // 0 = medium, 1 = far, 2 = close

    private val presetDistances = floatArrayOf(7.5f, 11.5f, 4.8f)
    private var currentDist = 7.5f
    private var userOrbitTimer = 0f

    // Aerial transition when switching separated characters
    var isTransitioning = false
        private set
    private var transitionTime = 0f
    private val transitionDuration = 2.0f
    private val transStart = Vec3()
    private val transEnd = Vec3()

    fun toggleDistance() {
        distancePreset = (distancePreset + 1) % presetDistances.size
    }

    fun addOrbit(dyaw: Float, dpitch: Float) {
        orbitYaw += dyaw
        orbitPitch = MathUtil.clamp(orbitPitch + dpitch, 0.12f, 1.15f)
        userOrbitTimer = 2.5f
    }

    fun startAerialTransition(from: Vec3, to: Vec3) {
        isTransitioning = true
        transitionTime = 0f
        transStart.set(from)
        transEnd.set(to)
    }

    fun update(dt: Float, focusPos: Vec3, focusYaw: Float, speedRatio: Float, grid: SpatialGrid) {
        if (isTransitioning) {
            transitionTime += dt
            val t = MathUtil.clamp(transitionTime / transitionDuration, 0f, 1f)
            val s = MathUtil.smoothStep(t)
            val arcHeight = sin(t * Math.PI.toFloat()) * 45f
            target.x = MathUtil.lerp(transStart.x, transEnd.x, s)
            target.y = MathUtil.lerp(transStart.y, transEnd.y, s) + 1.5f
            target.z = MathUtil.lerp(transStart.z, transEnd.z, s)

            position.x = target.x - sin(orbitYaw) * 10f
            position.y = target.y + 8f + arcHeight
            position.z = target.z - cos(orbitYaw) * 10f

            if (t >= 1f) {
                isTransitioning = false
            }
            return
        }

        if (userOrbitTimer > 0f) {
            userOrbitTimer -= dt
        } else {
            // Auto-recenter behind character/vehicle
            orbitYaw = MathUtil.lerpAngle(orbitYaw, focusYaw, dt * 3.2f)
        }

        val desiredDist = presetDistances[distancePreset] + speedRatio * 2.2f
        currentDist = MathUtil.lerp(currentDist, desiredDist, dt * 6f)

        val desiredTargetX = focusPos.x
        val desiredTargetY = focusPos.y + 1.6f
        val desiredTargetZ = focusPos.z

        target.x = MathUtil.lerp(target.x, desiredTargetX, dt * 12f)
        target.y = MathUtil.lerp(target.y, desiredTargetY, dt * 12f)
        target.z = MathUtil.lerp(target.z, desiredTargetZ, dt * 12f)

        val dirX = -sin(orbitYaw) * cos(orbitPitch)
        val dirY = sin(orbitPitch)
        val dirZ = -cos(orbitYaw) * cos(orbitPitch)

        // Raycast against buildings to avoid clipping through walls
        val hitDist = grid.raycast(target.x, target.y, target.z, dirX, dirY, dirZ, currentDist)
        val safeDist = if (hitDist != null) (hitDist - 0.6f).coerceAtLeast(1.5f) else currentDist

        val desiredPosX = target.x + dirX * safeDist
        val desiredPosY = target.y + dirY * safeDist
        val desiredPosZ = target.z + dirZ * safeDist

        position.x = MathUtil.lerp(position.x, desiredPosX, dt * 14f)
        position.y = MathUtil.lerp(position.y, desiredPosY, dt * 14f)
        position.z = MathUtil.lerp(position.z, desiredPosZ, dt * 14f)
    }
}
