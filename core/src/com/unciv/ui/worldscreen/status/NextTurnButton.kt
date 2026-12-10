package com.unciv.ui.worldscreen.status

import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.Color
import com.unciv.models.translations.tr
import com.unciv.ui.images.IconTextButton
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.utils.KeyCharAndCode
import com.unciv.ui.utils.KeyShortcut
import com.unciv.ui.utils.extensions.isEnabled
import com.unciv.ui.utils.extensions.keyShortcuts
import com.unciv.ui.utils.extensions.onActivation
import com.unciv.ui.utils.extensions.setSize
import com.unciv.ui.utils.extensions.setFontSize

class NextTurnButton(
) : IconTextButton("", null, 30) {
    private var nextTurnAction = NextTurnAction("", Color.BLACK) {}

    init {
//         label.setFontSize(30)
        labelCell.pad(10f)
        onActivation { nextTurnAction.action() }
        keyShortcuts.add(Input.Keys.SPACE)
        keyShortcuts.add('n')
        // Let unit actions override this for command "Wait".
        keyShortcuts.add(KeyShortcut(KeyCharAndCode('z'), -100))
    }

    fun update(isSomethingOpen: Boolean,
               isPlayersTurn: Boolean,
               waitingForAutosave: Boolean,
               isNextTurnUpdateRunning: Boolean,
               nextTurnAction: NextTurnAction? = null) {
        if (nextTurnAction != null) {
            this.nextTurnAction = nextTurnAction
            label.setText(nextTurnAction.text.tr())
            label.color = nextTurnAction.color
            if (nextTurnAction.icon != null && ImageGetter.imageExists(nextTurnAction.icon))
                iconCell.setActor(ImageGetter.getImage(nextTurnAction.icon).apply { setSize(30f) })
            else
                iconCell.clearActor()
            pack()
        }

        isEnabled = !isSomethingOpen && isPlayersTurn && !waitingForAutosave && !isNextTurnUpdateRunning
    }

}

/** Подпись занимает свободную ширину строки после размещения значка. */
internal fun IconTextButton.fitCommandDock(available: Float) {
    val up = com.unciv.ui.worldscreen.WorldDockArt.action(false)
    if (style.up !== up) {
        style = com.badlogic.gdx.scenes.scene2d.ui.Button.ButtonStyle(style).apply {
            this.up = up
            over = up
            down = up
            checked = up
            disabled = com.unciv.ui.worldscreen.WorldDockArt.action(true)
            pressedOffsetY = -2f
        }
    }
    val hasIcon = iconCell.hasActor()
    pad(3f, if (hasIcon) 12f else 6f, 3f, 6f)
    label.setFontSize(16)
    label.color = Color.valueOf("FFF0CB")
    label.wrap = false
    label.setEllipsis(true)
    label.setAlignment(com.badlogic.gdx.utils.Align.center)
    val iconWidth = if (hasIcon) 18f else 0f
    val gap = if (hasIcon) 3f else 0f
    iconCell.size(iconWidth).padRight(gap)
    labelCell.pad(0f).minWidth(0f).prefWidth((available - padLeft - padRight - iconWidth - gap).coerceAtLeast(0f)).growX()
    pack()
}

class NextTurnAction(val text: String, val color: Color, val icon: String? = null, val action: () -> Unit)
