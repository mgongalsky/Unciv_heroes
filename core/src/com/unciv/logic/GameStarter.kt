package com.unciv.logic

import com.unciv.Constants
import com.unciv.UncivGame
import com.unciv.logic.civilization.AlertType
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.civilization.PopupAlert
import com.unciv.logic.map.TileInfo
import com.unciv.logic.map.TileMap
import com.unciv.logic.map.mapgenerator.MapGenerator
import com.unciv.models.metadata.GameParameters
import com.unciv.models.metadata.GameSetupInfo
import com.unciv.models.ruleset.ModOptionsConstants
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.models.translations.equalsPlaceholderText
import com.unciv.models.translations.getPlaceholderParameters
import com.unciv.pure.application.scenario.SessionParticipant
import com.unciv.pure.application.scenario.SessionParticipants
import com.unciv.utils.debug
import java.util.*

object GameStarter {

    /** Обычный запуск сохраняет настройки только после успешного создания мира. */
    fun startNewGame(gameSetupInfo: GameSetupInfo): GameInfo = startNewGame(gameSetupInfo) { setup ->
        UncivGame.Current.settings.apply {
            lastGameSetup = setup
            save()
        }
    }

    /** Callback позволяет изолировать запись настроек, сохраняя настоящий запуск игры. */
    fun startNewGame(gameSetupInfo: GameSetupInfo, saveSetup: (GameSetupInfo) -> Unit): GameInfo =
        GameSessionFactory(gameSetupInfo).create(saveSetup)
}

private const val consoleTimings = false

/** Один экземпляр на запуск. Нормализация параметров и выбор стартовых мест работают с одним снимком. */
private class GameSessionFactory(request: GameSetupInfo) {
    // Ссылка на файл нужна при запуске карты, но не входит в сериализованные настройки.
    private val gameSetupInfo = GameSetupInfo(request).also { it.mapFile = request.mapFile }
    // Выбор наций и стартовых мест не расходует поток решений участников.
    private val setupRandom = com.unciv.pure.domain.scenario.ScenarioRandom(
        gameSetupInfo.mapParameters.run {
            if (name.isEmpty() && seed == 0L) reseed()
            seed xor 0x5354415254L
        }
    )

    /** Публикует настройки только после создания участников, стартовых армий и вступлений. */
    fun create(saveSetup: (GameSetupInfo) -> Unit): GameInfo {
        if (consoleTimings)
            debug(
                "\nGameStarter run with parameters %s, map %s",
                gameSetupInfo.gameParameters,
                gameSetupInfo.mapParameters
            )
        val gameInfo = GameInfo()
        lateinit var tileMap: TileMap
        val scenarioParticipants = linkedMapOf<String, CivilizationInfo>()
        gameSetupInfo.gameParameters.mods.removeAll { !RulesetCache.containsKey(it) }
        val baseRulesetInMods =
                gameSetupInfo.gameParameters.mods.firstOrNull { RulesetCache[it]!!.modOptions.isBaseRuleset }
        if (baseRulesetInMods != null) gameSetupInfo.gameParameters.baseRuleset = baseRulesetInMods
        if (!RulesetCache.containsKey(gameSetupInfo.gameParameters.baseRuleset))
            gameSetupInfo.gameParameters.baseRuleset = RulesetCache.getVanillaRuleset().name
        gameInfo.gameParameters = gameSetupInfo.gameParameters
        val ruleset = RulesetCache.getComplexRuleset(gameInfo.gameParameters)
        val mapGen = MapGenerator(ruleset)
        if (!ruleset.speeds.containsKey(gameSetupInfo.gameParameters.speed))
            gameSetupInfo.gameParameters.speed = ruleset.speeds.keys.first()
        if (gameSetupInfo.mapParameters.name != "") runAndMeasure("loadMap") {
            tileMap = MapSaver.loadMap(gameSetupInfo.mapFile!!)
        } else runAndMeasure("generateMap") {
            addCivilizations(gameSetupInfo.gameParameters, gameInfo, ruleset, existingMap = false)
            tileMap = mapGen.generateMap(
                gameSetupInfo.mapParameters,
                gameSetupInfo.gameParameters,
                gameInfo.civilizations
            )
            tileMap.mapParameters = gameSetupInfo.mapParameters
            gameInfo.civilizations.clear()
        }
        // Проверяем ограничения до создания участников и городов, даже при обходе меню.
        com.unciv.logic.map.ScenarioMapValidation.validateStructure(tileMap)
        val victorySettings = tileMap.scenarioVictorySettings?.deepCopy()
        if (victorySettings != null) {
            val resolved = com.unciv.pure.application.scenario.ResolveVictoryOptionsUseCase.execute(
                ruleset.victories.keys, victorySettings, gameInfo.gameParameters.victoryTypes
            )
            if (com.unciv.pure.domain.victory.CaptureCityObjective.VICTORY_TYPE in resolved)
                require(victorySettings.captureObjectives.isNotEmpty()) { "Enabled CaptureCity victory has no objectives" }
            require(gameInfo.gameParameters.players.none {
                it.scenarioSlotId.isNotEmpty() && it.chosenCiv == Constants.spectator
            }) { "A spectator cannot occupy a scenario player slot" }
            gameInfo.gameParameters = gameInfo.gameParameters.clone()
            gameInfo.gameParameters.victoryTypes = ArrayList(resolved)
        }
        tileMap.scenarioVictorySettings = victorySettings
        runAndMeasure("addCivilizations") {
            gameInfo.tileMap = tileMap
            tileMap.gameInfo = gameInfo
            addCivilizations(
                gameInfo.gameParameters, gameInfo, ruleset, existingMap = true,
                scenarioParticipants = scenarioParticipants
            )
            gameInfo.scenarioVictoryParticipants.putAll(scenarioParticipants.mapValues { it.value.civName })
        }
        runAndMeasure("Remove units") {
            for (tile in tileMap.values)
                for (unit in tile.getUnits())
                    if (gameInfo.civilizations.none { it.civName == unit.owner }) {
                        unit.currentTile = tile
                        unit.setTransients(ruleset)
                        unit.removeFromTile()
                    }
        }
        if (tileMap.continentSizes.isEmpty()) runAndMeasure("assignContinents") {
            tileMap.assignContinents(TileMap.AssignContinentsMode.Ensure)
        }
        runAndMeasure("setTransients") {
            gameInfo.difficulty = gameSetupInfo.gameParameters.difficulty
            gameInfo.setTransients()
            tileMap.setStartingLocationsTransients()
        }
        runAndMeasure("scenarioCities") {
            if (tileMap.scenarioCities.isNotEmpty() || tileMap.scenarioPlayerSlots.isNotEmpty())
                com.unciv.logic.city.InstantiateScenarioCitiesUseCase.execute(
                    gameInfo,
                    scenarioParticipants
                )
        }
        runAndMeasure("addCivStartingUnits") { addCivStartingUnits(gameInfo) }
        prepareStartingVillages(gameInfo)
        runAndMeasure("Policies") { addCivPolicies(gameInfo, ruleset) }
        runAndMeasure("Techs and Stats") { addCivTechs(gameInfo, ruleset, gameSetupInfo) }
        runAndMeasure("Starting stats") { addCivStats(gameInfo) }
        if (tileMap.scenarioCities.isNotEmpty()) {
            for (civ in gameInfo.civilizations.filter { it.cities.isNotEmpty() }) {
                civ.initialSetCitiesConnectedToCapitalTransients()
                civ.updateSightAndResources()
                for (city in civ.cities) city.population.autoAssignPopulation()
                civ.updateStatsForNextTurn()
            }
        }
        tileMap.clearStartingLocations()
        for (tile in tileMap.values)
            for (unit in tile.getUnits()) unit.currentMovement = unit.getMaxMovement().toFloat()
        addPlayerIntros(gameInfo)
        saveSetup(GameSetupInfo(gameSetupInfo).also { it.mapFile = gameSetupInfo.mapFile })
        return gameInfo
    }

    private fun runAndMeasure(text: String, action: () -> Unit) {
        if (!consoleTimings) return action()
        val startNanos = System.nanoTime()
        action()
        val delta = System.nanoTime() - startNanos
        debug("GameStarter.%s took %s.%sms", text, delta / 1000000L, (delta / 10000L).rem(100))
    }

    /** После подготовки мира ставит сюжетное вступление и сохраняет прежние вступления наций. */
    private fun addPlayerIntros(gameInfo: GameInfo) {
        com.unciv.logic.story.StoryRuntime.startMission(gameInfo)
        gameInfo.civilizations.filter {
            it.playerType == PlayerType.Human && it.nation.startIntroPart1.isNotEmpty()
        }.forEach { it.popupAlerts.add(PopupAlert(AlertType.StartIntro, "")) }
    }

    private fun addCivTechs(gameInfo: GameInfo, ruleset: Ruleset, gameSetupInfo: GameSetupInfo) {
        for (civInfo in gameInfo.civilizations.filter { !it.isBarbarian() }) {
            if (!civInfo.isPlayerCivilization())
                for (tech in gameInfo.getDifficulty().aiFreeTechs) civInfo.tech.addTechnology(tech)
            for (unique in civInfo.getMatchingUniques(UniqueType.StartsWithTech)) {
                val techName = unique.params[0]
                if (ruleset.technologies.containsKey(techName) && !civInfo.tech.isResearched(techName))
                    civInfo.tech.addTechnology(techName)
            }
            if (civInfo.isSpectator())
                for (tech in ruleset.technologies.values)
                    if (!civInfo.tech.isResearched(tech.name)) civInfo.tech.addTechnology(tech.name)
            for (tech in ruleset.technologies.values.filter {
                ruleset.eras[it.era()]!!.eraNumber < ruleset.eras[gameSetupInfo.gameParameters.startingEra]!!.eraNumber
            }) if (!civInfo.tech.isResearched(tech.name)) civInfo.tech.addTechnology(tech.name)
            civInfo.popupAlerts.clear()
        }
    }

    private fun addCivPolicies(gameInfo: GameInfo, ruleset: Ruleset) {
        for (civInfo in gameInfo.civilizations.filter { !it.isBarbarian() }) {
            for (unique in civInfo.getMatchingUniques(UniqueType.StartsWithPolicy)) {
                val policyName = unique.params[0]
                if (ruleset.policies.containsKey(policyName) && !civInfo.policies.isAdopted(policyName)) {
                    val policyToAdopt = ruleset.policies[policyName]!!
                    civInfo.policies.run { freePolicies++; adopt(policyToAdopt) }
                }
            }
        }
    }

    private fun addCivStats(gameInfo: GameInfo) {
        val era = gameInfo.ruleSet.eras[gameInfo.gameParameters.startingEra]!!
        for (civInfo in gameInfo.civilizations.filter { !it.isBarbarian() }) {
            civInfo.addGold((era.startingGold * gameInfo.speed.goldCostModifier).toInt())
            civInfo.policies.addCulture((era.startingCulture * gameInfo.speed.cultureCostModifier).toInt())
        }
    }

    /** Связывает стабильные слоты с результатом выбора наций, включая Random. */
    private fun addCivilizations(
        newGameParameters: GameParameters,
        gameInfo: GameInfo,
        ruleset: Ruleset,
        existingMap: Boolean,
        scenarioParticipants: MutableMap<String, CivilizationInfo>? = null
    ) {
        val participants = mutableListOf<SessionParticipant>()
        val availableCivNames = Stack<String>()
        availableCivNames.addAll(ruleset.nations.filter { it.value.isMajorCiv() }.keys.shuffled(setupRandom))
        availableCivNames.removeAll(newGameParameters.players.map { it.chosenCiv }.toSet())
        val startingTechs = ruleset.technologies.values.filter { it.hasUnique(UniqueType.StartingTech) }
        if (!newGameParameters.noBarbarians && ruleset.nations.containsKey(Constants.barbarians))
            gameInfo.civilizations.add(CivilizationInfo(Constants.barbarians))
        val civNamesWithStartingLocations = if (existingMap) gameInfo.tileMap.startingLocationsByNation.keys else emptySet()
        val presetMajors = Stack<String>()
        presetMajors.addAll(availableCivNames.filter { it in civNamesWithStartingLocations })
        for (player in newGameParameters.players.sortedBy { it.chosenCiv == Constants.random }) {
            val nationName = when {
                player.chosenCiv != Constants.random -> player.chosenCiv
                presetMajors.isNotEmpty() -> presetMajors.pop()
                else -> availableCivNames.pop()
            }
            availableCivNames.remove(nationName)
            val playerCiv = CivilizationInfo(nationName)
            for (tech in startingTechs) playerCiv.tech.techsResearched.add(tech.name)
            playerCiv.playerType = player.playerType
            playerCiv.playerId = player.playerId
            if (scenarioParticipants != null) {
                participants.add(SessionParticipant(
                    nationName, playerCiv.isPlayerCivilization(),
                    ruleset.nations.getValue(nationName).isMajorCiv(), player.scenarioSlotId
                ))
            }
            gameInfo.civilizations.add(playerCiv)
        }
        if (scenarioParticipants != null) {
            val slots = gameInfo.tileMap.scenarioPlayerSlots
            // На обычной карте могут остаться назначения из предыдущего выбора в меню.
            val bindings = if (slots.isEmpty()) {
                participants.filter { it.slotId.isNotEmpty() }.associate { it.slotId to it.name }
            } else SessionParticipants.bindings(slots, participants)
            for ((slot, name) in bindings) scenarioParticipants[slot] = gameInfo.getCivilization(name)
        }
        val availableCityStatesNames = Stack<String>()
        availableCityStatesNames.addAll(ruleset.nations.filter {
            it.value.isCityState() && !it.value.hasUnique(UniqueType.CityStateDeprecated)
        }.keys.shuffled(setupRandom).sortedBy { it in civNamesWithStartingLocations })
        var addedCityStates = 0
        while (addedCityStates < newGameParameters.numberOfCityStates) {
            if (availableCityStatesNames.isEmpty()) break
            val civ = CivilizationInfo(availableCityStatesNames.pop())
            if (civ.cityStateFunctions.initCityState(ruleset, newGameParameters.startingEra, availableCivNames)) {
                gameInfo.civilizations.add(civ)
                addedCityStates++
            }
        }
    }

    /** Сценарные герои создаются до обычных войск; их владельцы не получают дополнительный стартовый отряд. */
    private fun addCivStartingUnits(gameInfo: GameInfo) {
        val ruleSet = gameInfo.ruleSet
        val tileMap = gameInfo.tileMap
        val startingEra = gameInfo.gameParameters.startingEra
        val scenarioHeroes =
                com.unciv.logic.scenario.InstantiateScenarioHeroesUseCase.execute(gameInfo)
        val heroOwners = scenarioHeroes.mapTo(HashSet()) { it.owner }
        // В миссии без города авторская позиция героя заменяет случайный стартовый ориентир.
        for (hero in scenarioHeroes.distinctBy { it.owner }) {
            tileMap.removeStartingLocations(hero.owner)
            tileMap.addStartingLocation(hero.owner, hero.currentTile)
        }
        for (civ in gameInfo.civilizations.filter { it.cities.isNotEmpty() }) {
            val capital = civ.getCapital() ?: continue
            tileMap.removeStartingLocations(civ.civName)
            tileMap.addStartingLocation(civ.civName, capital.getCenterTile())
        }
        val startScores = HashMap<TileInfo, Float>(tileMap.values.size)
        for (tile in tileMap.values) startScores[tile] = tile.getTileStartScore()
        val allCivs = gameInfo.civilizations.filter { !it.isBarbarian() }
        val landTilesInBigEnoughGroup = getCandidateLand(allCivs.size, tileMap, startScores)
        val civNamesWithStartingLocations = tileMap.startingLocationsByNation.keys
        val bestCivs =
                allCivs.filter { !it.isCityState() || it.civName in civNamesWithStartingLocations }
        val bestLocations =
                getStartingLocations(bestCivs, tileMap, landTilesInBigEnoughGroup, startScores)
        for ((civ, tile) in bestLocations) {
            tileMap.removeStartingLocations(civ.civName)
            tileMap.addStartingLocation(civ.civName, tile)
        }
        val startingLocations =
                getStartingLocations(allCivs, tileMap, landTilesInBigEnoughGroup, startScores)
        val settlerLikeUnits = ruleSet.units.filter { it.value.hasUnique(UniqueType.FoundCity) }
        for (civ in gameInfo.civilizations.filter { !it.isBarbarian() && !it.isSpectator() }) {
            val startingLocation = startingLocations[civ]!!
            if (civ.civName in heroOwners || (civ.cities.isNotEmpty() && civ.getCivUnits()
                        .any())
            ) continue
            for (tile in startingLocation.getTilesInDistance(3)) {
                if (tile.improvement != null && tile.getTileImprovement()!!
                            .isAncientRuinsEquivalent()
                )
                    tile.changeImprovement(null)
            }
            val startingUnits = ruleSet.eras[startingEra]!!.getStartingUnits().toMutableList()
            val eraUnitReplacement = ruleSet.eras[startingEra]!!.startingMilitaryUnit
            startingUnits.addAll(
                when {
                    civ.isPlayerCivilization() -> gameInfo.getDifficulty().playerBonusStartingUnits
                    civ.isMajorCiv() -> gameInfo.getDifficulty().aiMajorCivBonusStartingUnits
                    else -> gameInfo.getDifficulty().aiCityStateBonusStartingUnits
                }
            )
            fun getEquivalentUnit(civ: CivilizationInfo, unitParam: String): String? {
                var unit = unitParam
                if (unit == Constants.eraSpecificUnit) unit = eraUnitReplacement
                if (unit == Constants.settler && Constants.settler !in ruleSet.units) {
                    val buildableSettlerLikeUnits = settlerLikeUnits.filter {
                        it.value.isBuildable(civ) && it.value.isCivilian()
                    }
                    if (buildableSettlerLikeUnits.isEmpty()) return null
                    return civ.getEquivalentUnit(buildableSettlerLikeUnits.keys.random(setupRandom)).name
                }
                if (unit == "Worker" && "Worker" !in ruleSet.units) {
                    val buildableWorkerLikeUnits = ruleSet.units.filter {
                        it.value.hasUnique(UniqueType.BuildImprovements) && it.value.isBuildable(civ) && it.value.isCivilian()
                    }
                    if (buildableWorkerLikeUnits.isEmpty()) return null
                    return civ.getEquivalentUnit(buildableWorkerLikeUnits.keys.random(setupRandom)).name
                }
                return civ.getEquivalentUnit(unit).name
            }
            if (civ.isCityState() && !ruleSet.modOptions.uniques.contains(ModOptionsConstants.allowCityStatesSpawnUnits)) {
                val startingSettlers = startingUnits.filter { settlerLikeUnits.contains(it) }
                startingUnits.clear()
                startingUnits.add(startingSettlers.random(setupRandom))
            }
            if (civ.playerType == PlayerType.Human && gameInfo.gameParameters.oneCityChallenge) {
                val startingSettlers = startingUnits.filter { settlerLikeUnits.contains(it) }
                startingUnits.removeAll(startingSettlers)
                startingUnits.add(startingSettlers.random(setupRandom))
            }
            for (unit in startingUnits) {
                val unitToAdd = getEquivalentUnit(civ, unit) ?: continue
                val definition = ruleSet.units[unitToAdd]!!
                if (civ.cities.isNotEmpty() && definition.isCivilian() && definition.hasUnique(
                            UniqueType.FoundCity
                        )
                ) continue
                civ.placeUnitNearTile(startingLocation.position, unitToAdd)
            }
        }
    }

    private fun getCandidateLand(civCount: Int, tileMap: TileMap, startScores: HashMap<TileInfo, Float>): Map<TileInfo, Float> {
        tileMap.assignContinents(TileMap.AssignContinentsMode.Ensure)
        val orderedContinents = tileMap.continentSizes.asSequence().sortedByDescending { it.value }.toList()
        val totalArea = tileMap.continentSizes.values.sum()
        var candidateArea = 0
        val candidateContinents = HashSet<Int>()
        for ((index, continentSize) in orderedContinents.withIndex()) {
            candidateArea += continentSize.value
            candidateContinents.add(continentSize.key)
            if (candidateArea * 4 >= totalArea * 3) break
            if (index >= civCount) break
        }
        return startScores.filter { it.key.getContinent() in candidateContinents }
    }

    private fun getStartingLocations(
        civs: List<CivilizationInfo>, tileMap: TileMap,
        landTilesInBigEnoughGroup: Map<TileInfo, Float>, startScores: HashMap<TileInfo, Float>
    ): HashMap<CivilizationInfo, TileInfo> {
        val civsOrderedByAvailableLocations = civs.shuffled(setupRandom).sortedBy { civ ->
            when {
                civ.civName in tileMap.startingLocationsByNation -> 1
                civ.nation.startBias.any { it in tileMap.naturalWonders } && !gameSetupInfo.gameParameters.noStartBias -> 2
                civ.nation.startBias.contains(Constants.tundra) && !gameSetupInfo.gameParameters.noStartBias -> 3
                civ.nation.startBias.isNotEmpty() && !gameSetupInfo.gameParameters.noStartBias -> 4
                else -> 5
            }
        }
        for (minimumDistanceBetweenStartingLocations in tileMap.tileMatrix.size / 6 downTo 0) {
            val freeTiles = landTilesInBigEnoughGroup.asSequence().filter {
                HexMath.getDistanceFromEdge(it.key.position, tileMap.mapParameters) >= (minimumDistanceBetweenStartingLocations * 2) / 3
            }.sortedWith(compareBy({ it.value }, { it.key.position.x }, { it.key.position.y })).map { it.key }.toMutableList()
            val startingLocations = HashMap<CivilizationInfo, TileInfo>()
            for (civ in civsOrderedByAvailableLocations) {
                val distanceToNext = minimumDistanceBetweenStartingLocations / (if (civ.isCityState()) 2 else 1)
                val presetStartingLocation = tileMap.startingLocationsByNation[civ.civName]?.randomOrNull(setupRandom)
                val startingLocation = if (presetStartingLocation != null) presetStartingLocation else {
                    if (freeTiles.isEmpty()) break
                    getOneStartingLocation(civ, tileMap, freeTiles, startScores)
                }
                startingLocations[civ] = startingLocation
                freeTiles.removeAll(tileMap.getTilesInDistance(startingLocation.position, distanceToNext))
            }
            if (startingLocations.size < civs.size) continue
            return startingLocations
        }
        throw Exception("Didn't manage to get starting tiles even with distance of 1?")
    }

    private fun getOneStartingLocation(
        civ: CivilizationInfo, tileMap: TileMap, freeTiles: MutableList<TileInfo>, startScores: HashMap<TileInfo, Float>
    ): TileInfo {
        if (gameSetupInfo.gameParameters.noStartBias) return freeTiles.random(setupRandom)
        if (civ.nation.startBias.any { it in tileMap.naturalWonders }) {
            val wonderNeighbor = tileMap.values.asSequence().filter { it.isNaturalWonder() && it.naturalWonder!! in civ.nation.startBias }
                .sortedByDescending { startScores[it] }.firstOrNull()
            if (wonderNeighbor != null) return wonderNeighbor
        }
        var preferredTiles = freeTiles.toList()
        for (startBias in civ.nation.startBias) {
            preferredTiles = when {
                startBias.equalsPlaceholderText("Avoid []") -> {
                    val tileToAvoid = startBias.getPlaceholderParameters()[0]
                    preferredTiles.filter { tile -> !tile.getTilesInDistance(1).any { it.matchesTerrainFilter(tileToAvoid) } }
                }
                startBias in tileMap.naturalWonders -> preferredTiles
                else -> preferredTiles.filter { tile -> tile.getTilesInDistance(1).any { it.matchesTerrainFilter(startBias) } }
            }
        }
        return preferredTiles.randomOrNull(setupRandom) ?: freeTiles.random(setupRandom)
    }

    /** На случайной карте готовим места первых столиц до выбора дорожных узлов и охраны. */
    private fun prepareStartingVillages(game: GameInfo) {
        val village = com.unciv.pure.domain.city.CityFoundingRules.VILLAGE
        if (gameSetupInfo.mapParameters.name.isNotEmpty() || village !in game.ruleSet.tileImprovements) return
        for (civ in game.civilizations) {
            if (civ.isBarbarian() || civ.isSpectator() || civ.cities.isNotEmpty()) continue
            val tile = civ.getCivUnits().filter { it.hasUnique(UniqueType.FoundCity) }
                .sortedBy { it.id }.map { it.currentTile }
                .firstOrNull { it.canBeSettled() && (it.improvement == null || it.improvement == village) }
                ?: continue
            if (tile.improvement == null) tile.changeImprovement(village)
        }
        com.unciv.logic.map.mapgenerator.AdventureMapAdapter.populate(game)
    }
}
