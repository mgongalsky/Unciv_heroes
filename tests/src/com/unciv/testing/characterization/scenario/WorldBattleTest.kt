package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.math.Vector2
import com.unciv.logic.army.ArmyInfo
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.BattleWorldOutcomeHandler
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.battle.NeutralCityBattleSession
import com.unciv.logic.city.CityInfo
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.MapUnit
import com.unciv.pure.application.battle.BattleTermination
import com.unciv.pure.application.scenario.TurnPhase
import com.unciv.pure.domain.city.CityOwnership
import com.unciv.testing.city.CityTestFixture
import com.unciv.testing.pure.fakes.FakeCivilizationInfo
import org.junit.Assert.*
import org.junit.Test

/** Фиксирует последствия столкновений на мировой карте до объединения боевых путей. */
class WorldBattleTest {
    /** Два знакомых воюющих участника с соседними героями и разной численностью армий. */
    private fun withHeroes(check: (MapUnit, MapUnit) -> Unit) {
        CityTestFixture().use { fixture ->
            val game = fixture.game
            val rome = fixture.civilization
            rome.playerType = PlayerType.AI
            game.turnPhase = TurnPhase.ACTIVE
            val greece = FakeCivilizationInfo().apply {
                civName = "Greece"
                nation = fixture.ruleset.nations.getValue(civName)
                gameInfo = game
                playerType = PlayerType.AI
                tech.techsResearched.addAll(rome.tech.techsResearched)
            }
            game.civilizations.add(greece)
            greece.setTransients()
            // Знакомство уже состоялось до боя. Обнаружение соседа не должно запускать обучение.
            for ((owner, enemy) in listOf(rome to greece, greece to rome)) {
                owner.diplomacy[enemy.civName] =
                        com.unciv.logic.civilization.diplomacy.DiplomacyManager(
                            owner, enemy.civName
                        ).apply {
                            diplomaticStatus =
                                    com.unciv.logic.civilization.diplomacy.DiplomaticStatus.War
                        }
            }
            val attacker = requireNotNull(rome.placeUnitNearTile(Vector2.Zero, "Warrior"))
            val defender = requireNotNull(greece.placeUnitNearTile(Vector2(1f, 0f), "Warrior"))
            attacker.army = ArmyInfo(rome, 2).apply { addUnits("Spearman", 50) }
            defender.army = ArmyInfo(greece, 2).apply { addUnits("Spearman", 1) }
            assertEquals(1, attacker.currentTile.aerialDistanceTo(defender.currentTile))
            assertTrue(rome.isAtWarWith(greece))
            check(attacker, defender)
        }
    }

    /** Старый путь ИИ уменьшает здоровье обоих героев, сохраняя состав армий. */
    @Test
    fun automatedDuelDamagesWorldUnitsWithoutTroopLosses() {
        withHeroes { attacker, defender ->
            val origin = attacker.currentTile
            val target = defender.currentTile
            val attacks = attacker.attacksThisTurn
            val memories = attacker.attacksSinceTurnStart.size
            val attackerHealth = attacker.health
            val defenderHealth = defender.health
            Battle.attack(MapUnitCombatant(attacker), MapUnitCombatant(defender))
            assertTrue(attacker.health in 1 until attackerHealth)
            assertTrue(defender.health in 1 until defenderHealth)
            assertEquals(50, attacker.army.getTroopAt(0)!!.currentAmount)
            assertEquals(1, defender.army.getTroopAt(0)!!.currentAmount)
            assertSame(attacker, origin.militaryUnit)
            assertSame(defender, target.militaryUnit)
            assertEquals(attacks + 1, attacker.attacksThisTurn)
            assertEquals(memories + 1, attacker.attacksSinceTurnStart.size)
            assertEquals(target.position, attacker.attacksSinceTurnStart.last())
            assertEquals(0f, attacker.currentMovement, 0f)
        }
    }

    /** Взаимное уничтожение убирает обоих героев с карты и из списков владельцев. */
    @Test
    fun mutualDefeatRemovesBothHeroes() {
        withHeroes { attacker, defender ->
            val origin = attacker.currentTile
            val target = defender.currentTile
            assertTrue(attacker in attacker.civInfo.getCivUnits())
            assertTrue(defender in defender.civInfo.getCivUnits())
            BattleWorldOutcomeHandler(MapUnitCombatant(attacker), MapUnitCombatant(defender)).apply(null)
            assertNull(origin.militaryUnit)
            assertNull(target.militaryUnit)
            assertFalse(attacker in attacker.civInfo.getCivUnits())
            assertFalse(defender in defender.civInfo.getCivUnits())
        }
    }

    /** Лимит первого действия останавливает тактику до определения победителя и передачи города. */
    @Test
    fun tacticalTurnLimitLeavesBothSidesInPlay() {
        CityTestFixture().use { fixture ->
            fixture.foundCity()
            val city = CityInfo().apply {
                state.ownership = CityOwnership.Neutral
                location = Vector2(4f, 0f)
                tiles.add(location)
                garrisonInfo = ArmyInfo(null, 2).apply { addUnits("Spearman", 10) }
                bindNeutralWorld(fixture.game)
                fixture.game.cityRegistry.register(this)
                setTransients()
            }
            val hero = requireNotNull(fixture.civilization.placeUnitNearTile(Vector2(3f, 0f), "Warrior"))
            hero.army = ArmyInfo(fixture.civilization, 2).apply { addUnits("Spearman", 10) }
            val origin = hero.currentTile
            val movement = hero.currentMovement
            val attacks = hero.attacksThisTurn
            val session = NeutralCityBattleSession.create(hero, city, seed = 42L)
            val result = session.runAutomated(maxTurns = 1)
            assertEquals(BattleTermination.MAX_TURNS, result.termination)
            assertEquals(1, result.turns)
            assertNull(result.winnerIsAttacker)
            assertTrue(session.manager.isBattleOn())
            assertSame(hero, origin.militaryUnit)
            assertTrue(hero in fixture.civilization.getCivUnits())
            assertNull(city.ownerOrNull)
            assertNull(city.getCenterTile().militaryUnit)
            assertTrue(city.garrisonInfo.getTroopAt(0)!!.currentAmount > 0)
            assertTrue(hero.army.getTroopAt(0)!!.currentAmount > 0)
            assertEquals(movement, hero.currentMovement, 0f)
            assertEquals(attacks, hero.attacksThisTurn)
        }
    }
}
