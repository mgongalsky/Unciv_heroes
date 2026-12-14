package com.unciv.pure.application.scenario

/** Состояние при выдаче команды. Ревизия карты и ревизия сюжетной очереди независимы. */
data class WorldStamp(
    val gameId: String = "",
    val player: String = "",
    val round: Int = 0,
    val phase: TurnPhase = TurnPhase.READY,
    val revision: Long = 0,
    val storyRevision: Long = 0
)

/** Данные героя до расчёта пути. Позиция сама по себе не различает двух героев. */
data class WorldActor(
    val id: Int = 0, val owner: String = "", val x: Float = 0f, val y: Float = 0f,
    val movement: Float = 0f, val action: String? = null
)

/** Команды хранят только значения. Номер запроса уникален внутри партии. */
sealed class WorldAction {
    /** Способ движения входит в идентичность запроса вместе с героем и конечной целью. */
    data class Move(
        val actor: WorldActor = WorldActor(), val x: Float = 0f, val y: Float = 0f,
        val intent: MoveIntent = MoveIntent.ROUTE
    ) : WorldAction()

    /** Посещение объекта на клетке героя требует повторной проверки самого объекта. */
    data class Visit(val actor: WorldActor = WorldActor(), val improvement: String = "") : WorldAction()

    /** Номер эффекта отличает последовательные сцены одного участника. */
    data class Answer(val sequence: Long = 0, val choice: String? = null, val cinematic: Boolean = false) : WorldAction()

    /** Основание на текущей клетке героя с проверкой улучшения, видимого при выдаче команды. */
    data class FoundCity(val actor: WorldActor = WorldActor(), val improvement: String? = null) :
        WorldAction()

    /** Покупка по согласованной цене. Координаты улучшения задаются только парой. */
    data class Purchase(
        val cityId: String = "",
        val x: Int = 0,
        val y: Int = 0,
        val acquired: Int = 0,
        val construction: String = "",
        val queuePosition: Int = -1,
        val currency: String = "",
        val cost: Int = 0,
        val tileX: Int? = null,
        val tileY: Int? = null
    ) : WorldAction()
}

/** Идентичность запроса включает все исходные данные, в том числе цель. */
data class WorldCommand(
    val number: Long = 0,
    val stamp: WorldStamp = WorldStamp(),
    val action: WorldAction = WorldAction.Move()
)

/** Принятая команда и причины отказа до применения игровых эффектов. */
enum class WorldResult { APPLIED, STALE, FORBIDDEN, BLOCKED, INVALID }

/** Доступ к состоянию одной партии. Проверки не изменяют мир и не расходуют случайность. */
interface WorldCommandPort {
    val stamp: WorldStamp
    val mapBlocked: Boolean
    val decisionOwner: String?
    val decisionSequence: Long?
    val pendingAttackOwner: String?
    fun actor(id: Int): WorldActor?
    fun accepted(number: Long): WorldCommand?
    fun canApply(action: WorldAction): Boolean
    fun applyAction(action: WorldAction)
    fun resumeAttack(owner: String)
    fun record(command: WorldCommand)

    /** Отказ размещения не создаёт принятую команду. */
    fun purchase(action: WorldAction.Purchase): Boolean = false
}

/** Последовательно исполняет команды. Участника устанавливает вызывающий адаптер до проверки запроса. */
class WorldCommands(private val world: WorldCommandPort) {
    fun execute(player: String, command: WorldCommand): WorldResult {
        val current = world.stamp
        if (player.isBlank() || player != command.stamp.player) return WorldResult.FORBIDDEN
        if (current.gameId != command.stamp.gameId) return WorldResult.STALE
        if (command.number <= 0) return WorldResult.INVALID
        val previous = world.accepted(command.number)
        if (previous != null) return if (previous == command) WorldResult.APPLIED else WorldResult.STALE
        if (current.player != player) return WorldResult.FORBIDDEN
        if (current != command.stamp || current.revision == Long.MAX_VALUE || command.number != current.revision + 1)
            return WorldResult.STALE
        if (current.phase != TurnPhase.ACTIVE) return WorldResult.BLOCKED
        val action = command.action
        if (action !is WorldAction.Answer && (world.mapBlocked || world.pendingAttackOwner != null)) return WorldResult.BLOCKED
        val expected = when (action) {
            is WorldAction.Move -> action.actor
            is WorldAction.Visit -> action.actor
            is WorldAction.FoundCity -> action.actor
            is WorldAction.Purchase -> {
                if (action.cityId.isBlank() || action.construction.isBlank() || action.currency.isBlank() ||
                        action.cost < 0 || action.queuePosition < -1 || (action.tileX == null) != (action.tileY == null)
                )
                    return WorldResult.INVALID
                if (!world.purchase(action)) return WorldResult.INVALID
                world.record(command)
                return WorldResult.APPLIED
            }

            is WorldAction.Answer -> {
                if (world.decisionSequence != action.sequence) return WorldResult.STALE
                if (world.decisionOwner != player) return WorldResult.FORBIDDEN
                if (action.cinematic && action.choice != null) return WorldResult.INVALID
                null
            }
        }
        if (expected != null) {
            if (expected.owner != player) return WorldResult.FORBIDDEN
            if (world.actor(expected.id) != expected) return WorldResult.STALE
            if ((action is WorldAction.Move || action is WorldAction.FoundCity) &&
                    (expected.movement <= 0f || !expected.movement.isFinite())
            ) return WorldResult.INVALID
            if (action is WorldAction.Move && (!action.x.isFinite() || !action.y.isFinite())) return WorldResult.INVALID
            if (action is WorldAction.Visit && action.improvement.isBlank()) return WorldResult.INVALID
        }
        if (!world.canApply(action)) return WorldResult.INVALID
        world.applyAction(action)
        world.record(command)
        if (action is WorldAction.Answer) resumePending(player)
        return WorldResult.APPLIED
    }

    /** После загрузки между ответом и продолжением остаётся только сохранённое ожидание атаки. */
    fun resumePending(player: String) {
        if (world.stamp.player == player && world.pendingAttackOwner == player && world.decisionSequence == null)
            world.resumeAttack(player)
    }
}

/** Маршрут сохраняет дальнюю цель, приближение действует один ход, точный шаг требует достижимой клетки. */
enum class MoveIntent { ROUTE, APPROACH, STEP }
