package com.unciv.pure.domain.scenario

import kotlin.random.Random

/**
 * Детерминированный поток решений одной партии на основе SplitMix64.
 * Состояние задаётся исходным seed и числом использованных слов.
 * Восстановление позиции не требует повторного перебора предыдущих значений.
 */
data class ScenarioRandom(
    val seed: Long = 0L,
    var position: Long = 0L
) : Random() {
    init {
        require(position >= 0L)
    }

    /** Возвращает старшие биты следующего слова. Запрос нулевой длины не расходует поток. */
    override fun nextBits(bitCount: Int): Int {
        require(bitCount in 0..32)
        if (bitCount == 0) return 0
        check(position in 0 until Long.MAX_VALUE) { "Scenario random stream exhausted" }
        position++
        var word = seed + position * -7046029254386353131L
        word = (word xor (word ushr 30)) * -4658895280553007687L
        word = (word xor (word ushr 27)) * -7723592293110705685L
        word = word xor (word ushr 31)
        return (word ushr (64 - bitCount)).toInt()
    }
}
