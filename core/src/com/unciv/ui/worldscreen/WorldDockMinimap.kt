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
        val innerWidth = (width - 2f).coerceAtLeast(0f)
        val innerHeight = (height - 2f).coerceAtLeast(0f)
        field.setBounds(1f, 1f, innerWidth, innerHeight)
        holder.pack()
        if (holder.width <= 0f || holder.height <= 0f) return
        val scale =
                minOf(innerWidth / holder.width, innerHeight / holder.height).coerceAtLeast(0.001f)
        holder.setScale(scale)
        holder.setPosition(
            (width - holder.width * scale) / 2f,
            (height - holder.height * scale) / 2f
        )
    }

    /** Высота обзора при заданной ширине с учётом переключателей и тонкой каймы. */
    fun heightForWidth(available: Float): Float {
        val inset = 2f
        return inset + (available - inset).coerceAtLeast(0f) * holder.prefHeight / holder.prefWidth.coerceAtLeast(
            1f
        )
    }
}
