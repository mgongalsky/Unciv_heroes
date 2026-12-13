package com.unciv.logic.multiplayer

import com.unciv.logic.GameInfo
import com.unciv.logic.GameTurnAdapter
import com.unciv.logic.WorldCommandAdapter
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.story.StoryRuntime
import com.unciv.pure.application.scenario.*
import com.unciv.scenario.protocol.ScenarioAction

/** Применяет намерения назначенного участника к единственному миру серверной комнаты. */
class ScenarioGameEngine(private val game: GameInfo) : ScenarioSessionEngine {
    private val commands = WorldCommandAdapter(game)
    private val turns = object : TurnWorld by GameTurnAdapter(game) {
        // Сервер не имеет локального пользователя, настроек перемотки и музыкального проигрывателя.
        override val manual: Boolean get() = game.currentPlayerCiv.let {
            it.playerType == PlayerType.Human && !it.isSpectator() && !it.isDefeated()
        }
        override fun handOver() = game.onTurnHandOver(playMusic = false)
    }

    override val activePlayer: String?
        get() = game.currentPlayer.takeIf {
            turns.manual && turns.phase == TurnPhase.ACTIVE && !turns.victory &&
                game.currentPlayerCiv.civName == it
        }

    private fun hero(id: Int) = game.currentPlayerCiv.getCivUnits().firstOrNull {
        it.id == id && !it.isDestroyed && it.civInfo === game.currentPlayerCiv &&
            it.currentTile.tileMap === game.tileMap
    }

    override fun execute(player: String, action: ScenarioAction): Boolean {
        if (player != activePlayer) return false
        val command = when (action) {
            ScenarioAction.EndTurn -> {
                if (turns.blocked || game.storyPendingAttack != null) return false
                // Событие после начала следующего хода уже является результатом принятой передачи.
                val result = TurnSession(turns).execute(game.endTurnCommand())
                return result != TurnStop.STALE
            }
            is ScenarioAction.Move -> {
                val actor = hero(action.actorId) ?: return false
                val target = action.target
                if (!game.tileMap.contains(target.x, target.y)) return false
                commands.movement(actor, game.tileMap[target.x, target.y])
            }
            is ScenarioAction.Visit -> commands.visit(hero(action.actorId) ?: return false)
            is ScenarioAction.FoundCity -> commands.foundCity(hero(action.actorId) ?: return false)
            is ScenarioAction.Answer -> {
                if (!StoryRuntime.isBlocked(game)) return false
                commands.request(WorldAction.Answer(action.sequence, action.choice, action.cinematic))
            }
            is ScenarioAction.Purchase -> {
                val city = game.currentPlayerCiv.cities.firstOrNull {
                    it.id == action.cityId && it.ownerOrNull === game.currentPlayerCiv
                } ?: return false
                val tile = action.tile
                commands.request(WorldAction.Purchase(
                    city.id, city.location.x.toInt(), city.location.y.toInt(), city.turnAcquired,
                    action.construction, action.queuePosition, action.currency, action.cost, tile?.x, tile?.y
                ))
            }
        }
        return commands.execute(player, command) == WorldResult.APPLIED
    }
}
