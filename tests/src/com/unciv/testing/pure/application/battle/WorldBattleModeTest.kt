package com.unciv.testing.pure.application.battle

import com.unciv.pure.application.battle.WorldBattleMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** Проверяет выбор управления без запуска графики и игрового мира. */
class WorldBattleModeTest {
    /** При нападении компьютера локальный защитник получает тактический бой. */
    @Test fun humanDefendsLocally() {
        assertEquals(WorldBattleMode.LOCAL_DEFENSE, WorldBattleMode.select(false, true, true))
    }

    /** Отсутствие интерфейса не останавливает фоновую симуляцию. */
    @Test fun unattendedDefenseIsAutomatic() {
        assertEquals(WorldBattleMode.AUTOMATIC, WorldBattleMode.select(false, true, false))
    }

    /** ИИ против ИИ и нейтрального гарнизона не требует ввода. */
    @Test fun noHumanParticipant() {
        for (available in listOf(false, true))
            assertEquals(WorldBattleMode.AUTOMATIC, WorldBattleMode.select(false, false, available))
    }

    /** Приказ человека сохраняет свой путь исполнения при любом составе защитников. */
    @Test fun humanAttackKeepsItsHandler() {
        for (available in listOf(false, true)) for (defender in listOf(false, true))
            assertEquals(WorldBattleMode.HUMAN_ATTACK, WorldBattleMode.select(true, defender, available))
    }
}
