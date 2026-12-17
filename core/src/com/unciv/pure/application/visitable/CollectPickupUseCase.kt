package com.unciv.pure.application.visitable

import com.unciv.pure.domain.visitable.PickupKind
import com.unciv.pure.domain.visitable.PickupReward
import com.unciv.pure.domain.visitable.PickupRules

/** Данные исчезнувшего объекта для отображения после применения награды. */
data class PickupCollected(val kind: PickupKind, val x: Float, val y: Float)

/** Проверяет возможность подбора и определяет получателя до изменения мира. */
object CollectPickupUseCase {
    /** Снимок на момент посещения. Охрана проверяется до выбора получателя и начисления. */
    data class Input(
        val expected: String,
        val actual: String?,
        val sameObject: Boolean,
        val heroAlive: Boolean,
        val heroOnTile: Boolean,
        val cityCount: Int,
        val hasResearch: Boolean,
        val x: Float,
        val y: Float,
        val guarded: Boolean = false
    )

    /** Нулевая награда тоже разрешает убрать объект. Отказ обозначается отсутствием результата. */
    data class Result(val reward: PickupReward, val cityIndex: Int?, val event: PickupCollected)

    fun execute(input: Input, chooseCity: (Int) -> Int): Result? {
        if (input.guarded || !input.sameObject || !input.heroAlive || !input.heroOnTile || input.expected != input.actual) return null
        val kind = PickupKind.fromImprovement(input.actual) ?: return null
        require(input.cityCount >= 0)
        val reward = PickupRules.reward(kind, input.cityCount > 0, input.hasResearch)
        val index = if (reward.food > 0 || reward.production > 0) {
            chooseCity(input.cityCount).also { require(it in 0 until input.cityCount) }
        } else null
        return Result(reward, index, PickupCollected(kind, input.x, input.y))
    }
}
