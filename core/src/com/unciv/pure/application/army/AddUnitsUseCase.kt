package com.unciv.pure.application.army

import com.unciv.pure.domain.army.IArmy
import com.unciv.pure.domain.troop.ITroopDefinitionSource
import com.unciv.pure.domain.troop.TroopFactory
import com.unciv.pure.domain.scenario.SessionIds

object AddUnitsUseCase {
    /** Пополнение существующего отряда сохраняет его ID. Новый номер нужен только для свободного слота. */
    fun execute(
        army: IArmy,
        unitName: String,
        amount: Int,
        source: ITroopDefinitionSource,
        ids: SessionIds? = null
    ): Boolean {
        if (amount <= 0) return false
        val troops = army.getAllTroops()
        for (slot in troops) {
            if (slot?.unitName == unitName) {
                slot.currentAmount += amount
                return true
            }
        }
        val index = troops.indexOfFirst { it == null }
        if (index < 0) return false
        army.setTroopAt(index, TroopFactory.create(unitName, amount, source, ids))
        return true
    }
}
