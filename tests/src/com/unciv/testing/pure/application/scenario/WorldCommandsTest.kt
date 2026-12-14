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

    /** Смена позиции, чужой основатель и отсутствие движения исключают исполнение. Повтор сохраняет исход. */
    @Test
    fun foundingChecksActorAndReplaysWithoutConsumingAnotherUnit() {
        val world = World()
        val commands = WorldCommands(world)
        val founder = world.hero
        val request = world.request(WorldAction.FoundCity(founder, "Small village"))
        world.hero = founder.copy(x = 2f)
        assertEquals(WorldResult.STALE, commands.execute("Rome", request))
        world.hero = founder.copy(movement = 0f)
        assertEquals(
            WorldResult.INVALID,
            commands.execute("Rome", world.request(WorldAction.FoundCity(world.hero)))
        )
        world.hero = founder.copy(owner = "Greece")
        assertEquals(
            WorldResult.FORBIDDEN,
            commands.execute("Rome", world.request(WorldAction.FoundCity(world.hero)))
        )
        world.hero = founder
        world.allowed = false
        assertEquals(WorldResult.INVALID, commands.execute("Rome", request))
        assertTrue(world.effects.isEmpty())
        assertTrue(world.history.isEmpty())
        world.allowed = true
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", request))
        world.hero = founder.copy(id = 8)
        assertEquals(WorldResult.APPLIED, commands.execute("Rome", request.copy()))
        assertEquals(
            WorldResult.STALE,
            commands.execute("Rome", request.copy(action = WorldAction.FoundCity(world.hero)))
        )
        assertEquals(listOf("apply"), world.effects)
        assertEquals(1L, world.stamp.revision)
    }

    /** Повтор не расходует квоту, новая команда после остановки не меняет мир, продолжение завершает ход один раз. */
    @Test
    fun commandBudgetStopsAtPhaseBoundaryAndResumesOnce() {
        val world = World()
        val budget = SimulationBudget(maxCommands = 1)
        val first = world.request()
        val events = mutableListOf<String>()
        val turns = object : TurnWorld {
            override val size = 1
            override var index = 0
            override var round = 2
            override var phase = TurnPhase.READY
            override val manual = false
            override val blocked = false
            override val victory = false
            override fun begin() {
                events.add("begin")
            }

            override fun automate() {
                events.add("ai")
                assertEquals(WorldResult.APPLIED, budget.execute(world, "Rome", first))
                assertEquals(WorldResult.APPLIED, budget.execute(world, "Rome", first.copy()))
                assertEquals(WorldResult.FORBIDDEN, budget.execute(world, "Greece", first))
                assertEquals(WorldResult.BLOCKED, budget.execute(world, "Rome", world.request()))
            }

            override fun finish() {
                events.add("end")
            }

            override fun completeRound() {
                events.add("round")
            }

            override fun handOver() = error("Нет человека")
        }
        val session = TurnSession(turns)
        assertEquals(TurnStop.COMMAND_LIMIT, session.runUntil(3, SimulationBudget(0)))
        assertTrue(events.isEmpty())
        assertEquals(TurnStop.COMMAND_LIMIT, session.runUntil(3, budget))
        assertEquals(TurnPhase.AFTER_ACTIONS, turns.phase)
        assertEquals(1L, budget.accepted)
        assertEquals(1, world.history.size)
        assertEquals(listOf("apply"), world.effects)
        assertEquals(TurnStop.LIMIT, session.runUntil(3, SimulationBudget()))
        assertEquals(listOf("begin", "ai", "end", "round"), events)
    }

    /** Новая запись сбрасывает серию отказов, повтор принятой команды оставляет её без изменений. */
    @Test
    fun consecutiveRejectionsStopOnlyAfterUninterruptedFailures() {
        val world = World()
        val budget = SimulationBudget(maxConsecutiveRejections = 2)
        val first = world.request()
        world.allowed = false
        assertEquals(WorldResult.INVALID, budget.execute(world, "Rome", first))
        world.allowed = true
        assertEquals(WorldResult.APPLIED, budget.execute(world, "Rome", first))
        assertEquals(0, budget.consecutiveRejections)
        world.allowed = false
        assertEquals(WorldResult.INVALID, budget.execute(world, "Rome", world.request()))
        assertEquals(WorldResult.APPLIED, budget.execute(world, "Rome", first))
        assertEquals(1, budget.consecutiveRejections)
        assertNull(budget.stop)
        assertEquals(WorldResult.INVALID, budget.execute(world, "Rome", world.request()))
        assertEquals(TurnStop.NO_PROGRESS, budget.stop)
        world.allowed = true
        assertEquals(WorldResult.BLOCKED, budget.execute(world, "Rome", world.request()))
        assertEquals(1L, budget.accepted)
        assertEquals(listOf("apply"), world.effects)
    }
}
