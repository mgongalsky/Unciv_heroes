package com.unciv.testing.pure.application.army

import com.unciv.pure.application.army.AddUnitsUseCase
import com.unciv.pure.application.army.FillArmyUseCase
import com.unciv.pure.domain.army.Army
import com.unciv.pure.domain.scenario.SessionIds
import com.unciv.pure.domain.troop.HardcodedTroopDefinitionSource
import org.junit.Assert.*
import org.junit.Test

/** Проверяет расход номеров партии только при создании новых отрядов. */
class SessionArmyIdsTest {
    private val source = HardcodedTroopDefinitionSource(5, 10, 100, 0, false)

    /** Пустые слоты не расходуют номера, а следующая армия продолжает последовательность мира. */
    @Test fun fillAndRecruitUseOneSequenceForOccupiedSlots() {
        val ids = SessionIds(lastTroop = 10)
        val army = Army(4)
        FillArmyUseCase.execute(army, "Spearman", 2, source, ids)
        assertEquals(listOf(11, 12, null, null), army.getAllTroops().map { it?.id })
        val other = Army(1)
        assertTrue(AddUnitsUseCase.execute(other, "Archer", 5, source, ids))
        assertEquals(13, other.getTroopAt(0)!!.id)
        assertEquals(0, ids.lastUnit)
    }

    /** Пополнение того же типа и отклонённые команды не меняют идентификатор и счётчик. */
    @Test fun mergeAndRejectedCommandsKeepCounter() {
        val ids = SessionIds()
        val army = Army(1)
        assertTrue(AddUnitsUseCase.execute(army, "Spearman", 5, source, ids))
        assertTrue(AddUnitsUseCase.execute(army, "Spearman", 2, source, ids))
        assertFalse(AddUnitsUseCase.execute(army, "Archer", 2, source, ids))
        assertFalse(AddUnitsUseCase.execute(army, "Spearman", 0, source, ids))
        assertEquals(1, ids.lastTroop)
        assertEquals(1, army.getTroopAt(0)!!.id)
        assertEquals(7, army.getTroopAt(0)!!.currentAmount)
    }

    /** При исчерпании ID в середине подготовки остаются прежние отряды и номер последнего успешного действия. */
    @Test fun exhaustedSequencePreservesArmyAndCounter() {
        val ids = SessionIds(lastTroop = Int.MAX_VALUE - 2)
        val army = Army(2)
        AddUnitsUseCase.execute(army, "Archer", 3, source, ids)
        val original = army.getTroopAt(0)
        try {
            FillArmyUseCase.execute(army, "Spearman", 10, source, ids)
            fail("Ожидался отказ при нехватке двух номеров")
        } catch (_: IllegalStateException) {
        }
        assertSame(original, army.getTroopAt(0))
        assertNull(army.getTroopAt(1))
        assertEquals(Int.MAX_VALUE - 1, ids.lastTroop)
    }
}
