package com.unciv.testing.pure.domain.city

import com.unciv.pure.domain.city.ConstructionResources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Проверяет добычу и оплату без игровой карты, загрузки правил и графики. */
class ConstructionResourcesTest {
    private val empty = ConstructionResources()

    /** Каждая подходящая клетка даёт единицу своего материала, включая повторные месторождения. */
    @Test
    fun addsOneUnitPerEligibleTile() {
        val income = listOf("Lumber", "Stone", "Clay", "Lumber").fold(empty) { total, name ->
            total + ConstructionResources.fromTile(
                name,
                owned = true,
                worked = true,
                revealed = true,
                hasMatchingImprovement = true
            )
        }
        assertEquals(ConstructionResources(lumber = 2, stone = 1, clay = 1), income)
        assertEquals(2, income["Lumber"])
        assertEquals(1, income["Stone"])
        assertEquals(1, income["Clay"])
    }

    /** Исправное улучшение не заменяет владение, назначение жителя или открытие залежи. */
    @Test
    fun requiresOwnershipAssignmentAndDiscovery() {
        assertEquals(
            empty,
            ConstructionResources.fromTile(
                "Stone",
                owned = false,
                worked = true,
                revealed = true,
                hasMatchingImprovement = true
            )
        )
        assertEquals(
            empty,
            ConstructionResources.fromTile(
                "Clay",
                owned = true,
                worked = false,
                revealed = true,
                hasMatchingImprovement = true
            )
        )
        assertEquals(
            empty,
            ConstructionResources.fromTile(
                "Lumber",
                owned = true,
                worked = true,
                revealed = false,
                hasMatchingImprovement = true
            )
        )
    }

    /** Пустая клетка, лошади и лес без месторождения не пополняют запас. */
    @Test
    fun ignoresUnrelatedResources() {
        for (name in listOf(null, "Horses", "Forest", "Iron")) {
            assertEquals(
                empty,
                ConstructionResources.fromTile(
                    name,
                    owned = true,
                    worked = true,
                    revealed = true,
                    hasMatchingImprovement = true
                )
            )
        }
        assertNull(empty["Horses"])
        assertEquals(0, empty["Clay"])
    }

    /** Прекращение добычи сохраняет накопленное за предыдущие ходы и исходный снимок. */
    @Test
    fun keepsStockWhenWorkerLeaves() {
        val first = ConstructionResources(lumber = 1)
        val second = first + ConstructionResources(lumber = 1, stone = 2)
        val third = second + ConstructionResources.fromTile(
            "Lumber", owned = true, worked = false, revealed = true, hasMatchingImprovement = true
        )
        assertEquals(ConstructionResources(lumber = 2, stone = 2), third)
        assertEquals(ConstructionResources(lumber = 1), first)
    }

    /** Можно заплатить несколькими материалами и исчерпать остаток до нуля. */
    @Test
    fun spendsMixedCostAndExactBalance() {
        val stock = ConstructionResources(4, 3, 2)
        assertEquals(ConstructionResources(1, 0, 1), stock.spend(ConstructionResources(3, 3, 1)))
        assertEquals(empty, stock.spend(stock))
        assertEquals(stock, stock.spend(empty))
    }

    /** Дефицит любого компонента исключает частичное списание остальных. */
    @Test
    fun rejectsUnaffordableCostAtomically() {
        val stock = ConstructionResources(2, 2, 2)
        assertNull(stock.spend(ConstructionResources(3, 1, 1)))
        assertNull(stock.spend(ConstructionResources(1, 3, 1)))
        assertNull(stock.spend(ConstructionResources(1, 1, 3)))
        assertEquals(ConstructionResources(2, 2, 2), stock)
    }

    /** Отрицательная цена не может превратить оплату в выдачу ресурсов. */
    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeAmounts() {
        ConstructionResources(clay = -1)
    }

    /** Переполнение одного счётчика не мешает накоплению других материалов. */
    @Test
    fun capsOnlyOverflowingAmounts() {
        val stock = ConstructionResources(Int.MAX_VALUE, Int.MAX_VALUE - 1, 4)
        assertEquals(ConstructionResources(Int.MAX_VALUE, Int.MAX_VALUE, 7), stock + ConstructionResources(1, 2, 3))
    }

    /** Даже назначенный житель не добывает материал без подходящего действующего улучшения. */
    @Test
    fun requiresMatchingImprovementForEveryMaterial() {
        for (name in listOf("Stone", "Clay", "Lumber")) {
            val income = ConstructionResources.fromTile(
                name, owned = true, worked = true, revealed = true, hasMatchingImprovement = false
            )
            assertEquals(name, empty, income)
        }
    }
}
