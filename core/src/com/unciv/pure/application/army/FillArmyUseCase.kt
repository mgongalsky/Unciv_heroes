package com.unciv.pure.application.army

import com.unciv.pure.domain.army.IArmy
import com.unciv.pure.domain.troop.ITroopDefinitionSource
import com.unciv.pure.domain.troop.TroopFactory
import com.unciv.pure.domain.scenario.SessionIds

object FillArmyUseCase {
    /** Готовит всю расстановку до замены прежней армии. Ошибка определения отряда не расходует номера партии. */
    fun execute(
        army: IArmy,
        unitName: String,
        totalCount: Int,
        source: ITroopDefinitionSource,
        ids: SessionIds? = null
    ) {
        require(totalCount > 0 && unitName.isNotBlank()) { "Invalid unit name or total count" }
        val size = army.getAllTroops().size
        require(size > 0) { "Army has no slots" }
        val pending = ids?.copy()
        val troops = List(size) { index ->
            val count = totalCount / size + if (index < totalCount % size) 1 else 0
            if (count == 0) null else TroopFactory.create(unitName, count, source, pending)
        }
        for (index in troops.indices) army.setTroopAt(index, troops[index])
        if (pending != null) ids?.reserveTroop(pending.lastTroop)
    }
}
