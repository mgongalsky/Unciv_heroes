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

    /** Снимает потери до восстановления и публикует их только при первом завершении боя. */
    fun finish(termination: BattleTermination): Boolean {
        check(started) { "Battle has not started" }
        val result = manager.getBattleResult()
        when (termination) {
            BattleTermination.VICTORY -> require(!manager.isBattleOn() && result?.winningArmy != null)
            BattleTermination.MUTUAL_DEFEAT -> require(!manager.isBattleOn() && result?.winningArmy == null)
            else -> require(manager.isBattleOn())
        }
        val winner = result?.winningArmy?.let { it === manager.getAttackerArmy() }
        val publish = battleTrace?.invoke(termination, winner)
        if (!lifecycle.finish(termination, winner)) return false
        publish?.invoke()
        return true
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

    /** Прерывание сохраняет потери и расход атаки без назначения победителя. */
    fun interrupt(): Boolean {
        check(started && manager.isBattleOn())
        val publish = battleTrace?.invoke(null, null)
        if (!lifecycle.interrupt()) return false
        publish?.invoke()
        return true
    }

    /** Снимок исходных сторон нужен только во время записи или проверки симуляции. */
    private val battleTrace = attacker.unit.civInfo.gameInfo.simulationTrace?.let { trace ->
        val game = attacker.unit.civInfo.gameInfo
        val attackerName = attacker.unit.civInfo.civName
        val defenderName = when (defender) {
            is CityCombatant -> defender.city.garrisonInfo.ownerOrNull?.civName
            else -> defender.getCivInfo().civName
        }
        val initialAttackers = strength(manager.getAttackerArmy())
        val initialDefenders = strength(manager.getDefenderArmy())
        val capture: (BattleTermination?, Boolean?) -> (() -> Unit) = { termination, winner ->
            val event = com.unciv.pure.application.scenario.SimulationBattle(
                game.turns,
                game.worldCommandHistory.size.toLong(),
                seed,
                attackerName,
                defenderName,
                target.x,
                target.y,
                termination,
                winner,
                (initialAttackers - strength(manager.getAttackerArmy())).coerceAtLeast(0L),
                (initialDefenders - strength(manager.getDefenderArmy())).coerceAtLeast(0L)
            )
            val publish: () -> Unit = { trace.recordBattle(event) }
            publish
        }
        capture
    }
    private fun strength(army: com.unciv.pure.domain.army.IArmy): Long =
            army.getAllTroops().sumOf { (it?.currentAmount ?: 0).coerceAtLeast(0).toLong() }
}
