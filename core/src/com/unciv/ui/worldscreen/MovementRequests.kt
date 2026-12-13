package com.unciv.ui.worldscreen

/** Отслеживает один фоновый расчёт на экране. Все обращения выполняются в потоке интерфейса. */
class MovementRequests {
    /** Значения, от которых зависит применимость рассчитанного шага. */
    data class State(
        val turn: Int,
        val player: String,
        val heroId: Int,
        val x: Float,
        val y: Float,
        val movement: Float,
        val action: String?
    )

    /** Даже при совпадающих координатах каждый запуск имеет собственную идентичность. */
    class Request internal constructor(internal val state: State)

    private var active: Request? = null
    val pending get() = active != null

    fun begin(state: State): Request? {
        if (pending) return null
        return Request(state).also { active = it }
    }

    /** Ошибка расчёта или потеря допуска завершают только соответствующий запрос. */
    fun finish(request: Request, current: State?): Boolean {
        if (request !== active) return false
        active = null
        return current == request.state
    }

    fun cancel() {
        active = null
    }
}
