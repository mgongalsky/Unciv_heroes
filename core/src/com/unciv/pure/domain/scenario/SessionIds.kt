package com.unciv.pure.domain.scenario

/**
 * Номера принадлежат одной партии. Храним последний выданный ID даже после гибели объекта.
 * Для старого сохранения без счётчиков восстанавливаем границы по сохранившимся ссылкам.
 */
class SessionIds(lastUnit: Int = 0, lastTroop: Int = 0) {
    var lastUnit = lastUnit
        private set
    var lastTroop = lastTroop
        private set

    fun nextUnit(): Int {
        check(lastUnit in 0 until Int.MAX_VALUE) { "Unit ID range exhausted" }
        return ++lastUnit
    }

    fun nextTroop(): Int {
        check(lastTroop in 0 until Int.MAX_VALUE) { "Troop ID range exhausted" }
        return ++lastTroop
    }

    fun reserveUnit(id: Int) {
        lastUnit = maxOf(lastUnit, id)
    }

    fun reserveTroop(id: Int) {
        lastTroop = maxOf(lastTroop, id)
    }

    fun copy() = SessionIds(lastUnit, lastTroop)
}
