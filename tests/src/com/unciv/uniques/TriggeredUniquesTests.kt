package com.unciv.uniques

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.headless.mock.input.MockInput
import com.badlogic.gdx.math.Vector2
import com.unciv.logic.battle.CombatAction
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.civilization.PlayerType
import com.unciv.models.ruleset.Policy
import com.unciv.models.ruleset.unique.StateForConditionals
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.testing.city.CityTestFixture
import com.unciv.testing.integration.support.FakeCivilizationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверяет временное действие принятой политики через правила цивилизации и военного юнита. */
class TriggeredUniquesTests {
    private fun policy() = Policy().apply {
        name = "Temporary military strength"
        uniques.add("[+42]% Strength <when attacking> <for [Military] units> <for [1] turns>")
    }

    /** Проверяет условия на двух военных юнитах в изолированной партии без графического контекста. */
    private fun withPolicy(check: (CityTestFixture, Policy, (CombatAction) -> Int) -> Unit) {
        val previousInput = Gdx.input
        Gdx.input = MockInput()
        try {
            CityTestFixture().use { fixture ->
                val civ = fixture.civilization
                civ.playerType = PlayerType.AI
                civ.isCurrentPlayerOverride = false
                val policy = policy()
                fixture.ruleset.policies[policy.name] = policy
                val enemy = FakeCivilizationInfo().apply {
                    civName = "Greece"
                    nation = fixture.ruleset.nations.getValue(civName)
                    gameInfo = fixture.game
                    playerType = PlayerType.AI
                    tech.techsResearched.addAll(civ.tech.techsResearched)
                }
                fixture.game.civilizations.add(enemy)
                enemy.setTransients()
                val attacker = MapUnitCombatant(requireNotNull(civ.placeUnitNearTile(Vector2.Zero, "Warrior")))
                val defender = MapUnitCombatant(requireNotNull(enemy.placeUnitNearTile(Vector2(1f, 0f), "Warrior")))
                fun strength(action: CombatAction): Int {
                    val state = StateForConditionals(
                        civ, unit = attacker.unit, ourCombatant = attacker, theirCombatant = defender,
                        combatAction = action, attackedTile = defender.getTile()
                    )
                    return attacker.unit.getMatchingUniques(UniqueType.Strength, state, checkCivInfoUniques = true)
                        .sumOf { it.params[0].toInt() }
                }
                check(fixture, policy, ::strength)
            }
        } finally {
            Gdx.input = previousInput
        }
    }

    /** Эффект с ограниченным сроком допускает активацию. */
    @Test
    fun testConditionalTimedUniqueIsTriggerable() {
        val unique = policy().getMatchingUniques(UniqueType.Strength, StateForConditionals.IgnoreConditionals).single()
        assertTrue("Unique with timed conditional must be triggerable", unique.isTriggerable)
    }

    /** Бонус действует сразу после принятия политики и только при атаке. */
    @Test
    fun testConditionalTimedUniqueStrength() {
        withPolicy { fixture, policy, strength ->
            assertEquals(0, strength(CombatAction.Attack))
            fixture.civilization.policies.adopt(policy, true)
            assertEquals(42, strength(CombatAction.Attack))
            assertEquals(0, strength(CombatAction.Defend))
        }
    }

    /** Конец хода снимает ранее активированный бонус. */
    @Test
    fun testConditionalTimedUniqueExpires() {
        withPolicy { fixture, policy, strength ->
            fixture.civilization.policies.adopt(policy, true)
            assertEquals(42, strength(CombatAction.Attack))
            fixture.civilization.endTurn()
            assertEquals(0, strength(CombatAction.Attack))
        }
    }
}
