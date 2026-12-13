package com.unciv.pure.application.scenario

/** Сохраняемая точка продолжения между операциями одного участника. */
enum class TurnPhase { READY, ACTIVE, AFTER_ACTIONS }

/** Причина возврата управления вызывающему коду. */
enum class TurnStop { HUMAN, VICTORY, STORY, LIMIT, NO_HUMAN, STALE }

/** Ожидаемое состояние защищает от передачи хода за другого участника или раунд. */
data class EndTurn(val index: Int, val round: Int, val phase: TurnPhase)

/** Мир хранит состояние хода. Адаптер выполняет эффекты для текущего участника. */
interface TurnWorld {
    val size: Int
    var index: Int
    var round: Int
    var phase: TurnPhase
    val manual: Boolean
    val blocked: Boolean
    val victory: Boolean
    fun begin()
    fun automate()
    fun finish()
    fun completeRound()
    fun handOver()
}

/** Последовательно исполняет ход человека и цепочку автоматических ходов в одной партии. */
class TurnSession(private val world: TurnWorld) {
    /** В обычной игре ждём человека. Перемотка автоматизирует участников до заданного раунда. */
    fun execute(command: EndTurn, debugUntil: Int = 0): TurnStop {
        if (command.index != world.index || command.round != world.round || command.phase != world.phase)
            return TurnStop.STALE
        return advance(null, debugUntil)
    }

    /** Абсолютный предел раундов проверяется и для партии, где нет ни одного человека. */
    fun runUntil(roundLimit: Int): TurnStop {
        require(roundLimit >= 0)
        return advance(roundLimit, 0)
    }

    private fun advance(limit: Int?, debugUntil: Int): TurnStop = with(world) {
        require(index in 0 until size)
        var remaining = size
        // Текущий человек уже отдал команду. На следующей остановке передаём управление ему или соседу.
        var endingHuman = limit == null && manual && phase == TurnPhase.ACTIVE
        while (true) {
            if (blocked) return TurnStop.STORY
            if (victory) return TurnStop.VICTORY
            if (limit != null && round >= limit) return TurnStop.LIMIT
            val automatic = limit != null || round < debugUntil || !manual
            if (limit == null && round >= debugUntil && remaining == 0 && automatic)
                return TurnStop.NO_HUMAN
            if (phase == TurnPhase.READY) {
                // Начало хода уже может продолжить маршрут, назначенный в прошлом раунде.
                phase = TurnPhase.ACTIVE
                begin()
                if (blocked) return TurnStop.STORY
                if (victory) return TurnStop.VICTORY
            }
            if (phase == TurnPhase.ACTIVE && !endingHuman) {
                if (!automatic) {
                    handOver()
                    return when {
                        blocked -> TurnStop.STORY
                        victory -> TurnStop.VICTORY
                        else -> TurnStop.HUMAN
                    }
                }
                automate()
                phase = TurnPhase.AFTER_ACTIONS
                if (blocked) return TurnStop.STORY
                if (victory) return TurnStop.VICTORY
            }
            endingHuman = false
            finish()
            index = (index + 1) % size
            phase = TurnPhase.READY
            if (index == 0) {
                round++
                completeRound()
            }
            if (round < debugUntil) remaining = size else remaining--
        }
        @Suppress("UNREACHABLE_CODE")
        error("Недостижимая фаза хода")
    }
}
