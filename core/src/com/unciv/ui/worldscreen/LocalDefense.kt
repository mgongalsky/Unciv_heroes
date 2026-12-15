package com.unciv.ui.worldscreen

import com.badlogic.gdx.Gdx
import com.unciv.logic.GameInfo
import com.unciv.logic.battle.ICombatant
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.ui.battlescreen.BattleScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking

/** Передаёт копию мира экрану боя на время защиты. Ожидает только поток расчёта хода. */
class LocalDefense(
    private val post: (() -> Unit) -> Unit,
    private val open: (MapUnitCombatant, ICombatant, (Boolean) -> Unit) -> Unit
) {
    private val lifetime = Job()

    /** Обработчик принадлежит одному расчёту и снимается до публикации копии мира. */
    fun <T> duringTurn(world: GameInfo, calculate: () -> T): T {
        if (world.gameParameters.isOnlineMultiplayer || world.simulateUntilWin) return calculate()
        check(world.localDefenseHandler == null)
        world.localDefenseHandler = ::defend
        return try {
            calculate()
        } finally {
            world.localDefenseHandler = null
        }
    }

    /** Каждый бой получает отдельный сигнал. Запоздалое закрытие не продолжит следующий бой. */
    private fun defend(attacker: MapUnitCombatant, defender: ICombatant) {
        val closed = CompletableDeferred<Boolean>(lifetime)
        try {
            post {
                if (!closed.isActive) return@post
                try {
                    open(attacker, defender) { applied -> closed.complete(applied) }
                } catch (failure: Throwable) {
                    closed.completeExceptionally(failure)
                }
            }
            // Синхронный стек автоматизации сохраняет текущего героя и уже выполненные действия.
            if (!runBlocking { closed.await() }) throw CancellationException("Defense screen detached")
        } finally {
            closed.cancel()
        }
    }

    /** При выгрузке мира освобождаем и уже открытый бой, и запрос, ожидающий первого кадра. */
    fun dispose() = lifetime.cancel()

    companion object {
        /** Создание Scene2D и проверка актуальности мира выполняются в одном кадре GL. */
        internal fun forScreen(world: WorldScreen) = LocalDefense(
            post = { action -> Gdx.app.postRunnable { action() } },
            open = { attacker, defender, closed ->
                val game = com.unciv.UncivGame.Current
                if (game.gameInfo !== world.gameInfo || game.worldScreen !== world || world !in game.screenStack) {
                    closed(false)
                } else {
                    val screen = BattleScreen.fromCombatants(attacker, defender)
                    screen.onLocalDefenseClosed = closed
                    game.pushScreen(screen)
                }
            }
        )
    }
}
