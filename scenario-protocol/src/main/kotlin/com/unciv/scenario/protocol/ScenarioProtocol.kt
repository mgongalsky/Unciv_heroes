package com.unciv.scenario.protocol

/** Версия сообщений сценария независима от формата сохранений и журнала симуляции. */
object ScenarioProtocol {
    const val VERSION = 1
}

/** Координаты клетки мировой карты. */
data class ScenarioPoint(val x: Int, val y: Int)

/** Клиент сообщает намерение. Владельца и исходное состояние объектов определяет сервер. */
sealed class ScenarioAction {
    /** Закончить ход и выполнить действия следующих участников ИИ. */
    object EndTurn : ScenarioAction()
    /** Проложить маршрут героя до выбранной клетки. */
    data class Move(val actorId: Int, val target: ScenarioPoint) : ScenarioAction()
    /** Посетить объект на текущей клетке. */
    data class Visit(val actorId: Int) : ScenarioAction()
    /** Основать город на месте после подтверждения игроком. */
    data class FoundCity(val actorId: Int) : ScenarioAction()
    /** Ответ относится к конкретному эффекту сюжетной очереди. */
    data class Answer(val sequence: Long, val choice: String?, val cinematic: Boolean) : ScenarioAction()
    /** Цена и позиция очереди фиксируются при подтверждении покупки. */
    data class Purchase(
        val cityId: String, val construction: String, val queuePosition: Int,
        val currency: String, val cost: Int, val tile: ScenarioPoint? = null
    ) : ScenarioAction()

    /** Атака с текущей клетки героя по видимой соседней цели. */
    data class Attack(val actorId: Int, val target: ScenarioPoint) : ScenarioAction()

    /** Выбор из предложенных действий привязан к ревизии комнаты и текущему отряду. */
    data class Tactic(val troopId: Int, val option: Int) : ScenarioAction()
}

/** Номер запроса относится к одной стороне внутри комнаты. */
data class ScenarioRequest(
    val version: Int, val sequence: Long, val expectedRevision: Long, val action: ScenarioAction
)

/** Причины отказа не раскрывают состояние скрытых объектов мира. */
enum class ScenarioRejection {
    VERSION, INVALID_SEQUENCE, OUT_OF_ORDER, CONFLICT, SPECTATOR, STALE, NOT_YOUR_TURN, INVALID_ACTION
}

/** Квитанция не содержит данных карты. После повтора клиент запрашивает свежий снимок отдельно. */
data class ScenarioReply(val sequence: Long, val revision: Long, val rejection: ScenarioRejection? = null)

/** Позиция клиента после подключения, включая его последнюю обработанную команду. */
data class ScenarioCursor(val revision: Long, val lastReply: ScenarioReply?)
