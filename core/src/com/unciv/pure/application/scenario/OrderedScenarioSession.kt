package com.unciv.pure.application.scenario

import com.unciv.scenario.protocol.*

/** Исполнитель одной партии. Отказ допустим только до изменения игрового состояния. */
interface ScenarioSessionEngine {
    val activePlayer: String?
    fun execute(player: String, action: ScenarioAction): Boolean
}

/** Последовательно применяет запросы одной комнаты. Сторону назначает сервер, null означает наблюдателя. */
class OrderedScenarioSession(private val engine: ScenarioSessionEngine) {
    /** Для восстановления после потери ответа достаточно последней квитанции каждой стороны. */
    private data class Receipt(val request: ScenarioRequest, val reply: ScenarioReply)
    private val receipts = mutableMapOf<String, Receipt>()
    private var revision = 0L

    @Synchronized
    fun cursor(player: String?): ScenarioCursor = ScenarioCursor(revision, player?.let { receipts[it]?.reply })

    /** Повтор проверяется до текущего хода и ревизии, которые могли измениться при первой доставке. */
    @Synchronized
    fun submit(player: String?, request: ScenarioRequest): ScenarioReply {
        fun reject(reason: ScenarioRejection) = ScenarioReply(request.sequence, revision, reason)
        if (request.version != ScenarioProtocol.VERSION) return reject(ScenarioRejection.VERSION)
        if (player.isNullOrBlank()) return reject(ScenarioRejection.SPECTATOR)
        if (request.sequence !in 1L until Long.MAX_VALUE) return reject(ScenarioRejection.INVALID_SEQUENCE)
        val previous = receipts[player]
        if (previous != null && previous.request.sequence == request.sequence)
            return if (previous.request == request) previous.reply else reject(ScenarioRejection.CONFLICT)
        if (request.sequence != (previous?.request?.sequence ?: 0L) + 1L)
            return reject(ScenarioRejection.OUT_OF_ORDER)

        val reply = when {
            request.expectedRevision != revision -> reject(ScenarioRejection.STALE)
            player != engine.activePlayer -> reject(ScenarioRejection.NOT_YOUR_TURN)
            else -> {
                check(revision < Long.MAX_VALUE) { "Scenario revision exhausted" }
                if (engine.execute(player, request.action)) ScenarioReply(request.sequence, ++revision)
                else reject(ScenarioRejection.INVALID_ACTION)
            }
        }
        receipts[player] = Receipt(request, reply)
        return reply
    }
}
