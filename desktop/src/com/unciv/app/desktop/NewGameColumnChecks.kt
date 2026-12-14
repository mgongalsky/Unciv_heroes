package com.unciv.app.desktop

import com.badlogic.gdx.Input
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox
import com.unciv.models.metadata.GameSetupInfo
import com.unciv.ui.newgamescreen.GameOptionsTable
import com.unciv.ui.newgamescreen.MapOptionsTable
import com.unciv.ui.newgamescreen.NewGameScreen
import com.unciv.ui.newgamescreen.PlayerPickerTable
import com.unciv.ui.utils.UncivSlider

/** Проверяет границы трёх колонок и нажатие на плюс внутри масштабированной формы. */
internal object NewGameColumnChecks {
    fun verify() {
        val screen = NewGameScreen(GameSetupInfo())
        try {
            val stage = screen.stage
            stage.draw()
            fun descendants(actor: Actor): Sequence<Actor> = sequence {
                yield(actor)
                if (actor is Group) for (child in actor.children) yieldAll(descendants(child))
            }
            val actors = descendants(stage.root).toList()
            val game = actors.filterIsInstance<GameOptionsTable>().single()
            val map = actors.filterIsInstance<MapOptionsTable>().single()
            val players = actors.filterIsInstance<PlayerPickerTable>().single()
            fun paneOf(actor: Actor) = generateSequence(actor.parent) { it.parent }.filterIsInstance<ScrollPane>().first()
            fun left(actor: Actor) = actor.localToStageCoordinates(Vector2()).x
            fun right(actor: Actor) = actor.localToStageCoordinates(Vector2(actor.width, 0f)).x
            val first = paneOf(game)
            val second = paneOf(map)
            check(right(first) <= left(second) + 1f && right(second) <= left(players) + 1f)
            for (form in listOf(game, map)) {
                val pane = paneOf(form)
                val fields = descendants(form).filterIsInstance<SelectBox<*>>().toList()
                check(fields.isNotEmpty())
                for (field in fields) check(left(field) >= left(pane) && right(field) <= right(pane) + 1f)
            }
            val slider = descendants(game).filterIsInstance<UncivSlider>().first { !it.isDisabled && it.value < it.maxValue }
            val plus = slider.cells.peek().actor
            val position = plus.localToAscendantCoordinates(first.actor, Vector2())
            first.scrollTo(position.x, position.y, plus.width, plus.height)
            first.updateVisualScroll()
            stage.draw()
            val point = plus.localToStageCoordinates(Vector2(plus.width / 2f, plus.height / 2f))
            val hit = stage.hit(point.x, point.y, true)
            check(hit === plus || hit?.isDescendantOf(plus) == true)
            val before = slider.value
            stage.stageToScreenCoordinates(point)
            stage.touchDown(point.x.toInt(), point.y.toInt(), 0, Input.Buttons.LEFT)
            stage.touchUp(point.x.toInt(), point.y.toInt(), 0, Input.Buttons.LEFT)
            check(slider.value > before)
        } finally {
            screen.dispose()
        }
    }
}
