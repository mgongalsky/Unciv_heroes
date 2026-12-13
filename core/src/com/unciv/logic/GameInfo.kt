package com.unciv.logic

import com.badlogic.gdx.utils.Json
import com.badlogic.gdx.utils.JsonValue
import com.unciv.logic.city.CitySaveValidation
import com.unciv.logic.city.CitySaveEntry
import com.unciv.pure.domain.city.CityOwnership
import com.unciv.Constants
import com.unciv.UncivGame
import com.unciv.UncivGame.Version
import com.unciv.logic.BackwardCompatibility.convertFortify
import com.unciv.logic.BackwardCompatibility.convertOldGameSpeed
import com.unciv.logic.BackwardCompatibility.guaranteeUnitPromotions
import com.unciv.logic.BackwardCompatibility.migrateBarbarianCamps
import com.unciv.logic.BackwardCompatibility.removeMissingModReferences
import com.unciv.logic.GameInfo.Companion.CURRENT_COMPATIBILITY_NUMBER
import com.unciv.logic.GameInfo.Companion.FIRST_WITHOUT
import com.unciv.logic.automation.civilization.NextTurnAutomation
import com.unciv.logic.city.WorldCityRegistry
import com.unciv.logic.city.CityInfo
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.CivilizationInfoPreview
import com.unciv.logic.civilization.LocationAction
import com.unciv.logic.civilization.NotificationIcon
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.civilization.TechManager
import com.unciv.logic.map.TileInfo
import com.unciv.logic.map.TileMap
import com.unciv.models.Religion
import com.unciv.models.metadata.GameParameters
import com.unciv.models.ruleset.Difficulty
import com.unciv.models.ruleset.ModOptionsConstants
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.ruleset.Speed
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.ui.audio.MusicMood
import com.unciv.ui.audio.MusicTrackChooserFlags
import com.unciv.utils.debug
import java.util.*


/**
 * A class that implements this interface is part of [GameInfo] serialization, i.e. save files.
 *
 * Take care with `lateinit` and `by lazy` fields - both are **never** serialized.
 *
 * When you change the structure of any class with this interface in a way which makes it impossible
 * to load the new saves from an older game version, increment [CURRENT_COMPATIBILITY_NUMBER]! And don't forget
 * to add backwards compatibility for the previous format.
 */
interface IsPartOfGameInfoSerialization

interface HasGameInfoSerializationVersion {
    val version: CompatibilityVersion
}

data class CompatibilityVersion(
    /** Contains the current serialization version of [GameInfo], i.e. when this number is not equal to [CURRENT_COMPATIBILITY_NUMBER], it means
     * this instance has been loaded from a save file json that was made with another version of the game. */
    val number: Int,
    val createdWith: Version
) : IsPartOfGameInfoSerialization {
    @Suppress("unused") // used by json serialization
    constructor() : this(-1, Version())

    operator fun compareTo(other: CompatibilityVersion) = number.compareTo(other.number)

}

class GameInfo : IsPartOfGameInfoSerialization, HasGameInfoSerializationVersion, Json.Serializable {
    companion object {
        /** Формат 8 добавляет авторский сюжет и прогресс партии с очередью незавершённых последствий. */
        const val CURRENT_COMPATIBILITY_NUMBER = 8

        val CURRENT_COMPATIBILITY_VERSION = CompatibilityVersion(CURRENT_COMPATIBILITY_NUMBER, UncivGame.VERSION)

        /** This is the version just before this field was introduced, i.e. all saves without any version will be from this version */
       // val FIRST_WITHOUT = CompatibilityVersion(1, Version("4.1.14", 731))
        val FIRST_WITHOUT = CompatibilityVersion(1, Version("4.3.12", 782))

        val VERSION = Version("4.3.12", 782)

        var monsterRuleset = Ruleset()
    }
    //region Fields - Serialized

    @Transient
    override var version = FIRST_WITHOUT

    @Transient
    var civilizations = mutableListOf<CivilizationInfo>()
    var barbarians = BarbarianManager()
    var religions: HashMap<String, Religion> = hashMapOf()
    var difficulty = "Chieftain" // difficulty is game-wide, think what would happen if 2 human players could play on different difficulties?
    var tileMap: TileMap = TileMap()
    var gameParameters = GameParameters()
    var turns = 0
    var oneMoreTurnMode = false
    var currentPlayer = ""
    var currentTurnStartTime = 0L
    var gameId = UUID.randomUUID().toString() // random string

    /** Последние выданные номера этой партии сохраняются даже после удаления юнита или отряда. */
    var sessionIds = com.unciv.pure.domain.scenario.SessionIds()

    // Maps a civ to the civ they voted for
    var diplomaticVictoryVotesCast = HashMap<String, String>()
    // Set to false whenever the results still need te be processed
    var diplomaticVictoryVotesProcessed = false

    /**
     * Keep track of a custom location this game was saved to _or_ loaded from, using it as the default custom location for any further save/load attempts.
     */
    @Volatile
    var customSaveLocation: String? = null

    //endregion
    //region Fields - Transient

    @Transient
    lateinit var difficultyObject: Difficulty // Since this is static game-wide, and was taking a large part of nextTurn

    @Transient
    lateinit var speed: Speed

    @Transient
    lateinit var currentPlayerCiv: CivilizationInfo // this is called thousands of times, no reason to search for it with a find{} every time

    /** This is used in multiplayer games, where I may have a saved game state on my phone
     * that is inconsistent with the saved game on the cloud */
    @Transient
    var isUpToDate = false

    @Transient
    var ruleSet: Ruleset = monsterRuleset

    /** Simulate until any player wins,
     *  or turns exceeds indicated number
     *  Does not update World View until finished.
     *  Should be set manually on each new game start.
     */
    @Transient
    var simulateMaxTurns: Int = 1000
    @Transient
    var simulateUntilWin = false

    @Transient
    var spaceResources = HashSet<String>()

    //endregion
    //region Pure functions

    /** Формат 5 хранит все города, включая нейтральные, в одной корневой коллекции с явным владением. */
    override fun write(json: Json) {
        val savedCities = getCities().toList()
        json.writeFields(this)
        json.writeValue("version", CURRENT_COMPATIBILITY_VERSION, CompatibilityVersion::class.java)
        json.writeArrayStart("civilizations")
        for (civ in civilizations) {
            json.writeObjectStart(civ.javaClass, CivilizationInfo::class.java)
            // Пишем поля напрямую, обходя отдельный CivilizationInfo.write с его старым контейнером cities.
            // У вычисляемого свойства cities нет собственного поля, поэтому дубликат городов здесь не появляется.
            json.writeFields(civ)
            json.writeObjectEnd()
        }
        json.writeArrayEnd()
        json.writeValue(
            "cities", ArrayList(savedCities.map { CitySaveEntry(it) }),
            ArrayList::class.java, CitySaveEntry::class.java
        )
    }

    /** Читает единый формат или мигрирует старые контейнеры цивилизаций, затем восстанавливает реестр городов. */
    override fun read(json: Json, jsonData: JsonValue) {
        version = jsonData.get("version")?.let {
            json.readValue(CompatibilityVersion::class.java, it)
        } ?: FIRST_WITHOUT
        require(version.number <= CURRENT_COMPATIBILITY_NUMBER) {
            "Unsupported game save version: ${version.number}"
        }
        val cityData = jsonData.get("cities")
        val civData = jsonData.get("civilizations")
        require(civData == null || civData.isArray) { "civilizations must be an array" }
        require(cityData == null || cityData.isArray) { "cities must be an array" }
        require(version.number < 5 || cityData != null) { "Version 5 game save has no cities collection" }
        // Два источника городов неоднозначны: вместо выбора одного явно отклоняем смешанное сохранение.
        if (cityData != null && civData != null) {
            require(civData.none { it.has("cities") }) {
                "Game save mixes canonical cities with legacy civilization city containers"
            }
        }
        // Эти коллекции читаются вручную; временно исключаем их из рефлексивного чтения обычных полей.
        val explicitFields = listOf("version", "civilizations", "cities").mapNotNull { name ->
            jsonData.remove(name)?.let {
                it.next = null
                it.prev = null
                name to it
            }
        }
        try {
            json.readFields(this, jsonData)
            civilizations = ArrayList()
            if (civData != null) {
                for (entry in civData) civilizations.add(
                    json.readValue(
                        CivilizationInfo::class.java,
                        entry
                    )
                )
            }
            val loadedCities = ArrayList<CityInfo>()
            if (cityData != null) {
                for (entry in cityData) loadedCities.add(
                    json.readValue(
                        CitySaveEntry::class.java,
                        entry
                    ).city
                )
            } else {
                // В старом формате принадлежность задавалась контейнером, а не самим JSON города.
                for (civ in civilizations) {
                    for (city in civ.cities) {
                        city.state.ownership = CityOwnership.Player(civ.civName)
                        loadedCities.add(city)
                    }
                }
            }
            // Реестр проверяет весь набор до публикации состава и связывания городов с владельцами.
            worldCityRegistry.restore(loadedCities)
        } finally {
            for ((name, value) in explicitFields) jsonData.addChild(name, value)
        }
    }

    /** Снимок сохраняет личность партии и продолжает собственные последовательности номеров. */
    fun clone(): GameInfo {
        val toReturn = GameInfo()
        toReturn.sessionIds = sessionIds.copy()
        toReturn.tileMap = tileMap.clone()
        toReturn.civilizations.addAll(civilizations.map { it.clone() })
        // Города игроков скопированы с цивилизациями, нейтральные восстанавливаем отдельно.
        for (city in getCities().filter { it.state.ownership == CityOwnership.Neutral }) {
            val copiedCity = city.clone()
            copiedCity.bindNeutralWorld(toReturn)
            toReturn.cityRegistry.register(copiedCity)
        }
        toReturn.barbarians = barbarians.clone()
        toReturn.religions.putAll(religions.map { Pair(it.key, it.value.clone()) })
        toReturn.currentPlayer = currentPlayer
        toReturn.currentTurnStartTime = currentTurnStartTime
        toReturn.turns = turns
        toReturn.difficulty = difficulty
        toReturn.gameParameters = gameParameters.clone()
        toReturn.gameId = gameId
        toReturn.diplomaticVictoryVotesCast.putAll(diplomaticVictoryVotesCast)
        toReturn.oneMoreTurnMode = oneMoreTurnMode
        toReturn.customSaveLocation = customSaveLocation
        toReturn.victoryWinner = victoryWinner
        toReturn.victoryType = victoryType
        toReturn.scenarioVictoryParticipants.putAll(scenarioVictoryParticipants)
        toReturn.storyProgress = storyProgress.deepCopy()
        toReturn.storyPendingAttack = storyPendingAttack?.copy()
        toReturn.storyAttackCancelled = storyAttackCancelled
        return toReturn
    }

    /** Выбирает наблюдаемого игрока; при остановке AI на победе человек сохраняет свой экран результата. */
    fun getPlayerToViewAs(): CivilizationInfo {
        if (!gameParameters.isOnlineMultiplayer) {
            if (victoryWinner.isNotEmpty() && getCurrentPlayerCivilization().playerType == PlayerType.AI)
                civilizations.firstOrNull { it.playerType == PlayerType.Human && !it.isSpectator() }
                    ?.let { return it }
            return getCurrentPlayerCivilization()
        }
        val userId = UncivGame.Current.settings.multiplayer.userId
        if (civilizations.any { it.playerId == userId }) {
            var civIndex = civilizations.map { it.civName }.indexOf(currentPlayer)
            while (true) {
                val civToCheck = civilizations[civIndex % civilizations.size]
                if (civToCheck.playerId == userId) return civToCheck
                civIndex++
            }
        }
        return getSpectator(userId)
    }

    /** Get a civ by name
     *  @throws NoSuchElementException if no civ of that name is in the game (alive or dead)! */
    fun getCivilization(civName: String) = civilizations.first { it.civName == civName }
    fun getCurrentPlayerCivilization() = currentPlayerCiv
    fun getCivilizationsAsPreviews() = civilizations.map { it.asPreview() }.toMutableList()
    /** Get barbarian civ
     *  @throws NoSuchElementException in no-barbarians games! */
    fun getBarbarianCivilization() = getCivilization(Constants.barbarians)
    fun getDifficulty() = difficultyObject
    @Transient
    private val worldCityRegistry = WorldCityRegistry(this)

    /** Единый реестр мира; при первом обращении принимает временные списки уже добавленных цивилизаций. */
    val cityRegistry: WorldCityRegistry
        get() {
            worldCityRegistry.attachCivilizations()
            return worldCityRegistry
        }

    /** Возвращает все города мира, включая нейтральные, которые отсутствуют в списках цивилизаций. */
    fun getCities() = cityRegistry.all().asSequence()
    fun getAliveCityStates() = civilizations.filter { it.isAlive() && it.isCityState() }
    fun getAliveMajorCivs() = civilizations.filter { it.isAlive() && it.isMajorCiv() }

    /** Returns the first spectator for a [playerId] or creates one if none found */
    fun getSpectator(playerId: String): CivilizationInfo {
        val gameSpectatorCiv = civilizations.firstOrNull {
            it.isSpectator() && it.playerId == playerId
        }
        return gameSpectatorCiv ?: createTemporarySpectatorCiv(playerId)

    }

    private fun createTemporarySpectatorCiv(playerId: String) = CivilizationInfo(Constants.spectator).also {
        it.playerType = PlayerType.Human
        it.playerId = playerId
        civilizations.add(it)
        it.gameInfo = this
        it.setNationTransient()
        it.setTransients()
    }

    fun isReligionEnabled(): Boolean {
        val religionDisabledByRuleset = (ruleSet.eras[gameParameters.startingEra]!!.hasUnique(UniqueType.DisablesReligion)
                || ruleSet.modOptions.uniques.contains(ModOptionsConstants.disableReligion))
        return !religionDisabledByRuleset && gameParameters.religionEnabled
    }

    fun isEspionageEnabled(): Boolean {
        return gameParameters.espionageEnabled
    }

    private fun getEquivalentTurn(): Int {
        val totalTurns = speed.numTotalTurns()
        val startPercent = ruleSet.eras[gameParameters.startingEra]!!.startPercent
        return turns + (totalTurns * startPercent / 100)
    }

    fun getYear(turnOffset: Int = 0): Int {
        val turn = getEquivalentTurn() + turnOffset
        val yearsToTurn = speed.yearsPerTurn
        var year = speed.startYear
        var i = 0
        var yearsPerTurn: Float

        while (i < turn) {
            yearsPerTurn = (yearsToTurn.firstOrNull { i < it.untilTurn }?.yearInterval ?: yearsToTurn.last().yearInterval)
            year += yearsPerTurn
            ++i
        }

        return year.toInt()
    }

    //endregion
    //region State changing functions

    /** Выполняет цепочку ходов до человека либо сохраняемого результата победы; сюжетная очередь удерживает текущий ход. */
    fun nextTurn() {
        if (com.unciv.logic.story.StoryRuntime.isBlocked(this)) return
        if (shouldStopForVictory) {
            simulateUntilWin = false
            return
        }
        val previousHumanPlayer = getCurrentPlayerCivilization()
        var thisPlayer = previousHumanPlayer
        var currentPlayerIndex = civilizations.indexOf(thisPlayer)
        // После остановки на победе AI его ход уже начат: продолжение не восстанавливает движение повторно.
        var resumeStartedAiTurn =
                victoryWinner.isNotEmpty() && oneMoreTurnMode && thisPlayer.playerType == PlayerType.AI

        fun endTurn() {
            thisPlayer.endTurn()
            currentPlayerIndex = (currentPlayerIndex + 1) % civilizations.size
            if (currentPlayerIndex == 0) {
                turns++
                for (city in getCities().filter { it.state.ownership == CityOwnership.Neutral }) city.completeNeutralRound()
                if (UncivGame.Current.simulateUntilTurnForDebug != 0) debug(
                    "Starting simulation of turn %s", turns
                )
            }
            thisPlayer = civilizations[currentPlayerIndex]
        }
        if (thisPlayer.isPlayerCivilization()) endTurn()
        while (thisPlayer.playerType == PlayerType.AI
                || turns < UncivGame.Current.simulateUntilTurnForDebug
                || turns < simulateMaxTurns && simulateUntilWin
                || gameParameters.isOnlineMultiplayer && (thisPlayer.isDefeated() ||
                        thisPlayer.isSpectator() && thisPlayer.playerId != UncivGame.Current.settings.multiplayer.userId)
        ) {
            if (!resumeStartedAiTurn) thisPlayer.startTurn()
            resumeStartedAiTurn = false
            if (!thisPlayer.isDefeated() || thisPlayer.isBarbarian()) {
                NextTurnAutomation.automateCivMoves(thisPlayer)
                thisPlayer.victoryManager.hasWon()
                if (shouldStopForVictory) {
                    currentPlayer = thisPlayer.civName
                    currentPlayerCiv = thisPlayer
                    currentTurnStartTime = System.currentTimeMillis()
                    simulateUntilWin = false
                    return
                }
                if (thisPlayer.isBarbarian() && !gameParameters.noBarbarians) barbarians.updateEncampments()
            }
            endTurn()
        }
        if (turns == UncivGame.Current.simulateUntilTurnForDebug) UncivGame.Current.simulateUntilTurnForDebug =
                0
        currentTurnStartTime = System.currentTimeMillis()
        currentPlayer = thisPlayer.civName
        currentPlayerCiv = getCivilization(currentPlayer)
        thisPlayer.startTurn()
        // Чужое человеческое вступление не блокирует предыдущего игрока; очередь создаётся на своём ходу.
        com.unciv.logic.story.StoryRuntime.startParticipant(this, currentPlayer)
        if (currentPlayerCiv.isSpectator()) currentPlayerCiv.popupAlerts.clear()
        if (turns % 10 == 0)
            UncivGame.Current.musicController.chooseTrack(
                currentPlayerCiv.civName,
                MusicMood.peaceOrWar(currentPlayerCiv.isAtWar()),
                MusicTrackChooserFlags.setNextTurn
            )
        visitableUpdater()
        notifyOfCloseEnemyUnits(thisPlayer)
    }

    /** Update counters in all regular visitables when finishing turn*/
    private fun visitableUpdater()
    {
        // Here recalculate turnsToRefresh for all regular visitables
        tileMap.tileMatrix.forEach { tm ->
            tm.forEach {
                if (it != null)
                    if (it?.visitable != null) {
                        val currVisit = it?.visitable!!
                        if (currVisit.turnsToRefresh > 0)
                            currVisit.turnsToRefresh -= 1

                    }

            }
        }


    }

    private fun notifyOfCloseEnemyUnits(thisPlayer: CivilizationInfo) {
        val viewableInvisibleTiles = thisPlayer.viewableInvisibleUnitsTiles.map { it.position }
        val enemyUnitsCloseToTerritory = thisPlayer.viewableTiles
            .filter {
                it.militaryUnit != null && it.militaryUnit!!.civInfo != thisPlayer
                        && thisPlayer.isAtWarWith(it.militaryUnit!!.civInfo)
                        && (it.getOwner() == thisPlayer || it.neighbors.any { neighbor -> neighbor.getOwner() == thisPlayer }
                        && (!it.militaryUnit!!.isInvisible(thisPlayer) || viewableInvisibleTiles.contains(it.position)))
            }

        // enemy units IN our territory
        addEnemyUnitNotification(
            thisPlayer,
            enemyUnitsCloseToTerritory.filter { it.getOwner() == thisPlayer },
            "in"
        )
        // enemy units NEAR our territory
        addEnemyUnitNotification(
            thisPlayer,
            enemyUnitsCloseToTerritory.filter { it.getOwner() != thisPlayer },
            "near"
        )

        addBombardNotification(
            thisPlayer,
            thisPlayer.cities.filter { city ->
                city.canBombard() &&
                        enemyUnitsCloseToTerritory.any { tile -> tile.aerialDistanceTo(city.getCenterTile()) <= city.range }
            }
        )
    }

    fun getEnabledVictories() = ruleSet.victories.filter { !it.value.hiddenInVictoryScreen && gameParameters.victoryTypes.contains(it.key) }

    fun processDiplomaticVictory() {
        if (diplomaticVictoryVotesProcessed) return
        for (civInfo in civilizations) {
            if (civInfo.victoryManager.hasEnoughVotesForDiplomaticVictory()) {
                civInfo.victoryManager.hasEverWonDiplomaticVote = true
            }
        }
        diplomaticVictoryVotesProcessed = true
    }

    private fun addEnemyUnitNotification(thisPlayer: CivilizationInfo, tiles: List<TileInfo>, inOrNear: String) {
        // don't flood the player with similar messages. instead cycle through units by clicking the message multiple times.
        if (tiles.size < 3) {
            for (tile in tiles) {
                val unitName = tile.militaryUnit!!.name
                thisPlayer.addNotification("An enemy [$unitName] was spotted $inOrNear our territory", tile.position, NotificationIcon.War, unitName)
            }
        } else {
            val positions = tiles.asSequence().map { it.position }
            thisPlayer.addNotification("[${tiles.size}] enemy units were spotted $inOrNear our territory", LocationAction(positions), NotificationIcon.War)
        }
    }

    private fun addBombardNotification(thisPlayer: CivilizationInfo, cities: List<CityInfo>) {
        if (cities.size < 3) {
            for (city in cities)
                thisPlayer.addNotification("Your city [${city.name}] can bombard the enemy!", city.location, NotificationIcon.City, NotificationIcon.Crosshair)
        } else {
            val positions = cities.asSequence().map { it.location }
            thisPlayer.addNotification("[${cities.size}] of your cities can bombard the enemy!", LocationAction(positions), NotificationIcon.City, NotificationIcon.Crosshair)
        }
    }

    /** Generate a notification pointing out resources.
     *  Used by [addTechnology][TechManager.addTechnology] and [ResourcesOverviewTab][com.unciv.ui.overviewscreen.ResourcesOverviewTab]
     * @param maxDistance from next City, 0 removes distance limitation.
     * @param showForeign Disables filter to exclude foreign territory.
     * @return `false` if no resources were found and no notification was added.
     */
    fun notifyExploredResources(
        civInfo: CivilizationInfo,
        resourceName: String,
        maxDistance: Int,
        showForeign: Boolean
    ): Boolean {
        data class CityTileAndDistance(val city: CityInfo, val tile: TileInfo, val distance: Int)

        val exploredRevealTiles: Sequence<TileInfo> =
                if (ruleSet.tileResources[resourceName]!!.hasUnique(UniqueType.CityStateOnlyResource)) {
                    // Look for matching mercantile CS centers
                    getAliveCityStates()
                        .asSequence()
                        .filter { it.cityStateResource == resourceName }
                        .map { it.getCapital()!!.getCenterTile() }
                } else {
                    tileMap.values
                        .asSequence()
                        .filter { it.resource == resourceName }
                }

        val exploredRevealInfo = exploredRevealTiles
            .filter { civInfo.hasExplored(it.position) }
            .flatMap { tile ->
                civInfo.cities.asSequence()
                    .map {
                        // build a full cross join all revealed tiles * civ's cities (should rarely surpass a few hundred)
                        // cache distance for each pair as sort will call it ~ 2n log n times
                        // should still be cheaper than looking up 'the' closest city per reveal tile before sorting
                            city ->
                        CityTileAndDistance(city, tile, tile.aerialDistanceTo(city.getCenterTile()))
                    }
            }
            .filter { (maxDistance == 0 || it.distance <= maxDistance) && (showForeign || it.tile.getOwner() == null || it.tile.getOwner() == civInfo) }
            .sortedWith(compareBy { it.distance })
            .distinctBy { it.tile }

        val chosenCity = exploredRevealInfo.firstOrNull()?.city ?: return false
        val positions = exploredRevealInfo
            // re-sort to a more pleasant display order
            .sortedWith(compareBy { it.tile.aerialDistanceTo(chosenCity.getCenterTile()) })
            .map { it.tile.position }

        val positionsCount = positions.count()
        val text = if (positionsCount == 1)
            "[$resourceName] revealed near [${chosenCity.name}]"
        else
            "[$positionsCount] sources of [$resourceName] revealed, e.g. near [${chosenCity.name}]"

        civInfo.addNotification(
            text,
            LocationAction(positions),
            "ResourceIcons/$resourceName"
        )
        return true
    }

    /** Загружает правила этой партии и восстанавливает ссылки без замены зависимостей приложения. */
    fun loadRulesetForMap() {
        tileMap.gameInfo = this
        val baseRulesetInMods =
                gameParameters.mods.firstOrNull { RulesetCache[it]?.modOptions?.isBaseRuleset == true }
        if (baseRulesetInMods != null) {
            gameParameters.baseRuleset = baseRulesetInMods
            gameParameters.mods =
                    LinkedHashSet(gameParameters.mods.filter { it != baseRulesetInMods })
        }
        barbarians.migrateBarbarianCamps()
        ruleSet = RulesetCache.getComplexRuleset(gameParameters)
        val missingMods = (gameParameters.mods + gameParameters.baseRuleset)
            .filterNot { it in ruleSet.mods }
            .joinToString(limit = 120) { it }
        if (missingMods.isNotEmpty()) throw MissingModsException(missingMods)

        // Ruleset.add переносит ссылки из кэша. Привязка к миру не должна менять исходные определения.
        for (entry in ruleSet.units.entries) entry.setValue(entry.value.copyForRuleset(ruleSet))
        removeMissingModReferences()
        convertOldGameSpeed()
    }

    /** Сначала резервирует номера всего мира, включая историю посещений, затем восстанавливает старые слоты. */
    private fun restoreSessionIds() {
        val armies = mutableListOf<com.unciv.logic.army.ArmyInfo>()
        for (city in getCities()) if (city.state.garrison != null) armies.add(city.garrisonInfo)
        val missing = mutableListOf<com.unciv.logic.map.MapUnit>()
        for (tile in tileMap.values) {
            tile.visitable?.visitedHeroesIDs?.forEach(sessionIds::reserveUnit)
            for (unit in tile.getUnits()) {
                if (unit.id > 0) sessionIds.reserveUnit(unit.id) else missing.add(unit)
                armies.add(unit.army)
            }
        }
        for (army in armies) for (troop in army.getAllTroops()) {
            if (troop != null) sessionIds.reserveTroop(troop.id)
        }
        for (unit in missing) unit.id = sessionIds.nextUnit()
        val source = com.unciv.pure.domain.troop.RulesetTroopDefinitionSource(ruleSet)
        for (army in armies) army.restoreSlots(source, sessionIds)
    }

    /** Проверяет сохранённые города и восстанавливает связи мира до расчёта видимости и ресурсов. */
    fun setTransients() {
        CitySaveValidation.validateTerritory(getCities().toList(), tileMap)
        loadRulesetForMap()
        CitySaveValidation.validateDefinitions(getCities().toList(), ruleSet)
        restoreSessionIds()

        // Юнитам при восстановлении карты уже нужны нации владельцев и дипломатические свойства.
        for (civInfo in civilizations) civInfo.gameInfo = this
        for (civInfo in civilizations) civInfo.setNationTransient()
        for (civInfo in civilizations) {
            for (diplomacyManager in civInfo.diplomacy.values) {
                diplomacyManager.civInfo = civInfo
                diplomacyManager.updateHasOpenBorders()
            }
        }
        tileMap.setTransients(ruleSet)
        // Нации уже восстановлены, поэтому можно отделить крупный ИИ от служебных цивилизаций.
        currentPlayer = com.unciv.pure.application.scenario.SessionParticipants.activePlayer(
            civilizations.map {
                com.unciv.pure.application.scenario.SessionParticipant(
                    it.civName, it.isPlayerCivilization(), it.isMajorCiv()
                )
            }, currentPlayer
        )
        currentPlayerCiv = getCivilization(currentPlayer)
        difficultyObject = ruleSet.difficulties[difficulty]!!
        speed = ruleSet.speeds[gameParameters.speed]!!
        for (religion in religions.values) religion.setTransients(this)

        // Нейтральные города не входят в списки цивилизаций.
        for (city in getCities().filter { it.state.ownership == CityOwnership.Neutral })
            city.setTransients()
        for (civInfo in civilizations) civInfo.setTransients()
        for (civInfo in civilizations) {
            civInfo.thingsToFocusOnForVictory =
                    civInfo.getPreferredVictoryTypeObject()?.getThingsToFocus(civInfo) ?: setOf()
        }
        tileMap.setNeutralTransients()
        convertFortify()
        for (civInfo in sequence {
            // Ресурсы городов-государств влияют на счастье крупных цивилизаций.
            yieldAll(civilizations.filter { it.isCityState() })
            yieldAll(civilizations.filter { !it.isCityState() })
        }) {
            for (unit in civInfo.getCivUnits()) unit.updateVisibleTiles(false)
            civInfo.updateSightAndResources()
            civInfo.initialSetCitiesConnectedToCapitalTransients()
            for (cityInfo in civInfo.cities) cityInfo.cityStats.updateCityHappiness(
                cityInfo.cityConstructions.getStats()
            )
            for (cityInfo in civInfo.cities) {
                if (cityInfo.cityConstructions.constructionQueue.isEmpty())
                    cityInfo.cityConstructions.chooseNextConstruction()
                if (!ruleSet.tileResources.containsKey(cityInfo.demandedResource))
                    cityInfo.demandedResource = ""
                cityInfo.cityStats.update()
            }
            if (civInfo.hasEverOwnedOriginalCapital == null) {
                civInfo.hasEverOwnedOriginalCapital = civInfo.cities.any { it.isOriginalCapital }
            }
        }
        spaceResources.clear()
        spaceResources.addAll(ruleSet.buildings.values.filter { it.hasUnique(UniqueType.SpaceshipPart) }
            .flatMap { it.getResourceRequirements().keys })
        spaceResources.addAll(ruleSet.victories.values.flatMap { it.requiredSpaceshipParts })
        barbarians.setTransients(this)
        guaranteeUnitPromotions()
    }

    //endregion

    fun asPreview() = GameInfoPreview(this)

    /** Первый победитель партии; пустая строка означает отсутствие зафиксированного результата. */
    var victoryWinner = ""

    /** Тип зафиксированной победы сохраняется и после продолжения партии или потери цели. */
    var victoryType = ""

    /** Стабильный слот сценария → нация после разрешения Random; не сетевой аккаунт. */
    var scenarioVictoryParticipants = linkedMapOf<String, String>()

    /** Фиксирует первый результат; повторная проверка и продолжение не заменяют победителя. */
    fun recordVictory(winner: String, type: String): Boolean {
        require(winner.isNotBlank() && type.isNotBlank()) { "Victory winner and type must not be empty" }
        require(civilizations.any { it.civName == winner && it.isMajorCiv() }) { "Unknown victory participant $winner" }
        if (victoryWinner.isNotEmpty()) return false
        victoryType = type
        victoryWinner = winner
        return true
    }

    /** Автоматизация останавливается на результате; явное продолжение разрешает её вне симуляции до победы. */
    val shouldStopForVictory: Boolean
        get() = victoryWinner.isNotEmpty() && (!oneMoreTurnMode || simulateUntilWin)

    /** Прогресс сюжета принадлежит партии: флаги, выполненные триггеры и незавершённая очередь сохраняются вместе с миром. */
    var storyProgress = com.unciv.pure.domain.story.StoryProgress()

    /** Контекст атаки, ожидающей сюжетного решения; хранит значения вместо callback или боевых объектов. */
    var storyPendingAttack: com.unciv.pure.domain.story.StoryEvent? = null

    /** Решение отменить текущую отложенную атаку сохраняется до обработки её продолжения. */
    var storyAttackCancelled = false

    /** Наблюдатель текущей партии доступен фоновым действиям и не переносится в сохранения и копии. */
    @Transient
    @Volatile
    internal var onPickupCollected: ((com.unciv.pure.application.visitable.PickupCollected) -> Unit)? =
            null
        private set

    /** Подключает наблюдателя текущего экрана. Закрытие старой подписки не затрагивает новый экран. */
    fun observePickups(observer: (com.unciv.pure.application.visitable.PickupCollected) -> Unit): java.io.Closeable {
        val subscription: (com.unciv.pure.application.visitable.PickupCollected) -> Unit =
                { observer(it) }
        onPickupCollected = subscription
        return java.io.Closeable {
            if (onPickupCollected === subscription) onPickupCollected = null
        }
    }
}

/**
 * Reduced variant of GameInfo used for load preview and multiplayer saves.
 * Contains additional data for multiplayer settings.
 */
class GameInfoPreview() {
    var civilizations = mutableListOf<CivilizationInfoPreview>()
    var difficulty = "Chieftain"
    var gameParameters = GameParameters()
    var turns = 0
    var gameId = ""
    var currentPlayer = ""
    var currentTurnStartTime = 0L

    /**
     * Converts a GameInfo object (can be uninitialized) into a GameInfoPreview object.
     * Sets all multiplayer settings to default.
     */
    constructor(gameInfo: GameInfo) : this() {
        civilizations = gameInfo.getCivilizationsAsPreviews()
        difficulty = gameInfo.difficulty
        gameParameters = gameInfo.gameParameters
        turns = gameInfo.turns
        gameId = gameInfo.gameId
        currentPlayer = gameInfo.currentPlayer
        currentTurnStartTime = gameInfo.currentTurnStartTime
    }

    fun getCivilization(civName: String) = civilizations.first { it.civName == civName }
}

/** Class to use when parsing jsons if you only want the serialization [version]. */
class GameInfoSerializationVersion : HasGameInfoSerializationVersion {
    override var version = FIRST_WITHOUT
}
