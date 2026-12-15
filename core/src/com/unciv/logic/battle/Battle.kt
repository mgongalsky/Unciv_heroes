package com.unciv.logic.battle

import com.unciv.Constants
import com.unciv.UncivGame
import com.unciv.logic.automation.unit.BattleHelper
import com.unciv.logic.civilization.AlertType
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.NotificationIcon
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.civilization.PopupAlert
import com.unciv.logic.map.TileInfo
import com.unciv.logic.story.StoryBattleEvents
import com.unciv.models.AttackableTile
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.pure.domain.city.CityOwnership
import com.unciv.ui.battlescreen.BattleScreen
import com.unciv.pure.application.battle.WorldBattleMode

/** Проверяет столкновения на карте и передаёт армии общей тактической сессии. */
object Battle {
    fun moveAndAttack(attacker: ICombatant, attackableTile: AttackableTile) {
        if (movePreparingAttack(attacker, attackableTile)) attackPrepared(attacker, attackableTile)
    }

    /** Проверяет выбранный подход до перемещения и повторно проверяет участников после него. */
    fun movePreparingAttack(attacker: ICombatant, attackableTile: AttackableTile): Boolean {
        if (attacker !is MapUnitCombatant) return false
        val hero = attacker.unit
        val from = attackableTile.tileToAttackFrom
        val target = attackableTile.tileToAttack
        if (hero.isDestroyed || !hero.canAttack() || target !in hero.civInfo.viewableTiles) return false
        val defender = getMapCombatantOfTile(target) ?: return false
        if (from !== hero.currentTile) {
            val approaches = BattleHelper.getAttackableEnemies(
                hero, hero.movement.getDistanceToTiles(), tilesToCheck = listOf(target)
            )
            if (approaches.none { it.tileToAttackFrom === from && it.tileToAttack === target }) return false
            hero.movement.moveToTile(from)
        }
        return hero.currentTile === from && canStart(attacker, defender)
    }

    /** Подготовленная команда действует только с выбранной клетки. */
    fun attackPrepared(attacker: ICombatant, attackableTile: AttackableTile) {
        if (attacker !is MapUnitCombatant || attacker.getTile() !== attackableTile.tileToAttackFrom) return
        val defender = getMapCombatantOfTile(attackableTile.tileToAttack) ?: return
        attack(attacker, defender)
    }

    /** Проверяет принадлежность объектов карте, видимость и возможность боя с соседней клетки. */
    internal fun canStart(attacker: MapUnitCombatant, defender: ICombatant): Boolean {
        val hero = attacker.unit
        if (hero.isDestroyed || hero.currentTile.militaryUnit !== hero || !hero.canAttack() ||
            hero.currentMovement <= Constants.minimumMovementEpsilon || hero.hasUnique(UniqueType.CannotAttack) ||
            hero.baseUnit.isNuclearWeapon() || hero.hasUnique(UniqueType.SelfDestructs) ||
            hero.army.getAllTroops().none { it != null && it.currentAmount > 0 }) return false
        val tile = defender.getTile()
        if (hero.currentTile.tileMap !== tile.tileMap || hero.currentTile.aerialDistanceTo(tile) != 1 ||
            tile !in hero.civInfo.viewableTiles) return false
        val actual = getMapCombatantOfTile(tile) ?: return false
        when (defender) {
            is MapUnitCombatant -> if (actual !is MapUnitCombatant || actual.unit !== defender.unit) return false
            is CityCombatant -> {
                if (actual !is CityCombatant || actual.city !== defender.city) return false
                if (defender.city.state.ownership == CityOwnership.Neutral &&
                    !NeutralCityBattleSession.canStart(hero, defender.city)) return false
            }
            else -> return false
        }
        return BattleHelper.containsAttackableEnemy(tile, attacker)
    }

    /** Сюжет может отменить атаку или изменить её цель до запуска боя. */
    fun attack(attacker: ICombatant, defender: ICombatant) {
        if (attacker !is MapUnitCombatant || !canStart(attacker, defender)) return
        if (!StoryBattleEvents.beforeAttack(attacker, defender) || !canStart(
                attacker,
                defender
            )
        ) return
        if (defender is CityCombatant && defender.city.garrisonInfo.getAllTroops()
                .none { it != null && it.currentAmount > 0 }
        ) {
            spendWorldAttack(attacker, defender.getTile().position)
            BattleWorldOutcomeHandler(attacker, defender).apply(true)
            return
        }
        dispatchBattle(attacker, defender)
    }

    /** Общая стоимость столкновения с армией и занятия незащищённого вражеского города. */
    internal fun spendWorldAttack(attacker: MapUnitCombatant, target: com.badlogic.gdx.math.Vector2) {
        val hero = attacker.unit
        hero.attacksThisTurn++
        hero.currentMovement = 0f
        hero.action = null
        hero.attacksSinceTurnStart.add(target.cpy())
    }

    fun getMapCombatantOfTile(tile: TileInfo): ICombatant? {
        if (tile.isCityCenter()) return tile.getCity()?.let { CityCombatant(it) }
        val unit = tile.militaryUnit ?: tile.civilianUnit ?: return null
        return MapUnitCombatant(unit)
    }

    /** Обрабатывает захват гражданского юнита при фактическом входе на его клетку. */
    fun captureCivilianUnit(attacker: ICombatant, defender: MapUnitCombatant, checkDefeat: Boolean = true) {
        val attackerCiv = attacker.getCivInfo()
        val defenderCiv = defender.getCivInfo()
        require(attackerCiv != defenderCiv) { "Can't capture our own unit!" }
        val capturedUnit = defender.unit
        capturedUnit.action = null
        val capturedUnitTile = capturedUnit.getTile()
        val originalOwner = capturedUnit.originalOwner?.let { defenderCiv.gameInfo.getCivilization(it) }
        var wasDestroyedInstead = false
        when {
            capturedUnit.hasUnique(UniqueType.Uncapturable) ||
                (capturedUnit.hasUnique(UniqueType.FoundCity) && attackerCiv.isCityState()) -> {
                capturedUnit.destroy()
                wasDestroyedInstead = true
            }
            attackerCiv == originalOwner -> capturedUnit.capturedBy(attackerCiv)
            defenderCiv.isBarbarian() && originalOwner != null && !originalOwner.isBarbarian() &&
                attackerCiv.knows(originalOwner) && originalOwner.isAlive() &&
                !attackerCiv.isAtWarWith(originalOwner) && attackerCiv.playerType == PlayerType.Human -> {
                capturedUnit.capturedBy(attackerCiv)
                attackerCiv.popupAlerts.add(PopupAlert(AlertType.RecapturedCivilian, capturedUnitTile.position.toString()))
            }
            capturedUnit.hasUnique(UniqueType.FoundCity) && !attackerCiv.isBarbarian() -> {
                capturedUnit.destroy()
                capturedUnit.civInfo = attackerCiv
                attackerCiv.placeUnitNearTile(capturedUnitTile.position, Constants.worker)
            }
            else -> capturedUnit.capturedBy(attackerCiv)
        }
        val message = if (wasDestroyedInstead)
            "An enemy [${attacker.getName()}] has destroyed our [${defender.getName()}]"
        else "An enemy [${attacker.getName()}] has captured our [${defender.getName()}]"
        defenderCiv.addNotification(message, capturedUnitTile.position, attacker.getName(), NotificationIcon.War, defender.getName())
        if (checkDefeat) destroyIfDefeated(defenderCiv, attackerCiv)
        capturedUnit.updateVisibleTiles()
    }

    fun destroyIfDefeated(attackedCiv: CivilizationInfo, attacker: CivilizationInfo) {
        if (!attackedCiv.isDefeated()) return
        if (attackedCiv.isCityState()) attackedCiv.cityStateFunctions.cityStateDestroyed(attacker)
        attackedCiv.destroy()
        attacker.popupAlerts.add(PopupAlert(AlertType.Defeated, attackedCiv.civName))
    }

    /** Для нейтрального гарнизона нельзя обращаться к обязательной цивилизации защитника. */
    private fun dispatchBattle(attacker: MapUnitCombatant, defender: ICombatant) {
        val civ = attacker.unit.civInfo
        val game = civ.gameInfo
        val owner =
                if (defender is CityCombatant) defender.city.ownerOrNull else defender.getCivInfo()
        val defense = game.localDefenseHandler
        val mode = WorldBattleMode.select(
            civ.isPlayerCivilization(), owner?.isPlayerCivilization() == true,
            defense != null && !game.gameParameters.isOnlineMultiplayer && game.scenarioBattleHandler == null
        )
        when (mode) {
            WorldBattleMode.HUMAN_ATTACK -> {
                val handler = game.scenarioBattleHandler
                if (handler != null) handler(attacker, defender)
                else UncivGame.Current.pushScreen(BattleScreen.fromCombatants(attacker, defender))
            }

            WorldBattleMode.LOCAL_DEFENSE -> checkNotNull(defense).invoke(attacker, defender)
            WorldBattleMode.AUTOMATIC -> WorldBattleSession.create(attacker, defender)
                .resolveAutomated()
        }
    }
}
