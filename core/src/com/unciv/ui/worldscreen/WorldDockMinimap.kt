package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.WidgetGroup
import com.unciv.ui.images.ImageGetter

/** Квадратная область обзора с тонкой каймой. Масштаб преобразует также координаты ввода карты. */
internal class WorldDockMinimap(private val holder: Table) : WidgetGroup() {
    private val rim = ImageGetter.getWhiteDot().apply {
        color = Color.valueOf("B69959")
        touchable = Touchable.disabled
    }
    private val field = ImageGetter.getWhiteDot().apply {
        color = Color.valueOf("344638")
        touchable = Touchable.disabled
    }

    init {
        addActor(rim)
        addActor(field)
        holder.isTransform = true
        holder.setOrigin(0f, 0f)
        addActor(holder)
    }

    override fun layout() {
        rim.setBounds(0f, 0f, width, height)
        field.setBounds(1f, 1f, (width - 2f).coerceAtLeast(0f), (height - 2f).coerceAtLeast(0f))
        holder.pack()
        if (holder.width <= 0f || holder.height <= 0f) return
        val scale = minOf((width - 6f) / holder.width, (height - 6f) / holder.height).coerceAtLeast(0.001f)
        holder.setScale(scale)
        holder.setPosition((width - holder.width * scale) / 2f, (height - holder.height * scale) / 2f)
    }
}
