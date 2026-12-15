package com.asfaltoneon.game.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.asfaltoneon.game.entities.CharacterId
import com.asfaltoneon.game.entities.PartnerCommand
import com.asfaltoneon.game.entities.Protagonist
import com.asfaltoneon.game.entities.Vehicle
import com.asfaltoneon.game.entities.VehicleModel
import com.asfaltoneon.game.physics.Mat4
import com.asfaltoneon.game.physics.MathUtil
import com.asfaltoneon.game.physics.Vec3
import com.asfaltoneon.game.audio.AudioEngine
import com.asfaltoneon.game.audio.RadioStation
import com.asfaltoneon.game.data.SaveData
import com.asfaltoneon.game.data.SaveManager
import com.asfaltoneon.game.systems.DayNightSystem
import com.asfaltoneon.game.systems.MissionSystem
import com.asfaltoneon.game.systems.PoliceSystem
import com.asfaltoneon.game.systems.TrafficSystem
import com.asfaltoneon.game.world.CityWorld
import com.asfaltoneon.game.world.PointLight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs

class InputState {
    @Volatile var moveX = 0f
    @Volatile var moveY = 0f
    @Volatile var sprint = false
    @Volatile var throttle = 0f
    @Volatile var brake = 0f
    @Volatile var handbrake = false
    @Volatile var horn = false
    @Volatile var orbitDeltaX = 0f
    @Volatile var orbitDeltaY = 0f

    // One-shot actions queued from UI
    private val actions = ArrayDeque<() -> Unit>()
    fun postAction(action: () -> Unit) {
        synchronized(actions) { actions.addLast(action) }
    }
    fun drainActions() {
        while (true) {
            val act = synchronized(actions) { if (actions.isEmpty()) null else actions.removeFirst() } ?: break
            act()
        }
    }
}

data class HudState(
    val activeChar: CharacterId = CharacterId.GABRIEL,
    val gabrielHealth: Float = 100f,
    val gabrielArmor: Float = 50f,
    val anaHealth: Float = 100f,
    val anaArmor: Float = 50f,
    val money: Int = 5000,
    val reputation: Int = 0,
    val missionTitle: String = "",
    val missionObjective: String = "",
    val missionTargetX: Float = 0f,
    val missionTargetZ: Float = 0f,
    val clueBoardOpen: Boolean = false,
    val radioName: String = RadioStation.NEON_101_3.title,
    val masterVolume: Float = 0.5f,
    val clock: String = "17:30",
    val timeOfDayHours: Float = 17.5f,
    val fogEnabled: Boolean = true,
    val isRaining: Boolean = false,
    val wetness: Float = 0f,
    val wantedLevel: Int = 0,
    val isPassenger: Boolean = false,
    val inVehicle: Boolean = false,
    val vehicleName: String = "",
    val speedKmh: Int = 0,
    val vehicleHealth: Float = 100f,
    val deductionActive: Boolean = false,
    val deductionCooldown: Float = 0f,
    val partnerCommand: PartnerCommand = PartnerCommand.FOLLOW,
    val nearPaintShop: Boolean = false,
    val paintShopOpen: Boolean = false,
    val paused: Boolean = false,
    val fps: Int = 60,
    val playerX: Float = 0f,
    val playerZ: Float = 0f,
    val playerYaw: Float = 0f,
    val partnerX: Float = 0f,
    val partnerZ: Float = 0f,
    val oficinaX: Float = -60f,
    val oficinaZ: Float = -40f,
    val dialogueText: String? = null,
    val shaderError: String? = null
)

class GameRenderer(val input: InputState) : GLSurfaceView.Renderer {
    private val _hudState = MutableStateFlow(HudState())
    val hudState: StateFlow<HudState> = _hudState

    val world = CityWorld()
    val dayNight = DayNightSystem()
    val traffic = TrafficSystem()
    val police = PoliceSystem()
    val missions = MissionSystem()
    val audio = AudioEngine()
    val camera = Camera3D()
    var saveManager: SaveManager? = null
    var reputation = 0
    var clueBoardOpen = false

    var isRaining = false
    var wetness = 0f
    private var totalTime = 0f
    private var muzzleFlashTimer = 0f

    val gabriel = Protagonist(CharacterId.GABRIEL, "Gabriel", Vec3(-56f, 0f, -24f))
    val anaClara = Protagonist(CharacterId.ANA_CLARA, "Ana Clara", Vec3(-53f, 0f, -24f))
    var activeChar: CharacterId = CharacterId.GABRIEL
        private set

    val vehicles = ArrayList<Vehicle>()
    var money = 5000
    var paused = false
    var paintShopOpen = false

    // Deduction state
    private var deductionTimer = 0f
    private var deductionCooldown = 0f

    // Dialogue toast
    private var dialogueText: String? = "Gabriel: 'Vila Garoa. A oficina do Tonho fica logo ali.'"
    private var dialogueTimer = 5f

    // GL resources
    private var mainShader: ShaderProgram? = null
    private var skyShader: ShaderProgram? = null
    private var shadowShader: ShaderProgram? = null
    private var skyQuadVao = 0
    private var shadowFbo = 0
    private var shadowTex = 0
    private val shadowSize = 2048
    private var shadowsEnabled = true
    private var shaderError: String? = null

    private var width = 1280
    private var height = 720

    // Timing & FPS
    private var lastTimeNs = System.nanoTime()
    private var accumulator = 0f
    private var hudTimer = 0f
    private var fpsFrames = 0
    private var fpsTimer = 0f
    private var currentFps = 60

    private val projMat = Mat4()
    private val viewMat = Mat4()
    private val vpMat = Mat4()
    private val invVpMat = Mat4()
    private val modelMat = Mat4()
    private val lightProjMat = Mat4()
    private val lightViewMat = Mat4()
    private val lightSpaceMat = Mat4()
    private val lightMvpMat = Mat4()

    init {
        vehicles.add(Vehicle(VehicleModel.MICO_1_0, Vec3(-62f, 0f, -20f), 0f, Vec3(0.15f, 0.55f, 0.85f)))
        vehicles.add(Vehicle(VehicleModel.CORISCO_GT, Vec3(40f, 0f, -12f), 1.57f, Vec3(0.92f, 0.14f, 0.28f)))
        vehicles.add(Vehicle(VehicleModel.BOTO_220, Vec3(275f, 0f, 0f), 0f, Vec3(0.95f, 0.95f, 0.95f)))
        vehicles.add(Vehicle(VehicleModel.PIRANHA, Vec3(275f, 0f, 12f), 0f, Vec3(0.10f, 0.90f, 1.0f)))
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        shaderError = null
        mainShader = ShaderProgram("Main", Shaders.MAIN_VS, Shaders.MAIN_FS).also {
            if (it.errorMessage != null) shaderError = it.errorMessage
        }
        skyShader = ShaderProgram("Sky", Shaders.SKY_VS, Shaders.SKY_FS).also {
            if (it.errorMessage != null && shaderError == null) shaderError = it.errorMessage
        }
        shadowShader = ShaderProgram("Shadow", Shaders.SHADOW_VS, Shaders.SHADOW_FS).also {
            if (it.errorMessage != null) shadowsEnabled = false
        }

        setupSkyQuad()
        setupShadowMap()

        world.build()
        world.staticMesh.upload()
        traffic.buildPedMesh()
        police.buildMeshes()
        gabriel.buildMesh()
        anaClara.buildMesh()
        for (v in vehicles) v.buildMesh()

        lastTimeNs = System.nanoTime()
    }

    private fun setupSkyQuad() {
        val verts = floatArrayOf(-1f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 0f, -1f, -1f, 0f, 1f, 1f, 0f, -1f, 1f, 0f)
        val vaos = IntArray(1); val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        skyQuadVao = vaos[0]
        val buf = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(verts)
        buf.position(0)
        GLES30.glBindVertexArray(skyQuadVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun setupShadowMap() {
        val fbos = IntArray(1); val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        shadowFbo = fbos[0]
        shadowTex = texs[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, shadowSize, shadowSize, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTex, 0)
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            shadowsEnabled = false
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w.coerceAtLeast(1)
        height = h.coerceAtLeast(1)
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        var rawDt = (now - lastTimeNs) / 1_000_000_000f
        lastTimeNs = now
        if (rawDt > 0.1f) rawDt = 0.1f // Spiral of death guard

        fpsFrames++
        fpsTimer += rawDt
        if (fpsTimer >= 0.5f) {
            currentFps = (fpsFrames / fpsTimer).toInt()
            fpsFrames = 0
            fpsTimer = 0f
        }

        input.drainActions()

        if (!paused && !paintShopOpen) {
            val timeScale = if (deductionTimer > 0f) 0.35f else 1.0f
            val simDt = rawDt * timeScale
            accumulator += simDt
            val fixedStep = 1f / 60f
            while (accumulator >= fixedStep) {
                stepSimulation(fixedStep)
                accumulator -= fixedStep
            }
            if (deductionTimer > 0f) deductionTimer = (deductionTimer - rawDt).coerceAtLeast(0f)
            if (deductionCooldown > 0f) deductionCooldown = (deductionCooldown - rawDt).coerceAtLeast(0f)
            if (muzzleFlashTimer > 0f) muzzleFlashTimer = (muzzleFlashTimer - rawDt).coerceAtLeast(0f)
            if (dialogueTimer > 0f) {
                dialogueTimer -= rawDt
                if (dialogueTimer <= 0f) dialogueText = null
            }
            dayNight.update(simDt)
            totalTime += rawDt
            if (isRaining) {
                wetness = (wetness + rawDt / 40f).coerceAtMost(1f)
            } else {
                wetness = (wetness - rawDt / 90f).coerceAtLeast(0f)
            }
            traffic.update(simDt, currentProtagonist().pos, world, wetness)
            missions.update(currentProtagonist().pos, deductionTimer > 0f) { m ->
                money += m.rewardMoney
                reputation += m.rewardRep
                showDialogue("Missão concluída: ${m.title} (+R$ ${m.rewardMoney})")
            }
            police.update(simDt, currentProtagonist().pos, world.grid) { dmg ->
                val p = currentProtagonist()
                p.health = (p.health - dmg).coerceAtLeast(0f)
                if (p.health <= 0f) {
                    p.health = 100f
                    p.inVehicle = null
                    p.pos.set(0f, 0f, 0f)
                    p.refreshRig()
                    money = (money - 250).coerceAtLeast(0)
                    police.setWantedLevel(0)
                    showDialogue("Hospital: 'Você foi nocauteado. Taxa: R$ 250.'")
                }
            }
        } else {
            dayNight.setHour(dayNight.timeOfDayHours)
        }

        // Orbit camera from touch drag
        if (abs(input.orbitDeltaX) > 0.0001f || abs(input.orbitDeltaY) > 0.0001f) {
            camera.addOrbit(input.orbitDeltaX, input.orbitDeltaY)
            input.orbitDeltaX = 0f
            input.orbitDeltaY = 0f
        }

        val active = currentProtagonist()
        val speedRatio = active.inVehicle?.let { abs(it.forwardSpeed) / it.model.maxSpeed } ?: 0f
        audio.engineSpeedRatio = speedRatio
        audio.sirenActive = police.wantedLevel > 0
        audio.setHorn(input.horn)
        camera.update(rawDt, active.pos, active.yaw, speedRatio, world.grid)

        renderScene(speedRatio)

        hudTimer += rawDt
        if (hudTimer >= 1f / 15f) {
            hudTimer = 0f
            emitHudState()
        }
    }

    private fun stepSimulation(dt: Float) {
        val active = currentProtagonist()
        val partner = partnerProtagonist()

        // Update active protagonist or vehicle
        val activeVeh = active.inVehicle
        if (activeVeh != null && active.isDriver) {
            activeVeh.update(dt, input.throttle, input.brake, -input.moveX, input.handbrake, world.grid, wetness)
            active.pos.set(activeVeh.pos)
            active.yaw = activeVeh.yaw
        } else if (activeVeh != null && !active.isDriver) {
            // Passenger mode in Phase 1: car brakes to a stop
            activeVeh.update(dt, 0f, 1f, 0f, true, world.grid, wetness)
            active.pos.set(activeVeh.pos)
            active.yaw = activeVeh.yaw
        } else {
            active.updateOnFoot(dt, input.moveX, input.moveY, camera.orbitYaw, input.sprint, world.grid)
        }

        // Update partner
        if (partner.inVehicle != null) {
            partner.pos.set(partner.inVehicle!!.pos)
            partner.yaw = partner.inVehicle!!.yaw
        } else {
            partner.updatePartnerAI(dt, active, world.grid)
        }
    }

    private fun renderScene(speedRatio: Float) {
        val active = currentProtagonist()
        val lState = dayNight.state

        // 1. Shadow Pass
        if (shadowsEnabled && shadowShader != null && shadowShader!!.programId != 0) {
            val sunPos = Vec3(
                active.pos.x + lState.sunDir.x * 70f,
                lState.sunDir.y * 70f,
                active.pos.z + lState.sunDir.z * 70f
            )
            lightProjMat.setOrtho(-65f, 65f, -65f, 65f, 1f, 160f)
            lightViewMat.setLookAt(sunPos, active.pos, Vec3(0f, 1f, 0f))
            lightSpaceMat.multiply(lightProjMat, lightViewMat)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
            GLES30.glViewport(0, 0, shadowSize, shadowSize)
            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
            shadowShader!!.use()
            val uLightMvp = shadowShader!!.getUniform("uLightMVP")

            modelMat.identity()
            lightMvpMat.multiply(lightSpaceMat, modelMat)
            GLES30.glUniformMatrix4fv(uLightMvp, 1, false, lightMvpMat.m, 0)
            world.staticMesh.draw()

            for (v in vehicles) {
                modelMat.setTRS(v.pos.x, v.pos.y, v.pos.z, v.yaw, v.pitchAngle, v.rollAngle)
                lightMvpMat.multiply(lightSpaceMat, modelMat)
                GLES30.glUniformMatrix4fv(uLightMvp, 1, false, lightMvpMat.m, 0)
                v.mesh?.draw()
            }
            if (gabriel.inVehicle == null) {
                gabriel.drawShadow(uLightMvp, lightSpaceMat)
            }
            if (anaClara.inVehicle == null) {
                anaClara.drawShadow(uLightMvp, lightSpaceMat)
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        }

        // 2. Main Pass
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(lState.skyHorizon.x, lState.skyHorizon.y, lState.skyHorizon.z, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val fov = 58f + speedRatio * 10f
        projMat.setPerspective(fov, width.toFloat() / height.toFloat(), 0.4f, 420f)
        viewMat.setLookAt(camera.position, camera.target, Vec3(0f, 1f, 0f))
        vpMat.multiply(projMat, viewMat)

        // Sky
        skyShader?.let { sky ->
            if (sky.programId != 0) {
                GLES30.glDepthMask(false)
                sky.use()
                // Approximate inverse VP for sky direction
                val skyView = Mat4().setLookAt(Vec3(0f, 0f, 0f), camera.target - camera.position, Vec3(0f, 1f, 0f))
                val skyVp = Mat4().multiply(projMat, skyView)
                invertMat4Simple(skyVp, invVpMat)
                GLES30.glUniformMatrix4fv(sky.getUniform("uInvVP"), 1, false, invVpMat.m, 0)
                GLES30.glUniform3f(sky.getUniform("uSkyTop"), lState.skyTop.x, lState.skyTop.y, lState.skyTop.z)
                GLES30.glUniform3f(sky.getUniform("uSkyHorizon"), lState.skyHorizon.x, lState.skyHorizon.y, lState.skyHorizon.z)
                GLES30.glUniform3f(sky.getUniform("uSunDir"), lState.sunDir.x, lState.sunDir.y, lState.sunDir.z)
                GLES30.glUniform3f(sky.getUniform("uSunColor"), lState.sunColor.x, lState.sunColor.y, lState.sunColor.z)
                GLES30.glUniform1f(sky.getUniform("uSunIntensity"), lState.sunIntensity)
                GLES30.glUniform1f(sky.getUniform("uNightFactor"), lState.nightFactor)
                GLES30.glBindVertexArray(skyQuadVao)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
                GLES30.glBindVertexArray(0)
                GLES30.glDepthMask(true)
            }
        }

        // World & Entities
        val sh = mainShader ?: return
        if (sh.programId == 0) return
        sh.use()

        GLES30.glUniformMatrix4fv(sh.getUniform("uVP"), 1, false, vpMat.m, 0)
        GLES30.glUniformMatrix4fv(sh.getUniform("uLightSpaceMatrix"), 1, false, lightSpaceMat.m, 0)
        GLES30.glUniform3f(sh.getUniform("uCamPos"), camera.position.x, camera.position.y, camera.position.z)
        GLES30.glUniform3f(sh.getUniform("uSunDir"), lState.sunDir.x, lState.sunDir.y, lState.sunDir.z)
        GLES30.glUniform3f(sh.getUniform("uSunColor"), lState.sunColor.x, lState.sunColor.y, lState.sunColor.z)
        GLES30.glUniform1f(sh.getUniform("uSunIntensity"), lState.sunIntensity)
        GLES30.glUniform3f(sh.getUniform("uAmbientColor"), lState.ambientColor.x, lState.ambientColor.y, lState.ambientColor.z)
        GLES30.glUniform3f(sh.getUniform("uFogColor"), lState.fogColor.x, lState.fogColor.y, lState.fogColor.z)
        GLES30.glUniform1f(sh.getUniform("uFogDensity"), lState.fogDensity)
        GLES30.glUniform1f(sh.getUniform("uNightFactor"), lState.nightFactor)
        GLES30.glUniform1f(sh.getUniform("uDeductionFactor"), if (deductionTimer > 0f) 1f else 0f)
        GLES30.glUniform1f(sh.getUniform("uWetness"), wetness)
        GLES30.glUniform1f(sh.getUniform("uTime"), totalTime)
        GLES30.glUniform1i(sh.getUniform("uShadowsEnabled"), if (shadowsEnabled) 1 else 0)

        if (shadowsEnabled) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
            GLES30.glUniform1i(sh.getUniform("uShadowMap"), 0)
        }

        // Upload up to 24 closest point lights (including dynamic giroflex & muzzle flash)
        val dynamicLights = ArrayList<PointLight>(world.pointLights.size + 8)
        dynamicLights.addAll(world.pointLights)
        if (muzzleFlashTimer > 0f) {
            dynamicLights.add(PointLight(Vec3(active.pos.x, active.pos.y + 1.4f, active.pos.z), Vec3(1f, 0.75f, 0.3f), 14f, 3.0f))
        }
        val isRed = kotlin.math.sin(police.giroflexPhase) > 0f
        for (u in police.units) {
            val col = if (isRed) Vec3(1f, 0.1f, 0.1f) else Vec3(0.1f, 0.35f, 1f)
            dynamicLights.add(PointLight(Vec3(u.vehicle.pos.x, 2.2f, u.vehicle.pos.z), col, 18f, 2.2f))
        }
        val sortedLights = dynamicLights
            .sortedBy { it.pos.distanceTo(active.pos) }
            .take(24)
        GLES30.glUniform1i(sh.getUniform("uNumPointLights"), sortedLights.size)
        val posRangeArr = FloatArray(24 * 4)
        val colIntArr = FloatArray(24 * 4)
        val nightBoost = 0.25f + lState.nightFactor * 0.95f
        for (i in sortedLights.indices) {
            val pl = sortedLights[i]
            posRangeArr[i * 4] = pl.pos.x
            posRangeArr[i * 4 + 1] = pl.pos.y
            posRangeArr[i * 4 + 2] = pl.pos.z
            posRangeArr[i * 4 + 3] = pl.range
            colIntArr[i * 4] = pl.color.x
            colIntArr[i * 4 + 1] = pl.color.y
            colIntArr[i * 4 + 2] = pl.color.z
            colIntArr[i * 4 + 3] = pl.intensity * nightBoost
        }
        GLES30.glUniform4fv(sh.getUniform("uPointLightPosRange"), 24, posRangeArr, 0)
        GLES30.glUniform4fv(sh.getUniform("uPointLightColorInt"), 24, colIntArr, 0)

        val uModel = sh.getUniform("uModel")
        val uHighlight = sh.getUniform("uHighlight")

        // Static city
        modelMat.identity()
        GLES30.glUniformMatrix4fv(uModel, 1, false, modelMat.m, 0)
        GLES30.glUniform1f(uHighlight, 0f)
        world.staticMesh.draw()

        // Vehicles (highlighted during Deduction!)
        GLES30.glUniform1f(uHighlight, if (deductionTimer > 0f) 1f else 0f)
        for (v in vehicles) {
            modelMat.setTRS(v.pos.x, v.pos.y, v.pos.z, v.yaw, v.pitchAngle, v.rollAngle)
            GLES30.glUniformMatrix4fv(uModel, 1, false, modelMat.m, 0)
            v.mesh?.draw()
        }
        for (v in traffic.trafficVehicles) {
            modelMat.setTRS(v.pos.x, v.pos.y, v.pos.z, v.yaw, v.pitchAngle, v.rollAngle)
            GLES30.glUniformMatrix4fv(uModel, 1, false, modelMat.m, 0)
            v.mesh?.draw()
        }
        for (u in police.units) {
            val v = u.vehicle
            modelMat.setTRS(v.pos.x, v.pos.y, v.pos.z, v.yaw, v.pitchAngle, v.rollAngle)
            GLES30.glUniformMatrix4fv(uModel, 1, false, modelMat.m, 0)
            v.mesh?.draw()
        }
        police.heliPos?.let { hp ->
            modelMat.setTRS(hp.x, hp.y, hp.z, police.heliYaw)
            GLES30.glUniformMatrix4fv(uModel, 1, false, modelMat.m, 0)
            police.heliMesh.draw()
        }
        GLES30.glUniform1f(uHighlight, 0f)
        for (p in traffic.pedestrians) {
            modelMat.setTRS(p.pos.x, p.pos.y, p.pos.z, p.yaw)
            GLES30.glUniformMatrix4fv(uModel, 1, false, modelMat.m, 0)
            traffic.pedMesh.draw()
        }

        // Protagonists (when on foot, articulated sub-meshes with local pivots)
        GLES30.glUniform1f(uHighlight, 0f)
        if (gabriel.inVehicle == null) {
            gabriel.draw(uModel)
        }
        if (anaClara.inVehicle == null) {
            anaClara.draw(uModel)
        }
    }

    private fun invertMat4Simple(src: Mat4, dst: Mat4) {
        val m = src.m
        val inv = dst.m
        inv[0] = m[5]*m[10]*m[15] - m[5]*m[11]*m[14] - m[9]*m[6]*m[15] + m[9]*m[7]*m[14] + m[13]*m[6]*m[11] - m[13]*m[7]*m[10]
        inv[4] = -m[4]*m[10]*m[15] + m[4]*m[11]*m[14] + m[8]*m[6]*m[15] - m[8]*m[7]*m[14] - m[12]*m[6]*m[11] + m[12]*m[7]*m[10]
        inv[8] = m[4]*m[9]*m[15] - m[4]*m[11]*m[13] - m[8]*m[5]*m[15] + m[8]*m[7]*m[13] + m[12]*m[5]*m[11] - m[12]*m[7]*m[9]
        inv[12] = -m[4]*m[9]*m[14] + m[4]*m[10]*m[13] + m[8]*m[5]*m[14] - m[8]*m[6]*m[13] - m[12]*m[5]*m[10] + m[12]*m[6]*m[9]
        inv[1] = -m[1]*m[10]*m[15] + m[1]*m[11]*m[14] + m[9]*m[2]*m[15] - m[9]*m[3]*m[14] - m[13]*m[2]*m[11] + m[13]*m[3]*m[10]
        inv[5] = m[0]*m[10]*m[15] - m[0]*m[11]*m[14] - m[8]*m[2]*m[15] + m[8]*m[3]*m[14] + m[12]*m[2]*m[11] - m[12]*m[3]*m[10]
        inv[9] = -m[0]*m[9]*m[15] + m[0]*m[11]*m[13] + m[8]*m[1]*m[15] - m[8]*m[3]*m[13] - m[12]*m[1]*m[11] + m[12]*m[3]*m[9]
        inv[13] = m[0]*m[9]*m[14] - m[0]*m[10]*m[13] - m[8]*m[1]*m[14] + m[8]*m[2]*m[13] + m[12]*m[1]*m[10] - m[12]*m[2]*m[9]
        inv[2] = m[1]*m[6]*m[15] - m[1]*m[7]*m[14] - m[5]*m[2]*m[15] + m[5]*m[3]*m[14] + m[13]*m[2]*m[7] - m[13]*m[3]*m[6]
        inv[6] = -m[0]*m[6]*m[15] + m[0]*m[7]*m[14] + m[4]*m[2]*m[15] - m[4]*m[3]*m[14] - m[12]*m[2]*m[7] + m[12]*m[3]*m[6]
        inv[10] = m[0]*m[5]*m[15] - m[0]*m[7]*m[13] - m[4]*m[1]*m[15] + m[4]*m[3]*m[13] + m[12]*m[1]*m[7] - m[12]*m[3]*m[5]
        inv[14] = -m[0]*m[5]*m[14] + m[0]*m[6]*m[13] + m[4]*m[1]*m[14] - m[4]*m[2]*m[13] - m[12]*m[1]*m[6] + m[12]*m[2]*m[5]
        inv[3] = -m[1]*m[6]*m[11] + m[1]*m[7]*m[10] + m[5]*m[2]*m[11] - m[5]*m[3]*m[10] - m[9]*m[2]*m[7] + m[9]*m[3]*m[6]
        inv[7] = m[0]*m[6]*m[11] - m[0]*m[7]*m[10] - m[4]*m[2]*m[11] + m[4]*m[3]*m[10] + m[8]*m[2]*m[7] - m[8]*m[3]*m[6]
        inv[11] = -m[0]*m[5]*m[11] + m[0]*m[7]*m[9] + m[4]*m[1]*m[11] - m[4]*m[3]*m[9] - m[8]*m[1]*m[7] + m[8]*m[3]*m[5]
        inv[15] = m[0]*m[5]*m[10] - m[0]*m[6]*m[9] - m[4]*m[1]*m[10] + m[4]*m[2]*m[9] + m[8]*m[1]*m[6] - m[8]*m[2]*m[5]
        var det = m[0]*inv[0] + m[1]*inv[4] + m[2]*inv[8] + m[3]*inv[12]
        if (abs(det) < 1e-6f) { dst.identity(); return }
        det = 1f / det
        for (i in 0..15) inv[i] *= det
    }

    fun currentProtagonist(): Protagonist = if (activeChar == CharacterId.GABRIEL) gabriel else anaClara
    fun partnerProtagonist(): Protagonist = if (activeChar == CharacterId.GABRIEL) anaClara else gabriel

    fun saveGame() {
        saveManager?.save(SaveData(money, reputation, missions.currentMissionIndex, dayNight.timeOfDayHours))
        showDialogue("Progresso salvo!")
    }

    fun loadGame() {
        val d = saveManager?.load() ?: return
        money = d.money
        reputation = d.reputation
        missions.currentMissionIndex = d.missionIndex.coerceIn(0, missions.missions.size - 1)
        missions.currentObjectiveIndex = 0
        dayNight.setHour(d.timeOfDay)
        showDialogue("Progresso carregado!")
    }

    fun fireWeapon() {
        muzzleFlashTimer = 0.06f
        audio.triggerGunshot()
        police.addHeat(12f)
        val active = currentProtagonist()
        active.triggerFire()
        // Hitscan against nearest police unit within 45m
        val target = police.units.minByOrNull { it.vehicle.pos.distanceTo(active.pos) }
        if (target != null && target.vehicle.pos.distanceTo(active.pos) < 45f) {
            target.vehicle.health -= 25f
            if (target.vehicle.health <= 0f) {
                police.units.remove(target)
                showDialogue("Viatura neutralizada!")
            }
        }
    }

    fun switchCharacter() {
        val prev = currentProtagonist()
        val next = partnerProtagonist()
        val together = (prev.inVehicle != null && prev.inVehicle == next.inVehicle) ||
            prev.pos.distanceTo(next.pos) < 15f

        activeChar = next.id
        if (!together) {
            camera.startAerialTransition(prev.pos, next.pos)
        }
    }

    fun toggleVehicle() {
        val active = currentProtagonist()
        val partner = partnerProtagonist()
        if (active.inVehicle != null) {
            val v = active.inVehicle!!
            active.inVehicle = null
            active.isDriver = false
            active.pos.set(v.pos.x - 2.2f, 0f, v.pos.z)
            active.refreshRig()
            if (partner.inVehicle == v) {
                partner.inVehicle = null
                partner.isDriver = false
                partner.pos.set(v.pos.x + 2.2f, 0f, v.pos.z)
                partner.refreshRig()
            }
        } else {
            val nearest = vehicles.minByOrNull { it.pos.distanceTo(active.pos) }
            if (nearest != null && nearest.pos.distanceTo(active.pos) < 4.5f) {
                active.inVehicle = nearest
                active.isDriver = true
                if (partner.partnerCommand == PartnerCommand.FOLLOW && partner.pos.distanceTo(nearest.pos) < 16f) {
                    partner.inVehicle = nearest
                    partner.isDriver = false
                }
            } else {
                showDialogue("Nenhum veículo por perto.")
            }
        }
    }

    fun activateDeduction() {
        if (activeChar != CharacterId.GABRIEL) return
        if (deductionCooldown <= 0f && deductionTimer <= 0f) {
            deductionTimer = 8f
            deductionCooldown = 30f
            showDialogue("Gabriel: 'Dedução ativa. Tempo reduzido a 35%.'")
        }
    }

    fun setPartnerCommand(cmd: PartnerCommand) {
        partnerProtagonist().partnerCommand = cmd
        showDialogue(if (cmd == PartnerCommand.FOLLOW) "Parceiro: 'Seguindo você.'" else "Parceiro: 'Esperando aqui.'")
    }

    fun paintCurrentVehicle(color: Vec3, basePrice: Int): Boolean {
        val active = currentProtagonist()
        val v = active.inVehicle ?: return false
        val finalPrice = if (active.id == CharacterId.ANA_CLARA) (basePrice * 0.7f).toInt() else basePrice
        if (money < finalPrice) {
            showDialogue("Saldo insuficiente!")
            return false
        }
        money -= finalPrice
        v.repaint(color)
        paintShopOpen = false
        showDialogue("Tonho: 'Pintura nova no capricho!'")
        return true
    }

    private fun showDialogue(text: String) {
        dialogueText = text
        dialogueTimer = 4f
    }

    private fun emitHudState() {
        val active = currentProtagonist()
        val partner = partnerProtagonist()
        val v = active.inVehicle
        val nearShop = v != null && v.pos.distanceTo(Vec3(world.tonhoOficinaPos.x, 0f, world.tonhoOficinaPos.z + 4f)) < 8f

        _hudState.value = HudState(
            activeChar = activeChar,
            gabrielHealth = gabriel.health,
            gabrielArmor = gabriel.armor,
            anaHealth = anaClara.health,
            anaArmor = anaClara.armor,
            money = money,
            reputation = reputation,
            missionTitle = missions.currentMission()?.title ?: "Modo Livre",
            missionObjective = missions.currentObjective()?.description ?: "Explore Porto Aurora",
            missionTargetX = missions.currentObjective()?.targetPos?.x ?: 0f,
            missionTargetZ = missions.currentObjective()?.targetPos?.z ?: 0f,
            clueBoardOpen = clueBoardOpen,
            radioName = audio.currentStation.title,
            masterVolume = audio.masterVolume,
            clock = dayNight.formattedClock(),
            timeOfDayHours = dayNight.timeOfDayHours,
            fogEnabled = dayNight.fogEnabled,
            isRaining = isRaining,
            wetness = wetness,
            wantedLevel = police.wantedLevel,
            isPassenger = v != null && !active.isDriver,
            inVehicle = v != null,
            vehicleName = v?.model?.displayName ?: "",
            speedKmh = v?.let { (abs(it.forwardSpeed) * 3.6f).toInt() } ?: 0,
            vehicleHealth = v?.health ?: 100f,
            deductionActive = deductionTimer > 0f,
            deductionCooldown = deductionCooldown,
            partnerCommand = partner.partnerCommand,
            nearPaintShop = nearShop,
            paintShopOpen = paintShopOpen,
            paused = paused,
            fps = currentFps,
            playerX = active.pos.x,
            playerZ = active.pos.z,
            playerYaw = active.yaw,
            partnerX = partner.pos.x,
            partnerZ = partner.pos.z,
            oficinaX = world.tonhoOficinaPos.x,
            oficinaZ = world.tonhoOficinaPos.z,
            dialogueText = dialogueText,
            shaderError = shaderError
        )
    }
}
