package com.unciv.scenario.protocol

/** Карта и квитанция сняты одновременно. Тактика доступна только участникам столкновения. */
data class ScenarioSnapshot(
    val version: Int, val cursor: ScenarioCursor, val round: Int, val activePlayer: String?,
    val viewer: String?, val gold: Int?, val tiles: List<ScenarioTile>, val scene: ScenarioScene?,
    val battle: ScenarioBattleView? = null
)

/** Для клетки под туманом передаётся только запомненное улучшение вместе с координатами. */
data class ScenarioTile(
    val position: ScenarioPoint, val visible: Boolean, val improvement: String?,
    val terrain: String? = null, val city: ScenarioCityView? = null,
    val units: List<ScenarioUnitView> = emptyList()
)

/** Идентификатор для покупки и очередь доступны только владельцу города. */
data class ScenarioCityView(val name: String, val id: String?, val queue: List<String>?)

/** Остаток движения передаётся только владельцу юнита. */
data class ScenarioUnitView(val id: Int, val name: String, val owner: String, val movement: Float?)

/** Текущая сцена без исходного события, скрытых условий и последствий выбора. */
data class ScenarioScene(
    val sequence: Long, val reference: String, val cinematic: Boolean,
    val node: String?, val choices: List<String>
)
