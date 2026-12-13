package com.unciv.testing.characterization.scenario

import com.unciv.logic.GameInfo
import com.unciv.logic.UncivFiles
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.map.MapUnit
import com.unciv.pure.domain.city.ScenarioPlayerSlot
import org.junit.Assert.*
import org.junit.Test

/** Проверяет независимость изменяемых данных при копировании и загрузке партии. */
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

    /** Восстановление копии сохраняет владельца исходной армии, а потери и удаление отряда ограничены копией. */
    @Test
    fun restoringCloneKeepsEachArmyBoundToItsOwnHero() {
        withWorld { game, hero ->
            val original = requireNotNull(hero.army.getTroopAt(0))
            val amount = original.currentAmount
            assertTrue(amount > 0)
            assertSame(hero, hero.army.hero)
            assertSame(game.currentPlayerCiv, hero.army.ownerOrNull)
            val snapshot = game.clone()
            assertSame(hero, hero.army.hero)
            assertSame(game.currentPlayerCiv, hero.army.ownerOrNull)
            snapshot.setTransients()
            val copy = snapshot.currentPlayerCiv.getCivUnits().single()
            assertNotSame(hero, copy)
            assertNotSame(hero.civInfo, copy.civInfo)
            assertSame(copy, snapshot.tileMap[hero.currentTile.position].militaryUnit)
            assertSame(game.currentPlayerCiv, hero.civInfo)
            assertNotSame(copy.army, hero.army)
            assertSame(hero, hero.army.hero)
            assertSame(game.currentPlayerCiv, hero.army.ownerOrNull)
            assertSame(copy, copy.army.hero)
            assertSame(snapshot.currentPlayerCiv, copy.army.ownerOrNull)
            val troop = requireNotNull(copy.army.getTroopAt(0))
            assertNotSame(original, troop)
            assertEquals(original.id, troop.id)
            assertEquals(amount, troop.currentAmount)
            troop.currentAmount--
            assertEquals(amount, original.currentAmount)
            copy.army.setTroopAt(0, null)
            assertNull(copy.army.getTroopAt(0))
            assertSame(original, hero.army.getTroopAt(0))
        }
    }

    /** Изменение игрока, размеров карты, сценарного слота и казны в копии оставляет исходную партию прежней. */
    @Test
    fun cloneSeparatesPlayersMapParametersScenarioSlotsAndGold() {
        withWorld { game, _ ->
            game.tileMap.scenarioPlayerSlots.add(ScenarioPlayerSlot("first", "Первый"))
            val player = game.gameParameters.players.first().apply {
                chosenCiv = "Rome"
                playerId = "account"
                scenarioSlotId = "first"
            }
            val gold = game.currentPlayerCiv.gold
            val map = game.tileMap.mapParameters
            val name = map.name
            val radius = map.mapSize.radius
            val copy = game.clone().apply { setTransients() }
            assertEquals(game.gameId, copy.gameId)
            assertSame(copy, copy.tileMap.gameInfo)
            assertSame(game, game.tileMap.gameInfo)
            assertNotSame(game.gameParameters, copy.gameParameters)
            assertNotSame(map, copy.tileMap.mapParameters)
            val copiedPlayer = copy.gameParameters.players.first()
            assertNotSame(player, copiedPlayer)
            assertEquals(player.playerType, copiedPlayer.playerType)
            assertEquals("Rome", copiedPlayer.chosenCiv)
            assertEquals("account", copiedPlayer.playerId)
            assertEquals("first", copiedPlayer.scenarioSlotId)
            copiedPlayer.playerId = "another"
            copiedPlayer.scenarioSlotId = "second"
            copy.gameParameters.noBarbarians = false
            copy.tileMap.mapParameters.name = "Копия"
            copy.tileMap.mapParameters.mapSize.radius++
            copy.tileMap.scenarioPlayerSlots.single().name = "Другой"
            copy.currentPlayerCiv.addGold(17)
            assertEquals("account", player.playerId)
            assertEquals("first", player.scenarioSlotId)
            assertTrue(game.gameParameters.noBarbarians)
            assertEquals(name, map.name)
            assertEquals(radius, map.mapSize.radius)
            assertEquals("Первый", game.tileMap.scenarioPlayerSlots.single().name)
            assertEquals(gold + 17, copy.currentPlayerCiv.gold)
            assertEquals(gold, game.currentPlayerCiv.gold)
        }
    }

    /** Посещения до копирования сохраняются, новые изменения в обоих направлениях изолированы. */
    @Test
    fun clonedVisitKeepsHistoryAndUsesIndependentSets() {
        withWorld { game, hero ->
            val tile = hero.currentTile
            val original = tile.placeResource("Citadel")
            original.visitedHeroesIDs.add(hero.id)
            original.visitedCivsIDs.add(7)
            original.turnsToRefresh = 3
            val copy = game.clone().apply { setTransients() }
            val copiedTile = copy.tileMap[tile.position]
            val visit = requireNotNull(copiedTile.visitable)
            assertNotSame(original, visit)
            assertSame(tile, original.parentTile)
            assertSame(copiedTile, visit.parentTile)
            assertEquals(3, visit.turnsToRefresh)
            assertEquals(original.visitedHeroesIDs, visit.visitedHeroesIDs)
            assertEquals(original.visitedCivsIDs, visit.visitedCivsIDs)
            assertTrue(visit.visitedHeroesIDs.remove(hero.id))
            assertTrue(original.visitedCivsIDs.remove(7))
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

    /** Снимок и загрузка помнят выданные номера даже после удаления юнита и его армии. */
    @Test
    fun removedUnitAndArmyIdsSurviveCloneAndSave() {
        withWorld { game, hero ->
            val owner = game.currentPlayerCiv
            val unitBefore = game.sessionIds.lastUnit
            val troopBefore = game.sessionIds.lastTroop
            val preview = game.ruleSet.units.getValue(hero.name).getMapUnit(owner)
            assertEquals(0, preview.id)
            assertEquals(unitBefore, game.sessionIds.lastUnit)
            assertEquals(troopBefore, game.sessionIds.lastTroop)
            val added =
                    requireNotNull(owner.placeUnitNearTile(hero.currentTile.position, hero.name))
            val removedId = added.id
            val lastTroop = added.army.getAllTroops().filterNotNull().maxOf { it.id }
            assertTrue(removedId > unitBefore)
            assertTrue(lastTroop > troopBefore)
            added.destroy()
            val snapshot = game.clone()
            assertNotSame(game.sessionIds, snapshot.sessionIds)
            assertEquals(removedId, snapshot.sessionIds.lastUnit)
            assertEquals(lastTroop, snapshot.sessionIds.lastTroop)
            val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(snapshot, false))
            val next = requireNotNull(
                loaded.currentPlayerCiv.placeUnitNearTile(
                    hero.currentTile.position,
                    hero.name
                )
            )
            assertEquals(removedId + 1, next.id)
            assertEquals(lastTroop + 1, requireNotNull(next.army.getTroopAt(0)).id)
            assertEquals(removedId, game.sessionIds.lastUnit)
            assertEquals(lastTroop, game.sessionIds.lastTroop)
        }
    }

    /** В старом JSON границы восстанавливаются по истории посещений и сохранившимся отрядам. */
    @Test
    fun legacySaveReservesVisitedHeroesAndExistingTroops() {
        withWorld { game, hero ->
            val visitedId = hero.id + 100
            hero.currentTile.placeResource("Citadel").visitedHeroesIDs.add(visitedId)
            val troopIds = hero.army.getAllTroops().filterNotNull().map { it.id }
            val tree = com.badlogic.gdx.utils.JsonReader()
                .parse(UncivFiles.gameInfoToString(game.clone(), false))
            assertNotNull(tree.remove("sessionIds"))
            val loaded =
                    UncivFiles.gameInfoFromString(tree.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json))
            val restored = loaded.currentPlayerCiv.getCivUnits().single()
            assertEquals(hero.id, restored.id)
            assertEquals(troopIds, restored.army.getAllTroops().filterNotNull().map { it.id })
            assertTrue(visitedId in requireNotNull(restored.currentTile.visitable).visitedHeroesIDs)
            val next = requireNotNull(
                loaded.currentPlayerCiv.placeUnitNearTile(
                    restored.currentTile.position,
                    restored.name
                )
            )
            assertEquals(visitedId + 1, next.id)
            assertEquals(troopIds.maxOrNull()!! + 1, requireNotNull(next.army.getTroopAt(0)).id)
        }
    }

    /** Монстр редактора использует параметры клетки и не расходует номера открытой партии. */
    @Test
    fun editorMonsterUsesTileRulesAndKeepsSessionCounters() {
        withWorld { game, hero ->
            val tile = hero.currentTile
            val definition = tile.ruleset.units.getValue("Spearman")
            val originalDamage = definition.damage
            val before = game.sessionIds.copy()
            try {
                definition.damage = 73
                val monster = MapUnit(11, "Spearman", tile)
                assertSame(definition, monster.baseUnit())
                assertTrue(monster.isMonster)
                assertSame(tile, monster.currentTile)
                val troops = monster.army.getAllTroops().filterNotNull()
                assertEquals(11, troops.sumOf { it.currentAmount })
                assertTrue(troops.all { it.damage == 73 })
                val copy = monster.clone()
                assertTrue(copy.isMonster)
                assertEquals(11, copy.amount)
                assertNotSame(monster.army, copy.army)
                assertEquals(before.lastUnit, game.sessionIds.lastUnit)
                assertEquals(before.lastTroop, game.sessionIds.lastTroop)
            } finally {
                definition.damage = originalDamage
            }
        }
    }

    /** Разделение после загрузки расходует один номер только в восстановленной партии. */
    @Test
    fun splitAfterLoadUsesOnlyRestoredWorldIds() {
        withWorld { game, hero ->
            val before = game.sessionIds.lastTroop
            val loaded =
                    UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game.clone(), true))
            val army = loaded.currentPlayerCiv.getCivUnits().single().army
            val manager = com.unciv.logic.army.ArmyManager(army)
            val source = requireNotNull(army.getTroopAt(0))
            val sourceId = source.id
            val originalAmount = source.amount
            army.setTroopAt(1, null)
            assertFalse(manager.splitTroop(army, 0, army, army.maxSlots, 2))
            assertEquals(before, loaded.sessionIds.lastTroop)
            assertEquals(originalAmount, source.amount)
            assertTrue(manager.splitTroop(army, 0, army, 1, 2))
            val split = requireNotNull(army.getTroopAt(1))
            assertEquals(before + 1, split.id)
            assertEquals(originalAmount - 2, split.amount)
            assertEquals(sourceId, source.id)
            assertEquals(2, source.amount)
            assertEquals(loaded.ruleSet.units.getValue(source.unitName).damage, split.damage)
            assertEquals(before, game.sessionIds.lastTroop)
            assertEquals(originalAmount, requireNotNull(hero.army.getTroopAt(0)).amount)
            val reloaded = UncivFiles.gameInfoFromString(
                UncivFiles.gameInfoToString(
                    loaded.clone(),
                    false
                )
            )
            val restored = reloaded.currentPlayerCiv.getCivUnits().single().army
            assertEquals(sourceId, requireNotNull(restored.getTroopAt(0)).id)
            assertEquals(split.id, requireNotNull(restored.getTroopAt(1)).id)
            assertEquals(split.id, reloaded.sessionIds.lastTroop)
        }
    }
}
