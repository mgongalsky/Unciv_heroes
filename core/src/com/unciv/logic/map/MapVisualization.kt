package com.unciv.logic.map

import com.badlogic.gdx.math.Vector2
import com.unciv.logic.GameInfo
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.PlayerType
import com.unciv.pure.application.scenario.MapObservation

/** Видимость для отрисовки мира. Не добавляет клеток в разведку и не даёт права на игровые действия. */
class MapVisualization(val gameInfo: GameInfo, val viewingCiv: CivilizationInfo) {
    /** Настройка относится к игроку за экраном, даже если выделен объект другой стороны. */
    val observingMap: Boolean get() = MapObservation.enabled(
        gameInfo.gameParameters.showEntireMap, gameInfo.gameParameters.isOnlineMultiplayer,
        viewingCiv.playerType == PlayerType.Human, viewingCiv.isSpectator()
    )

    /** В обычной партии весь пройденный чужим юнитом путь должен быть виден игроку. */
    fun isUnitPastVisible(unit: MapUnit): Boolean {
        if (observingMap || unit.civInfo == viewingCiv) return true
        val checkPositions = sequenceOf(unit.movementMemories.asSequence().map { it.position }, sequenceOf(unit.getTile().position)).flatten()
        return checkPositions.all { gameInfo.tileMap[it] in viewingCiv.viewableTiles }
            && (!unit.isInvisible(viewingCiv) || unit.getTile() in viewingCiv.viewableInvisibleUnitsTiles)
    }

    /** Открытая карта показывает совершённые действия. Планы чужих юнитов остаются скрыты. */
    fun isUnitFutureVisible(unit: MapUnit) = viewingCiv.isSpectator() || unit.civInfo == viewingCiv

    /** Обычно для показа чужой атаки нужен обзор её начала или цели. */
    fun isAttackVisible(attacker: CivilizationInfo, source: Vector2, target: Vector2) =
        observingMap || attacker == viewingCiv || gameInfo.tileMap[source] in viewingCiv.viewableTiles ||
            gameInfo.tileMap[target] in viewingCiv.viewableTiles
}
