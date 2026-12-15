package com.asfaltoneon.game.systems

import com.asfaltoneon.game.physics.Vec3

enum class ObjectiveType { GO_TO, INVESTIGATE }

data class MissionObjective(
    val description: String,
    val type: ObjectiveType,
    val targetPos: Vec3
)

data class MissionDefinition(
    val id: String,
    val title: String,
    val rewardMoney: Int,
    val rewardRep: Int,
    val objectives: List<MissionObjective>
)

data class ClueItem(
    val id: String,
    val title: String,
    val detail: String,
    val isCulpritLink: Boolean
)

class MissionSystem {
    val missions = listOf(
        MissionDefinition(
            "ato1_prova1",
            "Ato 1: Prova Número Um",
            1200,
            50,
            listOf(
                MissionObjective("Vá até a Baixa do Porto (-100, -140)", ObjectiveType.GO_TO, Vec3(-100f, 0f, -140f)),
                MissionObjective("Use a Dedução para investigar o contêiner", ObjectiveType.INVESTIGATE, Vec3(-100f, 0f, -140f))
            )
        ),
        MissionDefinition(
            "ato1_balanco",
            "Ato 1: Balanço Adulterado",
            1800,
            80,
            listOf(
                MissionObjective("Vá ao Centro Espelhado (80, 0)", ObjectiveType.GO_TO, Vec3(80f, 0f, 0f)),
                MissionObjective("Volte ao escritório do Gabriel (-100, 40)", ObjectiveType.GO_TO, Vec3(-100f, 0f, 40f))
            )
        ),
        MissionDefinition(
            "ato1_sinal",
            "Ato 1: Sinal Aberto",
            2500,
            120,
            listOf(
                MissionObjective("Encontre a Orla da Maré (140, -140)", ObjectiveType.GO_TO, Vec3(140f, 0f, -140f))
            )
        )
    )

    val clues = listOf(
        ClueItem("c1", "Manifesto de Carga #402", "Assinado por Augusto Valença (Grupo Meridiano).", true),
        ClueItem("c2", "Transferência Offshore", "Conta fantasma ligada ao porto.", true),
        ClueItem("c3", "Recibo de Combustível", "Abastecimento comum na Vila Garoa.", false)
    )

    var currentMissionIndex = 0
    var currentObjectiveIndex = 0
    var allCompleted = false

    fun currentMission(): MissionDefinition? =
        if (!allCompleted && currentMissionIndex in missions.indices) missions[currentMissionIndex] else null

    fun currentObjective(): MissionObjective? {
        val m = currentMission() ?: return null
        return if (currentObjectiveIndex in m.objectives.indices) m.objectives[currentObjectiveIndex] else null
    }

    fun update(playerPos: Vec3, deductionActive: Boolean, onMissionComplete: (MissionDefinition) -> Unit) {
        val m = currentMission() ?: return
        val obj = currentObjective() ?: return
        val dist = playerPos.distanceTo(obj.targetPos)

        val completed = when (obj.type) {
            ObjectiveType.GO_TO -> dist < 10f
            ObjectiveType.INVESTIGATE -> dist < 12f && deductionActive
        }

        if (completed) {
            currentObjectiveIndex++
            if (currentObjectiveIndex >= m.objectives.size) {
                onMissionComplete(m)
                currentObjectiveIndex = 0
                currentMissionIndex++
                if (currentMissionIndex >= missions.size) {
                    allCompleted = true
                }
            }
        }
    }
}
