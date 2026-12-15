package com.unciv.testing.pure.application.ai

import com.unciv.pure.application.ai.AiMatchReport
import com.unciv.pure.application.scenario.SimulationBattle
import com.unciv.pure.domain.ai.AiPlayStyle
import org.junit.Assert.*
import org.junit.Test

/** Проверки учёта событий двух соперников без игрового мира. */
class AiMatchReportTest {
    private val profiles = linkedMapOf("A" to AiPlayStyle.EXPAND, "B" to AiPlayStyle.SCOUT)

    /** Нейтральная сторона и посторонние участники не дают ложного контакта соперников. */
    @Test fun separatesRivalBattles() {
        val report = AiMatchReport(profiles)
        fun battle(round: Int, from: String, to: String?) = SimulationBattle(
            round, 1L, 42L, from, to, 0f, 0f, null, null, 0L, 0L
        )
        report.recordBattle(battle(0, "A", null))
        report.recordBattle(battle(1, "Barbarians", "B"))
        assertNull(report.firstRound("B", "rivalBattle"))
        report.recordBattle(battle(3, "B", "A"))
        report.recordBattle(battle(7, "A", "B"))
        assertEquals(4, report.battles)
        assertEquals(2, report.rivalBattles)
        assertEquals(3, report.firstRound("A", "rivalBattle"))
        assertEquals(3, report.firstRound("B", "rivalBattle"))
    }

    /** Повторные события сохраняют первый раунд и не переходят в другой прогон. */
    @Test fun isolatesRunsAndCountsActualEvents() {
        val report = AiMatchReport(profiles)
        val other = AiMatchReport(profiles)
        profiles.clear()
        report.record("A", "disband", 0)
        report.record("A", "disband", 4)
        report.record("Barbarians", "disband", 4)
        assertEquals(0, report.firstRound("A", "disband"))
        assertEquals(2, report.count("A", "disband"))
        assertEquals(0, report.count("Barbarians", "disband"))
        assertEquals(0, other.count("A", "disband"))
        assertNull(other.firstRound("A", "disband"))
    }
}
