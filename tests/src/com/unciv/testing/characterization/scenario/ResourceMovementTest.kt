package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.math.Vector2
import com.unciv.logic.UncivFiles
import com.unciv.logic.story.StoryRuntime
import com.unciv.pure.domain.city.CityPosition
import com.unciv.pure.domain.story.*
import org.junit.Assert.*
import org.junit.Test

/** Проверяет размещение героя и выдачу добычи на обычной и сюжетной картах. */
class ResourceMovementTest {
    /** До входа на клетку добыча недоступна. Движение и подбор завершаются одной командой. */
    @Test
    fun ordinaryMoveCollectsOnlyOnArrival() {
        withResourceMap { fixture, hero ->
            val origin = hero.currentTile
            val target = fixture.game.tileMap[Vector2(1f, 0f)]
            val resource = target.placeResource("Gold")
            val gold = fixture.civilization.gold
            val movement = hero.currentMovement
            assertFalse(resource.visit(hero))
            assertSame(origin, hero.currentTile)
            assertSame(hero, origin.militaryUnit)
            assertNull(target.militaryUnit)
            assertEquals(movement, hero.currentMovement, 0f)
            assertEquals(gold, fixture.civilization.gold)
            assertSame(resource, target.visitable)
            hero.movement.moveToTile(target)
            assertSame(target, hero.currentTile)
            assertSame(hero, target.militaryUnit)
            assertNull(origin.militaryUnit)
            assertTrue(hero.currentMovement < movement)
            assertEquals(gold + 5, fixture.civilization.gold)
            assertNull(target.improvement)
            assertNull(target.visitable)
        }
    }

    /** Сюжет видит объект до очистки. Повтор команды не изменяет прогресс, движение и золото. */
    @Test
    fun storyMoveRegistersVisitAndGrantsGoldOnce() {
        withResourceMap { fixture, hero ->
            val game = fixture.game
            val origin = hero.currentTile
            val target = game.tileMap[Vector2(1f, 0f)]
            target.placeResource("Gold")
            game.tileMap.story = StoryScenario(triggers = arrayListOf(goldVisit(1f)))
            val gold = fixture.civilization.gold
            val movement = hero.currentMovement
            hero.movement.moveToTile(target)
            assertSame(target, hero.currentTile)
            assertSame(hero, target.militaryUnit)
            assertNull(origin.militaryUnit)
            assertTrue(hero.currentMovement < movement)
            val remaining = hero.currentMovement
            assertTrue("visited-gold" in game.storyProgress.flags)
            assertEquals(gold + 5, fixture.civilization.gold)
            assertNull(target.improvement)
            assertNull(target.visitable)
            val progress = game.storyProgress.deepCopy()
            hero.movement.moveToTile(target)
            assertEquals(gold + 5, fixture.civilization.gold)
            assertSame(target, hero.currentTile)
            assertEquals(remaining, hero.currentMovement, 0f)
            assertEquals(progress, game.storyProgress)
        }
    }

    /** Промежуточный диалог удерживает героя перед добычей. Ответ сам по себе не запускает подбор дальней цели. */
    @Test
    fun interruptedRouteStartsCollectionOnlyAfterHeroReachesGold() {
        withResourceMap { fixture, hero ->
            val game = fixture.game
            val stop = game.tileMap[Vector2(1f, 0f)]
            val target = game.tileMap[Vector2(2f, 0f)]
            val resource = target.placeResource("Gold")
            val gold = fixture.civilization.gold
            game.tileMap.story = StoryScenario(
                zones = arrayListOf(StoryZone("gate", positions = arrayListOf(CityPosition(1f, 0f)))),
                triggers = arrayListOf(
                    StoryTrigger(id = "stop", zoneId = "gate",
                        effects = arrayListOf(StoryEffect(StoryEffectKind.Dialogue, "talk"))),
                    goldVisit(2f)
                ),
                dialogues = arrayListOf(StoryDialogue(id = "talk", startNodeId = "question",
                    nodes = arrayListOf(StoryDialogueNode(id = "question", text = "Продолжить?",
                        choices = arrayListOf(StoryChoice("go", "Да")))),
                    aiChoices = linkedMapOf("question" to "go")))
            )
            hero.movement.moveToTile(target)
            assertSame(stop, hero.currentTile)
            assertSame(hero, stop.militaryUnit)
            assertTrue(StoryRuntime.isMapActionBlocked(game))
            assertFalse("gold-visit" in game.storyProgress.firedTriggers)
            assertEquals(gold, fixture.civilization.gold)
            assertEquals("Gold", target.improvement)
            assertSame(resource, target.visitable)
            val progress = game.storyProgress
            StoryRuntime.respond(game, fixture.civilization.civName, progress.pending.single().sequence,
                progress.revision, "go")
            assertSame(stop, hero.currentTile)
            assertSame(resource, target.visitable)
            assertFalse("visited-gold" in game.storyProgress.flags)
            assertEquals(gold, fixture.civilization.gold)
            hero.movement.moveToTile(target)
            assertSame(target, hero.currentTile)
            assertTrue("visited-gold" in game.storyProgress.flags)
            assertEquals(gold + 5, fixture.civilization.gold)
            assertNull(target.improvement)
            assertNull(target.visitable)
        }
    }

    /** Первая загрузка восстанавливает добычу, вторая сохраняет баланс, героя и пустую клетку. */
    @Test
    fun saveBeforeAndAfterPickupPreservesExactlyOneReward() {
        withResourceMap { fixture, hero ->
            val position = Vector2(1f, 0f)
            fixture.game.tileMap[position].placeResource("Gold")
            val origin = hero.currentTile.position.cpy()
            val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(fixture.game.clone(), true))
            val restoredHero = requireNotNull(loaded.tileMap[origin].militaryUnit)
            val before = restoredHero.civInfo.gold
            val target = loaded.tileMap[position]
            assertEquals("Gold", target.improvement)
            restoredHero.movement.moveToTile(target)
            assertSame(target, restoredHero.currentTile)
            assertEquals(before + 5, restoredHero.civInfo.gold)
            val saved = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(loaded.clone(), true))
            val cleared = saved.tileMap[position]
            assertNull(cleared.improvement)
            assertNull(cleared.visitable)
            assertEquals(before + 5, requireNotNull(cleared.militaryUnit).civInfo.gold)
        }
    }

    /** Флаг позволяет отличить сюжетное посещение клетки от начисления золота. */
    private fun goldVisit(x: Float) = StoryTrigger(
        id = "gold-visit", event = StoryEventKind.ObjectVisited,
        targetPosition = CityPosition(x, 0f),
        effects = arrayListOf(StoryEffect(StoryEffectKind.SetFlag, "visited-gold"))
    )

    /** Получатель видит завершённый подбор только в своей партии и только пока подписка активна. */
    @Test
    fun pickupPublishesOnceAfterApplyingRewardAndClearingTile() {
        withResourceMap { fixture, hero ->
            val game = fixture.game
            val origin = hero.currentTile.position.cpy()
            val target = game.tileMap[Vector2(1f, 0f)]
            val pickup = target.placeResource("Gold")
            val before = fixture.civilization.gold
            val events = mutableListOf<com.unciv.pure.application.visitable.PickupCollected>()
            val oldScreen = game.observePickups { error("Событие ушло на старый экран") }
            val subscription = game.observePickups { event ->
                assertSame(target, hero.currentTile)
                assertNull(target.improvement)
                assertNull(target.visitable)
                assertEquals(before + 5, fixture.civilization.gold)
                events.add(event)
            }
            oldScreen.close()
            subscription.use {
                val copy = game.clone().apply { setTransients() }
                val otherHero = requireNotNull(copy.tileMap[origin].militaryUnit)
                val copyGold = otherHero.civInfo.gold
                otherHero.movement.moveToTile(copy.tileMap[target.position])
                assertEquals(copyGold + 5, otherHero.civInfo.gold)
                assertEquals(before, fixture.civilization.gold)
                assertSame(pickup, target.visitable)
                assertFalse(pickup.visit(hero))
                assertTrue(events.isEmpty())
                hero.movement.moveToTile(target)
                assertFalse(pickup.visit(hero))
                assertEquals(
                    com.unciv.pure.application.visitable.PickupCollected(
                        com.unciv.pure.domain.visitable.PickupKind.Gold, 1f, 0f
                    ), events.single()
                )
            }
            val next = game.tileMap[Vector2(2f, 0f)]
            next.placeResource("Gold")
            hero.movement.moveToTile(next)
            assertEquals(before + 10, fixture.civilization.gold)
            assertEquals(1, events.size)
        }
    }

    /** Событие добычи заменяет старое обращение к глобальному экрану даже при отсутствии подписки. */
    @Test
    fun pickupDoesNotRequestTheGlobalWorldScreen() {
        withResourceMap { fixture, hero ->
            val tile = hero.currentTile
            tile.placeResource("Gold")
            val visitor = object : com.unciv.logic.map.MapUnit() {
                override fun onVisitPlace() = error("Подбор обратился к глобальному экрану")
            }
            visitor.civInfo = fixture.civilization
            visitor.currentTile = tile
            val before = fixture.civilization.gold
            visitor.visitPlace(tile)
            assertEquals(before + 5, fixture.civilization.gold)
            assertNull(tile.improvement)
        }
    }
}
