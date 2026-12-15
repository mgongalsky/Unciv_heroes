package com.unciv.testing.integration.calendar

import com.unciv.logic.HolidayDates.Holidays
import com.unciv.logic.HolidayDates.getHolidayByDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Проверяет выбор праздника по дате при отключённом переопределении через JVM. */
class HolidayByDateTest {
    @Test
    fun testGetHolidayByDate() {
        val previous = System.clearProperty("easterEgg")
        try {
            assertEquals(Holidays.Easter, getHolidayByDate(LocalDate.of(2022, 4, 15)))
        } finally {
            if (previous != null) System.setProperty("easterEgg", previous)
        }
    }
}
