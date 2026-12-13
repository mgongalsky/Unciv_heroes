package com.unciv.testing.characterization.scenario

import com.unciv.scenario.protocol.*
import org.junit.Assert.*
import org.junit.Test

/** Проверяет сериализацию границы HTTP без запуска игры и сервера. */
class ScenarioCodecTest {
    private val point = ScenarioPoint(-2, 4)
    private val first = ScenarioRequest(ScenarioProtocol.VERSION, 1, 0, ScenarioAction.EndTurn)

    /** Все намерения сохраняют идентичность, включая необязательные параметры и большие номера. */
    @Test fun everyActionRoundTrips() {
        val actions = listOf(ScenarioAction.EndTurn, ScenarioAction.Move(2, point), ScenarioAction.Attack(2, point),
            ScenarioAction.Visit(4), ScenarioAction.FoundCity(5), ScenarioAction.Answer(8, "выбор", false),
            ScenarioAction.Answer(9, null, true), ScenarioAction.Tactic(3, 0),
            ScenarioAction.Purchase("id", "Granary", 0, "Gold", 230),
            ScenarioAction.Purchase("id", "Улучшение", -1, "Faith", 230, point))
        for (action in actions) {
            val request = first.copy(sequence = Long.MAX_VALUE - 1, action = action)
            assertEquals(request, ScenarioCodec.request(ScenarioCodec.encode(request)))
        }
    }

    /** Лишние и повторные поля, неверные числовые типы и обрезанные запросы отклоняются до игры. */
    @Test fun rejectsAmbiguousOrInvalidRequests() {
        val end = ScenarioCodec.encode(first)
        val move = ScenarioCodec.encode(first.copy(action = ScenarioAction.Move(2, point)))
        val buy = ScenarioCodec.encode(first.copy(action = ScenarioAction.Purchase("id", "Granary", 0, "Gold", 10)))
        for (text in listOf(end.dropLast(1) + ",\"player\":\"Rome\"}", end.dropLast(1) + ",\"sequence\":1}",
            end + end, end.dropLast(1), "[]", " ".repeat(4097), move.replace("-2", "-2.5"),
            move.replace("-2", "2147483648"), move.replace("-2", "\"-2\""),
            buy.dropLast(1) + ",\"x\":1}", buy.dropLast(1) + ",\"y\":1}")) {
            assertTrue(text.take(100), runCatching { ScenarioCodec.request(text) }.exceptionOrNull() is IllegalArgumentException)
        }
    }

    /** Снимок переносит сведения о городе, сцене, бое и квитанции без потери пустых значений. */
    @Test fun snapshotAndReceiptsRoundTrip() {
        val reply = ScenarioReply(2, 1, ScenarioRejection.STALE)
        for (result in listOf(reply, ScenarioReply(3, 2)))
            assertEquals(result, ScenarioCodec.reply(ScenarioCodec.encode(result)))
        val snapshot = ScenarioSnapshot(ScenarioProtocol.VERSION, ScenarioCursor(1, reply), 3, "Rome", "Rome", 12,
            listOf(ScenarioTile(point, true, null, "Grassland", ScenarioCityView("Рим", "id", listOf("Granary")),
                listOf(ScenarioUnitView(7, "Warrior", "Rome", 0.5f)))),
            ScenarioScene(4, "intro", false, "start", listOf("yes")),
            ScenarioBattleView(3, 8, listOf(ScenarioTroop(8, true, "Archer", 3, 9, point)),
                listOf(ScenarioOption("SKIP"), ScenarioOption("MOVE", point))))
        assertEquals(snapshot, ScenarioCodec.snapshot(ScenarioCodec.encode(snapshot)))
        assertTrue(runCatching { ScenarioCodec.snapshot(ScenarioCodec.encode(snapshot.copy(version = 0))) }.isFailure)
    }
}
