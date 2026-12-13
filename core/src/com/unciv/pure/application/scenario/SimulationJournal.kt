package com.unciv.pure.application.scenario

/** Условия запуска и начальная позиция потока решений. Номер формата сохранения от них независим. */
data class SimulationStart(
    val rulesVersion: Int,
    val baseRuleset: String,
    val mods: List<String>,
    val seed: Long,
    val randomPosition: Long,
    val stamp: WorldStamp,
    val roundLimit: Int,
    val commandLimit: Long,
    val rejectionLimit: Int
)

/** Значимые результаты участника без ссылок на изменяемые объекты мира. */
data class SimulationParticipant(
    val name: String,
    val defeated: Boolean,
    val gold: Int,
    val technologies: List<String>,
    val policies: List<String>,
    val cities: List<String>,
    val units: List<WorldActor>
)

/** Итог на границе фазы, включая причину остановки и состояние генератора. */
data class SimulationOutcome(
    val stop: TurnStop,
    val stamp: WorldStamp,
    val randomPosition: Long,
    val winner: String?,
    val victoryType: String?,
    val participants: List<SimulationParticipant>
)

/** Выбор задания внутри хода. Число команд относится к текущему прогону до завершения внешней операции. */
data class ProductionDecision(
    val round: Int, val commandsBefore: Int, val owner: String,
    val x: Float, val y: Float, val turnAcquired: Int,
    val previous: String, val selected: String
)

/** Команды мира и события прогона, включая вложенные решения о производстве. */
data class SimulationJournal(
    val start: SimulationStart,
    val commands: List<WorldCommand>,
    val outcome: SimulationOutcome,
    val battles: List<SimulationBattle> = emptyList(),
    val purchases: List<PurchaseAttempt> = emptyList(),
    val production: List<ProductionDecision> = emptyList()
) {
    companion object {
        const val RULES_VERSION = 2
    }

    /** Число погибших бойцов по первоначальным владельцам, включая нейтральные гарнизоны. */
    fun losses(): Map<String?, Long> {
        val totals = linkedMapOf<String?, Long>()
        for (battle in battles) {
            totals[battle.attacker] = (totals[battle.attacker] ?: 0L) + battle.attackerLosses
            totals[battle.defender] = (totals[battle.defender] ?: 0L) + battle.defenderLosses
        }
        return totals
    }
}

/** Сверяет команды до их применения, затем проверяет события боёв и итог прогона. */
class SimulationTrace(private val expected: SimulationJournal? = null) {
    private val commands = mutableListOf<WorldCommand>()
    private val battles = mutableListOf<SimulationBattle>()
    private val production = mutableListOf<ProductionDecision>()

    /** Проверка предшествует изменению очереди. Вложенный выбор не расходует номер команды мира. */
    fun recordProduction(
        round: Int, owner: String, x: Float, y: Float, turnAcquired: Int,
        previous: String, selected: String
    ) {
        val decision = ProductionDecision(round, commands.size, owner, x, y, turnAcquired, previous, selected)
        check(expected == null || expected.production.getOrNull(production.size) == decision) {
            "Simulation diverged at production ${production.size + 1} in round $round for $owner ($x, $y)"
        }
        production.add(decision)
    }

    fun begin(start: SimulationStart) {
        require(expected == null || expected.start == start) { "Simulation starting conditions differ" }
    }

    fun checkNext(command: WorldCommand) {
        if (expected == null) return
        check(expected.commands.getOrNull(commands.size) == normalized(command)) {
            "Simulation diverged at command ${command.number} in round ${command.stamp.round}"
        }
    }

    fun record(command: WorldCommand) {
        commands.add(normalized(command))
    }

    fun recordBattle(event: SimulationBattle) {
        check(expected == null || expected.battles.getOrNull(battles.size) == event) {
            "Simulation diverged at battle ${battles.size + 1} in round ${event.round}"
        }
        battles.add(event)
    }

    fun finish(start: SimulationStart, outcome: SimulationOutcome): SimulationJournal {
        if (expected != null) {
            check(commands.size == expected.commands.size) { "Simulation ended after ${commands.size} of ${expected.commands.size} commands" }
            check(battles.size == expected.battles.size) { "Simulation ended after ${battles.size} of ${expected.battles.size} battles" }
            check(purchases.size == expected.purchases.size) { "Simulation ended after ${purchases.size} of ${expected.purchases.size} purchases" }
            check(production.size == expected.production.size) {
                "Simulation ended after ${production.size} of ${expected.production.size} production decisions"
            }
            check(outcome == expected.outcome) { "Simulation outcome differs in round ${outcome.stamp.round}" }
        }
        return SimulationJournal(
            start,
            commands.toList(),
            outcome,
            battles.toList(),
            purchases.toList(),
            production.toList()
        )
    }

    /** Идентификаторы независимых миров и их городов различаются. Позиция, владелец и ход получения сохраняются. */
    private fun normalized(command: WorldCommand): WorldCommand {
        val action = command.action
        return command.copy(
            stamp = command.stamp.copy(gameId = ""),
            action = if (action is WorldAction.Purchase) action.copy(cityId = "") else action
        )
    }
    private val purchases = mutableListOf<PurchaseAttempt>()

    /** Сверяет запрос до попытки, затем проверяет результат. Только успешная покупка входит в команды. */
    fun purchase(command: WorldCommand, apply: () -> Boolean): Boolean {
        require(command.action is WorldAction.Purchase)
        val request = normalized(command)
        val planned = expected?.purchases?.getOrNull(purchases.size)
        check(expected == null || planned?.command == request) { "Unexpected purchase in round ${command.stamp.round}" }
        if (planned?.applied == true) checkNext(command)
        val applied = apply()
        check(expected == null || planned?.applied == applied) { "Purchase result differs in round ${command.stamp.round}" }
        purchases.add(PurchaseAttempt(request, applied))
        return applied
    }
}

/** Попытка покупки может быть отклонена без изменения ревизии мира. */
data class PurchaseAttempt(val command: WorldCommand, val applied: Boolean)
