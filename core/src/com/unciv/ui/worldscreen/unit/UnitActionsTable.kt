package com.unciv.ui.worldscreen.unit

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.UncivGame
import com.unciv.logic.map.MapUnit
import com.unciv.models.UnitAction
import com.unciv.models.translations.tr
import com.unciv.ui.images.IconTextButton
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.KeyCharAndCode
import com.unciv.ui.utils.UncivTooltip.Companion.addTooltip
import com.unciv.ui.utils.extensions.disable
import com.unciv.ui.utils.extensions.keyShortcuts
import com.unciv.ui.utils.extensions.onActivation
import com.unciv.ui.worldscreen.WorldScreen
import com.unciv.ui.worldscreen.commandPanelWidth
import com.unciv.ui.worldscreen.worldParchment

class UnitActionsTable(val worldScreen: WorldScreen) : Table() {
    private companion object {
        const val buttonSize = 26f
        const val cellPadding = 1f
    }

    fun update(unit: MapUnit?) {
        clear()
        background = null
        if (unit == null || !worldScreen.canChangeState) return
        val compact = worldScreen.game.settings.skin == "Minimal"
        val columns = if (compact) {
            background = worldParchment()
            val availableWidth = worldScreen.commandPanelWidth() - 22f
            (availableWidth / (buttonSize + 2f * cellPadding)).toInt().coerceAtLeast(1)
        } else 1
        for ((index, action) in UnitActions.getUnitActions(unit, worldScreen).withIndex()) {
            val button = getUnitActionButton(unit, action, compact)
            if (compact) add(button).size(buttonSize).pad(cellPadding)
            else add(button).left().padBottom(2f)
            if ((index + 1) % columns == 0) row()
        }
        pack()
    }

    private fun getUnitActionButton(unit: MapUnit, unitAction: UnitAction, compact: Boolean): Button {
        val icon = unitAction.getIcon()
        val key = if (KeyCharAndCode.keyboardAvailable) unitAction.type.key else KeyCharAndCode.UNKNOWN
        val actionButton = if (compact) {
            val fill = when {
                unitAction.action == null -> "D9D3BE"
                unitAction.isCurrentAction -> "476A80"
                else -> "EFE2C2"
            }
            val surface = BaseScreen.skinStrings.getUiBackground("WorldScreen/OrderCell", tintColor = Color.valueOf(fill))
            Button(Button.ButtonStyle(surface, surface, surface).apply {
                disabled = surface
                pressedOffsetY = -1f
            }).apply {
                pad(0f)
                add(icon).size(20f)
                val title = unitAction.title.tr()
                addTooltip(if (key == KeyCharAndCode.UNKNOWN) title else "$title (${key.toString().tr()})", size = 20f, always = true)
            }
        } else {
            val fontColor = if (unitAction.isCurrentAction) Color.YELLOW else Color.WHITE
            IconTextButton(unitAction.title, icon, fontColor = fontColor).apply {
                addTooltip(key)
                pack()
            }
        }
        if (unitAction.action == null) {
            actionButton.disable()
        } else {
            actionButton.onActivation(unitAction.uncivSound) {
                unitAction.action.invoke()
                UncivGame.Current.worldScreen!!.shouldUpdate = true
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
