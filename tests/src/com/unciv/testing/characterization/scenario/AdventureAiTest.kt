package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.math.Vector2
import com.unciv.Constants
import com.unciv.logic.army.ArmyInfo
import com.unciv.logic.automation.StrategicAiAdapter
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.pure.application.scenario.TurnPhase
import com.unciv.testing.city.CityTestFixture
import com.unciv.testing.integration.support.FakeCivilizationInfo
import org.junit.Assert.*
import org.junit.Test

/** Проверяет выбор ИИ и последствия настоящей тактической схватки на мировой карте. */
class AdventureAiTest {
    /** Единственная находка рядом с героем. Варварская армия при необходимости стоит на соседнем гексе. */
    private fun withLoot(amount: Int, check: (MapUnit, TileInfo, MapUnit?) -> Unit) {
        CityTestFixture().use { fixture ->
            val game = fixture.game
            val civ = fixture.civilization
            civ.playerType = PlayerType.AI
            game.turnPhase = TurnPhase.ACTIVE
            val hero = requireNotNull(civ.placeUnitNearTile(Vector2.Zero, "Warrior"))
            hero.army = ArmyInfo(civ, 2).apply { addUnits("Spearman", 50) }
            val loot = game.tileMap[1, 0]
            loot.placeResource("Gold")
            val guard = if (amount > 0) {
                game.gameParameters.noBarbarians = false
                val barbarians = FakeCivilizationInfo().apply {
                    civName = Constants.barbarians
                    nation = fixture.ruleset.nations.getValue(civName)
                    gameInfo = game
                    playerType = PlayerType.AI
                }
                game.civilizations.add(barbarians)
                barbarians.setTransients()
                val tile = game.tileMap[1, 1]
                MapUnit(amount, "Peasant", tile).apply {
                    id = game.sessionIds.nextUnit()
                    assignOwner(barbarians, false)
                    tile.militaryUnit = this
                    setTransients(fixture.ruleset)
                    addMovementMemory()
                }
            } else null
            civ.updateViewableTiles()
            assertTrue(loot in civ.viewableTiles)
            if (guard != null) assertTrue(guard.currentTile in civ.viewableTiles)
            check(hero, loot, guard)
        }
    }

    /** Близкое свободное золото выбирается вместо обычной разведки. */
    @Test fun collectsVisibleGold() {
        withLoot(0) { hero, loot, _ ->
            val civ = hero.civInfo
            val gold = civ.gold
            assertTrue(StrategicAiAdapter(civ).act(hero))
            assertSame(loot, hero.currentTile)
            assertNull(loot.improvement)
            assertEquals(gold + 5, civ.gold)
        }
    }

    /** Сильный монстр остаётся на месте, а золото не начисляется через движение к границе разведки. */
    @Test fun avoidsOverwhelmingGuard() {
        withLoot(5000) { hero, loot, defender ->
            val guard = requireNotNull(defender)
            val gold = hero.civInfo.gold
            StrategicAiAdapter(hero.civInfo).act(hero)
            assertEquals(0, hero.attacksThisTurn)
            assertFalse(hero.isDestroyed)
            assertSame(guard, guard.currentTile.militaryUnit)
            assertEquals("Gold", loot.improvement)
            assertEquals(gold, hero.civInfo.gold)
        }
    }

    /** Победа освобождает награду. Следующее решение ИИ приносит золото через обычное посещение. */
    @Test(timeout = 60000) fun defeatsGuardThenCollectsGold() {
        withLoot(1) { hero, loot, defender ->
            val guard = requireNotNull(defender)
            val civ = hero.civInfo
            val guardTile = guard.currentTile
            assertTrue("Не выбрана атака", StrategicAiAdapter(civ).act(hero))
            assertEquals("Охрана не атакована", 1, hero.attacksThisTurn)
            assertFalse(hero.isDestroyed)
            assertNull(guardTile.militaryUnit)
            assertEquals("Gold", loot.improvement)
            val gold = civ.gold
            hero.currentMovement = hero.getMaxMovement().toFloat()
            hero.attacksThisTurn = 0
            civ.updateViewableTiles()
            assertTrue("Не выбрана добыча", StrategicAiAdapter(civ).act(hero))
            assertSame(loot, hero.currentTile)
            assertNull(loot.improvement)
            assertEquals(gold + 5, civ.gold)
        }
    }
}
