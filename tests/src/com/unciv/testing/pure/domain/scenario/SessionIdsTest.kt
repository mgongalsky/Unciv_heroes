package com.unciv.testing.pure.domain.scenario

import com.unciv.pure.domain.scenario.SessionIds
import org.junit.Assert.*
import org.junit.Test

/** Проверки выдачи идентификаторов без движка, сериализации и глобальных счётчиков. */
class SessionIdsTest {
    /** Независимые партии и разные типы объектов не расходуют номера друг друга. */
    @Test fun worldsAndEntityTypesAdvanceIndependently() {
        val first = SessionIds()
        val second = SessionIds()
        assertEquals(1, first.nextUnit())
        assertEquals(2, first.nextUnit())
        assertEquals(1, first.nextTroop())
        assertEquals(1, second.nextUnit())
        assertEquals(1, second.nextTroop())
        assertEquals(2, first.nextTroop())
    }

    /** У старого сохранения номера могут встречаться в любом порядке, в том числе только в истории посещений. */
    @Test fun restoreReservesHighestKnownIdentifiers() {
        val ids = SessionIds()
        listOf(2, 0, 41, 3, 41).forEach(ids::reserveUnit)
        listOf(9, 3, 0).forEach(ids::reserveTroop)
        assertEquals(42, ids.nextUnit())
        assertEquals(10, ids.nextTroop())
    }

    /** Повторная привязка мира с погибшими юнитами не возвращает уже выданные номера в оборот. */
    @Test fun restoringLowerIdsDoesNotRewindSavedCounters() {
        val ids = SessionIds(lastUnit = 50, lastTroop = 70)
        ids.reserveUnit(5)
        ids.reserveTroop(12)
        assertEquals(51, ids.nextUnit())
        assertEquals(71, ids.nextTroop())
    }

    /** Снимок продолжает те же последовательности и изменяет только собственные счётчики. */
    @Test fun snapshotAdvancesWithoutChangingOriginal() {
        val original = SessionIds(13, 25)
        val copy = original.copy()
        assertEquals(14, copy.nextUnit())
        assertEquals(26, copy.nextTroop())
        assertEquals(14, original.nextUnit())
        assertEquals(26, original.nextTroop())
    }

    /** Исчерпание допустимых ID завершает выдачу до переполнения и не меняет состояние. */
    @Test fun exhaustedIdsCannotWrapAround() {
        val ids = SessionIds(Int.MAX_VALUE, Int.MAX_VALUE)
        for (next in listOf(ids::nextUnit, ids::nextTroop)) {
            try {
                next()
                fail("Ожидался отказ при исчерпании идентификаторов")
            } catch (_: IllegalStateException) {
            }
        }
        assertEquals(Int.MAX_VALUE, ids.lastUnit)
        assertEquals(Int.MAX_VALUE, ids.lastTroop)
    }
}
