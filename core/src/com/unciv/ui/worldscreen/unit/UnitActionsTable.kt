package com.unciv.ui.worldscreen.unit

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.UncivGame
import com.unciv.logic.map.MapUnit
import com.unciv.models.UnitAction
import com.unciv.ui.images.IconTextButton
import com.unciv.ui.utils.KeyCharAndCode
import com.unciv.ui.utils.UncivTooltip.Companion.addTooltip
import com.unciv.ui.utils.extensions.disable
import com.unciv.ui.utils.extensions.keyShortcuts
import com.unciv.ui.utils.extensions.onActivation
import com.unciv.ui.worldscreen.WorldScreen
import com.unciv.ui.worldscreen.commandPanelWidth
import com.unciv.ui.utils.extensions.setFontSize

class UnitActionsTable(val worldScreen: WorldScreen) : Table() {

    fun update(unit: MapUnit?) {
        clear()
        background = null
        if (unit == null || !worldScreen.canChangeState) return
        val compact = worldScreen.game.settings.skin == "Minimal"
        val columns = 3
        val slotWidth = ((worldScreen.commandPanelWidth() - 22f) / columns).coerceAtLeast(32f)
        if (compact) background = com.unciv.ui.worldscreen.worldParchment()
        for ((index, action) in UnitActions.getUnitActions(unit, worldScreen).withIndex()) {
            val button = getUnitActionButton(unit, action)
            if (compact && button is IconTextButton) {
                val active = action.isCurrentAction
                val available = action.action != null
                val fill = when {
                    !available -> "D9D3BE"
                    active -> "476A80"
                    else -> "EFE2C2"
                }
                val surface = com.unciv.ui.utils.BaseScreen.skinStrings.getUiBackground(
                    "WorldScreen/OrderCell",
                    tintColor = Color.valueOf(fill)
                )
                button.style = Button.ButtonStyle(button.style).apply {
                    up = surface
                    down = surface
                    over = surface
                    checked = surface
                    disabled = surface
                    pressedOffsetY = -1f
                }
                button.clearChildren()
                button.pad(3f)
                button.label.setFontSize(13)
                button.label.wrap = true
                button.label.setAlignment(com.badlogic.gdx.utils.Align.center)
                button.label.color =
                        Color.valueOf(if (active && available) "FFF0CA" else if (available) "405E61" else "746F61")
                button.icon?.let { button.add(it).size(18f).row() }
                button.add(button.label).width(slotWidth - 8f)
                add(button).width(slotWidth).minHeight(39f).fillY().pad(1f)
                if ((index + 1) % columns == 0) row()
            } else add(button).left().padBottom(2f).row()
        }
        pack()
    }


    private fun getUnitActionButton(unit: MapUnit, unitAction: UnitAction): Button {
        val icon = unitAction.getIcon()
        // If peripheral keyboard not detected, hotkeys will not be displayed
        val key = if (KeyCharAndCode.keyboardAvailable) unitAction.type.key else KeyCharAndCode.UNKNOWN

        val fontColor = if (unitAction.isCurrentAction) Color.YELLOW else Color.WHITE
        val actionButton = IconTextButton(unitAction.title, icon, fontColor = fontColor)
        actionButton.addTooltip(key)
        actionButton.pack()
        if (unitAction.action == null) {
            actionButton.disable()
        } else {
            actionButton.onActivation(unitAction.uncivSound) {
                unitAction.action.invoke()
                UncivGame.Current.worldScreen!!.shouldUpdate = true
                // We keep the unit action/selection overlay from the previous unit open even when already selecting another unit
                // so you need less clicks/touches to do things, but once we do an action with the new unit, we want to close this
                // overlay, since the user definitely wants to interact with the new unit.
                worldScreen.mapHolder.removeUnitActionOverlay()
                if (UncivGame.Current.settings.autoUnitCycle
                        && (unitAction.type.isSkippingToNextUnit || unit.currentMovement == 0f)) {
                    worldScreen.switchToNextUnit()
                }
            }
            actionButton.keyShortcuts.add(key)
        }

        return actionButton
    }
}
