package com.unciv.ui.newgamescreen

import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.WidgetGroup

/** Вписывает форму в ширину области прокрутки вместе с её отступами и областями нажатия. */
internal class NewGameColumn(private val form: Table) : WidgetGroup() {
    init {
        form.isTransform = true
        form.setOrigin(0f, 0f)
        form.top()
        addActor(form)
    }

    private val contentWidth get() = (width - 8f).coerceAtLeast(1f)
    private val formWidth get() = maxOf(form.prefWidth, contentWidth)
    private val formScale get() = contentWidth / formWidth

    override fun getPrefHeight(): Float = form.prefHeight * formScale + 8f

    override fun sizeChanged() {
        super.sizeChanged()
        // Ширина области становится известна при раскладке ScrollPane и определяет высоту прокрутки.
        invalidateHierarchy()
    }

    override fun layout() {
        val scale = formScale
        val formHeight = form.prefHeight
        form.setBounds(4f, height - 4f - formHeight * scale, formWidth, formHeight)
        form.setScale(scale)
        form.validate()
    }
}
