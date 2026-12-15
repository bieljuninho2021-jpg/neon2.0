package com.asfaltoneon.game.entities

import android.opengl.GLES30
import com.asfaltoneon.game.engine.Mesh
import com.asfaltoneon.game.engine.MeshBuilder
import com.asfaltoneon.game.physics.AABB
import com.asfaltoneon.game.physics.Mat4
import com.asfaltoneon.game.physics.MathUtil
import com.asfaltoneon.game.physics.SpatialGrid
import com.asfaltoneon.game.physics.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class CharacterId { GABRIEL, ANA_CLARA }
enum class PartnerCommand { FOLLOW, WAIT }

class RigPart(
    val mesh: Mesh,
    var pivotX: Float = 0f,
    var pivotY: Float = 0f,
    var pivotZ: Float = 0f
) {
    var visible = true
    var rotYaw = 0f
    var rotPitch = 0f
    var rotRoll = 0f
    val localMat = Mat4()
    val worldMat = Mat4()
    val children = ArrayList<RigPart>()

    fun addChild(part: RigPart): RigPart {
        children.add(part)
        return part
    }

    fun upload() {
        mesh.upload()
        for (i in children.indices) children[i].upload()
    }

    fun release() {
        mesh.release()
        for (i in children.indices) children[i].release()
    }

    fun updateWorldMatrices(parentWorld: Mat4) {
        localMat.setTRS(pivotX, pivotY, pivotZ, rotYaw, rotPitch, rotRoll)
        worldMat.multiply(parentWorld, localMat)
        for (i in children.indices) children[i].updateWorldMatrices(worldMat)
    }

    fun draw(uModel: Int) {
        if (!visible) return
        GLES30.glUniformMatrix4fv(uModel, 1, false, worldMat.m, 0)
        mesh.draw()
        for (i in children.indices) children[i].draw(uModel)
    }

    fun drawShadow(uLightMvp: Int, lightSpaceMat: Mat4, tmpMvp: Mat4) {
        if (!visible) return
        tmpMvp.multiply(lightSpaceMat, worldMat)
        GLES30.glUniformMatrix4fv(uLightMvp, 1, false, tmpMvp.m, 0)
        mesh.draw()
        for (i in children.indices) children[i].drawShadow(uLightMvp, lightSpaceMat, tmpMvp)
    }
}

class Protagonist(
    val id: CharacterId,
    val name: String,
    startPos: Vec3
) {
    val pos = Vec3().set(startPos)
    val vel = Vec3()
    var yaw = 0f
    var health = 100f
    var armor = 50f
    var inVehicle: Vehicle? = null
    var isDriver = false
    var partnerCommand = PartnerCommand.FOLLOW

    // Hierarchical articulated rig
    private var rootNode: RigPart? = null
    private var torsoNode: RigPart? = null
    private var headNode: RigPart? = null
    private var armLNode: RigPart? = null
    private var forearmLNode: RigPart? = null
    private var armRNode: RigPart? = null
    private var forearmRNode: RigPart? = null
    private var thighLNode: RigPart? = null
    private var shinLNode: RigPart? = null
    private var thighRNode: RigPart? = null
    private var shinRNode: RigPart? = null
    private var braidLNode: RigPart? = null
    private var braidRNode: RigPart? = null
    private var skirtFrontLNode: RigPart? = null
    private var skirtFrontRNode: RigPart? = null
    private var skirtBackNode: RigPart? = null
    private var weaponNode: RigPart? = null
    var weaponVisible = false

    private val rootWorldMat = Mat4()
    private val shadowTmpMat = Mat4()

    // Procedural animation state
    private var walkPhase = 0f
    private var idleTime = 0f
    private var animBlend = 0f
    private var runBlend = 0f
    private var hipBobY = 0f
    private var weaponDrawBlend = 0f
    private var aimTimer = 0f
    private var recoilTimer = 0f

    fun buildMesh() {
        rootNode?.release()

        if (id == CharacterId.GABRIEL) {
            buildGabrielRig()
        } else {
            buildAnaClaraRig()
        }
        rootNode?.upload()
        updateRigMatrices()
    }

    private fun buildGabrielRig() {
        val coatR = 0.11f; val coatG = 0.13f; val coatB = 0.17f
        val shirtR = 0.78f; val shirtG = 0.80f; val shirtB = 0.84f
        val pantsR = 0.14f; val pantsG = 0.15f; val pantsB = 0.19f
        val shoeR = 0.08f; val shoeG = 0.08f; val shoeB = 0.09f
        val skinR = 0.84f; val skinG = 0.67f; val skinB = 0.55f
        val hairR = 0.10f; val hairG = 0.08f; val hairB = 0.07f

        // 1. Hips (pivot at y = 0.90)
        val hipsMb = MeshBuilder().apply {
            addTaperedBox(0f, 0f, 0f, 0.38f, 0.24f, 0.36f, 0.22f, 0.16f, pantsR, pantsG, pantsB)
        }
        val hips = RigPart(hipsMb.build(), 0f, 0.90f, 0f)

        // 2. Torso (pivot at waist y = +0.08)
        val torsoMb = MeshBuilder().apply {
            addTaperedBox(0f, 0.24f, 0f, 0.36f, 0.22f, 0.46f, 0.26f, 0.48f, coatR, coatG, coatB)
            // Shirt V-front + dark tie
            addTaperedBox(0f, 0.32f, 0.12f, 0.08f, 0.03f, 0.15f, 0.03f, 0.30f, shirtR, shirtG, shirtB)
            addBox(0f, 0.28f, 0.138f, 0.045f, 0.28f, 0.02f, 0.07f, 0.08f, 0.11f)
            // Jacket lapels & collar
            addBox(-0.10f, 0.43f, 0.125f, 0.07f, 0.14f, 0.04f, coatR * 1.15f, coatG * 1.15f, coatB * 1.15f)
            addBox(0.10f, 0.43f, 0.125f, 0.07f, 0.14f, 0.04f, coatR * 1.15f, coatG * 1.15f, coatB * 1.15f)
            addCylinderY(0f, 0.49f, -0.01f, 0.12f, 0.07f, 12, coatR, coatG, coatB)
        }
        val torso = hips.addChild(RigPart(torsoMb.build(), 0f, 0.08f, 0f))

        // 3. Head + Neck (pivot at neck base y = +0.48)
        val headMb = MeshBuilder().apply {
            addCylinderY(0f, 0.055f, 0f, 0.068f, 0.11f, 14, skinR, skinG, skinB)
            addEllipsoid(0f, 0.22f, 0.01f, 0.135f, 0.16f, 0.145f, 10, 14, skinR, skinG, skinB)
            // Jaw & nose detail
            addBox(0f, 0.13f, 0.03f, 0.17f, 0.09f, 0.18f, skinR * 0.96f, skinG * 0.96f, skinB * 0.96f)
            addBox(0f, 0.21f, 0.145f, 0.035f, 0.055f, 0.04f, skinR * 0.95f, skinG * 0.93f, skinB * 0.90f)
            // Ears
            addEllipsoid(0.135f, 0.21f, 0f, 0.025f, 0.045f, 0.03f, 6, 8, skinR * 0.92f, skinG * 0.92f, skinB * 0.92f)
            addEllipsoid(-0.135f, 0.21f, 0f, 0.025f, 0.045f, 0.03f, 6, 8, skinR * 0.92f, skinG * 0.92f, skinB * 0.92f)
            // Hair
            addEllipsoid(0f, 0.30f, -0.01f, 0.145f, 0.10f, 0.155f, 8, 14, hairR, hairG, hairB)
            addBox(0f, 0.23f, -0.12f, 0.24f, 0.15f, 0.07f, hairR, hairG, hairB)
        }
        val head = torso.addChild(RigPart(headMb.build(), 0f, 0.48f, 0f))

        // 4. Arms & Forearms (pivot at shoulders)
        val armLMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.085f, 0.085f, 0.085f, 8, 10, coatR, coatG, coatB)
            addTaperedBox(0f, -0.135f, 0f, 0.125f, 0.125f, 0.15f, 0.15f, 0.27f, coatR, coatG, coatB)
        }
        val armL = torso.addChild(RigPart(armLMb.build(), 0.275f, 0.41f, 0f))
        val forearmLMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.062f, 0.062f, 0.062f, 6, 10, coatR, coatG, coatB)
            addTaperedBox(0f, -0.115f, 0f, 0.105f, 0.105f, 0.125f, 0.125f, 0.23f, coatR, coatG, coatB)
            addEllipsoid(0f, -0.265f, 0.01f, 0.048f, 0.065f, 0.042f, 6, 8, skinR, skinG, skinB)
        }
        val forearmL = armL.addChild(RigPart(forearmLMb.build(), 0f, -0.27f, 0f))

        val armRMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.085f, 0.085f, 0.085f, 8, 10, coatR, coatG, coatB)
            addTaperedBox(0f, -0.135f, 0f, 0.125f, 0.125f, 0.15f, 0.15f, 0.27f, coatR, coatG, coatB)
        }
        val armR = torso.addChild(RigPart(armRMb.build(), -0.275f, 0.41f, 0f))
        val forearmRMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.062f, 0.062f, 0.062f, 6, 10, coatR, coatG, coatB)
            addTaperedBox(0f, -0.115f, 0f, 0.105f, 0.105f, 0.125f, 0.125f, 0.23f, coatR, coatG, coatB)
            addEllipsoid(0f, -0.265f, 0.01f, 0.048f, 0.065f, 0.042f, 6, 8, skinR, skinG, skinB)
        }
        val forearmR = armR.addChild(RigPart(forearmRMb.build(), 0f, -0.27f, 0f))
        val weaponG = buildPistolPart(0f, -0.265f, 0.03f)
        forearmR.addChild(weaponG)
        weaponNode = weaponG

        // 5. Legs: Thighs & Shins + Shoes
        val thighLMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.09f, 0.09f, 0.09f, 8, 10, pantsR, pantsG, pantsB)
            addTaperedBox(0f, -0.21f, 0f, 0.135f, 0.145f, 0.175f, 0.185f, 0.42f, pantsR, pantsG, pantsB)
        }
        val thighL = hips.addChild(RigPart(thighLMb.build(), 0.12f, -0.02f, 0f))
        val shinLMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.068f, 0.068f, 0.068f, 6, 10, pantsR, pantsG, pantsB)
            addTaperedBox(0f, -0.19f, 0f, 0.11f, 0.115f, 0.135f, 0.145f, 0.38f, pantsR, pantsG, pantsB)
            addBox(0f, -0.42f, 0.045f, 0.13f, 0.08f, 0.24f, shoeR, shoeG, shoeB)
        }
        val shinL = thighL.addChild(RigPart(shinLMb.build(), 0f, -0.42f, 0f))

        val thighRMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.09f, 0.09f, 0.09f, 8, 10, pantsR, pantsG, pantsB)
            addTaperedBox(0f, -0.21f, 0f, 0.135f, 0.145f, 0.175f, 0.185f, 0.42f, pantsR, pantsG, pantsB)
        }
        val thighR = hips.addChild(RigPart(thighRMb.build(), -0.12f, -0.02f, 0f))
        val shinRMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.068f, 0.068f, 0.068f, 6, 10, pantsR, pantsG, pantsB)
            addTaperedBox(0f, -0.19f, 0f, 0.11f, 0.115f, 0.135f, 0.145f, 0.38f, pantsR, pantsG, pantsB)
            addBox(0f, -0.42f, 0.045f, 0.13f, 0.08f, 0.24f, shoeR, shoeG, shoeB)
        }
        val shinR = thighR.addChild(RigPart(shinRMb.build(), 0f, -0.42f, 0f))

        // 6. Long detective coat tail flaps (articulated from hips)
        val coatBackMb = MeshBuilder().apply {
            addTaperedBox(0f, -0.17f, 0f, 0.46f, 0.05f, 0.38f, 0.05f, 0.34f, coatR, coatG, coatB)
        }
        skirtBackNode = hips.addChild(RigPart(coatBackMb.build(), 0f, 0.05f, -0.12f))

        val coatSideLMb = MeshBuilder().apply {
            addTaperedBox(0f, -0.16f, 0f, 0.04f, 0.24f, 0.04f, 0.20f, 0.32f, coatR, coatG, coatB)
        }
        skirtFrontLNode = hips.addChild(RigPart(coatSideLMb.build(), 0.20f, 0.05f, 0.01f))

        val coatSideRMb = MeshBuilder().apply {
            addTaperedBox(0f, -0.16f, 0f, 0.04f, 0.24f, 0.04f, 0.20f, 0.32f, coatR, coatG, coatB)
        }
        skirtFrontRNode = hips.addChild(RigPart(coatSideRMb.build(), -0.20f, 0.05f, 0.01f))

        rootNode = hips
        torsoNode = torso
        headNode = head
        armLNode = armL
        forearmLNode = forearmL
        armRNode = armR
        forearmRNode = forearmR
        thighLNode = thighL
        shinLNode = shinL
        thighRNode = thighR
        shinRNode = shinR
        braidLNode = null
        braidRNode = null
    }

    private fun buildAnaClaraRig() {
        val skinR = 0.76f; val skinG = 0.58f; val skinB = 0.45f
        val hairR = 0.08f; val hairG = 0.07f; val hairB = 0.08f
        val goldR = 0.92f; val goldG = 0.76f; val goldB = 0.28f
        val blueR = 0.12f; val blueG = 0.28f; val blueB = 0.80f
        val robeR = 0.09f; val robeG = 0.09f; val robeB = 0.11f
        val shoeR = 0.78f; val shoeG = 0.62f; val shoeB = 0.50f

        // 1. Hips (pivot at y = 0.90)
        val hipsMb = MeshBuilder().apply {
            addTaperedBox(0f, 0f, 0f, 0.38f, 0.25f, 0.34f, 0.22f, 0.16f, robeR, robeG, robeB)
        }
        val hips = RigPart(hipsMb.build(), 0f, 0.90f, 0f)

        // 2. Torso (pivot at waist y = +0.08)
        val torsoMb = MeshBuilder().apply {
            // Black robe upper torso
            addTaperedBox(0f, 0.24f, 0f, 0.34f, 0.22f, 0.43f, 0.25f, 0.48f, robeR, robeG, robeB)
            // V-neck skin opening at chest top
            addTaperedBox(0f, 0.42f, 0.115f, 0.03f, 0.02f, 0.11f, 0.03f, 0.13f, skinR, skinG, skinB)
            // Royal blue stole draped on both sides of upper chest
            addTaperedBox(0.135f, 0.25f, 0.128f, 0.105f, 0.035f, 0.11f, 0.035f, 0.46f, blueR, blueG, blueB)
            addTaperedBox(-0.135f, 0.25f, 0.128f, 0.105f, 0.035f, 0.11f, 0.035f, 0.46f, blueR, blueG, blueB)
            // Blue collar wrap behind neck
            addCylinderY(0f, 0.475f, -0.02f, 0.115f, 0.045f, 14, blueR, blueG, blueB)
        }
        val torso = hips.addChild(RigPart(torsoMb.build(), 0f, 0.08f, 0f))

        // 3. Head + Neck + Choker + Glasses + Cornrows (pivot at neck base y = +0.48)
        val headMb = MeshBuilder().apply {
            // Neck & gold choker
            addCylinderY(0f, 0.055f, 0f, 0.062f, 0.11f, 16, skinR, skinG, skinB)
            addCylinderY(0f, 0.048f, 0f, 0.075f, 0.028f, 16, goldR, goldG, goldB)

            // Sculpted head
            addEllipsoid(0f, 0.215f, 0.005f, 0.132f, 0.155f, 0.142f, 12, 16, skinR, skinG, skinB)
            // Eyebrows, eyes, nose & lips
            addBox(0.058f, 0.265f, 0.136f, 0.052f, 0.012f, 0.016f, hairR, hairG, hairB)
            addBox(-0.058f, 0.265f, 0.136f, 0.052f, 0.012f, 0.016f, hairR, hairG, hairB)
            addEllipsoid(0.056f, 0.235f, 0.136f, 0.016f, 0.012f, 0.012f, 6, 8, 0.10f, 0.08f, 0.08f)
            addEllipsoid(-0.056f, 0.235f, 0.136f, 0.016f, 0.012f, 0.012f, 6, 8, 0.10f, 0.08f, 0.08f)
            addBox(0f, 0.205f, 0.142f, 0.028f, 0.045f, 0.032f, skinR * 0.94f, skinG * 0.92f, skinB * 0.90f)
            addBox(0f, 0.145f, 0.134f, 0.055f, 0.018f, 0.022f, 0.65f, 0.38f, 0.36f)
            // Ears + small gold earrings
            addEllipsoid(0.13f, 0.205f, 0f, 0.022f, 0.04f, 0.026f, 6, 8, skinR * 0.92f, skinG * 0.92f, skinB * 0.92f)
            addEllipsoid(-0.13f, 0.205f, 0f, 0.022f, 0.04f, 0.026f, 6, 8, skinR * 0.92f, skinG * 0.92f, skinB * 0.92f)
            addEllipsoid(0.132f, 0.165f, 0.005f, 0.014f, 0.014f, 0.014f, 6, 8, goldR, goldG, goldB)
            addEllipsoid(-0.132f, 0.165f, 0.005f, 0.014f, 0.014f, 0.014f, 6, 8, goldR, goldG, goldB)

            // Cornrow braids on top & back hair cap
            addEllipsoid(0f, 0.295f, -0.02f, 0.136f, 0.08f, 0.142f, 8, 14, hairR, hairG, hairB)
            for (bx in listOf(-0.09f, -0.045f, 0f, 0.045f, 0.09f)) {
                addEllipsoid(bx, 0.345f, -0.01f, 0.020f, 0.028f, 0.138f, 6, 10, hairR, hairG, hairB)
            }
            addEllipsoid(0f, 0.20f, -0.11f, 0.132f, 0.15f, 0.055f, 8, 12, hairR, hairG, hairB)

            // Round dark-framed glasses (thin rims, bridge, subtle tinted lenses, temples)
            addBox(0.062f, 0.232f, 0.145f, 0.095f, 0.075f, 0.020f, 0.06f, 0.06f, 0.08f)
            addBox(-0.062f, 0.232f, 0.145f, 0.095f, 0.075f, 0.020f, 0.06f, 0.06f, 0.08f)
            addBox(0.062f, 0.232f, 0.148f, 0.074f, 0.056f, 0.018f, 0.18f, 0.22f, 0.28f)
            addBox(-0.062f, 0.232f, 0.148f, 0.074f, 0.056f, 0.018f, 0.18f, 0.22f, 0.28f)
            addBox(0f, 0.242f, 0.146f, 0.042f, 0.016f, 0.020f, 0.06f, 0.06f, 0.08f)
            addBox(0.13f, 0.232f, 0.06f, 0.016f, 0.016f, 0.17f, 0.06f, 0.06f, 0.08f)
            addBox(-0.13f, 0.232f, 0.06f, 0.016f, 0.016f, 0.17f, 0.06f, 0.06f, 0.08f)
        }
        val head = torso.addChild(RigPart(headMb.build(), 0f, 0.48f, 0f))

        // 3b. Articulated long falling braid clusters on left & right of head
        fun buildBraidCluster(xSign: Float): RigPart {
            val bMb = MeshBuilder().apply {
                addCylinderY(0f, -0.22f, 0.03f, 0.032f, 0.44f, 12, hairR, hairG, hairB)
                addCylinderY(xSign * 0.02f, -0.25f, -0.04f, 0.030f, 0.50f, 12, hairR, hairG, hairB)
                // Gold beads along braids
                addCylinderY(0f, -0.18f, 0.03f, 0.038f, 0.026f, 12, goldR, goldG, goldB)
                addCylinderY(0f, -0.34f, 0.03f, 0.038f, 0.026f, 12, goldR, goldG, goldB)
                addCylinderY(xSign * 0.02f, -0.28f, -0.04f, 0.036f, 0.026f, 12, goldR, goldG, goldB)
                addCylinderY(xSign * 0.02f, -0.42f, -0.04f, 0.036f, 0.026f, 12, goldR, goldG, goldB)
            }
            return head.addChild(RigPart(bMb.build(), xSign * 0.14f, 0.24f, 0.01f))
        }
        braidLNode = buildBraidCluster(1f)
        braidRNode = buildBraidCluster(-1f)

        // 4. Wide Robe Arms & Forearms + Hands
        val armLMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.08f, 0.08f, 0.08f, 8, 10, robeR, robeG, robeB)
            addTaperedBox(0f, -0.13f, 0f, 0.17f, 0.18f, 0.14f, 0.14f, 0.26f, robeR, robeG, robeB)
        }
        val armL = torso.addChild(RigPart(armLMb.build(), 0.26f, 0.41f, 0f))
        val forearmLMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.068f, 0.068f, 0.068f, 6, 10, robeR, robeG, robeB)
            addTaperedBox(0f, -0.105f, 0f, 0.19f, 0.20f, 0.16f, 0.17f, 0.21f, robeR, robeG, robeB)
            addEllipsoid(0f, -0.245f, 0.015f, 0.044f, 0.060f, 0.038f, 6, 8, skinR, skinG, skinB)
        }
        val forearmL = armL.addChild(RigPart(forearmLMb.build(), 0f, -0.26f, 0f))

        val armRMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.08f, 0.08f, 0.08f, 8, 10, robeR, robeG, robeB)
            addTaperedBox(0f, -0.13f, 0f, 0.17f, 0.18f, 0.14f, 0.14f, 0.26f, robeR, robeG, robeB)
        }
        val armR = torso.addChild(RigPart(armRMb.build(), -0.26f, 0.41f, 0f))
        val forearmRMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.068f, 0.068f, 0.068f, 6, 10, robeR, robeG, robeB)
            addTaperedBox(0f, -0.105f, 0f, 0.19f, 0.20f, 0.16f, 0.17f, 0.21f, robeR, robeG, robeB)
            addEllipsoid(0f, -0.245f, 0.015f, 0.044f, 0.060f, 0.038f, 6, 8, skinR, skinG, skinB)
        }
        val forearmR = armR.addChild(RigPart(forearmRMb.build(), 0f, -0.26f, 0f))
        val weaponA = buildPistolPart(0f, -0.245f, 0.03f)
        forearmR.addChild(weaponA)
        weaponNode = weaponA

        // 5. Legs: Thighs & Shins + Light Heels
        val thighLMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.085f, 0.085f, 0.085f, 8, 10, skinR, skinG, skinB)
            addCylinderY(0f, -0.21f, 0f, 0.072f, 0.42f, 12, skinR, skinG, skinB)
        }
        val thighL = hips.addChild(RigPart(thighLMb.build(), 0.115f, -0.02f, 0f))
        val shinLMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.062f, 0.062f, 0.062f, 6, 10, skinR, skinG, skinB)
            addCylinderY(0f, -0.19f, 0f, 0.056f, 0.38f, 12, skinR, skinG, skinB)
            // Heel sandal
            addBox(0f, -0.415f, 0.04f, 0.11f, 0.07f, 0.22f, shoeR, shoeG, shoeB)
            addBox(0f, -0.43f, -0.05f, 0.04f, 0.06f, 0.04f, shoeR, shoeG, shoeB)
        }
        val shinL = thighL.addChild(RigPart(shinLMb.build(), 0f, -0.42f, 0f))

        val thighRMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.085f, 0.085f, 0.085f, 8, 10, skinR, skinG, skinB)
            addCylinderY(0f, -0.21f, 0f, 0.072f, 0.42f, 12, skinR, skinG, skinB)
        }
        val thighR = hips.addChild(RigPart(thighRMb.build(), -0.115f, -0.02f, 0f))
        val shinRMb = MeshBuilder().apply {
            addEllipsoid(0f, 0f, 0f, 0.062f, 0.062f, 0.062f, 6, 10, skinR, skinG, skinB)
            addCylinderY(0f, -0.19f, 0f, 0.056f, 0.38f, 12, skinR, skinG, skinB)
            addBox(0f, -0.415f, 0.04f, 0.11f, 0.07f, 0.22f, shoeR, shoeG, shoeB)
            addBox(0f, -0.43f, -0.05f, 0.04f, 0.06f, 0.04f, shoeR, shoeG, shoeB)
        }
        val shinR = thighR.addChild(RigPart(shinRMb.build(), 0f, -0.42f, 0f))

        // 6. Articulated Black Robe Skirt Panels + Lower Royal-Blue Stole Tails
        val frontLMb = MeshBuilder().apply {
            addTaperedBox(0f, -0.34f, 0f, 0.30f, 0.05f, 0.22f, 0.05f, 0.68f, robeR, robeG, robeB)
            // Royal blue stole lower tip
            addTaperedBox(0.02f, -0.22f, 0.032f, 0.10f, 0.025f, 0.105f, 0.025f, 0.44f, blueR, blueG, blueB)
        }
        skirtFrontLNode = hips.addChild(RigPart(frontLMb.build(), 0.115f, 0.02f, 0.11f))

        val frontRMb = MeshBuilder().apply {
            addTaperedBox(0f, -0.34f, 0f, 0.30f, 0.05f, 0.22f, 0.05f, 0.68f, robeR, robeG, robeB)
            // Royal blue stole lower tip
            addTaperedBox(-0.02f, -0.22f, 0.032f, 0.10f, 0.025f, 0.105f, 0.025f, 0.44f, blueR, blueG, blueB)
        }
        skirtFrontRNode = hips.addChild(RigPart(frontRMb.build(), -0.115f, 0.02f, 0.11f))

        val backMb = MeshBuilder().apply {
            addTaperedBox(0f, -0.36f, 0f, 0.56f, 0.16f, 0.40f, 0.14f, 0.72f, robeR, robeG, robeB)
        }
        skirtBackNode = hips.addChild(RigPart(backMb.build(), 0f, 0.02f, -0.06f))

        rootNode = hips
        torsoNode = torso
        headNode = head
        armLNode = armL
        forearmLNode = forearmL
        armRNode = armR
        forearmRNode = forearmR
        thighLNode = thighL
        shinLNode = shinL
        thighRNode = thighR
        shinRNode = shinR
    }

    fun updateOnFoot(dt: Float, moveX: Float, moveY: Float, camYaw: Float, sprint: Boolean, grid: SpatialGrid) {
        if (inVehicle != null) {
            val v = inVehicle!!
            pos.set(v.pos)
            yaw = v.yaw
            vel.set(0f, 0f, 0f)
            updateAnimation(dt, false)
            return
        }

        val mag = sqrt(moveX * moveX + moveY * moveY)
        val speed = if (sprint) 8.5f else 4.8f
        if (mag > 0.08f) {
            val forwardX = sin(camYaw)
            val forwardZ = cos(camYaw)
            val rightX = -cos(camYaw)
            val rightZ = sin(camYaw)

            val wx = (forwardX * moveY + rightX * moveX) / mag
            val wz = (forwardZ * moveY + rightZ * moveX) / mag
            vel.x = wx * speed * mag.coerceAtMost(1f)
            vel.z = wz * speed * mag.coerceAtMost(1f)
            val targetYaw = atan2(wx, wz)
            yaw = MathUtil.lerpAngle(yaw, targetYaw, dt * 12f)
        } else {
            vel.x *= (1f - dt * 10f).coerceAtLeast(0f)
            vel.z *= (1f - dt * 10f).coerceAtLeast(0f)
        }

        pos.x += vel.x * dt
        pos.z += vel.z * dt

        val candidates = ArrayList<AABB>(8)
        grid.query(pos.x, pos.z, 1.5f, candidates)
        for (i in candidates.indices) {
            candidates[i].resolveCircleXZ(pos, 0.45f)
        }

        updateAnimation(dt, sprint)
    }

    fun updatePartnerAI(dt: Float, active: Protagonist, grid: SpatialGrid) {
        if (inVehicle != null) {
            pos.set(inVehicle!!.pos)
            yaw = inVehicle!!.yaw
            vel.set(0f, 0f, 0f)
            updateAnimation(dt, false)
            return
        }
        if (partnerCommand == PartnerCommand.WAIT) {
            vel.set(0f, 0f, 0f)
            updateAnimation(dt, false)
            return
        }

        val targetPos = active.inVehicle?.pos ?: active.pos
        val dx = targetPos.x - pos.x
        val dz = targetPos.z - pos.z
        val dist = sqrt(dx * dx + dz * dz)

        var sprinting = false
        if (dist > 3.2f && dist < 80f) {
            sprinting = dist > 8f
            val speed = if (sprinting) 7.5f else 4.5f
            val nx = dx / dist
            val nz = dz / dist
            vel.x = nx * speed
            vel.z = nz * speed
            pos.x += vel.x * dt
            pos.z += vel.z * dt
            yaw = MathUtil.lerpAngle(yaw, atan2(nx, nz), dt * 10f)

            val candidates = ArrayList<AABB>(8)
            grid.query(pos.x, pos.z, 1.5f, candidates)
            for (i in candidates.indices) {
                candidates[i].resolveCircleXZ(pos, 0.45f)
            }
        } else {
            vel.x *= (1f - dt * 10f).coerceAtLeast(0f)
            vel.z *= (1f - dt * 10f).coerceAtLeast(0f)
        }

        updateAnimation(dt, sprinting)
    }

    private fun updateAnimation(dt: Float, sprint: Boolean) {
        idleTime += dt
        val horizSpeed = sqrt(vel.x * vel.x + vel.z * vel.z)
        val isMoving = horizSpeed > 0.25f
        val targetBlend = if (isMoving) (horizSpeed / 4.8f).coerceIn(0f, 1f) else 0f
        val targetRun = if (isMoving && sprint) ((horizSpeed - 4.5f) / 4.0f).coerceIn(0f, 1f) else 0f

        animBlend = MathUtil.lerp(animBlend, targetBlend, (dt * 10f).coerceAtMost(1f))
        runBlend = MathUtil.lerp(runBlend, targetRun, (dt * 8f).coerceAtMost(1f))

        if (animBlend > 0.02f) {
            val gaitFreq = MathUtil.lerp(6.8f, 11.4f, runBlend)
            walkPhase = (walkPhase + dt * gaitFreq) % (2f * PI.toFloat())
        }

        val strideAmp = MathUtil.lerp(0.55f, 0.96f, runBlend) * animBlend
        val legPhaseL = sin(walkPhase)
        val legPhaseR = -legPhaseL
        val piF = PI.toFloat()

        // Vertical hip bob & natural weight shift (yaw + roll)
        hipBobY = -abs(sin(walkPhase)) * 0.055f * animBlend * (1f + 0.35f * runBlend)
        rootNode?.rotYaw = legPhaseL * 0.08f * animBlend
        rootNode?.rotRoll = legPhaseL * 0.045f * animBlend + sin(idleTime * 1.1f) * 0.015f * (1f - animBlend)

        // Thighs swing (-pitch = forward, +pitch = backward)
        thighLNode?.rotPitch = -legPhaseL * strideAmp
        thighRNode?.rotPitch = -legPhaseR * strideAmp
        thighLNode?.rotRoll = 0.02f * animBlend
        thighRNode?.rotRoll = -0.02f * animBlend

        // Knees bend backward (+pitch) during swing phase
        val swingL = cos(walkPhase).coerceAtLeast(0f)
        val swingR = cos(walkPhase + piF).coerceAtLeast(0f)
        shinLNode?.rotPitch = (0.06f + swingL * (0.62f + 0.45f * runBlend)) * animBlend
        shinRNode?.rotPitch = (0.06f + swingR * (0.62f + 0.45f * runBlend)) * animBlend

        // Opposite arms swing & elbow bend forward (-pitch) + natural shoulder roll
        val idleSway = sin(idleTime * 2.1f) * 0.03f * (1f - animBlend)
        armLNode?.rotPitch = -legPhaseR * strideAmp * 0.72f + idleSway
        armRNode?.rotPitch = -legPhaseL * strideAmp * 0.72f - idleSway
        armLNode?.rotRoll = 0.08f + (0.04f * runBlend + legPhaseR * 0.04f) * animBlend
        armRNode?.rotRoll = -0.08f - (0.04f * runBlend + legPhaseL * 0.04f) * animBlend

        forearmLNode?.rotPitch = -(0.14f + (0.28f + 0.55f * runBlend) * (0.5f + 0.5f * legPhaseR) * animBlend)
        val baseForearmRPitch = -(0.14f + (0.28f + 0.55f * runBlend) * (0.5f + 0.5f * legPhaseL) * animBlend)

        // Weapon draw, aim & recoil blend on right arm
        if (aimTimer > 0f) aimTimer = (aimTimer - dt).coerceAtLeast(0f)
        if (recoilTimer > 0f) recoilTimer = (recoilTimer - dt).coerceAtLeast(0f)
        val targetDraw = if (aimTimer > 0f) 1f else 0f
        weaponDrawBlend = MathUtil.lerp(weaponDrawBlend, targetDraw, (dt * 14f).coerceAtMost(1f))
        weaponVisible = weaponDrawBlend > 0.15f
        weaponNode?.visible = weaponVisible

        val recoilKick = if (recoilTimer > 0f) sin((recoilTimer / 0.14f) * PI.toFloat()) * 0.34f else 0f
        if (weaponDrawBlend > 0.01f) {
            val baseArmRPitch = armRNode?.rotPitch ?: 0f
            val baseArmRRoll = armRNode?.rotRoll ?: 0f
            armRNode?.rotPitch = MathUtil.lerp(baseArmRPitch, -1.45f - recoilKick, weaponDrawBlend)
            armRNode?.rotRoll = MathUtil.lerp(baseArmRRoll, -0.05f, weaponDrawBlend)
            forearmRNode?.rotPitch = MathUtil.lerp(baseForearmRPitch, -0.10f - recoilKick * 0.5f, weaponDrawBlend)
            // Keep pistol pointing forward relative to forearm
            weaponNode?.rotPitch = 1.48f
        } else {
            forearmRNode?.rotPitch = baseForearmRPitch
        }

        // Torso counter-twist, counter-roll & sprint lean
        val breath = sin(idleTime * 2.1f) * 0.025f * (1f - animBlend)
        torsoNode?.rotYaw = -legPhaseL * 0.14f * animBlend
        torsoNode?.rotRoll = -legPhaseL * 0.04f * animBlend
        torsoNode?.rotPitch = (0.06f + 0.16f * runBlend) * animBlend + breath

        // Head stabilization & subtle idle look
        headNode?.rotPitch = -(torsoNode?.rotPitch ?: 0f) * 0.65f
        headNode?.rotYaw = -(torsoNode?.rotYaw ?: 0f) * 0.55f + sin(idleTime * 0.85f) * 0.07f * (1f - animBlend)
        headNode?.rotRoll = -(torsoNode?.rotRoll ?: 0f) * 0.5f

        // Smooth secondary braid sway (Ana Clara)
        val lag = (dt * 12f).coerceAtMost(1f)
        val targetBraidPitch = (0.08f + 0.36f * runBlend) * animBlend + sin(walkPhase * 2f) * 0.05f * animBlend
        val targetBraidRoll = 0.05f + abs(sin(walkPhase)) * 0.08f * animBlend
        braidLNode?.let {
            it.rotPitch = MathUtil.lerp(it.rotPitch, targetBraidPitch, lag)
            it.rotRoll = MathUtil.lerp(it.rotRoll, targetBraidRoll, lag)
        }
        braidRNode?.let {
            it.rotPitch = MathUtil.lerp(it.rotPitch, targetBraidPitch, lag)
            it.rotRoll = MathUtil.lerp(it.rotRoll, -targetBraidRoll, lag)
        }

        // Coat / Robe skirt panels respond smoothly to leg stride
        if (id == CharacterId.ANA_CLARA) {
            val frontPitchL = (-legPhaseL * strideAmp * 0.85f).coerceAtMost(-0.04f)
            val frontPitchR = (-legPhaseR * strideAmp * 0.85f).coerceAtMost(-0.04f)
            val backPush = (abs(legPhaseL) * strideAmp * 0.45f).coerceAtLeast(0.05f)
            skirtFrontLNode?.let { it.rotPitch = MathUtil.lerp(it.rotPitch, frontPitchL, lag) }
            skirtFrontRNode?.let { it.rotPitch = MathUtil.lerp(it.rotPitch, frontPitchR, lag) }
            skirtBackNode?.let { it.rotPitch = MathUtil.lerp(it.rotPitch, backPush, lag) }
        } else {
            val backPitch = (0.08f + 0.30f * runBlend) * animBlend + abs(sin(walkPhase)) * 0.08f * animBlend
            val sideRollL = 0.04f + abs(legPhaseL) * 0.14f * animBlend
            val sideRollR = -0.04f - abs(legPhaseR) * 0.14f * animBlend
            skirtBackNode?.let { it.rotPitch = MathUtil.lerp(it.rotPitch, backPitch, lag) }
            skirtFrontLNode?.let { it.rotRoll = MathUtil.lerp(it.rotRoll, sideRollL, lag) }
            skirtFrontRNode?.let { it.rotRoll = MathUtil.lerp(it.rotRoll, sideRollR, lag) }
        }

        updateRigMatrices()
    }

    fun triggerFire() {
        aimTimer = 2.6f
        recoilTimer = 0.14f
    }

    private fun buildPistolPart(px: Float, py: Float, pz: Float): RigPart {
        val mb = MeshBuilder().apply {
            // Grip
            addBox(0f, -0.045f, -0.015f, 0.032f, 0.095f, 0.048f, 0.12f, 0.12f, 0.14f)
            // Slide & barrel
            addBox(0f, 0.02f, 0.055f, 0.036f, 0.042f, 0.18f, 0.22f, 0.24f, 0.28f)
            // Muzzle tip
            addBox(0f, 0.02f, 0.15f, 0.024f, 0.024f, 0.025f, 0.08f, 0.08f, 0.09f)
        }
        return RigPart(mb.build(), px, py, pz)
    }

    fun refreshRig() {
        updateRigMatrices()
    }

    private fun updateRigMatrices() {
        rootWorldMat.setTRS(pos.x, pos.y + hipBobY, pos.z, yaw)
        rootNode?.updateWorldMatrices(rootWorldMat)
    }

    fun draw(uModel: Int) {
        rootNode?.draw(uModel)
    }

    fun drawShadow(uLightMvp: Int, lightSpaceMat: Mat4) {
        rootNode?.drawShadow(uLightMvp, lightSpaceMat, shadowTmpMat)
    }

    fun release() {
        rootNode?.release()
    }
}
