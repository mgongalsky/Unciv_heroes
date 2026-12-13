package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.math.Vector2
import com.unciv.logic.story.StoryRuntime
import com.unciv.pure.domain.city.CityPosition
import com.unciv.pure.domain.story.*
import org.junit.Assert.*
import org.junit.Test

/** Фиксирует порядок размещения героя и выдачи добычи на двух путях настоящего движения. */
class ResourceMovementTest {
    /** На обычной карте до завершения подбора герой остаётся на исходной клетке с полным запасом движения. */
    @Test
    fun ordinaryMoveWaitsForCollectionBeforeLeavingOrigin() {
        withResourceMap { fixture, hero ->
            val origin = hero.currentTile
            val target = fixture.game.tileMap[Vector2(1f, 0f)]
            val resource = target.placeResource("Gold")
            val gold = fixture.civilization.gold
            val movement = hero.currentMovement

            hero.movement.moveToTile(target)

            assertSame(origin, hero.currentTile)
            assertSame(hero, origin.militaryUnit)
            assertNull(target.militaryUnit)
            assertEquals(movement, hero.currentMovement, 0f)
            assertEquals(gold, fixture.civilization.gold)
            assertSame(resource, target.visitable)
            assertTrue(target.isItemBeingCollected)

            requireNotNull(target.collectionCallback).invoke()

            assertSame(target, hero.currentTile)
            assertSame(hero, target.militaryUnit)
            assertNull(origin.militaryUnit)
            assertTrue(hero.currentMovement < movement)
            assertEquals(gold + 5, fixture.civilization.gold)
            assertNull(target.improvement)
            assertNull(target.visitable)
            assertNull(target.collectionCallback)
            assertFalse(target.isItemBeingCollected)
        }
    }

    /** На сюжетной карте посещение уже зарегистрировано до выдачи золота, а завершение не расходует движение повторно. */
    @Test
    fun storyMoveRegistersVisitAndPlacesHeroBeforeGoldIsGranted() {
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
            assertTrue(target.isItemBeingCollected)
            assertEquals("Gold", target.improvement)
            assertEquals(gold, fixture.civilization.gold)
            val progress = game.storyProgress.deepCopy()

            requireNotNull(target.collectionCallback).invoke()

            assertEquals(gold + 5, fixture.civilization.gold)
            assertSame(target, hero.currentTile)
            assertEquals(remaining, hero.currentMovement, 0f)
            assertEquals(progress, game.storyProgress)
            assertNull(target.improvement)
            assertNull(target.collectionCallback)
            assertFalse(target.isItemBeingCollected)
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
            assertFalse(target.isItemBeingCollected)
            assertNull(target.collectionCallback)
            assertSame(resource, target.visitable)
            val progress = game.storyProgress
            StoryRuntime.respond(game, fixture.civilization.civName, progress.pending.single().sequence,
                progress.revision, "go")
            assertSame(stop, hero.currentTile)
            assertNull(target.collectionCallback)
            assertFalse("visited-gold" in game.storyProgress.flags)
            assertEquals(gold, fixture.civilization.gold)

            hero.movement.moveToTile(target)

            assertSame(target, hero.currentTile)
            assertTrue("visited-gold" in game.storyProgress.flags)
            assertEquals(gold, fixture.civilization.gold)
            requireNotNull(target.collectionCallback).invoke()
            assertEquals(gold + 5, fixture.civilization.gold)
            assertNull(target.improvement)
            assertNull(target.collectionCallback)
        }
    }

    /** Флаг позволяет отличить сюжетное посещение клетки от последующего начисления золота. */
    private fun goldVisit(x: Float) = StoryTrigger(
        id = "gold-visit", event = StoryEventKind.ObjectVisited,
        targetPosition = CityPosition(x, 0f),
        effects = arrayListOf(StoryEffect(StoryEffectKind.SetFlag, "visited-gold"))
    )
}
