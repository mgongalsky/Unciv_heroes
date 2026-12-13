package com.unciv.testing.pure.application.scenario

import com.unciv.pure.application.scenario.*
import org.junit.Assert.*
import org.junit.Test

/** Проверяет допуск и порядок эффектов без карты, файлов и игрового движка. */
class WorldCommandsTest {
    /** Память одной партии. Счётчик применения отмечает и точку возможного расхода случайности. */
    private class World : WorldCommandPort {
        override var stamp = WorldStamp("game", "Rome", 2, TurnPhase.ACTIVE, 0, 4)
        override var mapBlocked = false
        override var decisionOwner: String? = null
        override var decisionSequence: Long? = null
        override var pendingAttackOwner: String? = null
        var hero = WorldActor(7, "Rome", 1f, 0f, 2f, null)
        var allowed = true
        var nextScene: Long? = null
        val effects = mutableListOf<String>()
        val history = mutableMapOf<Long, WorldCommand>()
        override fun actor(id: Int) = hero.takeIf { it.id == id }
        override fun accepted(number: Long) = history[number]
        override fun canApply(action: WorldAction) = allowed
        override fun applyAction(action: WorldAction) {
            effects.add("apply")
            if (action is WorldAction.Answer) decisionSequence = nextScene
        }
        override fun resumeAttack(owner: String) {
            effects.add("resume")
            pendingAttackOwner = null
        }
        override fun record(command: WorldCommand) {
            history[command.number] = command
            stamp = stamp.copy(revision = stamp.revision + 1)
        }
        fun request(action: WorldAction = WorldAction.Move(hero, 3f, 0f)) =
            WorldCommand(stamp.revision + 1, stamp, action)
    }

    /** Повтор сохраняет результат даже после следующей команды. Подмена цели не считается повтором. */
    @Test fun replayDoesNotRepeatEffects() {
        val world = World()
        val commands = WorldCommands(world)
        val first = world.request()
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", first))
        val visit = world.request(WorldAction.Visit(world.hero, "Gold"))
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", visit))
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", first.copy()))
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", visit))
        assertEquals(WorldResult.STALE, commands.execute("Rome", first.copy(action = WorldAction.Move(world.hero, 4f, 0f))))
        assertEquals(WorldResult.FORBIDDEN, commands.execute("Greece", first))
        assertEquals(2L, world.stamp.revision)
        assertEquals(listOf("apply", "apply"), world.effects)
    }

    /** Между началом расчёта и применением могут измениться мир, ход, сюжет или сам герой. */
    @Test fun staleCalculationLeavesWorldAlone() {
        val world = World()
        val commands = WorldCommands(world)
        val request = world.request()
        val stamp = world.stamp
        for (old in listOf(stamp.copy(gameId = "other"), stamp.copy(round = 1), stamp.copy(revision = 1),
                stamp.copy(storyRevision = 3), stamp.copy(phase = TurnPhase.READY))) {
            assertEquals(WorldResult.STALE, commands.execute("Rome", request.copy(stamp = old)))
        }
        val hero = world.hero
        for (changed in listOf(hero.copy(x = 2f), hero.copy(movement = 1f), hero.copy(action = "Explore"), hero.copy(id = 8))) {
            world.hero = changed
            assertEquals(WorldResult.STALE, commands.execute("Rome", request))
        }
        assertEquals(stamp, world.stamp)
        assertTrue(world.effects.isEmpty())
        assertTrue(world.history.isEmpty())
    }

    /** Нельзя двигать чужого героя, ходить вне активной фазы или взаимодействовать с исчезнувшим объектом. */
    @Test fun deniedActionsDoNotConsumeRevision() {
        val world = World()
        val commands = WorldCommands(world)
        val foreign = WorldAction.Move(world.hero.copy(owner = "Greece"), 2f, 0f)
        assertEquals(WorldResult.FORBIDDEN, commands.execute("Rome", world.request(foreign)))
        for (phase in listOf(TurnPhase.READY, TurnPhase.AFTER_ACTIONS)) {
            world.stamp = world.stamp.copy(phase = phase)
            assertEquals(WorldResult.BLOCKED, commands.execute("Rome", world.request()))
        }
        world.stamp = world.stamp.copy(phase = TurnPhase.ACTIVE)
        world.allowed = false
        val visit = world.request(WorldAction.Visit(world.hero, "Gold"))
        assertEquals(WorldResult.INVALID, commands.execute("Rome", visit))
        assertEquals(0L, world.stamp.revision)
        assertTrue(world.effects.isEmpty())
        assertTrue(world.history.isEmpty())
    }

    /** Линейная реплика допускает маршрут, обязательная сцена и ожидание атаки удерживают героя. */
    @Test fun nonModalDialogueAllowsMovement() {
        val world = World()
        val commands = WorldCommands(world)
        world.decisionOwner = "Rome"
        world.decisionSequence = 5
        world.mapBlocked = true
        val move = world.request()
        assertEquals(WorldResult.BLOCKED, commands.execute("Rome", move))
        world.mapBlocked = false
        world.pendingAttackOwner = "Rome"
        assertEquals(WorldResult.BLOCKED, commands.execute("Rome", move))
        world.pendingAttackOwner = null
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", move))
        assertEquals(listOf("apply"), world.effects)
    }

    /** Очередь другого участника и устаревший номер сцены исключают применение ответа. */
    @Test fun answerRequiresCurrentSceneAndOwner() {
        val world = World()
        val commands = WorldCommands(world)
        world.decisionOwner = "Greece"
        world.decisionSequence = 5
        val answer = world.request(WorldAction.Answer(5, "leave"))
        assertEquals(WorldResult.FORBIDDEN, commands.execute("Rome", answer))
        world.decisionOwner = "Rome"
        world.decisionSequence = 6
        assertEquals(WorldResult.STALE, commands.execute("Rome", answer))
        assertEquals(0L, world.stamp.revision)
        assertTrue(world.effects.isEmpty())
    }

    /** Ответ с последующим роликом продолжает атаку только после последней сцены. */
    @Test fun lastDecisionResumesAttackOnce() {
        val world = World()
        val commands = WorldCommands(world)
        world.decisionOwner = "Rome"
        world.decisionSequence = 5
        world.pendingAttackOwner = "Rome"
        world.mapBlocked = true
        world.nextScene = 6
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", world.request(WorldAction.Answer(5, "fight"))))
        assertEquals(listOf("apply"), world.effects)
        world.nextScene = null
        val end = world.request(WorldAction.Answer(6, cinematic = true))
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", end))
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", end))
        commands.resumePending("Rome")
        assertEquals(listOf("apply", "apply", "resume"), world.effects)
    }

    /** Восстановленное ожидание может продолжить только действующий владелец. */
    @Test fun loadedAttackWaitsForItsOwner() {
        val world = World()
        world.pendingAttackOwner = "Rome"
        val commands = WorldCommands(world)
        commands.resumePending("Greece")
        assertTrue(world.effects.isEmpty())
        commands.resumePending("Rome")
        commands.resumePending("Rome")
        assertEquals(listOf("resume"), world.effects)
    }
}
