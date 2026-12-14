package com.unciv.logic

import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.logic.map.Visitability
import com.unciv.logic.story.StoryBattleEvents
import com.unciv.logic.story.StoryRuntime
import com.unciv.pure.application.scenario.*
import com.unciv.pure.application.story.AdvanceStory
import com.unciv.pure.domain.story.StoryEffectKind

/** Привязывает команды к конкретной партии. Ссылки на клетки остаются внутри адаптера. */
class WorldCommandAdapter(private val game: GameInfo) {
    val stamp: WorldStamp get() = WorldStamp(
        game.gameId, game.currentPlayer, game.turns, GameTurnAdapter(game).phase,
        game.worldCommandHistory.size.toLong(), game.storyProgress.revision
    )

    /** Снимает состояние до фонового расчёта или показа вопроса. */
    fun request(action: WorldAction): WorldCommand {
        val current = stamp
        return WorldCommand(current.revision + 1, current, action)
    }

    private fun snapshot(hero: MapUnit) = with(hero.currentTile.position) {
        WorldActor(hero.id, hero.civInfo.civName, x, y, hero.currentMovement, hero.action)
    }

    /** Цель и намерение фиксируются до расчёта. У ИИ промежуточная цель не заменяет назначенное действие. */
    fun movement(
        hero: MapUnit,
        target: TileInfo,
        intent: MoveIntent = MoveIntent.ROUTE
    ): WorldCommand {
        require(hero.civInfo.gameInfo === game && target.tileMap === game.tileMap)
        return request(
            WorldAction.Move(
                snapshot(hero),
                target.position.x,
                target.position.y,
                intent
            )
        )
    }

    fun visit(hero: MapUnit): WorldCommand {
        require(hero.civInfo.gameInfo === game)
        return request(WorldAction.Visit(snapshot(hero), hero.currentTile.improvement.orEmpty()))
    }

    /** Участника передаёт вызывающий адаптер независимо от содержимого запроса. */
    fun execute(player: String, command: WorldCommand): WorldResult =
            submit(player, command, Operations())

    /** Восстанавливает уже принятое решение без повторного ответа и без вложенного вызова из события. */
    fun resumePending(player: String) {
        exclusive {
            WorldCommands(Operations()).resumePending(player)
            WorldResult.APPLIED
        }
    }

    private fun findHero(id: Int) = game.currentPlayerCiv.getCivUnits().firstOrNull {
        it.id == id && !it.isDestroyed && it.civInfo === game.currentPlayerCiv && it.currentTile.tileMap === game.tileMap
    }

    private fun target(move: WorldAction.Move): TileInfo? {
        val x = move.x.toInt()
        val y = move.y.toInt()
        if (x.toFloat() != move.x || y.toFloat() != move.y || !game.tileMap.contains(x, y)) return null
        return game.tileMap[x, y]
    }

    /** Результат расчёта связан с исходной командой и породившей его партией. */
    inner class PreparedMove internal constructor(
        private val command: WorldCommand, private val hero: MapUnit, private val step: TileInfo
    ) {
        fun execute(player: String): WorldResult = submit(player, command, Operations(hero, step))
    }

    /** Фоновый расчёт подготавливает шаг для повторной проверки на игровом потоке. */
    fun prepareMove(command: WorldCommand): PreparedMove? {
        val move = command.action as? WorldAction.Move ?: return null
        val hero = findHero(move.actor.id) ?: return null
        if (hero.baseUnit.movesLikeAirUnits()) return null
        val destination = target(move) ?: return null
        return PreparedMove(command, hero, hero.movement.getTileToMoveToThisTurn(destination))
    }

    /** Подготовленные объекты существуют только во время исполнения одного запроса. */
    private inner class Operations(
        private val calculatedHero: MapUnit? = null,
        private val calculatedStep: TileInfo? = null
    ) : WorldCommandPort {
        override val stamp get() = this@WorldCommandAdapter.stamp
        override val mapBlocked get() = game.shouldStopForVictory || StoryRuntime.isMapActionBlocked(game)
        private val pending get() = game.storyProgress.pending.firstOrNull()
        override val decisionOwner get() = pending?.event?.ownerName
        override val decisionSequence get() = pending?.sequence
        override val pendingAttackOwner get() = game.storyPendingAttack?.ownerName
        private var step: TileInfo? = null

        override fun actor(id: Int) = findHero(id)?.let { snapshot(it) }

        override fun accepted(number: Long): WorldCommand? =
            if (number in 1L..game.worldCommandHistory.size.toLong()) game.worldCommandHistory[(number - 1).toInt()]
            else null

        override fun record(command: WorldCommand) {
            check(command.number == game.worldCommandHistory.size + 1L)
            game.worldCommandHistory.add(command)
        }

        override fun canApply(action: WorldAction): Boolean {
            return when (action) {
                is WorldAction.Purchase -> false // Покупка возвращает результат через purchase.
                is WorldAction.FoundCity -> {
                    val hero = findHero(action.actor.id) ?: return false
                    hero.currentTile.improvement == action.improvement && com.unciv.logic.city.CityFounding.canFoundHere(
                        hero
                    )
                }

                is WorldAction.Move -> {
                    val hero = findHero(action.actor.id) ?: return false
                    val destination = target(action) ?: return false
                    if (hero.baseUnit.movesLikeAirUnits() || calculatedHero != null && calculatedHero !== hero) return false
                    val movement = hero.movement
                    val next = when {
                        action.intent == MoveIntent.STEP -> destination
                        calculatedStep != null -> calculatedStep
                        !movement.canReach(destination) -> return false
                        else -> movement.getTileToMoveToThisTurn(destination)
                    }
                    if (next.tileMap !== game.tileMap || next === hero.currentTile || !movement.canMoveTo(
                                next
                            ) ||
                            !movement.getDistanceToTiles().containsKey(next)
                    ) return false
                    step = next
                    true
                }

                is WorldAction.Visit -> {
                    val hero = findHero(action.actor.id) ?: return false
                    val tile = hero.currentTile
                    val place = tile.visitable ?: return false
                    hero.civInfo.isMajorCiv() && tile.improvement == action.improvement &&
                            place.parentTile === tile && place.improvement == action.improvement &&
                            when (place.visitability) {
                                Visitability.takeable -> true
                                Visitability.once_per_hero -> hero.id !in place.visitedHeroesIDs
                                Visitability.regular -> place.turnsToRefresh == 0
                                else -> false
                            }
                }

                is WorldAction.Answer -> {
                    val scenario = game.tileMap.story ?: return false
                    val effect = pending?.effect ?: return false
                    if (action.cinematic) return effect.kind == StoryEffectKind.Cinematic
                    if (effect.kind != StoryEffectKind.Dialogue) return false
                    val progress = game.storyProgress
                    if (action.choice == null) AdvanceStory.currentNode(
                        scenario,
                        progress
                    ).choices.isEmpty()
                    else AdvanceStory.availableChoices(scenario, progress)
                        .any { it.id == action.choice }
                }
            }
        }

        override fun applyAction(action: WorldAction) {
            when (action) {
                is WorldAction.Purchase -> error("Purchase requires a placement result")
                is WorldAction.FoundCity -> {
                    val hero = requireNotNull(findHero(action.actor.id))
                    com.unciv.logic.city.CityFounding.complete(hero, hero.currentTile)
                }

                is WorldAction.Move -> {
                    val hero = requireNotNull(findHero(action.actor.id))
                    hero.movement.moveToTile(requireNotNull(step))
                    if (hero.isDestroyed || action.intent != MoveIntent.ROUTE) return
                    if (hero.isExploring() || hero.isMoving()) hero.action = null
                    if (hero.currentTile !== target(action) && !mapBlocked && pendingAttackOwner == null)
                        hero.action = "moveTo ${action.x.toInt()},${action.y.toInt()}"
                }

                is WorldAction.Visit -> WorldInteraction.visit(requireNotNull(findHero(action.actor.id)))
                is WorldAction.Answer -> {
                    val revision = game.storyProgress.revision
                    if (action.cinematic) StoryRuntime.finishCinematic(
                        game,
                        game.currentPlayer,
                        action.sequence,
                        revision
                    )
                    else StoryRuntime.respond(
                        game,
                        game.currentPlayer,
                        action.sequence,
                        revision,
                        action.choice
                    )
                }
            }
        }

        override fun resumeAttack(owner: String) = StoryBattleEvents.resume(game, owner)

        /** Проверяет принадлежность города и применяет покупку без повторного входа в обработчик команд. */
        override fun purchase(action: WorldAction.Purchase): Boolean {
            val owner = game.currentPlayerCiv
            val city = owner.cities.firstOrNull { it.id == action.cityId } ?: return false
            if (city.ownerOrNull !== owner || city.turnAcquired != action.acquired ||
                    city.location.x != action.x.toFloat() || city.location.y != action.y.toFloat()
            ) return false
            val stat =
                    com.unciv.models.stats.Stat.values().firstOrNull { it.name == action.currency }
                        ?: return false
            val x = action.tileX
            val y = action.tileY
            val tile = if (x == null && y == null) null else {
                if (x == null || y == null || !game.tileMap.contains(x, y)) return false
                game.tileMap[x, y]
            }
            return city.cityConstructions.applyPurchase(
                action.construction,
                action.queuePosition,
                !owner.isPlayerCivilization() || game.simulateUntilWin,
                stat,
                tile,
                action.cost
            )
        }
    }

    /** Подписчик может синхронно вызвать другой адаптер этой же партии до записи результата. */
    private inline fun exclusive(operation: () -> WorldResult): WorldResult {
        if (!game.worldCommandRunning.compareAndSet(false, true)) return WorldResult.BLOCKED
        return try {
            operation()
        } finally {
            game.worldCommandRunning.set(false)
        }
    }

    /** Запоминает основателя и улучшение до возможного дипломатического подтверждения. */
    fun foundCity(hero: MapUnit): WorldCommand {
        require(hero.civInfo.gameInfo === game && hero.currentTile.tileMap === game.tileMap)
        return request(WorldAction.FoundCity(snapshot(hero), hero.currentTile.improvement))
    }

    /** Записывает принятые команды и отдельно сверяет попытки покупки, включая отказ размещения. */
    private fun submit(
        player: String,
        command: WorldCommand,
        operations: WorldCommandPort
    ): WorldResult = exclusive {
        val trace = game.simulationTrace
        val port = if (trace == null) operations else object : WorldCommandPort by operations {
            override fun applyAction(action: WorldAction) {
                trace.checkNext(command)
                operations.applyAction(action)
            }

            override fun purchase(action: WorldAction.Purchase): Boolean =
                    trace.purchase(command) { operations.purchase(action) }

            override fun record(command: WorldCommand) {
                operations.record(command)
                trace.record(command)
            }
        }
        game.simulationBudget?.execute(port, player, command)
            ?: WorldCommands(port).execute(player, command)
    }

    /** Вызывает обработчики интерфейса только для нового, проверенного основания города. */
    fun executeFounding(
        player: String, command: WorldCommand, beforeFounding: () -> Unit, afterFounding: () -> Unit
    ): WorldResult {
        require(command.action is WorldAction.FoundCity)
        val operations = Operations()
        var founded = false
        val result = submit(player, command, object : WorldCommandPort by operations {
            override fun applyAction(action: WorldAction) {
                beforeFounding()
                operations.applyAction(action)
                founded = true
            }
        })
        if (founded) afterFounding()
        return result
    }

    /** Фиксирует город, условия оплаты и выбранную клетку до подтверждения покупки. */
    fun purchase(
        city: com.unciv.logic.city.CityInfo, construction: String, queuePosition: Int,
        stat: com.unciv.models.stats.Stat, cost: Int, tile: TileInfo? = null
    ): WorldCommand {
        require(city.ownerOrNull?.gameInfo === game && (tile == null || tile.tileMap === game.tileMap))
        return request(
            WorldAction.Purchase(
                city.id,
                city.location.x.toInt(),
                city.location.y.toInt(),
                city.turnAcquired,
                construction,
                queuePosition,
                stat.name,
                cost,
                tile?.position?.x?.toInt(),
                tile?.position?.y?.toInt()
            )
        )
    }
}

/** Прибытие и явное посещение используют одно событие до очистки клетки и один разбор очереди. */
internal object WorldInteraction {
    fun visit(hero: MapUnit) {
        val game = hero.civInfo.gameInfo
        val tile = hero.currentTile
        val scenario = game.tileMap.story
        val story = scenario != null && com.unciv.logic.story.StoryMapEvents.isEligible(hero)
        if (story && (tile.improvement != null || tile.isCityCenter())) {
            val event = com.unciv.logic.story.StoryMapEvents.event(
                hero, com.unciv.pure.domain.story.StoryEventKind.ObjectVisited, tile
            )
            game.storyProgress = com.unciv.pure.application.story.ProcessStoryEvent.execute(
                requireNotNull(scenario), game.storyProgress, event
            )
        }
        hero.visitPlace(tile)
        if (story) StoryRuntime.drain(game)
    }
}
