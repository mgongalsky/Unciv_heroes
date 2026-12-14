package com.unciv.pure.domain.army

import com.unciv.pure.domain.troop.Troop

/** Независимый снимок армии с отдельными слотами, войсками и изменяемым строем. */
fun Army.deepCopy(): Army = Army(maxSlots, getAllTroops().map { it?.copyForArmy() }.toTypedArray())

/** При миграции можно заполнить отсутствующие номер и бонус, сохранив текущее боевое состояние. */
internal fun Troop.copyForArmy(
    id: Int = this.id,
    supportBonusPercent: Int = this.supportBonusPercent
): Troop = Troop(
    unitName = unitName,
    amount = amount,
    speed = speed,
    damage = damage,
    maxHealth = maxHealth,
    rangedStrength = rangedStrength,
    isSelfFeeding = isSelfFeeding,
    currentAmount = currentAmount,
    currentHealth = currentHealth,
    id = id,
    formation = formation.copy(),
    formationHealthPercent = formationHealthPercent,
    formationDamageReductionPercent = formationDamageReductionPercent,
    supportBonusPercent = supportBonusPercent
).also {
    // Конструктор может нормализовать строй; снимок должен сохранить точное исходное состояние.
    it.formation = formation.copy()
    it.flanking = flanking
    it.rangedShot = rangedShot
    it.ignoresMovementFormationPenalty = ignoresMovementFormationPenalty
    it.isCavalry = isCavalry
    it.antiCavalryDamageBonusPercent = antiCavalryDamageBonusPercent
}
