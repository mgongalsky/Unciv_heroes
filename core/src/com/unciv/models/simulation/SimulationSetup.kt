package com.unciv.models.simulation

import com.unciv.Constants
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.MapSize
import com.unciv.logic.map.MapSizeNew
import com.unciv.models.metadata.GameSetupInfo
import com.unciv.models.metadata.Player
import com.unciv.models.ruleset.RulesetCache
import com.unciv.pure.application.scenario.ResolveVictoryOptionsUseCase
import com.unciv.pure.domain.victory.CaptureCityObjective

/** Общие параметры консольного запуска и проверки двух ИИ без экрана новой игры. */
object SimulationSetup {
    /** Каждый запуск получает собственные настройки и список доступных обычных побед. */
    fun twoAi(seed: Long = 42L): GameSetupInfo = GameSetupInfo().apply {
        require(seed != 0L) { "A reproducible simulation requires a non-zero map seed" }
        gameParameters.apply {
            difficulty = "Chieftain"
            noBarbarians = true
            numberOfCityStates = 0
            players = arrayListOf(
                Player("China").apply { playerType = PlayerType.AI },
                Player("Greece").apply { playerType = PlayerType.AI }
            )
            val available = RulesetCache.getComplexRuleset(this).victories.keys.filterNot {
                it == Constants.neutralVictoryType || it == CaptureCityObjective.VICTORY_TYPE
            }
            victoryTypes = ArrayList(ResolveVictoryOptionsUseCase.execute(available, null, null))
            victorySelectionInitialized = true
        }
        mapParameters.mapSize = MapSizeNew(MapSize.Tiny)
        mapParameters.seed = seed
        mapParameters.noRuins = true
        mapParameters.noNaturalWonders = true
    }
}
