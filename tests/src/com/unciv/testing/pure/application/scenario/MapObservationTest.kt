package com.unciv.testing.pure.application.scenario

import com.unciv.pure.application.scenario.MapObservation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверяет условия дополнительного обзора без загрузки мира и интерфейса. */
class MapObservationTest {
    /** Человек в локальной партии сам выбирает, открывать ли карту. */
    @Test fun localPlayerCanOptIn() {
        assertFalse(MapObservation.enabled(false, false, true, false))
        assertTrue(MapObservation.enabled(true, false, true, false))
    }

    /** Сохранённая галочка не раскрывает сетевую карту и не меняет обзор ИИ или наблюдателя. */
    @Test fun excludesOnlineGamesAndOtherRoles() {
        assertFalse(MapObservation.enabled(true, true, true, false))
        assertFalse(MapObservation.enabled(true, false, false, false))
        assertFalse(MapObservation.enabled(true, false, true, true))
    }
}
