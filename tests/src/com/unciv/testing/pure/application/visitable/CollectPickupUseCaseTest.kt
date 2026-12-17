package com.unciv.testing.pure.application.visitable

import com.unciv.pure.application.visitable.CollectPickupUseCase
import com.unciv.pure.application.visitable.PickupCollected
import com.unciv.pure.domain.visitable.PickupKind
import com.unciv.pure.domain.visitable.PickupReward
import org.junit.Assert.*
import org.junit.Test

/** Проверяет решения о подборе без создания игрового мира и запуска интерфейса. */
class CollectPickupUseCaseTest {
    private val food = CollectPickupUseCase.Input(
        expected = "Food", actual = "Food", sameObject = true, heroAlive = true,
        heroOnTile = true, cityCount = 3, hasResearch = false, x = -2f, y = 4f
    )

    /** Устаревшая ссылка, отсутствие объекта и недоступный герой исключают даже выбор города. */
    @Test
    fun invalidVisitDoesNotConsumeRandomness() {
        for (input in listOf(food.copy(sameObject = false), food.copy(actual = null),
            food.copy(actual = "Production"), food.copy(heroAlive = false), food.copy(heroOnTile = false),
            food.copy(expected = "Farm", actual = "Farm"))) {
            assertNull(CollectPickupUseCase.execute(input) { error("Отказ не должен выбирать город") })
        }
    }

    /** При нескольких городах выбор выполняется один раз и событие сохраняет исходные координаты. */
    @Test
    fun selectsOneRecipientAndReportsTheCollectedObject() {
        val calls = mutableListOf<Int>()
        val result = requireNotNull(CollectPickupUseCase.execute(food) { calls.add(it); 2 })
        assertEquals(listOf(3), calls)
        assertEquals(2, result.cityIndex)
        assertEquals(PickupReward(gold = 20, food = 20), result.reward)
        assertEquals(PickupCollected(PickupKind.Food, -2f, 4f), result.event)
    }

    /** Отсутствие города оставляет команду успешной без награды и обращения к генератору. */
    @Test
    fun noCitiesStillProducesCollectionEvent() {
        val result = requireNotNull(CollectPickupUseCase.execute(food.copy(cityCount = 0)) { error("Нет городов") })
        assertNull(result.cityIndex)
        assertEquals(PickupReward(), result.reward)
        assertEquals(PickupKind.Food, result.event.kind)
    }

    /** У науки нет городского получателя даже при наличии нескольких городов. */
    @Test
    fun scienceUsesResearchWithoutChoosingACity() {
        val input = food.copy(expected = "Science", actual = "Science", hasResearch = true)
        val result = requireNotNull(CollectPickupUseCase.execute(input) { error("Лишний выбор") })
        assertEquals(PickupReward(science = 30), result.reward)
        assertNull(result.cityIndex)
    }

    /** Ошибка выбора города обнаруживается до возврата результата для применения. */
    @Test(expected = IllegalArgumentException::class)
    fun rejectsRecipientOutsideTheSnapshot() {
        CollectPickupUseCase.execute(food) { it }
    }

    /** Закрытая добыча не расходует случайность даже при наличии получателя. После победы выбор доступен. */
    @Test
    fun guardPreventsRewardAndRecipientSelection() {
        val guarded = food.copy(guarded = true)
        assertNull(CollectPickupUseCase.execute(guarded) { error("Охрана ещё на месте") })
        assertNull(
            CollectPickupUseCase.execute(
                guarded.copy(
                    expected = "Gold",
                    actual = "Gold"
                )
            ) { error("Лишний выбор") })
        assertEquals(
            1,
            CollectPickupUseCase.execute(guarded.copy(guarded = false)) { 1 }?.cityIndex
        )
    }
}
