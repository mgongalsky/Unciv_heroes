package com.unciv.testing.pure.application.scenario

import com.unciv.pure.application.scenario.SessionParticipant
import com.unciv.pure.application.scenario.SessionParticipants
import com.unciv.pure.domain.city.ScenarioPlayerSlot
import org.junit.Assert.*
import org.junit.Test

/** Выбор участника и разрешение слотов без карты, игровых цивилизаций и глобального контекста. */
class SessionParticipantsTest {
    private val ai = SessionParticipant("Rome", human = false, major = true)
    private val human = SessionParticipant("Greece", human = true, major = true)
    private val observer = SessionParticipant("Spectator", human = true, major = false)
    private val neutral = SessionParticipant("Barbarians", human = false, major = false)

    /** Первый человек получает ход даже после нескольких записей ИИ. */
    @Test fun firstHumanKeepsPriorityInHotseat() {
        val players = listOf(ai, human, human.copy(name = "Sweden"))
        assertEquals("Greece", SessionParticipants.activePlayer(players, ""))
    }

    /** Человек-наблюдатель сохраняет прежний порядок старта консольной симуляции. */
    @Test fun humanObserverStillStartsConsoleSimulation() {
        assertEquals("Spectator", SessionParticipants.activePlayer(listOf(ai, observer), ""))
    }

    /** При полностью автоматическом запуске пропускаются варвары и города-государства. */
    @Test fun firstMajorAiStartsWithoutHuman() {
        val players = listOf(neutral, neutral.copy(name = "Geneva"), ai, ai.copy(name = "Sweden"))
        assertEquals("Rome", SessionParticipants.activePlayer(players, ""))
    }

    /** Восстановление даже промежуточного хода специальной цивилизации не выбирает игрока заново. */
    @Test fun savedTurnSurvivesControllerChange() {
        val players = listOf(human, ai, neutral)
        assertEquals("Rome", SessionParticipants.activePlayer(players, "Rome"))
        assertEquals("Barbarians", SessionParticipants.activePlayer(players, "Barbarians"))
    }

    /** Отсутствующего участника сохранения нельзя молча подменять первым человеком. */
    @Test fun missingSavedPlayerIsRejected() {
        rejects { SessionParticipants.activePlayer(listOf(human), "Rome") }
    }

    /** Пустой мир и мир только со служебными цивилизациями не имеют начального хода. */
    @Test fun noEligiblePlayerIsRejected() {
        rejects { SessionParticipants.activePlayer(emptyList(), "") }
        rejects { SessionParticipants.activePlayer(listOf(neutral), "") }
    }

    /** Слот получает выбранную нацию независимо от порядка участников и вида управления. */
    @Test fun resolvedNamesFollowExplicitSlots() {
        val players = listOf(ai.copy(slotId = "second"), observer, human.copy(slotId = "first"))
        val slots = listOf(ScenarioPlayerSlot("first"), ScenarioPlayerSlot("second"))
        assertEquals(mapOf("first" to "Greece", "second" to "Rome"), SessionParticipants.bindings(slots, players))
        assertEquals("second", players.first().slotId)
    }

    /** Проверка назначений использует единый контракт сценария и отвергает повторные или пустые назначения. */
    @Test fun invalidAssignmentsFailBeforePublishingBindings() {
        val slots = listOf(ScenarioPlayerSlot("first"))
        rejects { SessionParticipants.bindings(slots, listOf(ai)) }
        rejects { SessionParticipants.bindings(slots, listOf(ai.copy(slotId = "first"), human.copy(slotId = "first"))) }
        rejects { SessionParticipants.bindings(slots, listOf(ai.copy(slotId = "missing"))) }
    }

    private fun rejects(action: () -> Unit) {
        try {
            action()
            fail("Ожидался отказ при некорректном составе участников")
        } catch (_: IllegalArgumentException) {
        }
    }
}
