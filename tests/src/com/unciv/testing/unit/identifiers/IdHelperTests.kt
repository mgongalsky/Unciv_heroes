package com.unciv.testing.unit.identifiers

import com.unciv.logic.IdChecker
import org.junit.Assert
import org.junit.Test

/** Проверяет форматы идентификаторов и контрольные цифры без запуска приложения. */
class IdHelperTests {
    private val uuid = "2ddb3a34-0699-4126-b7a5-38603e665928"

    @Test
    fun testCheckDigits() {
        val inputs = listOf(
            uuid,
            "2ddb3a34-0699-4126-b7a5-38603e665929",
            "2ddb3a34-0969-4126-b7a5-38603e665928",
            "2ddb3a34-0699-4126-b7a",
            "0699-4126-b7a5-38603e665928-2ddb3a34"
        )
        val digits = inputs.map(IdChecker::getCheckDigit)
        Assert.assertEquals(digits.first(), IdChecker.getCheckDigit(uuid))
        Assert.assertEquals("Контрольные цифры для выбранных строк должны различаться: $digits", inputs.size, digits.distinct().size)
    }

    @Test
    fun testIdsSuccess() {
        val gameUuid = "c872b8e0-f274-47d4-b761-ce684c5d224c"
        Assert.assertEquals(uuid, IdChecker.checkAndReturnPlayerUuid(uuid))
        Assert.assertEquals(gameUuid, IdChecker.checkAndReturnGameUuid(gameUuid))
        Assert.assertEquals(uuid, IdChecker.checkAndReturnGameUuid("G-$uuid-2"))
        Assert.assertEquals(uuid, IdChecker.checkAndReturnPlayerUuid("P-$uuid-2"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun testIdFailure1() {
        IdChecker.checkAndReturnGameUuid(uuid.dropLast(1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun testIdFailure2() {
        IdChecker.checkAndReturnGameUuid("P-$uuid-2")
    }

    @Test(expected = IllegalArgumentException::class)
    fun testIdFailure3() {
        IdChecker.checkAndReturnPlayerUuid("G-$uuid-2")
    }

    @Test(expected = IllegalArgumentException::class)
    fun testIdFailure4() {
        IdChecker.checkAndReturnGameUuid("G-$uuid-3")
    }

    @Test(expected = IllegalArgumentException::class)
    fun testIdFailure5() {
        IdChecker.checkAndReturnGameUuid("G-2ddb3a34-0699-4126-b7a5-48603e665928-2")
    }
}
