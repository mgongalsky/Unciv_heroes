package com.unciv.ui.worldscreen.status

import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.utils.Disposable

/** Основная команда занимает свободную ширину строки после сетевого индикатора. */
class StatusButtons(
    nextTurnButton: NextTurnButton,
    multiplayerStatusButton: MultiplayerStatusButton? = null
) : Table(), Disposable {
    private val networkCell = add(multiplayerStatusButton)
        .padRight(if (multiplayerStatusButton == null) 0f else 10f)

    var multiplayerStatusButton: MultiplayerStatusButton? = multiplayerStatusButton
        set(button) {
            field = button
            networkCell.setActor(button).padRight(if (button == null) 0f else 10f)
            invalidateHierarchy()
        }

    init {
        add(nextTurnButton).minWidth(0f).growX()
    }

    override fun dispose() {
        multiplayerStatusButton?.dispose()
    }
}
