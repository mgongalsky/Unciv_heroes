package com.unciv.testing.unit.calendar

import com.unciv.logic.HolidayDates.DateRange
import com.unciv.logic.HolidayDates.Holidays
import com.unciv.logic.HolidayDates.getHolidayByYear
import org.junit.Assert.assertEquals
import org.junit.Test

/** Проверяет расчёт праздничных периодов по заданному году без обращения к системным часам. */
class HolidayDatesTest {
    @Test
    fun testEasterExamples() {
        assertEquals(DateRange.of(1961, 3, 31, 4), getHolidayByYear(Holidays.Easter, 1961))
        assertEquals(DateRange.of(2022, 4, 15, 4), getHolidayByYear(Holidays.Easter, 2022))
    }
}
