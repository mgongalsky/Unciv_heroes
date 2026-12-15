package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.math.Vector2
import com.unciv.ai.AIBattlePolicy
import com.unciv.logic.army.ArmyInfo
import com.unciv.logic.battle.BattleManager
import com.unciv.logic.battle.execute
import com.unciv.pure.application.battle.BattleCommand
import com.unciv.pure.domain.battle.Point
import com.unciv.testing.city.CityTestFixture
import com.unciv.testing.integration.support.FakeBattleField
import com.unciv.testing.pure.fakes.FakeBattleRandom
import com.unciv.testing.unit.support.FakeBattleTile
import org.junit.Assert.*
import org.junit.Test

/** Проверяет выбор и исполнение шага ИИ у прохода, занятого союзником. */
class BattleApproachTest {
    /** Единственный обход удаляет отряд от цели. Собственная клетка ближе, но уже занята. */
    @Test
    fun choosesFreeDetourInsteadOfMovingOntoItself() = verifyApproach(true)

    /** При полном окружении пропуск остаётся допустимой командой. */
    @Test
    fun skipsWhenNoFreeStepExists() = verifyApproach(false)

    private fun verifyApproach(detour: Boolean) {
        CityTestFixture().use { fixture ->
            val allies = ArmyInfo(fixture.civilization, 2).apply {
                addUnits("Spearman", 10)
                addUnits("Archer", 5)
            }
            val enemies = ArmyInfo(null, 2).apply { addUnits("Spearman", 10) }
            val actor = requireNotNull(allies.getTroopAt(0))
            val blocker = requireNotNull(allies.getTroopAt(1))
            val enemy = requireNotNull(enemies.getTroopAt(0))
            val origin = FakeBattleTile(Vector2(0f, 0f))
            val occupied = FakeBattleTile(Vector2(1f, 0f))
            val goal = FakeBattleTile(Vector2(2f, 0f))
            val free = FakeBattleTile(Vector2(-1f, 0f))
            fun connect(a: FakeBattleTile, b: FakeBattleTile) {
                a.addNeighbor(b)
                b.addNeighbor(a)
            }
            connect(origin, occupied)
            connect(occupied, goal)
            if (detour) connect(origin, free)
            val manager = BattleManager(
                allies, enemies, FakeBattleField(listOf(origin, occupied, goal, free)),
                FakeBattleRandom(List(100) { 0.5 }), moraleProbability = 0.0, luckProbability = 0.0
            )
            for ((unit, tile) in listOf(actor to origin, blocker to occupied, enemy to goal)) {
                tile.receiveTroop(unit)
                manager.setTroopPosition(unit, tile)
            }
            manager.initializeTurnQueue()
            val command = requireNotNull(AIBattlePolicy(manager).chooseCommand(actor.id))
            if (detour) assertEquals(BattleCommand.Move(actor.id, Point(-1, 0)), command)
            else assertEquals(BattleCommand.Skip(actor.id), command)
            assertSame(actor, origin.getTroop())
            assertSame(origin, manager.getTroopTile(actor))
            assertTrue(manager.execute(command).success)
            val expectedTile = if (detour) free else origin
            assertSame(expectedTile, manager.getTroopTile(actor))
            assertSame(actor, expectedTile.getTroop())
            assertNull((if (detour) origin else free).getTroop())
            assertSame(blocker, occupied.getTroop())
            assertSame(enemy, goal.getTroop())
        }
    }
}
