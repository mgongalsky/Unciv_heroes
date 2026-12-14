package com.unciv.ui.worldscreen.bottombar

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.automation.unit.BattleHelper
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.CityCombatant
import com.unciv.logic.battle.ICombatant
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.battle.WorldBattleThreat
import com.unciv.logic.city.NeutralCityEntry
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.models.UncivSound
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.models.translations.tr
import com.unciv.pure.domain.city.CityOwnership
import com.unciv.pure.domain.city.NeutralCityEntryRules
import com.unciv.ui.audio.SoundPlayer
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.UnitGroup
import com.unciv.ui.utils.extensions.addBorderAllowOpacity
import com.unciv.ui.utils.extensions.addSeparator
import com.unciv.ui.utils.extensions.disable
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.toLabel
import com.unciv.ui.utils.extensions.toTextButton
import com.unciv.ui.worldscreen.WorldScreen
import com.unciv.ui.worldscreen.commandPanelWidth

/** Показывает доступное действие на мировой карте и оценку живых тактических армий. */
class BattleTable(val worldScreen: WorldScreen) : Table() {
    private val docked get() = worldScreen.game.settings.skin == "Minimal"
    private val previewWidth get() = if (docked) (worldScreen.commandPanelWidth() - 42f).coerceAtLeast(1f) else null

    init {
        isVisible = false
        skin = BaseScreen.skin
        background = BaseScreen.skinStrings.getUiBackground(
            "WorldScreen/BattleTable",
            tintColor = BaseScreen.skinStrings.skinConfig.baseColor.cpy().apply { a = 0.8f }
        )
        defaults().pad(if (docked) 2f else 5f)
        pad(5f)
        touchable = Touchable.enabled
    }

    private fun hide() {
        isVisible = false
        clear()
        pack()
    }

    private fun selectedHero(): MapUnit? = worldScreen.bottomUnitTable.selectedUnit?.takeIf {
        it.civInfo === worldScreen.viewingCiv && !it.isDestroyed && !it.isCivilian() &&
            !it.baseUnit.movesLikeAirUnits() && !it.hasUnique(UniqueType.CannotAttack)
    }

    /** Проверяем видимость как выбранной клетки, так и фактической позиции защитника. */
    private fun defenderAt(hero: MapUnit, selected: TileInfo): ICombatant? {
        val civ = hero.civInfo
        if (selected !in civ.viewableTiles) return null
        val defender = Battle.getMapCombatantOfTile(selected)
            ?: selected.getEnemyProtectors(civ).firstOrNull {
                it.currentTile in civ.viewableTiles &&
                    (!MapUnitCombatant(it).isInvisible(civ) || it.currentTile in civ.viewableInvisibleUnitsTiles)
            }?.let { MapUnitCombatant(it) } ?: return null
        return when (defender) {
            is CityCombatant -> defender.takeUnless { it.city.ownerOrNull === civ }
            is MapUnitCombatant -> defender.takeIf {
                it.unit.civInfo !== civ && !it.unit.isDestroyed && !it.unit.isCivilian() &&
                    it.getTile() in civ.viewableTiles &&
                    (!it.isInvisible(civ) || it.getTile() in civ.viewableInvisibleUnitsTiles)
            }
            else -> null
        }
    }

    private fun stillSelected(hero: MapUnit, selected: TileInfo, defender: ICombatant): Boolean {
        if (!worldScreen.canChangeState || !worldScreen.isPlayersTurn || selectedHero() !== hero ||
            worldScreen.mapHolder.selectedTile !== selected) return false
        val current = defenderAt(hero, selected) ?: return false
        return when (defender) {
            is CityCombatant -> current is CityCombatant && current.city === defender.city
            is MapUnitCombatant -> current is MapUnitCombatant && current.unit === defender.unit
            else -> false
        }
    }

    private fun participant(combatant: ICombatant) = Table().apply {
        val icon = when (combatant) {
            is MapUnitCombatant -> UnitGroup(combatant.unit, 25f)
            is CityCombatant -> combatant.city.ownerOrNull?.let { ImageGetter.getNationIndicator(it.nation, 25f) }
            else -> null
        }
        if (icon != null) add(icon).size(25f).padRight(5f)
        val label = combatant.getName().tr().toLabel()
        val cell = add(label)
        previewWidth?.let {
            label.wrap = true
            cell.width((it / 2f - if (icon == null) 0f else 30f).coerceAtLeast(1f))
        }
    }

    private fun approach(hero: MapUnit, target: TileInfo) = BattleHelper.getAttackableEnemies(
        hero, hero.movement.getDistanceToTiles(), tilesToCheck = listOf(target)
    ).maxByOrNull { it.movementLeftAfterMovingToAttackTile }

    private fun refreshWorld() {
        worldScreen.mapHolder.removeUnitActionOverlay()
        worldScreen.shouldUpdate = true
    }

    fun update() {
        if (!worldScreen.canChangeState) return hide()
        val hero = selectedHero() ?: return hide()
        val selected = worldScreen.mapHolder.selectedTile ?: return hide()
        val defender = defenderAt(hero, selected) ?: return hide()
        val attacker = MapUnitCombatant(hero)
        clear()
        add(participant(attacker))
        add(participant(defender)).row()
        addSeparator().pad(0f)
        if (defender is CityCombatant && defender.city.state.ownership == CityOwnership.Neutral &&
            NeutralCityEntry.decision(defender.city, hero) == NeutralCityEntryRules.Decision.ACQUIRE
        ) {
            val button = "Occupy".toTextButton().apply { name = "neutral-city-occupy" }
            if (!worldScreen.isPlayersTurn || !NeutralCityEntry.canEnterThisTurn(defender.city, hero)) button.disable()
            else button.onClick(UncivSound.Silent) {
                if (!stillSelected(hero, selected, defender)) return@onClick
                NeutralCityEntry.enterThisTurn(defender.city, hero)
                refreshWorld()
            }
            add(button).colspan(2).padTop(8f)
        } else {
            val target = defender.getTile()
            val assessment = WorldBattleThreat.assess(hero, target) ?: return hide()
            val defenderArmy = when (defender) {
                is MapUnitCombatant -> defender.unit.army
                is CityCombatant -> defender.city.garrisonInfo
                else -> return hide()
            }
            val troops = defenderArmy.getAllTroops().filterNotNull().filter { it.currentAmount > 0 }
            val defenseSkill = (defender as? MapUnitCombatant)?.unit?.heroDefenseSkill ?: 0
            add(buildBattleThreatPreview(assessment, troops, defenseSkill, hero.civInfo.gameInfo.ruleSet, previewWidth))
                .colspan(2).growX().row()
            val button = "Attack".toTextButton().apply { color = Color.RED }
            if (!worldScreen.isPlayersTurn || approach(hero, target) == null) {
                button.disable()
                button.label.color = Color.GRAY
            } else button.onClick(UncivSound.Silent) {
                if (!stillSelected(hero, selected, defender) || defender.getTile() !== target) return@onClick
                val current = approach(hero, target) ?: return@onClick
                refreshWorld()
                if (Battle.movePreparingAttack(attacker, current)) {
                    SoundPlayer.play(attacker.getAttackSound())
                    Battle.attackPrepared(attacker, current)
                }
            }
            add(button).colspan(2).padTop(8f)
        }
        isVisible = true
        pack()
        if (!docked) {
            setPosition(worldScreen.stage.width / 2 - width / 2, 5f)
            addBorderAllowOpacity(1f, Color.WHITE)
        }
    }
}
