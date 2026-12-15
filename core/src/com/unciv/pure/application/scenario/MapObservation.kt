package com.unciv.pure.application.scenario

/** Разрешает дополнительный обзор только локальному игроку. Режим наблюдателя управляется отдельно. */
object MapObservation {
    fun enabled(requested: Boolean, online: Boolean, human: Boolean, spectator: Boolean): Boolean =
        requested && !online && human && !spectator
}
