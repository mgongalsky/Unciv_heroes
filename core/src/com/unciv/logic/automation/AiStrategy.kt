package com.unciv.logic.automation

import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.PlayerType
import com.unciv.pure.application.ai.SelectAiStyle

/** Одинаковый выбор стратегии для дипломатии, найма и действий на карте. */
object AiStrategy {
    fun styleFor(civ: CivilizationInfo) = SelectAiStyle.resolve(
        computer = civ.playerType == PlayerType.AI,
        major = civ.isMajorCiv() && !civ.isSpectator() && !civ.isBarbarian() && !civ.isCityState(),
        overrideStyle = civ.gameInfo.aiStyleOverrides[civ.civName]
    )
}
