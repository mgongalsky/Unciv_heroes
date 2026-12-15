package com.unciv.pure.application.ai

import com.unciv.pure.application.scenario.SimulationBattle
import com.unciv.pure.domain.ai.AiPlayStyle

/** События одной партии. Владелец отчёта передаёт каждый завершённый журнал ровно один раз. */
class AiMatchReport(profiles: Map<String, AiPlayStyle>) {
    val styles = profiles.toMap()
    private val first = linkedMapOf<String, Int>()
    private val counts = linkedMapOf<String, Int>()

    init {
        require(styles.size == 2 && styles.keys.none { it.isBlank() })
    }

    /** Отметка состояния не увеличивает счётчик на каждом следующем ходу. */
    fun observe(player: String, event: String, round: Int) {
        if (player in styles) first.getOrPut("$player.$event") { round }
    }

    /** Вызывается после фактического исполнения операции. */
    fun record(player: String, event: String, round: Int) {
        if (player !in styles) return
        observe(player, event, round)
        val key = "$player.$event"
        counts[key] = (counts[key] ?: 0) + 1
    }

    var battles = 0
        private set
    var rivalBattles = 0
        private set

    /** Встречи с нейтралами и варварами входят только в общее число боёв. */
    fun recordBattle(battle: SimulationBattle) {
        battles++
        val defender = battle.defender ?: return
        if (battle.attacker == defender || battle.attacker !in styles || defender !in styles) return
        rivalBattles++
        observe(battle.attacker, "rivalBattle", battle.round)
        observe(defender, "rivalBattle", battle.round)
    }

    fun firstRound(player: String, event: String): Int? = first["$player.$event"]
    fun count(player: String, event: String): Int = counts["$player.$event"] ?: 0

    override fun toString() = "styles=$styles battles=$battles rivalBattles=$rivalBattles first=$first counts=$counts"
}
