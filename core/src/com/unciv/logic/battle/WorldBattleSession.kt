package com.unciv.logic.battle

import com.badlogic.gdx.math.Vector2
import com.unciv.ai.AIBattlePolicy
import com.unciv.infrastructure.battle.SeededBattleRandom
import com.unciv.logic.map.ClimateParameters
import com.unciv.logic.map.TileMap
import com.unciv.logic.map.mapgenerator.MapGenerator
import com.unciv.pure.application.battle.BattleSimulationResult
import com.unciv.pure.application.battle.BattleTermination
import com.unciv.pure.application.scenario.WorldBattleLifecycle
import com.unciv.pure.domain.city.CityOwnership

/** Одно поле и один менеджер для столкновения на карте. Тактика меняет армии участников напрямую. */
class WorldBattleSession private constructor(
    val battleField: TileMap,
    val manager: BattleManager,
    val seed: Long,
    attacker: MapUnitCombatant,
    defender: ICombatant
) {
    private val target = Vector2(defender.getTile().position)
    private val lifecycle = WorldBattleLifecycle(
        spendAttack = { Battle.spendWorldAttack(attacker, target) },
        finishArmies = manager::finishBattle,
        applyOutcome = BattleWorldOutcomeHandler(attacker, defender)::apply
    )
    private var started = false

    /** Повторная инициализация могла бы заново расставить уже сражавшиеся отряды. */
    fun start() {
        check(!started) { "Battle already started" }
        started = true
        manager.initializeBattle()
    }

    fun consumeWorldAttack() = lifecycle.consumeWorldAttack()

    /** Проводит тактические ходы. Применение исхода выделено для общего с экраном завершения. */
    fun runAutomated(maxTurns: Int = 1_000): BattleSimulationResult {
        require(maxTurns > 0) { "maxTurns must be positive" }
        start()
        val policy = AIBattlePolicy(manager)
        return BattleSimulationRunner(
            manager, policy, policy, maxTurns = maxTurns,
            maxTurnsWithoutProgress = 100, seed = seed
        ).run()
    }

    /** Победителя определяют оставшиеся войска. Экран не назначает сторону по данным события. */
    fun finish(termination: BattleTermination): Boolean {
        check(started) { "Battle has not started" }
        val result = manager.getBattleResult()
        when (termination) {
            BattleTermination.VICTORY -> require(!manager.isBattleOn() && result?.winningArmy != null)
            BattleTermination.MUTUAL_DEFEAT -> require(!manager.isBattleOn() && result?.winningArmy == null)
            else -> require(manager.isBattleOn())
        }
        val winner = result?.winningArmy?.let { it === manager.getAttackerArmy() }
        return lifecycle.finish(termination, winner)
    }

    /** Исполняет бой без экрана и завершает его по той же причине, которую сообщает симулятор. */
    fun resolveAutomated(maxTurns: Int = 1_000): BattleSimulationResult =
        runAutomated(maxTurns).also { finish(it.termination) }

    companion object {
        /** Подготовка не списывает атаку и не копирует стеки с общими изменяемыми ссылками. */
        fun create(attacker: MapUnitCombatant, defender: ICombatant, seed: Long = 42L): WorldBattleSession {
            val hero = attacker.unit
            val origin = hero.currentTile
            val target = defender.getTile()
            require(origin.tileMap === target.tileMap && origin !== target)
            val defendingArmy = when (defender) {
                is MapUnitCombatant -> defender.unit.army
                is CityCombatant -> {
                    if (defender.city.state.ownership == CityOwnership.Neutral)
                        require(NeutralCityBattleSession.canStart(hero, defender.city)) {
                            "Hero cannot attack this neutral garrison"
                        }
                    defender.city.garrisonInfo
                }
                else -> throw IllegalArgumentException("Unsupported defender")
            }
            require(hero.army !== defendingArmy)
            val field = MapGenerator(hero.civInfo.gameInfo.ruleSet).generateBattlefield(
                14, 8,
                origin.getClimateParameters() ?: ClimateParameters(0.3, 0.5, 0.6),
                target.getClimateParameters() ?: ClimateParameters(0.3, 0.5, 0.6)
            )
            val manager = BattleManager(hero.army, defendingArmy, field, SeededBattleRandom(seed))
            return WorldBattleSession(field, manager, seed, attacker, defender)
        }
    }

    /** Выход из незавершённого боя сохраняет потери и расход атаки без победы и передачи города. */
    fun interrupt(): Boolean {
        check(started && manager.isBattleOn())
        return lifecycle.interrupt()
    }
}
