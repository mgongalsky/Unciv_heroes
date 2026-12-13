package com.unciv.pure.domain.troop

object TroopFactory {
    private var nextId = 1

    // Seam for testing
    fun resetIdCounter() { nextId = 1 }

    /** В партии фиксируем номер после успешного создания отряда. Для автономных вызовов сохраняем прежнюю последовательность. */
    fun create(
        unitName: String,
        amount: Int,
        source: ITroopDefinitionSource,
        ids: com.unciv.pure.domain.scenario.SessionIds? = null
    ): Troop {
        if (ids == null) return createWithId(nextId++, unitName, amount, source)
        val id = ids.copy().nextTroop()
        val troop = createWithId(id, unitName, amount, source)
        ids.reserveTroop(id)
        return troop
    }

    fun createWithId(
        id: Int,
        unitName: String,
        amount: Int,
        source: ITroopDefinitionSource
    ): Troop = Troop(
        id = id,
        unitName = unitName,
        amount = amount,
        speed = source.getSpeed(unitName),
        damage = source.getDamage(unitName),
        maxHealth = source.getMaxHealth(unitName),
        rangedStrength = source.getRangedStrength(unitName),
        currentAmount = amount,
        currentHealth = source.getMaxHealth(unitName),
        isSelfFeeding = source.isSelfFeeding(unitName),
        formationHealthPercent = source.getFormationHealthPercent(unitName).coerceAtLeast(0),
        formationDamageReductionPercent = source.getFormationDamageReductionPercent(unitName)
            .coerceIn(0, 100),
        supportBonusPercent = source.getSupportBonusPercent(unitName).coerceAtLeast(0)
    ).also {
        it.flanking = source.getFlankingProfile(unitName)
        it.rangedShot = source.getRangedShotProfile(unitName)
        it.ignoresMovementFormationPenalty = source.ignoresMovementFormationPenalty(unitName)
        it.isCavalry = source.isCavalry(unitName)
        it.antiCavalryDamageBonusPercent =
                source.getAntiCavalryDamageBonusPercent(unitName).also { bonus ->
                    require(bonus >= 0) { "Negative anti-cavalry damage bonus for $unitName" }
                }
    }
}
