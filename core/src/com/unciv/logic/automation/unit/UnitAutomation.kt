package com.unciv.logic.automation.unit

import com.unciv.Constants
import com.unciv.logic.automation.Automation
import com.unciv.logic.automation.civilization.NextTurnAutomation
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.city.CityInfo
import com.unciv.logic.civilization.ReligionState
import com.unciv.logic.civilization.diplomacy.DiplomaticStatus
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.ui.worldscreen.unit.UnitActions

object UnitAutomation {

    private const val CLOSE_ENEMY_TILES_AWAY_LIMIT = 5
    private const val CLOSE_ENEMY_TURNS_AWAY_LIMIT = 3f

    private fun isGoodTileToExplore(unit: MapUnit, tile: TileInfo): Boolean {
        return unit.movement.canMoveTo(tile)
                && (tile.getOwner() == null || !tile.getOwner()!!.isCityState())
                && tile.neighbors.any { !unit.civInfo.hasExplored(it) }
                && (!unit.civInfo.isCityState() || tile.neighbors.any { it.getOwner() == unit.civInfo }) // Don't want city-states exploring far outside their borders
                && unit.getDamageFromTerrain(tile) <= 0    // Don't take unnecessary damage
                && tile.getTilesInDistance(3)  // don't walk in range of enemy units
            .none { tile_it -> containsEnemyMilitaryUnit(unit, tile_it)}
                && unit.movement.canReach(tile) // expensive, evaluate last
    }

    internal fun tryExplore(unit: MapUnit): Boolean {
        if (tryGoToRuinAndEncampment(unit) && (unit.currentMovement == 0f || unit.isDestroyed)) return true

        val explorableTilesThisTurn =
                unit.movement.getDistanceToTiles().keys.filter { isGoodTileToExplore(unit, it) }
        if (explorableTilesThisTurn.any()) {
            val bestTile = explorableTilesThisTurn
                .sortedByDescending { it.height }  // secondary sort is by 'how far can you see'
                .maxByOrNull { it.aerialDistanceTo(unit.currentTile) }!! // primary sort is by 'how far can you go'
            unit.movement.headTowards(bestTile)
            return true
        }

        // Nothing immediate, lets look further. Number increases exponentially with distance - at 10 this took a looong time
        for (tile in unit.currentTile.getTilesInDistance(5))
            if (isGoodTileToExplore(unit, tile)) {
                unit.movement.headTowards(tile)
                return true
            }
        return false
    }

    private fun tryGoToRuinAndEncampment(unit: MapUnit): Boolean {
        if (!unit.civInfo.isMajorCiv()) return false // barbs don't have anything to do in ruins

        val tileWithRuinOrEncampment = unit.viewableTiles
            .firstOrNull {
                (
                        (it.improvement != null && it.getTileImprovement()!!.isAncientRuinsEquivalent())
                                || it.improvement == Constants.barbarianEncampment
                        )
                        && unit.movement.canMoveTo(it) && unit.movement.canReach(it)
            } ?: return false
        unit.movement.headTowards(tileWithRuinOrEncampment)
        return true
    }

    // "Fog busting" is a strategy where you put your units slightly outside your borders to discourage barbarians from spawning
    private fun tryFogBust(unit: MapUnit): Boolean {
        if (!Automation.afraidOfBarbarians(unit.civInfo)) return false // Not if we're not afraid

        val reachableTilesThisTurn =
                unit.movement.getDistanceToTiles().keys.filter { isGoodTileForFogBusting(unit, it) }
        if (reachableTilesThisTurn.any()) {
            unit.movement.headTowards(reachableTilesThisTurn.random(unit.civInfo.gameInfo.decisionRandom)) // Just pick one
            return true
        }

        // Nothing immediate, lets look further. Number increases exponentially with distance - at 10 this took a looong time
        for (tile in unit.currentTile.getTilesInDistance(5))
            if (isGoodTileForFogBusting(unit, tile)) {
                unit.movement.headTowards(tile)
                return true
            }
        return false
    }

    private fun isGoodTileForFogBusting(unit: MapUnit, tile: TileInfo): Boolean {
        return unit.movement.canMoveTo(tile)
                && tile.getOwner() == null
                && tile.neighbors.all { it.getOwner() == null }
                && unit.civInfo.hasExplored(tile)
                && tile.getTilesInDistance(2).any { it.getOwner() == unit.civInfo }
                && unit.getDamageFromTerrain(tile) <= 0
                && unit.movement.canReach(tile) // expensive, evaluate last
    }

    @JvmStatic
    fun wander(unit: MapUnit, stayInTerritory: Boolean = false) {
        val unitDistanceToTiles = unit.movement.getDistanceToTiles()
        val reachableTiles = unitDistanceToTiles
                .filter { unit.movement.canMoveTo(it.key) && unit.movement.canReach(it.key) }

        val reachableTilesMaxWalkingDistance = reachableTiles
                .filter { it.value.totalDistance == unit.currentMovement
                        && unit.getDamageFromTerrain(it.key) <= 0 // Don't end turn on damaging terrain for no good reason
                        && (!stayInTerritory || it.key.getOwner() == unit.civInfo) }
        if (reachableTilesMaxWalkingDistance.any()) unit.movement.moveToChosenTile(reachableTilesMaxWalkingDistance.toList().random(unit.civInfo.gameInfo.decisionRandom).first)
        else if (reachableTiles.any()) unit.movement.moveToChosenTile(reachableTiles.keys.random(unit.civInfo.gameInfo.decisionRandom))
    }

    internal fun tryUpgradeUnit(unit: MapUnit): Boolean {
        if (unit.baseUnit.upgradesTo == null) return false
        val upgradedUnit = unit.getUnitToUpgradeTo()
        if (!upgradedUnit.isBuildable(unit.civInfo)) return false // for resource reasons, usually

        if (upgradedUnit.getResourceRequirements().keys.any { !unit.baseUnit.requiresResource(it) }) {
            // The upgrade requires new resource types, so check if we are willing to invest them
            if (!Automation.allowSpendingResource(unit.civInfo, upgradedUnit)) return false
        }

        val upgradeAction = UnitActions.getUpgradeAction(unit)
            ?: return false

        upgradeAction.action?.invoke()
        return unit.isDestroyed // a successful upgrade action will destroy this unit
    }

    /** Выполняет действия гражданских юнитов и армий, участвующих в боях на карте. */
    fun automateUnitMoves(unit: MapUnit) {
        check(!unit.civInfo.isBarbarian()) { "Barbarians are not allowed here." }
        if (unit.isDestroyed || unit.baseUnit.movesLikeAirUnits() || unit.baseUnit.isNuclearWeapon()) return
        if (!unit.isCivilian() && unit.hasUnique(UniqueType.SelfDestructs)) return
        if (unit.health <= unit.getDamageFromTerrain() && tryHealUnit(unit)) return
        if (unit.promotions.canBePromoted()) {
            val availablePromotions = unit.promotions.getAvailablePromotions()
            if (availablePromotions.any()) unit.promotions.addPromotion(
                availablePromotions.toList().random(unit.civInfo.gameInfo.decisionRandom).name
            )
        }
        if (unit.isCivilian()) {
            if (tryRunAwayIfNeccessary(unit)) return
            if (unit.hasUnique(UniqueType.FoundCity)) return SpecificUnitAutomation.automateSettlerActions(
                unit
            )
            if (unit.hasUniqueToBuildImprovements) return WorkerAutomation.automateWorkerAction(unit)
            if (unit.hasUnique(UniqueType.MayFoundReligion) &&
                    unit.civInfo.religionManager.religionState < ReligionState.Religion &&
                    unit.civInfo.religionManager.mayFoundReligionAtAll(unit)
            ) return SpecificUnitAutomation.foundReligion(unit)
            if (unit.hasUnique(UniqueType.MayEnhanceReligion) &&
                    unit.civInfo.religionManager.religionState < ReligionState.EnhancedReligion &&
                    unit.civInfo.religionManager.mayEnhanceReligionAtAll(unit)
            ) return SpecificUnitAutomation.enhanceReligion(unit)
            if (unit.hasUnique(UniqueType.CreateWaterImprovements)) return SpecificUnitAutomation.automateWorkBoats(
                unit
            )
            if (unit.hasUnique(UniqueType.AddInCapital)) return SpecificUnitAutomation.automateAddInCapital(
                unit
            )
            if (unit.hasStrengthBonusInRadiusUnique && SpecificUnitAutomation.automateGreatGeneral(
                        unit
                    )
            ) return
            if (unit.hasCitadelPlacementUnique && SpecificUnitAutomation.automateCitadelPlacer(unit)) return
            if (unit.hasCitadelPlacementUnique || unit.hasStrengthBonusInRadiusUnique)
                return SpecificUnitAutomation.automateGreatGeneralFallback(unit)
            if (unit.civInfo.religionManager.maySpreadReligionAtAll(unit)) return SpecificUnitAutomation.automateMissionary(
                unit
            )
            if (unit.hasUnique(UniqueType.PreventSpreadingReligion) || unit.canDoReligiousAction(
                        Constants.removeHeresy
                    )
            )
                return SpecificUnitAutomation.automateInquisitor(unit)
            if (unit.hasUnique(UniqueType.ConstructImprovementConsumingUnit))
                return SpecificUnitAutomation.automateImprovementPlacer(unit)
            return
        }
        if (tryGoToRuinAndEncampment(unit) && unit.currentMovement == 0f) return
        if (tryUpgradeUnit(unit)) return
        if (tryAccompanySettlerOrGreatPerson(unit)) return
        if (tryHeadTowardsSiegedCity(unit)) return
        if (unit.health < 50 && tryHealUnit(unit)) return
        if (BattleHelper.tryDisembarkUnitToAttackPosition(unit)) return
        if (tryAttacking(unit)) return
        if (tryTakeBackCapturedCity(unit)) return
        if (tryGarrisoningUnit(unit)) return
        if (unit.health < 80 && tryHealUnit(unit)) return
        if (tryAdvanceTowardsCloseEnemy(unit)) return
        if (unit.health < 100 && tryHealUnit(unit)) return
        if (tryHeadTowardsEnemyCity(unit)) return
        if (tryHeadTowardsEncampment(unit)) return
        if (tryExplore(unit)) return
        if (tryFogBust(unit)) return
        if (unit.civInfo.isCityState()) wander(unit, stayInTerritory = true)
    }

    /** @return true only if the unit has 0 movement left */
    private fun tryAttacking(unit: MapUnit): Boolean {
        for (attackNumber in unit.attacksThisTurn until unit.maxAttacksPerTurn()) {
            if (BattleHelper.tryAttackNearbyEnemy(unit)) return true
        }
        return false
    }

    private fun tryHeadTowardsEncampment(unit: MapUnit): Boolean {
        if (unit.hasUnique(UniqueType.SelfDestructs)) return false // don't use single-use units against barbarians...
        val knownEncampments = unit.civInfo.gameInfo.tileMap.values.asSequence()
                .filter { it.improvement == Constants.barbarianEncampment && unit.civInfo.hasExplored(it) }
        val cities = unit.civInfo.cities
        val encampmentsCloseToCities = knownEncampments.filter { cities.any { city -> city.getCenterTile().aerialDistanceTo(it) < 6 } }
                .sortedBy { it.aerialDistanceTo(unit.currentTile) }
        val encampmentToHeadTowards = encampmentsCloseToCities.firstOrNull { unit.movement.canReach(it) }
            ?: return false
        unit.movement.headTowards(encampmentToHeadTowards)
        return true
    }

    /** Выбирает место лечения с учётом опасной местности и видимых вражеских армий. */
    private fun tryHealUnit(unit: MapUnit): Boolean {
        if (unit.baseUnit.isRanged() && unit.hasUnique(UniqueType.HealsEvenAfterAction)) return false
        if (tryPillageImprovement(unit)) return true
        val reach = unit.movement.getDistanceToTiles()
        if (reach.isEmpty()) return true
        val origin = unit.currentTile
        val civ = unit.civInfo
        val threatened = origin.getTilesInDistance(3)
            .filter { it in civ.viewableTiles }
            .mapNotNull { it.militaryUnit }
            .filter { enemy ->
                enemy.civInfo !== civ && (enemy.isMonster || civ.isAtWarWith(enemy.civInfo)) &&
                        (!enemy.isInvisible(civ) || enemy.currentTile in civ.viewableInvisibleUnitsTiles) &&
                        enemy.army.getAllTroops().any { it != null && it.currentAmount > 0 }
            }
            .flatMap { it.currentTile.getTilesInDistance(1) }.toHashSet()
        val tilesByHealingRate = reach.keys
            .filter {
                it !in threatened && unit.getDamageFromTerrain(it) <= 0 && unit.movement.canMoveTo(
                    it
                )
            }
            .groupBy { unit.rankTileForHealing(it) }
        if (tilesByHealingRate.keys.all { it == 0 }) {
            if (!unit.baseUnit.movesLikeAirUnits()) {
                val city = civ.cities.asSequence().map { it.getCenterTile() }
                    .sortedBy { it.aerialDistanceTo(origin) }
                    .firstOrNull {
                        it !in threatened && unit.getDamageFromTerrain(it) <= 0 && unit.movement.canReach(
                            it
                        )
                    }
                if (city != null) unit.movement.headTowards(city) else wander(unit)
                return true
            }
            val emptyCities =
                    civ.cities.map { it.getCenterTile() }.filter { unit.movement.canMoveTo(it) }
            if (emptyCities.isEmpty()) return false
            val next = reach.keys.filter { unit.movement.canMoveTo(it) }
                .minByOrNull { tile -> emptyCities.minOf { it.aerialDistanceTo(tile) } }
                ?: return false
            return unit.movement.moveToChosenTile(next)
        }
        val best = tilesByHealingRate.maxByOrNull { it.key }?.value
            ?.maxByOrNull { it.getDefensiveBonus() } ?: return false
        if (origin != best && (origin in threatened ||
                        unit.rankTileForHealing(best) > unit.rankTileForHealing(origin) - unit.getDamageFromTerrain()) &&
                !unit.movement.moveToChosenTile(best)
        ) return false
        unit.fortifyIfCan()
        return true
    }

    fun tryPillageImprovement(unit: MapUnit): Boolean {
        if (unit.isCivilian()) return false
        val unitDistanceToTiles = unit.movement.getDistanceToTiles()
        val tilesThatCanWalkToAndThenPillage = unitDistanceToTiles
            .filter { it.value.totalDistance < unit.currentMovement }.keys
            .filter { unit.movement.canMoveTo(it) && UnitActions.canPillage(unit, it)
                    && (it.canPillageTileImprovement()
                    || (it.canPillageRoad() && it.getRoadOwner() != null && unit.civInfo.isAtWarWith(it.getRoadOwner()!!)))}

        if (tilesThatCanWalkToAndThenPillage.isEmpty()) return false
        val tileToPillage = tilesThatCanWalkToAndThenPillage.maxByOrNull { it.getDefensiveBonus() }!!
        if (unit.getTile() != tileToPillage && !unit.movement.moveToChosenTile(tileToPillage)) return false

        UnitActions.getPillageAction(unit)?.action?.invoke()
        return unit.currentMovement == 0f
    }

    /** Выбирает безопасную клетку подхода к видимому противнику с посильной армией. */
    private fun tryAdvanceTowardsCloseEnemy(unit: MapUnit): Boolean {
        val origin = unit.currentTile
        val reach = unit.movement.getDistanceToTilesWithinTurn(
            origin.position, unit.getMaxMovement() * CLOSE_ENEMY_TURNS_AWAY_LIMIT
        )
        val candidates = BattleHelper.getAttackableEnemies(
            unit, reach,
            tilesToCheck = origin.getTilesInDistance(CLOSE_ENEMY_TILES_AWAY_LIMIT).toList()
        )
        val decisions = hashMapOf<TileInfo, Boolean>()
        val closest = candidates.asSequence()
            .filter { it.tileToAttackFrom !== origin && unit.getDamageFromTerrain(it.tileToAttackFrom) <= 0 }
            .filter { candidate ->
                decisions.getOrPut(candidate.tileToAttack) {
                    com.unciv.logic.battle.WorldBattleThreat.shouldAttack(
                        unit,
                        candidate.tileToAttack
                    )
                }
            }
            .minWithOrNull(compareBy<com.unciv.models.AttackableTile> {
                it.tileToAttack.aerialDistanceTo(origin)
            }.thenByDescending { it.movementLeftAfterMovingToAttackTile }
                .thenBy { it.tileToAttack.position.x }.thenBy { it.tileToAttack.position.y })
            ?: return false
        unit.movement.headTowards(closest.tileToAttackFrom)
        return unit.currentTile !== origin
    }

    private fun tryAccompanySettlerOrGreatPerson(unit: MapUnit): Boolean {
        val settlerOrGreatPersonToAccompany = unit.civInfo.getCivUnits()
            .firstOrNull {
                val tile = it.currentTile
                it.isCivilian() &&
                        (it.hasUnique(UniqueType.FoundCity) || unit.isGreatPerson())
                        && tile.militaryUnit == null && unit.movement.canMoveTo(tile) && unit.movement.canReach(tile)
            } ?: return false
        unit.movement.headTowards(settlerOrGreatPersonToAccompany.currentTile)
        return true
    }

    private fun tryHeadTowardsSiegedCity(unit: MapUnit): Boolean {
        val siegedCities = unit.civInfo.cities
                .asSequence()
                .filter {
                    unit.civInfo == it.civInfo &&
                            it.health < it.getMaxHealth() * 0.75
                } //Weird health issues and making sure that not all forces move to good defenses

        if (siegedCities.any { it.getCenterTile().aerialDistanceTo(unit.getTile()) <= 2 })
            return false

        val reachableTileNearSiegedCity = siegedCities
                .flatMap { it.getCenterTile().getTilesAtDistance(2) }
                .sortedBy { it.aerialDistanceTo(unit.currentTile) }
                .firstOrNull { unit.movement.canMoveTo(it) && unit.movement.canReach(it)
                        && unit.getDamageFromTerrain(it) <= 0 } // Avoid ending up on damaging terrain

        if (reachableTileNearSiegedCity != null) {
            unit.movement.headTowards(reachableTileNearSiegedCity)
        }
        return unit.currentMovement == 0f
    }

    /** Выбирает видимый вражеский город, к которому армия может подойти для тактического боя. */
    fun tryHeadTowardsEnemyCity(unit: MapUnit): Boolean {
        if (unit.isDestroyed || !unit.canAttack() || unit.isCivilian() ||
                unit.hasUnique(com.unciv.models.ruleset.unique.UniqueType.CannotAttack) ||
                unit.army.getAllTroops().none { it != null && it.currentAmount > 0 }
        ) return false
        val civ = unit.civInfo
        val origin = unit.currentTile
        val attacker = com.unciv.logic.battle.MapUnitCombatant(unit)
        val targets = civ.getKnownCivs().asSequence()
            .filter { civ.isAtWarWith(it) }
            .flatMap { it.cities.asSequence() }
            .map { it.getCenterTile() }
            .filter {
                it in civ.viewableTiles && BattleHelper.containsAttackableEnemy(
                    it,
                    attacker
                )
            }
            .sortedWith(compareBy<TileInfo> { it.aerialDistanceTo(origin) }
                .thenBy { it.position.x }.thenBy { it.position.y })
        for (target in targets) {
            if (!com.unciv.logic.battle.WorldBattleThreat.shouldAttack(unit, target)) continue
            if (origin.aerialDistanceTo(target) == 1) return false
            if (headTowardsEnemyCity(unit, target)) return true
        }
        return false
    }


    /** Подводит героя к свободной соседней клетке, исключая опасную местность и сам центр города. */
    private fun headTowardsEnemyCity(unit: MapUnit, closestReachableEnemyCity: TileInfo): Boolean {
        val origin = unit.currentTile
        val approach = closestReachableEnemyCity.getTilesInDistance(1).asSequence()
            .filter { it.aerialDistanceTo(closestReachableEnemyCity) == 1 && it !== origin }
            .filter { unit.getDamageFromTerrain(it) <= 0 && unit.movement.canMoveTo(it) }
            .sortedWith(compareBy<TileInfo> { it.aerialDistanceTo(origin) }
                .thenBy { it.position.x }.thenBy { it.position.y })
            .firstOrNull { unit.movement.canReach(it) } ?: return false
        val destination = unit.movement.getTileToMoveToThisTurn(approach) ?: return false
        if (destination === origin || destination === closestReachableEnemyCity ||
                unit.getDamageFromTerrain(destination) > 0 || !unit.movement.canMoveTo(destination)
        ) return false
        unit.movement.headTowards(approach)
        return unit.currentTile !== origin
    }

    fun tryEnterOwnClosestCity(unit: MapUnit): Boolean {
        val closestCity = unit.civInfo.cities
            .asSequence()
            .sortedBy { it.getCenterTile().aerialDistanceTo(unit.getTile()) }
            .firstOrNull { unit.movement.canReach(it.getCenterTile()) }
          ?: return false // Panic!

        unit.movement.headTowards(closestCity.getCenterTile())
        return true
    }

    private fun tryTakeBackCapturedCity(unit: MapUnit): Boolean {
        var capturedCities = unit.civInfo.getKnownCivs().asSequence()
                .flatMap { it.cities.asSequence() }
                .filter {
                    unit.civInfo.isAtWarWith(it.civInfo) &&
                            unit.civInfo.civName == it.foundingCiv &&
                            it.isInResistance() &&
                            it.health < it.getMaxHealth()
                } //Most likely just been captured


        if (unit.baseUnit.isRanged()) // ranged units don't harm capturable cities, waste of a turn
            capturedCities = capturedCities.filterNot { it.health == 1 }

        val closestReachableCapturedCity = capturedCities
                .map { it.getCenterTile() }
                .sortedBy { it.aerialDistanceTo(unit.getTile()) }
                .firstOrNull { unit.movement.canReach(it) }

        if (closestReachableCapturedCity != null) {
            return headTowardsEnemyCity(unit, closestReachableCapturedCity)
        }
        return false

    }

    private fun tryGarrisoningUnit(unit: MapUnit): Boolean {
        if (unit.baseUnit.isMelee() || unit.baseUnit.isWaterUnit()) return false // don't garrison melee units, they're not that good at it
        val citiesWithoutGarrison = unit.civInfo.cities.filter {
            val centerTile = it.getCenterTile()
            centerTile.militaryUnit == null
                    && unit.movement.canMoveTo(centerTile)
        }

        fun isCityThatNeedsDefendingInWartime(city: CityInfo): Boolean {
            if (city.health < city.getMaxHealth()) return true // this city is under attack!
            for (enemyCivCity in unit.civInfo.diplomacy.values
                    .filter { it.diplomaticStatus == DiplomaticStatus.War }
                    .map { it.otherCiv() }.flatMap { it.cities })
                if (city.getCenterTile().aerialDistanceTo(enemyCivCity.getCenterTile()) <= 5) return true // this is an edge city that needs defending
            return false
        }

        val citiesToTry = if (!unit.civInfo.isAtWar()) {
            if (unit.getTile().isCityCenter()) return true // It's always good to have a unit in the city center, so if you haven't found anyone around to attack, forget it.
            citiesWithoutGarrison.asSequence()
        } else {
            if (unit.getTile().isCityCenter() &&
                    isCityThatNeedsDefendingInWartime(unit.getTile().getCity()!!)) return true
            citiesWithoutGarrison.asSequence()
                    .filter { isCityThatNeedsDefendingInWartime(it) }
        }

        val closestReachableCityNeedsDefending = citiesToTry
            .sortedBy { it.getCenterTile().aerialDistanceTo(unit.currentTile) }
            .firstOrNull { unit.movement.canReach(it.getCenterTile()) }
            ?: return false
        unit.movement.headTowards(closestReachableCityNeedsDefending.getCenterTile())
        return true
    }

    /** This is what a unit with the 'explore' action does.
    It also explores, but also has other functions, like healing if necessary. */
    fun automatedExplore(unit: MapUnit) {
        if (tryGoToRuinAndEncampment(unit) && (unit.currentMovement == 0f || unit.isDestroyed)) return
        if (unit.health < 80 && tryHealUnit(unit)) return
        if (tryExplore(unit)) return
        unit.civInfo.addNotification("${unit.shortDisplayName()} finished exploring.", unit.currentTile.position, unit.name, "OtherIcons/Sleep")
        unit.action = null
    }

    /** Returns whether the civilian spends its turn hiding and not moving */
    private fun tryRunAwayIfNeccessary(unit: MapUnit): Boolean {
        // This is a little 'Bugblatter Beast of Traal': Run if we can attack an enemy
        // Cheaper than determining which enemies could attack us next turn
        //todo - stay when we're stacked with a good military unit???
        val enemyUnitsInWalkingDistance = unit.movement.getDistanceToTiles().keys
            .filter { containsEnemyMilitaryUnit(unit, it) }

        if (enemyUnitsInWalkingDistance.isNotEmpty() && !unit.baseUnit.isMilitary()) {
            if (unit.getTile().militaryUnit == null && !unit.getTile().isCityCenter())
                runAway(unit)

            return true
        }

        return false
    }

    fun runAway(unit: MapUnit) {
        val reachableTiles = unit.movement.getDistanceToTiles()
        val enterableCity = reachableTiles.keys
            .firstOrNull { it.isCityCenter() && unit.movement.canMoveTo(it) }
        if (enterableCity != null) {
            unit.movement.moveToChosenTile(enterableCity)
            return
        }
        val defensiveUnit = reachableTiles.keys
            .firstOrNull {
                it.militaryUnit != null && it.militaryUnit!!.civInfo == unit.civInfo && it.civilianUnit == null
            }
        if (defensiveUnit != null) {
            unit.movement.moveToChosenTile(defensiveUnit)
            return
        }
        val tileFurthestFromEnemy = reachableTiles.keys
            .filter { unit.movement.canMoveTo(it) && unit.getDamageFromTerrain(it) < unit.health }
            .maxByOrNull { countDistanceToClosestEnemy(unit, it) }
            ?: return // can't move anywhere!
        unit.movement.moveToChosenTile(tileFurthestFromEnemy)
    }


    private fun countDistanceToClosestEnemy(unit: MapUnit, tile: TileInfo): Int {
        for (i in 1..3)
            if (tile.getTilesAtDistance(i).any { containsEnemyMilitaryUnit(unit, it) })
                return i
        return 4
    }

    private fun containsEnemyMilitaryUnit(unit: MapUnit, tileInfo: TileInfo) =
        tileInfo.militaryUnit != null
        && tileInfo.militaryUnit!!.civInfo.isAtWarWith(unit.civInfo)

}
