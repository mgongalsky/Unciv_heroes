package com.unciv.logic.automation

import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.pure.domain.ai.ArmyBudget

/** Передаёт в бюджет найма численность армии и текущие заказы всех городов стороны. */
internal object AiRecruitment {
    fun canRecruit(civ: CivilizationInfo): Boolean {
        if (AiStrategy.styleFor(civ) == null) return true
        val queued = civ.cities.count { city ->
            val name = city.cityConstructions.currentConstructionFromQueue
            civ.gameInfo.ruleSet.units[name]?.isMilitary() == true
        }
        return ArmyBudget.canRecruit(
            civ.gold, civ.statsForNextTurn.gold, civ.cities.size,
            civ.getCivUnits().count { it.baseUnit.isMilitary() }, queued
        )
    }
}
