package com.unciv.ui.utils

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.NinePatch
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.Skin
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable

/** Общие ресурсы Royal Parchment; текстура принадлежит переданному Skin. */
object RoyalUi {
    const val assetRoot = "UI_bundles/Heroic-Civs-Royal-UI-Bundle/Heroic-Civs-Royal-UI-Bundle/assets/"

    fun installButtons(skin: Skin) {
        val normal = actionBackground(skin, false)
        val inactive = actionBackground(skin, true)
        val hover = normal.tint(Color.valueOf("FFF1CE"))
        val pressed = normal.tint(Color.valueOf("BAC4D3"))
        val cream = Color.valueOf("FFF0CB")
        fun applyStates(style: Button.ButtonStyle, disabledStyle: Boolean = false) = with(style) {
            up = if (disabledStyle) inactive else normal
            over = if (disabledStyle) inactive else hover
            down = if (disabledStyle) inactive else pressed
            checked = down
            checkedOver = over
            disabled = inactive
        }
        applyStates(skin.get(Button.ButtonStyle::class.java))
        for (name in listOf("default", "positive", "negative", "disabled", "fantasy")) {
            if (!skin.has(name, TextButton.TextButtonStyle::class.java)) continue
            val style = skin.get(name, TextButton.TextButtonStyle::class.java)
            applyStates(style, name == "disabled")
            val ink = when (name) {
                "positive" -> Color.valueOf("DAF1BA")
                "negative" -> Color.valueOf("FFC5AC")
                else -> cream
            }
            style.fontColor = ink
            style.overFontColor = ink
            style.downFontColor = ink
            style.checkedFontColor = ink
            style.disabledFontColor = Color(cream).apply { a = 0.65f }
        }
    }

    /** Подключает две гарнитуры, сохраняя пользовательский шрифт и значки NativeBitmapFontData. */
    fun installTypography(skin: Skin) {
        val game = com.unciv.UncivGame.Current
        if (game.settings.fontFamily != Fonts.DEFAULT_FONT_FAMILY) return
        val platform = game.fontImplementation ?: return
        fun loadFont(name: String, family: String): com.badlogic.gdx.graphics.g2d.BitmapFont {
            if (skin.has(name, com.badlogic.gdx.graphics.g2d.BitmapFont::class.java))
                return skin.get(name, com.badlogic.gdx.graphics.g2d.BitmapFont::class.java)
            val data =
                NativeBitmapFontData(platform.withBundledFont(assetRoot + "fonts/$family/font.ttf"))
            return NativeBitmapFont(data).also {
                it.data.setScale(com.unciv.Constants.defaultFontSize / Fonts.ORIGINAL_FONT_SIZE)
                skin.add(name, it, com.badlogic.gdx.graphics.g2d.BitmapFont::class.java)
            }
        }

        val body = loadFont("royal-body", "ebgaramond")
        val display = loadFont("royal-display", "berkshireswash")
        // Расширения Label.setFontSize используют этот же основной шрифт.
        Fonts.font = body
        skin.get(com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle::class.java).font = body
        skin.get(com.badlogic.gdx.scenes.scene2d.ui.CheckBox.CheckBoxStyle::class.java).font = body
        skin.get(com.badlogic.gdx.scenes.scene2d.ui.TextField.TextFieldStyle::class.java).font =
            body
        skin.get(com.badlogic.gdx.scenes.scene2d.ui.List.ListStyle::class.java).font = body
        skin.get(com.badlogic.gdx.scenes.scene2d.ui.SelectBox.SelectBoxStyle::class.java).apply {
            font = body
            listStyle.font = body
        }
        for (name in listOf("default", "positive", "negative", "disabled", "fantasy")) {
            if (skin.has(name, TextButton.TextButtonStyle::class.java))
                skin.get(name, TextButton.TextButtonStyle::class.java).font = display
        }
        if (skin.has("default", com.badlogic.gdx.scenes.scene2d.ui.Window.WindowStyle::class.java))
            skin.get(com.badlogic.gdx.scenes.scene2d.ui.Window.WindowStyle::class.java).titleFont =
                display
        if (skin.has(
                "fantasyLabel",
                com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle::class.java
            )
        )
            skin.get(
                "fantasyLabel",
                com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle::class.java
            ).font = display
    }

    /** Меняет только индикаторы: подписи и локальные смысловые стили сохраняются. */
    fun installCheckBoxes(skin: Skin) {
        val style = skin.get(com.badlogic.gdx.scenes.scene2d.ui.CheckBox.CheckBoxStyle::class.java)
        val size = maxOf(
            16f, style.checkboxOff.minWidth, style.checkboxOff.minHeight,
            style.checkboxOn.minWidth, style.checkboxOn.minHeight
        )
        style.checkboxOff = RoyalCheckBoxDrawable(skin, false, false, false, size)
        style.checkboxOn = RoyalCheckBoxDrawable(skin, true, false, false, size)
        style.checkboxOver = RoyalCheckBoxDrawable(skin, false, true, false, size)
        style.checkboxOnOver = RoyalCheckBoxDrawable(skin, true, true, false, size)
        style.checkboxOffDisabled = RoyalCheckBoxDrawable(skin, false, false, true, size)
        style.checkboxOnDisabled = RoyalCheckBoxDrawable(skin, true, false, true, size)
    }

    /** Вызывается после installCheckBoxes, создавшего общий белый пиксель в Skin. */
    fun installSliders(skin: Skin) {
        val pixel = skin.get("royal-control-pixel", Texture::class.java)
        for (vertical in listOf(false, true)) {
            val name = if (vertical) "default-vertical" else "default-horizontal"
            val style = skin.get(
                name,
                com.badlogic.gdx.scenes.scene2d.ui.Slider.SliderStyle::class.java
            )
            val width = maxOf(20f, style.knob?.minWidth ?: 0f)
            val height = maxOf(20f, style.knob?.minHeight ?: 0f)
            fun knob(emphasized: Boolean = false, disabled: Boolean = false) =
                    RoyalSliderDrawable(pixel, true, vertical, emphasized, disabled, width, height)

            fun track(disabled: Boolean = false) =
                    RoyalSliderDrawable(
                        pixel, false, vertical, false, disabled,
                        if (vertical) 5f else 0f, if (vertical) 0f else 5f
                    )
            style.background = track()
            style.disabledBackground = track(true)
            style.knob = knob()
            style.knobOver = knob(emphasized = true)
            style.knobDown = knob(emphasized = true)
            style.disabledKnob = knob(disabled = true)
            style.knobBefore = null
            style.knobAfter = null
            style.disabledKnobBefore = null
            style.disabledKnobAfter = null
        }
    }

    /** Оформляет поля после installCheckBoxes; общий пиксель остаётся собственностью Skin. */
    fun installTextFields(skin: Skin) {
        val pixel = skin.get("royal-control-pixel", Texture::class.java)
        val style =
                skin.get(com.badlogic.gdx.scenes.scene2d.ui.TextField.TextFieldStyle::class.java)
        val previous = style.background
        fun background(focused: Boolean = false, disabled: Boolean = false) =
                object : com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable() {
                    private val border = Color.valueOf(if (focused) "8a632e" else "baa06a")
                    private val paper = Color.valueOf(if (disabled) "d3c7a7" else "eadfbd")

                    init {
                        leftWidth = maxOf(7f, previous?.leftWidth ?: 0f)
                        rightWidth = maxOf(7f, previous?.rightWidth ?: 0f)
                        topHeight = maxOf(7f, previous?.topHeight ?: 0f)
                        bottomHeight = maxOf(7f, previous?.bottomHeight ?: 0f)
                        minWidth = previous?.minWidth ?: 0f
                        minHeight = previous?.minHeight ?: 0f
                    }

                    override fun draw(
                        batch: com.badlogic.gdx.graphics.g2d.Batch,
                        x: Float,
                        y: Float,
                        width: Float,
                        height: Float
                    ) {
                        if (width <= 0f || height <= 0f) return
                        val packed = batch.packedColor
                        val r = batch.color.r
                        val g = batch.color.g
                        val b = batch.color.b
                        val a = batch.color.a
                        try {
                            batch.setColor(r * border.r, g * border.g, b * border.b, a)
                            batch.draw(pixel, x, y, width, height)
                            val edge = minOf(if (focused) 2f else 1f, width / 2f, height / 2f)
                            batch.setColor(r * paper.r, g * paper.g, b * paper.b, a)
                            batch.draw(
                                pixel,
                                x + edge,
                                y + edge,
                                width - 2f * edge,
                                height - 2f * edge
                            )
                        } finally {
                            batch.packedColor = packed
                        }
                    }
                }

        fun solid(hex: String) = com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(
            com.badlogic.gdx.graphics.g2d.TextureRegion(pixel)
        ).tint(Color.valueOf(hex))

        style.background = background()
        style.focusedBackground = background(focused = true)
        style.disabledBackground = background(disabled = true)
        style.fontColor = Color.valueOf("453925")
        style.focusedFontColor = Color.valueOf("453925")
        style.disabledFontColor = Color.valueOf("70634c")
        style.messageFontColor = Color.valueOf("7f6d50")
        style.cursor = solid("453925").apply { minWidth = maxOf(1f, style.cursor?.minWidth ?: 1f) }
        style.selection = solid("d3bd8c")
    }

    /** Оформляет SelectBox и его выпадающую панель, сохраняя обработчики выбора. */
    fun installSelectBoxes(skin: Skin) {
        val pixel = skin.get("royal-control-pixel", Texture::class.java)
        val style =
                skin.get(com.badlogic.gdx.scenes.scene2d.ui.SelectBox.SelectBoxStyle::class.java)

        fun background(
            previous: com.badlogic.gdx.scenes.scene2d.utils.Drawable?, arrow: Boolean = false,
            emphasized: Boolean = false, disabled: Boolean = false
        ) =
                object : com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable() {
                    private val line = Color.valueOf(if (emphasized) "8a632e" else "baa06a")
                    private val paper = Color.valueOf(if (disabled) "d3c7a7" else "eadfbd")

                    init {
                        leftWidth = maxOf(7f, previous?.leftWidth ?: 0f)
                        rightWidth = maxOf(if (arrow) 25f else 7f, previous?.rightWidth ?: 0f)
                        topHeight = maxOf(7f, previous?.topHeight ?: 0f)
                        bottomHeight = maxOf(7f, previous?.bottomHeight ?: 0f)
                        minWidth = maxOf(if (arrow) 32f else 0f, previous?.minWidth ?: 0f)
                        minHeight = maxOf(if (arrow) 20f else 0f, previous?.minHeight ?: 0f)
                    }

                    override fun draw(
                        batch: com.badlogic.gdx.graphics.g2d.Batch,
                        x: Float,
                        y: Float,
                        width: Float,
                        height: Float
                    ) {
                        if (width <= 0f || height <= 0f) return
                        val packed = batch.packedColor
                        val r = batch.color.r
                        val g = batch.color.g
                        val b = batch.color.b
                        val a = batch.color.a
                        try {
                            batch.setColor(r * line.r, g * line.g, b * line.b, a)
                            batch.draw(pixel, x, y, width, height)
                            val edge = minOf(if (emphasized) 2f else 1f, width / 2f, height / 2f)
                            batch.setColor(r * paper.r, g * paper.g, b * paper.b, a)
                            batch.draw(
                                pixel,
                                x + edge,
                                y + edge,
                                width - edge * 2,
                                height - edge * 2
                            )
                            if (arrow && width >= 25f && height >= 12f) {
                                batch.setColor(r * line.r, g * line.g, b * line.b, a)
                                for (row in 0..3) {
                                    val arrowWidth = 2f + row * 2f
                                    batch.draw(
                                        pixel, x + width - 13f - arrowWidth / 2f,
                                        y + height / 2f - 2f + row, arrowWidth, 1f
                                    )
                                }
                            }
                        } finally {
                            batch.packedColor = packed
                        }
                    }
                }

        fun selection(previous: com.badlogic.gdx.scenes.scene2d.utils.Drawable) =
                com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(
                    com.badlogic.gdx.graphics.g2d.TextureRegion(pixel)
                ).tint(Color.valueOf("4c492e")).apply {
                    leftWidth = maxOf(7f, previous.leftWidth)
                    rightWidth = maxOf(7f, previous.rightWidth)
                    topHeight = maxOf(4f, previous.topHeight)
                    bottomHeight = maxOf(4f, previous.bottomHeight)
                    minWidth = previous.minWidth
                    minHeight = previous.minHeight
                }

        val previous = style.background
        style.background = background(previous, arrow = true)
        style.backgroundOver = background(previous, arrow = true, emphasized = true)
        style.backgroundOpen = background(previous, arrow = true, emphasized = true)
        style.backgroundDisabled = background(previous, arrow = true, disabled = true)
        style.fontColor = Color.valueOf("453925")
        style.disabledFontColor = Color.valueOf("70634c")
        style.listStyle = com.badlogic.gdx.scenes.scene2d.ui.List.ListStyle(style.listStyle).apply {
            fontColorUnselected = Color.valueOf("453925")
            fontColorSelected = Color.valueOf("fff0cb")
            selection = selection(this.selection)
            background = null
        }
        style.scrollStyle =
                com.badlogic.gdx.scenes.scene2d.ui.ScrollPane.ScrollPaneStyle(style.scrollStyle)
                    .apply {
                        background = background(this.background)
                    }
    }

    /** Replaces existing scrollbar knobs while preserving their layout and hit dimensions. */
    fun installScrollBars(skin: Skin) {
        val pixel = skin.get("royal-control-pixel", Texture::class.java)
        val style =
                skin.get(com.badlogic.gdx.scenes.scene2d.ui.ScrollPane.ScrollPaneStyle::class.java)

        fun knob(previous: com.badlogic.gdx.scenes.scene2d.utils.Drawable?): com.badlogic.gdx.scenes.scene2d.utils.Drawable? {
            if (previous == null) return null
            return com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(
                com.badlogic.gdx.graphics.g2d.TextureRegion(pixel)
            ).tint(Color.valueOf("8a632e")).apply {
                minWidth = previous.minWidth
                minHeight = previous.minHeight
                leftWidth = previous.leftWidth
                rightWidth = previous.rightWidth
                topHeight = previous.topHeight
                bottomHeight = previous.bottomHeight
            }
        }
        style.hScrollKnob = knob(style.hScrollKnob)
        style.vScrollKnob = knob(style.vScrollKnob)
    }

    /** Затемняет обычные белые подписи на явно выбранной пергаментной поверхности. */
    fun applyPaperText(root: com.badlogic.gdx.scenes.scene2d.Actor) {
        if (com.unciv.UncivGame.Current.settings.skin != "Minimal") return
        fun visit(actor: com.badlogic.gdx.scenes.scene2d.Actor) {
            when (actor) {
                is com.badlogic.gdx.scenes.scene2d.ui.CheckBox -> {
                    if (actor.style.fontColor == Color.WHITE) {
                        actor.style =
                                com.badlogic.gdx.scenes.scene2d.ui.CheckBox.CheckBoxStyle(actor.style)
                                    .apply {
                                        fontColor = Color.valueOf("453925")
                                        disabledFontColor = Color.valueOf("70634c")
                                    }
                    }
                }

                is Button -> Unit
                is com.badlogic.gdx.scenes.scene2d.ui.Label -> {
                    if (actor.style.fontColor == Color.WHITE && actor.color == Color.WHITE) {
                        actor.style =
                                com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle(actor.style)
                                    .apply {
                                        fontColor = Color.valueOf("453925")
                                    }
                    }
                }

                is com.badlogic.gdx.scenes.scene2d.ui.Table -> {
                    // У вложенной карточки может быть тёмный или национальный фон.
                    if (actor === root || actor.background == null)
                        for (child in actor.children) visit(child)
                }

                is com.badlogic.gdx.scenes.scene2d.Group -> {
                    for (child in actor.children) visit(child)
                }
            }
        }
        visit(root)
    }

    /** Загружает синюю рамку один раз для каждого состояния кнопки и экземпляра темы. */
    internal fun actionBackground(skin: Skin, disabled: Boolean, cityStyle: Boolean = false): NinePatchDrawable {
        val name = when {
            !disabled -> "action-up.9"
            cityStyle -> "city-action-disabled.9"
            else -> "action-disabled.9"
        }
        val key = "royal-action:$name"
        if (skin.has(key, NinePatchDrawable::class.java)) return skin.get(
            key,
            NinePatchDrawable::class.java
        )
        val path = "UI_bundles/HeroicCivs-LibGDX-Handoff/HeroicCivs-Handoff/skin/$name.png"
        val texture = Texture(Gdx.files.internal(path)).apply {
            setFilter(
                Texture.TextureFilter.Linear,
                Texture.TextureFilter.Linear
            )
        }
        skin.add(path, texture, Texture::class.java)
        val region = com.badlogic.gdx.graphics.g2d.TextureRegion(
            texture,
            1,
            1,
            texture.width - 2,
            texture.height - 2
        )
        val drawable = NinePatchDrawable(NinePatch(region, 20, 20, 26, 25).apply {
            scale(0.6f, 0.6f)
            setPadding(14f, 14f, 5f, 5f)
        })
        skin.add(key, drawable, NinePatchDrawable::class.java)
        return drawable
    }
}
