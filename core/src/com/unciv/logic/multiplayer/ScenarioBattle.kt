package com.unciv.logic.multiplayer

import com.unciv.ai.AIBattlePolicy
import com.unciv.logic.battle.*
import com.unciv.logic.battle.session.BattleAvailableCommandsReader
import com.unciv.logic.battle.session.BattleManagerSessionEngine
import com.unciv.logic.civilization.PlayerType
import com.unciv.pure.application.battle.BattleCommand
import com.unciv.pure.application.battle.BattleTermination
import com.unciv.pure.application.battle.session.BattleSessionRequest
import com.unciv.pure.application.battle.session.OrderedBattleSession
import com.unciv.pure.domain.battle.BattleSide
import com.unciv.pure.domain.battle.Point
import com.unciv.scenario.protocol.*

/** Вложенная сессия использует армии карты и закрывается до возврата управления миру. */
internal class ScenarioBattle(attacker: MapUnitCombatant, defender: ICombatant) {
    private val attacking = attacker.unit.civInfo.civName
    private val defending = (if (defender is CityCombatant) defender.city.ownerOrNull else defender.getCivInfo())
        ?.takeIf { it.playerType == PlayerType.Human }?.civName
    private val world = WorldBattleSession.create(attacker, defender)
    private val engine = BattleManagerSessionEngine(world.manager)
    private val session = OrderedBattleSession(engine)
    private val policy = AIBattlePolicy(world.manager)
    private var options = emptyList<BattleCommand>()
    var closed = false
        private set
    val activePlayer: String? get() = when (engine.currentSide) {
        BattleSide.ATTACKER -> attacking
        BattleSide.DEFENDER -> defending
        null -> null
    }

    init {
        world.start()
        world.consumeWorldAttack()
        advance()
    }

    private fun submit(command: BattleCommand): Boolean {
        val side = requireNotNull(engine.currentSide)
        val request = BattleSessionRequest(session.lastSequence(side) + 1, session.revision, command)
        val reply = session.submit(side, request)
        check(reply.rejection == null)
        return reply.result?.success == true
    }

    /** Движок может израсходовать случайность даже при отказе правила, поэтому обработанный ход меняет ревизию. */
    fun play(action: ScenarioAction.Tactic): Boolean {
        if (closed || action.troopId != engine.currentTroopId) return false
        val command = options.getOrNull(action.option) ?: return false
        submit(command)
        advance()
        return true
    }

    /** Нейтральный гарнизон и защитник ИИ действуют до следующего решения человека. */
    private fun advance() {
        while (!engine.isFinished && engine.currentTroopId != null && session.revision < 1000L) {
            if (activePlayer != null) {
                options = BattleAvailableCommandsReader.capture(world.manager)
                if (options.isNotEmpty()) return
                break
            }
            val id = requireNotNull(engine.currentTroopId)
            val command = policy.chooseCommand(id) ?: BattleCommand.Skip(id)
            if (!submit(command) && !engine.isFinished && !submit(BattleCommand.Skip(id))) break
        }
        val termination = when {
            !engine.isFinished -> if (session.revision >= 1000L) BattleTermination.MAX_TURNS else BattleTermination.NO_CURRENT_TROOP
            world.manager.getBattleResult()?.winningArmy == null -> BattleTermination.MUTUAL_DEFEAT
            else -> BattleTermination.VICTORY
        }
        world.finish(termination)
        closed = true
    }

    private fun Point.view() = ScenarioPoint(x, y)

    fun read(viewer: String?): ScenarioBattleView? {
        if (closed || viewer == null || viewer != attacking && viewer != defending) return null
        val state = engine.snapshot()
        val troops = state.troops.map {
            ScenarioTroop(it.id, it.side == BattleSide.ATTACKER, it.unitName, it.currentAmount,
                it.currentHealth, it.position?.view())
        }
        val actions = if (viewer != activePlayer) emptyList() else options.map {
            when (it) {
                is BattleCommand.Skip -> ScenarioOption("SKIP")
                is BattleCommand.Move -> ScenarioOption("MOVE", it.target.view())
                is BattleCommand.Shoot -> ScenarioOption("SHOOT", it.target.view())
                is BattleCommand.Attack -> ScenarioOption("ATTACK", it.target.view(), it.attackFrom?.view())
            }
        }
        return ScenarioBattleView(session.revision, requireNotNull(state.currentTroopId), troops, actions)
    }
}
