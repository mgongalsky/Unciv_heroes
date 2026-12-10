package com.unciv.ui.worldscreen.bottombar

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.UncivGame
import com.unciv.logic.automation.unit.BattleHelper
import com.unciv.logic.automation.unit.UnitAutomation
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.BattleDamage
import com.unciv.logic.battle.CityCombatant
import com.unciv.logic.battle.ICombatant
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.map.TileInfo
import com.unciv.models.AttackableTile
import com.unciv.models.UncivSound
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.models.translations.tr
import com.unciv.ui.audio.SoundPlayer
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.Fonts
import com.unciv.ui.utils.UnitGroup
import com.unciv.ui.utils.extensions.addBorderAllowOpacity
import com.unciv.ui.utils.extensions.addSeparator
import com.unciv.ui.utils.extensions.disable
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.toLabel
import com.unciv.ui.utils.extensions.toTextButton
import com.unciv.ui.worldscreen.commandPanelWidth
import com.unciv.ui.worldscreen.WorldScreen
import com.unciv.ui.worldscreen.bottombar.BattleTableHelpers.flashWoundedCombatants
import com.unciv.ui.worldscreen.bottombar.BattleTableHelpers.getHealthBar
import kotlin.math.max

class BattleTable(val worldScreen: WorldScreen): Table() {

    init {
        isVisible = false
        skin = BaseScreen.skin
        background = BaseScreen.skinStrings.getUiBackground(
            "WorldScreen/BattleTable",
            tintColor = BaseScreen.skinStrings.skinConfig.baseColor.apply { a = 0.8f }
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

    fun update() {
        if (!worldScreen.canChangeState) return hide()

        val attacker = tryGetAttacker() ?: return hide()

        if (attacker is MapUnitCombatant && attacker.unit.baseUnit.isNuclearWeapon()) {
            val selectedTile = worldScreen.mapHolder.selectedTile
                ?: return hide() // no selected tile
            simulateNuke(attacker, selectedTile)
        } else if (attacker is MapUnitCombatant && attacker.unit.isPreparingAirSweep()) {
            val selectedTile = worldScreen.mapHolder.selectedTile
                ?: return hide() // no selected tile
            simulateAirsweep(attacker, selectedTile)
        } else {

            // Here is handling of normal battle (not nukes or air strike)
            val defender = tryGetDefender() ?: return hide()
            if (attacker is CityCombatant && defender is CityCombatant) return hide()
            simulateBattle(attacker, defender)
        }

        isVisible = true
        pack()
        if (!docked) addBorderAllowOpacity(1f, Color.WHITE)
    }

    private fun tryGetAttacker(): ICombatant? {
        val unitTable = worldScreen.bottomUnitTable
        return if (unitTable.selectedUnit != null
                && !unitTable.selectedUnit!!.isCivilian()
                && !unitTable.selectedUnit!!.hasUnique(UniqueType.CannotAttack))
                    MapUnitCombatant(unitTable.selectedUnit!!)
        else if (unitTable.selectedCity != null)
            CityCombatant(unitTable.selectedCity!!)
        else null // no attacker
    }

    private fun tryGetDefender(): ICombatant? {
        val selectedTile = worldScreen.mapHolder.selectedTile ?: return null // no selected tile
        return tryGetDefenderAtTile(selectedTile, false)
    }

    private fun tryGetDefenderAtTile(selectedTile: TileInfo, includeFriendly: Boolean): ICombatant? {
        val verbose_protectedTiles = false // Enable verbose logging for debugging

        val attackerCiv = worldScreen.viewingCiv
        var defender: ICombatant? = Battle.getMapCombatantOfTile(selectedTile)

        // Log the current state of the selected tile
        if (verbose_protectedTiles) {
            println(
                "Checking defender at tile: ${selectedTile.position}. " +
                        "IsProtected=${selectedTile.hasProtector()}"
            )
        }

        // If there is no direct defender, check if the tile is protected
        if (defender == null && selectedTile.hasEnemyProtector(attackerCiv)) {
            if (verbose_protectedTiles) {
                println("Tile is protected. Checking protectors...")
            }

            // Find the first enemy protector of the tile
            val firstEnemyProtector = selectedTile.getEnemyProtectors(attackerCiv).first()
            if (verbose_protectedTiles) {
                println(
                    "Found enemy protector: ${firstEnemyProtector.name} at ${firstEnemyProtector.currentTile.position}"
                )
            }
            defender = MapUnitCombatant(firstEnemyProtector)
        } else if (verbose_protectedTiles) {
            println("No enemy protectors found for this tile.")
        }


        // If no defender or the defender is friendly and `includeFriendly` is false, return null
        val defenderOwner = when (defender) {
            is CityCombatant -> defender.city.ownerOrNull
            null -> null
            else -> defender.getCivInfo()
        }
        if (defender == null || (!includeFriendly && defenderOwner == attackerCiv)) {
            if (verbose_protectedTiles) {
                println("No valid defender found for tile: ${selectedTile.position}")
            }
            return null
        }

        // Check if the defender is visible to the attacker
        val canSeeDefender =
                if (UncivGame.Current.viewEntireMapForDebug) {
                    true
                } else {
                    when {
                        defender.isInvisible(attackerCiv) -> attackerCiv.viewableInvisibleUnitsTiles.contains(selectedTile)
                        defender.isCity() -> attackerCiv.hasExplored(selectedTile)
                        else -> attackerCiv.viewableTiles.contains(selectedTile)
                    }
                }

        if (!canSeeDefender) {
            if (verbose_protectedTiles) {
                println("Defender at tile ${selectedTile.position} is not visible.")
            }
            return null
        }

        if (verbose_protectedTiles) {
            println("Defender found and visible: ${defender.getName()} at tile: ${selectedTile.position}")
        }

        return defender
    }

    private fun getIcon(combatant:ICombatant) =
        if (combatant is MapUnitCombatant) UnitGroup(combatant.unit,25f)
        else ImageGetter.getNationIndicator(combatant.getCivInfo().nation, 25f)

    private val docked get() = worldScreen.game.settings.skin == "Minimal"
    private val previewWidth get() = if (docked) (worldScreen.commandPanelWidth() - 2f - 10f - 10f - 8f - 12f).coerceAtLeast(1f) else null
    private val quarterScreen get() = previewWidth?.div(2f) ?: (worldScreen.stage.width / 4)

    private fun Table.addParticipantIcon(combatant: ICombatant) {
        val cell = add(getIcon(combatant)).padRight(5f)
        if (docked) cell.size(25f)
    }

    /** Ограничивает имя участника его колонкой с учётом места для значка. */
    private fun Table.addParticipantName(label: Label, withIcon: Boolean) {
        val cell = add(label)
        previewWidth?.let { available ->
            label.wrap = true
            cell.width((available / 2f - if (withIcon) 30f else 0f).coerceAtLeast(1f))
        }
    }

    private fun getModifierTable(key: String, value: Int) = Table().apply {
        val description = if (key.startsWith("vs "))
            ("vs [" + key.drop(3) + "]").tr()
        else key.tr()
        val percentage = (if (value > 0) "+" else "") + value + "%"
        val upOrDownLabel = if (value > 0f) "⬆".toLabel(Color.GREEN)
        else "⬇".toLabel(Color.RED)

        add(upOrDownLabel)
        val modifierLabel = "$percentage $description".toLabel(fontSize = 14).apply { wrap = true }
        add(modifierLabel).width(quarterScreen - upOrDownLabel.minWidth)
    }

    /** Показывает занятие пустого города либо оценку тактических армий; обычная формула урона по городу здесь не подходит. */
    private fun simulateNeutralGarrison(attacker: MapUnitCombatant, defender: CityCombatant) {
        clear()
        addParticipantName(attacker.getName().tr().toLabel(), false)
        addParticipantName(defender.getName().tr().toLabel(), false)
        row()
        if (com.unciv.logic.city.NeutralCityEntry.decision(defender.city, attacker.unit) ==
            com.unciv.pure.domain.city.NeutralCityEntryRules.Decision.ACQUIRE
        ) {
            val enterButton = "Occupy".toTextButton().apply { name = "neutral-city-occupy" }
            if (!worldScreen.isPlayersTurn ||
                !com.unciv.logic.city.NeutralCityEntry.canEnterThisTurn(
                    defender.city,
                    attacker.unit
                )
            ) enterButton.disable()
            else enterButton.onClick(UncivSound.Silent) {
                // Состояние может измениться после показа кнопки; проверяем право действия и условия входа заново.
                if (!worldScreen.canChangeState || !worldScreen.isPlayersTurn) return@onClick
                com.unciv.logic.city.NeutralCityEntry.enterThisTurn(defender.city, attacker.unit)
                worldScreen.mapHolder.removeUnitActionOverlay()
                worldScreen.shouldUpdate = true
            }
            add(enterButton).colspan(2).padTop(8f)
            pack()
            if (!docked) setPosition(worldScreen.stage.width / 2 - width / 2, 5f)
            return
        }
        // У гарнизона нет героя и цивилизации; оценка использует живые войска с нулевыми навыками защитника.
        add(
            buildBattleThreatPreview(
                BattleThreatArmyPreview(
                    attacker.unit.heroAttackSkill, attacker.unit.heroDefenseSkill,
                    attacker.unit.army.getAllTroops().filterNotNull()
                        .filter { it.currentAmount > 0 }
                ),
                BattleThreatArmyPreview(
                    0, 0, defender.city.garrisonInfo.getAllTroops()
                        .filterNotNull().filter { it.currentAmount > 0 }
                ),
                availableWidth = previewWidth
            )).colspan(2).growX().row()
        val target = BattleHelper.getAttackableEnemies(
            attacker.unit, attacker.unit.movement.getDistanceToTiles()
        ).firstOrNull { it.tileToAttack == defender.getTile() }
        val button = "Attack".toTextButton().apply { color = Color.RED }
        if (target == null) {
            button.disable()
            button.label.color = Color.GRAY
        } else button.onClick(UncivSound.Silent) {
            worldScreen.mapHolder.removeUnitActionOverlay()
            worldScreen.shouldUpdate = true
            if (Battle.movePreparingAttack(attacker, target)) {
                SoundPlayer.play(attacker.getAttackSound())
                Battle.attackOrNuke(attacker, target)
            }
        }
        add(button).colspan(2).padTop(8f)
        pack()
        if (!docked) setPosition(worldScreen.stage.width / 2 - width / 2, 5f)
    }

    private fun simulateBattle(attacker: ICombatant, defender: ICombatant) {
        if (defender is CityCombatant &&
            defender.city.state.ownership == com.unciv.pure.domain.city.CityOwnership.Neutral
        ) {
            if (attacker is MapUnitCombatant) simulateNeutralGarrison(attacker, defender)
            else hide()
            return
        }
        clear()

        val attackerNameWrapper = Table().apply {
            addParticipantIcon(attacker)
            addParticipantName(attacker.getName().toLabel(), true)
        }
        val defenderNameWrapper = Table().apply {
            addParticipantIcon(defender)
            addParticipantName(defender.getName().tr().toLabel(), true)
        }
        add(attackerNameWrapper)
        add(defenderNameWrapper).row()
        addSeparator().pad(0f)

        if (attacker is MapUnitCombatant && defender is MapUnitCombatant) {
            val attackerArmy = BattleThreatArmyPreview(
                attackSkill = attacker.unit.heroAttackSkill,
                defenseSkill = attacker.unit.heroDefenseSkill,
                troops = attacker.unit.army.getAllTroops().filterNotNull()
            )
            val defenderArmy = BattleThreatArmyPreview(
                attackSkill = defender.unit.heroAttackSkill,
                defenseSkill = defender.unit.heroDefenseSkill,
                troops = defender.unit.army.getAllTroops().filterNotNull()
            )
            add(buildBattleThreatPreview(attackerArmy, defenderArmy, previewWidth)).colspan(2).growX().row()
        } else {
            add("HP ${attacker.getHealth()} / ${attacker.getMaxHealth()}".toLabel(fontSize = 14))
            add("HP ${defender.getHealth()} / ${defender.getMaxHealth()}".toLabel(fontSize = 14)).row()
        }

        val maxXPFromBarbarians =
                attacker.getCivInfo().gameInfo.ruleSet.modOptions.constants.maxXPfromBarbarians
        if (attacker is MapUnitCombatant &&
                attacker.unit.promotions.totalXpProduced() >= maxXPFromBarbarians &&
                defender.getCivInfo().isBarbarian()
        ) {
            add("Cannot gain more XP from Barbarians".toLabel(fontSize = 16).apply { wrap = true })
                .colspan(2).width(quarterScreen * 2f)
            row()
        }

        var damageToDefender = BattleDamage.calculateDamageToDefender(attacker, defender, true)
        var damageToAttacker = BattleDamage.calculateDamageToAttacker(attacker, defender, true)

        if (damageToAttacker > attacker.getHealth() && damageToDefender > defender.getHealth()) {
            if (damageToDefender * attacker.getHealth() > damageToAttacker * defender.getHealth()) {
                damageToDefender = defender.getHealth()
                damageToAttacker *= (defender.getHealth() / damageToDefender.toFloat()).toInt()
            } else {
                damageToAttacker = attacker.getHealth()
                damageToDefender *= (attacker.getHealth() / damageToAttacker.toFloat()).toInt()
            }
        } else if (damageToAttacker > attacker.getHealth()) damageToAttacker = attacker.getHealth()
        else if (damageToDefender > defender.getHealth()) damageToDefender = defender.getHealth()

        if (attacker.isMelee() &&
                (defender.isCivilian() || defender is CityCombatant && defender.isDefeated())
        ) {
            add()
            val defeatedText = when {
                !defender.isCivilian() -> "Occupied!"
                (defender as MapUnitCombatant).unit.hasUnique(UniqueType.Uncapturable) -> ""
                else -> "Captured!"
            }
            add(defeatedText.toLabel()).row()
        }

        val attackText = if (attacker is CityCombatant) "Bombard" else "Attack"
        val attackButton = attackText.toTextButton().apply { color = Color.RED }
        var attackableTile: AttackableTile? = null

        if (attacker.canAttack()) {
            if (attacker is MapUnitCombatant) {
                attackableTile = BattleHelper
                    .getAttackableEnemies(
                        attacker.unit,
                        attacker.unit.movement.getDistanceToTiles()
                    )
                    .firstOrNull { it.tileToAttack == defender.getTile() }
            } else if (attacker is CityCombatant &&
                    UnitAutomation.getBombardTargets(attacker.city).contains(defender.getTile())
            ) {
                attackableTile = AttackableTile(attacker.getTile(), defender.getTile(), 0f)
            }
        }

        if (attackableTile != null) {
            attackButton.onClick(UncivSound.Silent) {
                onAttackButtonClicked(
                    attacker,
                    defender,
                    attackableTile,
                    damageToAttacker,
                    damageToDefender
                )
            }
        } else {
            attackButton.disable()
            attackButton.label.color = Color.GRAY
        }
        add(attackButton).colspan(2).padTop(8f)

        pack()
        if (!docked) setPosition(worldScreen.stage.width / 2 - width / 2, 5f)
    }


    private fun onAttackButtonClicked(
        attacker: ICombatant,
        defender: ICombatant,
        attackableTile: AttackableTile,
        damageToAttacker: Int,
        damageToDefender: Int
    ) {
        val canStillAttack = Battle.movePreparingAttack(attacker, attackableTile)
        worldScreen.mapHolder.removeUnitActionOverlay() // the overlay was one of attacking
        // There was a direct worldScreen.update() call here, removing its 'private' but not the comment justifying the modifier.
        // My tests (desktop only) show the red-flash animations look just fine without.
        worldScreen.shouldUpdate = true
        //Gdx.graphics.requestRendering()  // Use this if immediate rendering is required

        if (!canStillAttack) return
        SoundPlayer.play(attacker.getAttackSound())
        Battle.attackOrNuke(attacker, attackableTile)

        worldScreen.flashWoundedCombatants(attacker, damageToAttacker, defender, damageToDefender)
    }


    private fun simulateNuke(attacker: MapUnitCombatant, targetTile: TileInfo){
        clear()

        val attackerNameWrapper = Table()
        val attackerLabel = attacker.getName().toLabel()
        attackerNameWrapper.addParticipantIcon(attacker)
        attackerNameWrapper.addParticipantName(attackerLabel, true)
        add(attackerNameWrapper)

        val canNuke = Battle.mayUseNuke(attacker, targetTile)

        val blastRadius =
            if (!attacker.unit.hasUnique(UniqueType.BlastRadius)) 2
            else attacker.unit.getMatchingUniques(UniqueType.BlastRadius).first().params[0].toInt()

        val defenderNameWrapper = Table()
        for (tile in targetTile.getTilesInDistance(blastRadius)) {
            val defender = tryGetDefenderAtTile(tile, true) ?: continue

            val defenderLabel = Label(defender.getName().tr(), skin)
            defenderNameWrapper.addParticipantIcon(defender)
            defenderNameWrapper.addParticipantName(defenderLabel, true)
            defenderNameWrapper.row()
        }
        add(defenderNameWrapper).row()

        addSeparator().pad(0f)
        row().pad(5f)

        val attackButton = "NUKE".toTextButton().apply { color = Color.RED }

        val canReach = attacker.unit.currentTile.getTilesInDistance(attacker.unit.getRange()).contains(targetTile)

        if (!worldScreen.isPlayersTurn || !attacker.canAttack() || !canReach || !canNuke) {
            attackButton.disable()
            attackButton.label.color = Color.GRAY
        }
        else {
            attackButton.onClick(attacker.getAttackSound()) {
                Battle.NUKE(attacker, targetTile)
                worldScreen.mapHolder.removeUnitActionOverlay() // the overlay was one of attacking
                worldScreen.shouldUpdate = true
            }
        }

        add(attackButton).colspan(2)

        pack()

        if (!docked) setPosition(worldScreen.stage.width / 2 - width / 2, 5f)
    }

    private fun simulateAirsweep(attacker: MapUnitCombatant, targetTile: TileInfo)
    {
        clear()

        val attackerNameWrapper = Table()
        val attackerLabel = attacker.getName().toLabel()
        attackerNameWrapper.addParticipantIcon(attacker)
        attackerNameWrapper.addParticipantName(attackerLabel, true)
        add(attackerNameWrapper)

        val canAttack = attacker.canAttack()

        val defenderLabel = Label("???", skin)
        add(defenderLabel).row()

        addSeparator().pad(0f)

        val attackIcon = Fonts.rangedStrength
        add(attacker.getAttackingStrength().toString() + attackIcon)
        add("???$attackIcon").row()

        val attackerModifiers =
                BattleDamage.getAirSweepAttackModifiers(attacker).map {
                    getModifierTable(it.key, it.value)
                }

        for (modifier in attackerModifiers) {
            add(modifier)
            add()
            row().pad(2f)
        }

        add(getHealthBar(attacker.getHealth(), attacker.getMaxHealth(), 0))
        add(getHealthBar(attacker.getMaxHealth(), attacker.getMaxHealth(), 0))
        row().pad(5f)

        val attackButton = "Air Sweep".toTextButton().apply { color = Color.RED }

        val canReach = attacker.unit.currentTile.getTilesInDistance(attacker.unit.getRange()).contains(targetTile)

        if (!worldScreen.isPlayersTurn || !attacker.canAttack() || !canReach || !canAttack) {
            attackButton.disable()
            attackButton.label.color = Color.GRAY
        }
        else {
            attackButton.onClick(attacker.getAttackSound()) {
                Battle.airSweep(attacker, targetTile)
                worldScreen.mapHolder.removeUnitActionOverlay() // the overlay was one of attacking
                worldScreen.shouldUpdate = true
            }
        }

        add(attackButton).colspan(2)

        pack()

        if (!docked) setPosition(worldScreen.stage.width / 2 - width / 2, 5f)
    }
}
