package com.unciv.testing.characterization.scenario

import com.unciv.logic.GameInfo
import com.unciv.logic.UncivFiles
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.map.MapUnit
import com.unciv.pure.domain.city.ScenarioPlayerSlot
import org.junit.Assert.*
import org.junit.Test

/** Характеристизация M2-A. Общие ссылки копии фиксируют существующие дефекты для последующего исправления. */
class GameIsolationTest {
    /** Конструктор настоящей цивилизации при копировании и чтении JSON загружает правила в общий мир монстров. */
    private fun withWorld(check: (GameInfo, MapUnit) -> Unit) {
        val previous = CivilizationInfo.monsterGameInfo
        try {
            CivilizationInfo.monsterGameInfo = GameInfo()
            withResourceMap { fixture, hero ->
                hero.army.fillArmy("Spearman", 20)
                check(fixture.game, hero)
            }
        } finally {
            CivilizationInfo.monsterGameInfo = previous
        }
    }

    /** Восстановление копии переназначает общую армию другому герою и владельцу. Изменение слота видно оригиналу. */
    @Test
    fun restoringCloneRebindsOriginalArmyToCopiedHero() {
        withWorld { game, hero ->
            assertSame(hero, hero.army.hero)
            assertSame(game.currentPlayerCiv, hero.army.ownerOrNull)
            val snapshot = game.clone()
            assertSame(hero, hero.army.hero)
            snapshot.setTransients()
            val copy = snapshot.currentPlayerCiv.getCivUnits().single()
            assertNotSame(hero, copy)
            assertNotSame(hero.civInfo, copy.civInfo)
            assertSame(copy, snapshot.tileMap[hero.currentTile.position].militaryUnit)
            assertSame(game.currentPlayerCiv, hero.civInfo)
            assertSame(copy.army, hero.army)
            assertSame(copy, hero.army.hero)
            assertSame(snapshot.currentPlayerCiv, hero.army.ownerOrNull)
            assertNotNull(hero.army.getTroopAt(0))
            copy.army.setTroopAt(0, null)
            assertNull(hero.army.getTroopAt(0))
        }
    }

    /** Параметры мира и карты общие, а описание слота и казна изменяются только в копии. */
    @Test
    fun cloneSharesParametersButSeparatesScenarioSlotsAndGold() {
        withWorld { game, _ ->
            game.tileMap.scenarioPlayerSlots.add(ScenarioPlayerSlot("first", "Первый"))
            val gold = game.currentPlayerCiv.gold
            val copy = game.clone().apply { setTransients() }
            assertEquals(game.gameId, copy.gameId)
            assertSame(copy, copy.tileMap.gameInfo)
            assertSame(game, game.tileMap.gameInfo)
            assertSame(game.gameParameters, copy.gameParameters)
            assertSame(game.tileMap.mapParameters, copy.tileMap.mapParameters)
            copy.gameParameters.noBarbarians = false
            copy.tileMap.mapParameters.name = "Копия"
            copy.tileMap.scenarioPlayerSlots.single().name = "Другой"
            copy.currentPlayerCiv.addGold(17)
            assertFalse(game.gameParameters.noBarbarians)
            assertEquals("Копия", game.tileMap.mapParameters.name)
            assertEquals("Первый", game.tileMap.scenarioPlayerSlots.single().name)
            assertEquals(gold + 17, copy.currentPlayerCiv.gold)
            assertEquals(gold, game.currentPlayerCiv.gold)
        }
    }

    /** После восстановления связь с клеткой локальна, но история посещений доступна из обоих миров. */
    @Test
    fun clonedVisitUsesCopiedTileAndSharedHistory() {
        withWorld { game, hero ->
            val tile = hero.currentTile
            val original = tile.placeResource("Citadel")
            val copy = game.clone().apply { setTransients() }
            val copiedTile = copy.tileMap[tile.position]
            val visit = requireNotNull(copiedTile.visitable)
            assertNotSame(original, visit)
            assertSame(tile, original.parentTile)
            assertSame(copiedTile, visit.parentTile)
            assertTrue(visit.visitedHeroesIDs.add(hero.id))
            assertTrue(original.visitedCivsIDs.add(7))
            assertTrue(hero.id in original.visitedHeroesIDs)
            assertTrue(7 in visit.visitedCivsIDs)
        }
    }

    /** Оба формата сохранения создают отдельные армию, историю посещений и параметры с прежними идентификаторами мира и героя. */
    @Test
    fun plainAndCompressedSavesRestoreIndependentWorlds() {
        withWorld { game, hero ->
            val original = hero.currentTile.placeResource("Citadel")
            original.visitedHeroesIDs.add(hero.id)
            original.visitedCivsIDs.add(7)
            val troop = requireNotNull(hero.army.getTroopAt(0))
            for (compressed in listOf(false, true)) {
                val data = UncivFiles.gameInfoToString(game.clone(), compressed)
                val loaded = UncivFiles.gameInfoFromString(data)
                val restored = loaded.currentPlayerCiv.getCivUnits().single()
                assertEquals(game.gameId, loaded.gameId)
                assertEquals(hero.id, restored.id)
                assertSame(loaded, restored.civInfo.gameInfo)
                assertSame(restored, loaded.tileMap[hero.currentTile.position].militaryUnit)
                assertSame(restored, restored.army.hero)
                assertSame(loaded.currentPlayerCiv, restored.army.ownerOrNull)
                assertNotSame(hero.army, restored.army)
                val restoredTroop = requireNotNull(restored.army.getTroopAt(0))
                assertNotSame(troop, restoredTroop)
                assertEquals(troop.currentAmount, restoredTroop.currentAmount)
                val visit = requireNotNull(restored.currentTile.visitable)
                assertSame(restored.currentTile, visit.parentTile)
                assertTrue(visit.visitedHeroesIDs.remove(hero.id))
                assertTrue(visit.visitedCivsIDs.remove(7))
                restored.army.setTroopAt(0, null)
                loaded.gameParameters.noBarbarians = false
                assertTrue(game.gameParameters.noBarbarians)
                assertSame(hero, hero.army.hero)
                assertSame(game.currentPlayerCiv, hero.army.ownerOrNull)
                assertSame(troop, hero.army.getTroopAt(0))
                assertTrue(hero.id in original.visitedHeroesIDs)
                assertTrue(7 in original.visitedCivsIDs)
            }
        }
    }
}
