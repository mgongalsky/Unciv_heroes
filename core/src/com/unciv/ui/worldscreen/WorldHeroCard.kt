package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.map.MapUnit
import com.unciv.ui.heroscreen.HeroOverviewScreen
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.UnitGroup
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.toLabel

/** Походная карточка показывает сведения выбранного юнита и все слоты его армии. */
internal class WorldHeroCard(private val screen: WorldScreen) : Table() {
    private val ink = Color.valueOf("405F69")
    private val muted = Color.valueOf("625B45")
    private val drawings = setOf("worker", "settler", "scout", "warrior", "peasant")

    fun update(unit: MapUnit?, availableWidth: Float) {
        clearChildren()
        isVisible = unit != null
        if (unit == null) return
        background = worldParchment()
        pad(4f)
        val inside = (availableWidth - 8f).coerceAtLeast(40f)
        val heading = Table().apply {
            touchable = Touchable.enabled
            add(UnitGroup(unit, 32f)).size(35f).padRight(4f)
            val description = Table().apply {
                add(unit.displayName().toLabel(ink, 17).apply { wrap = true }).growX().left().row()
                val movement = Table().apply {
                    add(ImageGetter.getStatIcon("Movement")).size(14f).padRight(3f)
                    add(unit.getMovementString().toLabel(muted, 13))
                }
                add(movement).left()
            }
            add(description).width((inside - 54f).coerceAtLeast(12f)).left()
            add("›".toLabel(muted, 18))
            onClick {
                if (screen.canChangeState && screen.bottomUnitTable.selectedUnit === unit)
                    screen.game.pushScreen(HeroOverviewScreen(unit))
            }
        }
        add(heading).width(inside).row()
        val stats = Table().apply {
            add(ImageGetter.getStatIcon("Strength")).size(16f)
            add(unit.heroAttackSkill.toString().toLabel(ink, 15)).padRight(12f)
            add("Defense".toLabel(muted, 13)).padRight(3f)
            add(unit.heroDefenseSkill.toString().toLabel(ink, 15))
        }
        add(stats).left().pad(3f).row()
        val slots = unit.army.getAllTroops()
        if (slots.isEmpty()) return
        val columns = minOf(slots.size, 7)
        val size = minOf(38f, inside / columns)
        val army = Table()
        for ((index, troop) in slots.withIndex()) {
            val slot = Table().apply {
                background = BaseScreen.skinStrings.getUiBackground("WorldScreen/ArmySlot", tintColor = Color.valueOf("DFD3B1"))
                if (troop == null) add("–".toLabel(muted, 13))
                else {
                    val id = troop.unitName.lowercase(java.util.Locale.ROOT)
                    val art = if (id in drawings) WorldDockArt.image("item-$id") else ImageGetter.getPortraitImage(troop.unitName, size * 0.70f)
                    add(art).size(size * 0.70f).row()
                    add(troop.amount.toString().toLabel(ink, 12))
                    touchable = Touchable.enabled
                    onClick { com.unciv.ui.army.UnitInfoPopup(screen, troop).open() }
                }
            }
            army.add(slot).width((size - 1f).coerceAtLeast(1f)).height(size + 8f).padRight(1f)
            if ((index + 1) % columns == 0) army.row()
        }
        add(army).left()
    }
}
