package com.unciv.pure.application.scenario

/** Ограничения одного запуска. Нулевая квота команд запрещает начинать ход. */
class SimulationBudget(
    private val maxCommands: Long = Long.MAX_VALUE,
    private val maxConsecutiveRejections: Int = Int.MAX_VALUE
) {
    init {
        require(maxCommands >= 0)
        require(maxConsecutiveRejections > 0)
    }

    var accepted: Long = 0
        private set
    var consecutiveRejections: Int = 0
        private set

    val stop: TurnStop?
        get() = when {
            accepted >= maxCommands -> TurnStop.COMMAND_LIMIT
            consecutiveRejections >= maxConsecutiveRejections -> TurnStop.NO_PROGRESS
            else -> null
        }

    /** Адаптер сериализует вызовы. Повтор проходит обычную проверку владельца даже после остановки. */
    fun execute(world: WorldCommandPort, player: String, command: WorldCommand): WorldResult {
        val previous = world.accepted(command.number)
        if (previous == null && stop != null) return WorldResult.BLOCKED
        val result = WorldCommands(world).execute(player, command)
        if (stop != null) return result
        if (result != WorldResult.APPLIED) consecutiveRejections++
        else if (previous == null) {
            accepted++
            consecutiveRejections = 0
        }
        return result
    }
}
