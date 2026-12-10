package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener
import com.unciv.logic.map.MapUnit
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.utils.UnitGroup
import com.unciv.ui.utils.extensions.toLabel

/** Постоянная область нажатия сохраняет двойной клик при обновлении выбранного героя. */
internal class WorldHeroSelector(
    private val inspect: (MapUnit) -> Unit,
    private val openProfile: (MapUnit) -> Unit
) : Table() {
    private var displayed: MapUnit? = null
    private val listener = object : ClickListener() {
        override fun clicked(event: InputEvent, x: Float, y: Float) {
            val hero = displayed ?: return
            if (tapCount == 2) openProfile(hero) else inspect(hero)
        }
    }

    init {
        name = "worldHeroSelector"
        touchable = Touchable.enabled
        background = worldParchment()
        pad(4f)
        left()
        addListener(listener)
    }

    fun update(unit: MapUnit?, width: Float) {
        if (displayed !== unit) listener.tapCount = 0
        displayed = unit
        clearChildren()
        isVisible = unit != null
        if (unit == null) return
        add(UnitGroup(unit, 32f)).size(35f).padRight(4f)
        val details = Table().apply {
            left()
            add(unit.displayName().toLabel(Color.valueOf("405F69"), 17).apply { wrap = true })
                .colspan(2).growX().left().row()
            add(ImageGetter.getStatIcon("Movement")).size(14f).padRight(3f)
            add(unit.getMovementString().toLabel(Color.valueOf("625B45"), 13)).left().expandX()
        }
        add(details).width((width - 52f).coerceAtLeast(1f)).left()
    }
}
