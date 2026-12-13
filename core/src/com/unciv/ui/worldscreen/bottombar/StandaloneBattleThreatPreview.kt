package com.unciv.ui.worldscreen.bottombar

import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.pure.application.battle.AssessBattleThreatUseCase
import com.unciv.ui.images.ImageGetter

/** Рассчитывает угрозу для демонстрационных армий без привязки к партии на мировой карте. */
internal fun buildBattleThreatPreview(
    attacker: BattleThreatArmyPreview,
    defender: BattleThreatArmyPreview,
    availableWidth: Float? = null
): Table {
    val result = AssessBattleThreatUseCase.execute(
        attacker = attacker.troops.filter { it.currentAmount > 0 }.map { it.toThreatSnapshot() },
        defender = defender.troops.filter { it.currentAmount > 0 }.map { it.toThreatSnapshot() },
        attackerAttackSkill = attacker.attackSkill,
        attackerDefenseSkill = attacker.defenseSkill,
        defenderAttackSkill = defender.attackSkill,
        defenderDefenseSkill = defender.defenseSkill
    )
    return buildBattleThreatPreview(result, defender.troops, defender.defenseSkill, ImageGetter.ruleset, availableWidth)
}
