package com.unciv.scenario.protocol

/** Тактические координаты относятся только к полю текущего боя. */
data class ScenarioBattleView(
    val revision: Long, val currentTroop: Int, val troops: List<ScenarioTroop>,
    val options: List<ScenarioOption>
)

/** Состояние участвующего отряда без ссылок на армию мира. */
data class ScenarioTroop(
    val id: Int, val attacker: Boolean, val name: String, val amount: Int,
    val health: Int, val position: ScenarioPoint?
)

/** Варианты действий в порядке, зафиксированном до следующего тактического хода. */
data class ScenarioOption(val kind: String, val target: ScenarioPoint? = null, val from: ScenarioPoint? = null)
