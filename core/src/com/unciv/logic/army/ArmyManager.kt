package com.unciv.logic.army

import com.unciv.pure.domain.troop.HardcodedTroopDefinitionSource
import com.unciv.pure.domain.troop.ITroopDefinitionSource
import com.unciv.pure.domain.troop.Troop
import com.unciv.pure.domain.troop.TroopFactory

/**
 * Manages operations on armies, including swapping, combining, and splitting troops.
 * Ensures that hero references are updated accordingly when troops move between armies.
 */
class ArmyManager(
    private val army1: ArmyInfo, // The first army
    private val army2: ArmyInfo? = null, // The second army for exchange operations (optional)
    @Transient
    val troopDefinitionSource: ITroopDefinitionSource = HardcodedTroopDefinitionSource(5, 10, 100, 0, false)
) {

    /**
     * Adds a troop to the specified army.
     * @param troop The troop to add.
     * @param toArmy1 If true, adds to army1; otherwise, to army2.
     * @return True if the troop was added successfully, false otherwise.
     */
    fun addTroop(troop: Troop, toArmy1: Boolean = true): Boolean {
        val targetArmy = if (toArmy1) army1 else army2 ?: return false
        // Update the troop's hero reference to match the target army
        //troop.hero = targetArmy.hero
        return targetArmy.addTroop(troop)
    }

    /**
     * Removes a troop from the specified army.
     * @param index The index of the troop to remove.
     * @param fromArmy1 If true, removes from army1; otherwise, from army2.
     * @return The removed troop, or null if the operation failed.
     */
    fun removeTroop(index: Int, fromArmy1: Boolean = true): Troop? {
        val targetArmy = if (fromArmy1) army1 else army2 ?: return null
        return targetArmy.removeTroopAt(index)
    }

    /**
     * Retrieves a troop by index from the specified army.
     * @param index The index of the troop to retrieve.
     * @param fromArmy1 If true, retrieves from army1; otherwise, from army2.
     * @return The troop at the specified index, or null if not found.
     */
    fun getTroop(index: Int, fromArmy1: Boolean = true): Troop? {
        val targetArmy = if (fromArmy1) army1 else army2 ?: return null
        return targetArmy.getTroopAt(index)
    }

    /**
     * Swaps or combines two troops between the same or different armies.
     * When swapping, the hero reference is updated to the target army's hero.
     *
     * @param firstArmy The first army involved in the operation.
     * @param firstIndex The index of the troop in the first army.
     * @param secondArmy The second army involved in the operation.
     * @param secondIndex The index of the troop in the second army.
     * @param combine If true, attempts to combine troops if they are of the same type; otherwise, swaps them.
     * @return True if the operation was successful, false otherwise.
     */
    fun swapOrCombineTroops(
        firstArmy: ArmyInfo,
        firstIndex: Int,
        secondArmy: ArmyInfo,
        secondIndex: Int,
        combine: Boolean = true
    ): Boolean {
        // Retrieve troops from both armies
        val firstTroop = firstArmy.getTroopAt(firstIndex)
        val secondTroop = secondArmy.getTroopAt(secondIndex)

        // If both slots are empty, nothing to do.
        if (firstTroop == null && secondTroop == null) {
            println("Error: two empty slots are selected")
            return false
        }

        if (combine && firstTroop != null && secondTroop != null && firstTroop.unitName == secondTroop.unitName) {
            // Combine troops if they are of the same type.
            secondTroop.amount += firstTroop.amount
            firstArmy.removeTroopAt(firstIndex)
            // Update hero reference in the combined troop to match the target army (secondArmy)
            //secondTroop.hero = secondArmy.hero
            return true
        } else {
            // Perform the swap
            if (secondTroop != null) {
                firstArmy.setTroopAt(firstIndex, secondTroop)
                // Update hero reference: troop now belongs to firstArmy.
                //secondTroop.hero = firstArmy.hero
            } else {
                firstArmy.removeTroopAt(firstIndex)
            }

            if (firstTroop != null) {
                secondArmy.setTroopAt(secondIndex, firstTroop)
                // Update hero reference: troop now belongs to secondArmy.
                //firstTroop.hero = secondArmy.hero
            } else {
                secondArmy.removeTroopAt(secondIndex)
            }
            return true
        }
    }

    /** При разделении новый отряд получает ID мира назначения. Проверки и создание предшествуют изменению исходного слота. */
    fun splitTroop(
        sourceArmy: ArmyInfo,
        sourceIndex: Int,
        targetArmy: ArmyInfo,
        targetIndex: Int,
        finalFirstTroopCount: Int
    ): Boolean {
        val sourceTroop = sourceArmy.getTroopAt(sourceIndex) ?: return false
        if (targetIndex !in 0 until targetArmy.maxSlots) return false
        if (finalFirstTroopCount < 0 || finalFirstTroopCount >= sourceTroop.amount) return false
        val targetTroop = targetArmy.getTroopAt(targetIndex)
        val splitAmount = sourceTroop.amount - finalFirstTroopCount
        if (targetTroop == null) {
            val world = targetArmy.sessionWorld ?: sourceArmy.sessionWorld
            val source =
                world?.let { com.unciv.pure.domain.troop.RulesetTroopDefinitionSource(it.ruleSet) }
                    ?: troopDefinitionSource
            val newTroop =
                TroopFactory.create(sourceTroop.unitName, splitAmount, source, world?.sessionIds)
            sourceTroop.amount = finalFirstTroopCount
            sourceArmy.setTroopAt(sourceIndex, sourceTroop)
            targetArmy.setTroopAt(targetIndex, newTroop)
        } else if (targetTroop.unitName == sourceTroop.unitName) {
            targetTroop.amount += splitAmount
            sourceTroop.amount = finalFirstTroopCount
            if (sourceTroop.amount == 0) sourceArmy.removeTroopAt(sourceIndex)
        } else return false
        return true
    }
}
