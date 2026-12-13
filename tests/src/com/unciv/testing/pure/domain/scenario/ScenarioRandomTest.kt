package com.unciv.testing.pure.domain.scenario

import com.unciv.pure.domain.scenario.ScenarioRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверяет стабильность потока решений независимо от игровых объектов и глобальных генераторов. */
class ScenarioRandomTest {
    /** Известные старшие слова SplitMix64 защищают последовательность от случайной смены алгоритма. */
    @Test
    fun seedZeroMatchesReferenceWords() {
        val random = ScenarioRandom(0L)
        assertEquals(0xe220a839L.toInt(), random.nextInt())
        assertEquals(0x6e789e6aL.toInt(), random.nextInt())
        assertEquals(0x06c45d18, random.nextInt())
        assertEquals(3L, random.position)
    }

    /** Позиция учитывает реальное число выборок при ограниченных диапазонах и перемешивании. */
    @Test
    fun restoredPositionReproducesMixedChoices() {
        val original = ScenarioRandom(42L)
        repeat(17) { original.nextInt(37) }
        original.nextDouble()
        val restored = ScenarioRandom(original.seed, original.position)
        val names = listOf("China", "Greece", "Rome", "Egypt")
        repeat(30) {
            assertEquals(names.shuffled(original), names.shuffled(restored))
            assertEquals(names.random(original), names.random(restored))
            assertEquals(original.nextLong(), restored.nextLong())
            assertEquals(original.position, restored.position)
        }
    }

    /** Копирование мира сохраняет позицию и отделяет дальнейшие выборы каждого экземпляра. */
    @Test
    fun copiedStreamDoesNotAdvanceItsSource() {
        val original = ScenarioRandom(42L)
        original.nextInt()
        val copy = original.copy()
        val expected = copy.nextInt()
        assertEquals(1L, original.position)
        assertEquals(2L, copy.position)
        assertEquals(expected, original.nextInt())
        assertNotEquals(ScenarioRandom(43L).nextInt(), ScenarioRandom(42L).nextInt())
    }

    /** Ошибочные границы и нулевой запрос не меняют сохранённую позицию. */
    @Test
    fun invalidOrEmptyRequestsLeavePositionUntouched() {
        val random = ScenarioRandom(7L)
        assertEquals(0, random.nextBits(0))
        assertTrue(runCatching { random.nextBits(33) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { random.nextBits(-1) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { ScenarioRandom(7L, -1L) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0L, random.position)
    }
}
