package com.unciv.ui.cityscreen

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable
import com.badlogic.gdx.scenes.scene2d.utils.Drawable
import com.badlogic.gdx.utils.Scaling
import com.unciv.ui.utils.BaseScreen

/** Локальное оформление города. Текстурами владеет Skin; общие стили не изменяются. */
internal object HeroicCityStyle {
    private const val root = "UI_bundles/Heroic-Civs-LibGDX-Handoff/heroic-civs-libgdx-handoff/libgdx-ready/"

    private fun region(path: String): TextureRegion {
        val skin = BaseScreen.skin
        val key = "heroic-city:$path"
        val texture = if (skin.has(key, Texture::class.java)) skin.get(key, Texture::class.java)
        else Texture(Gdx.files.internal(root + path)).also {
            it.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            skin.add(key, it, Texture::class.java)
        }
        return TextureRegion(texture)
    }

    /** Текстуры декабрьского комплекта принадлежат скину и используются при повторном открытии города. */
    internal fun handoffRegion(name: String): TextureRegion {
        val path = "UI_bundles/HeroicCivs-LibGDX-Handoff/HeroicCivs-Handoff/skin/$name.png"
        val skin = BaseScreen.skin
        if (!skin.has(path, Texture::class.java)) {
            val texture = Texture(Gdx.files.internal(path))
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            skin.add(path, texture, Texture::class.java)
        }
        return TextureRegion(skin.get(path, Texture::class.java))
    }

    /** Пергамент и орнамент лежат под содержимым панели. Отступы согласованы с шириной страниц. */
    fun panel(): Drawable {
        val paper = com.unciv.ui.worldscreen.worldParchment()
        val frame = com.unciv.ui.worldscreen.WorldMapFrame(cornerSize = 39f)
        return object : BaseDrawable() {
            init {
                leftWidth = 24f
                rightWidth = 24f
                topHeight = 30f
                bottomHeight = 30f
            }

            override fun draw(batch: Batch, x: Float, y: Float, width: Float, height: Float) {
                if (width <= 0f || height <= 0f) return
                paper.draw(batch, x, y, width, height)
                frame.draw(batch, x, y, width, height)
            }
        }
    }

    /** Мантия занимает квадрат карты, нижний герб масштабируется пропорционально от центра нижней кромки. */
    fun mapOverlay(): Drawable {
        val mantle = handoffRegion("city-mantle")
        val seal = handoffRegion("footer")
        return object : BaseDrawable() {
            override fun draw(batch: Batch, x: Float, y: Float, width: Float, height: Float) {
                if (width <= 0f || height <= 0f) return
                batch.draw(mantle, x, y, width, height)
                val sealWidth = minOf(width * 0.4875f, 357.5f)
                val sealHeight = sealWidth * seal.regionHeight / seal.regionWidth
                batch.draw(
                    seal,
                    x + (width - sealWidth) / 2f,
                    y + height * 0.003f,
                    sealWidth,
                    sealHeight
                )
            }
        }
    }

    /** Отдельный декоративный Actor при необходимости не перехватывает ввод. */
    fun footer(): Image = Image(region("frames/azure/footer-shield-banner.png")).apply {
        setScaling(Scaling.fit)
        touchable = Touchable.disabled
    }

    /** Синяя ткань только городских кнопок; доступность и обработчики сохраняются. */
    fun applyActionStyle(button: TextButton) {
        val inactive = button.isDisabled || button.touchable == Touchable.disabled
        val previous = button.style
        if (previous is CityButtonStyle && previous.inactive == inactive) return
        button.style = CityButtonStyle(previous, inactive).apply {
            up = com.unciv.ui.utils.RoyalUi.actionBackground(BaseScreen.skin, inactive, cityStyle = true)
            disabled = com.unciv.ui.utils.RoyalUi.actionBackground(BaseScreen.skin, true, cityStyle = true)
            over = up
            down = up
            checked = up
            checkedOver = up
            pressedOffsetY = -2f
            fontColor = if (inactive) Color.valueOf("333333") else Color.valueOf("FFF0CB")
            overFontColor = fontColor.cpy()
            downFontColor = fontColor.cpy()
            checkedFontColor = fontColor.cpy()
            disabledFontColor = Color.valueOf("333333")
        }
    }

    /** Маркер локальной копии позволяет не создавать стили повторно при обходе видимых контролов. */
    private class CityButtonStyle(source: TextButton.TextButtonStyle, val inactive: Boolean) :
        TextButton.TextButtonStyle(source)

    /** Обновляет оформление новых кнопок, сохраняя компактные действия и прозрачные элементы каталога. */
    fun applyButtons(actor: com.badlogic.gdx.scenes.scene2d.Actor) {
        if (actor is com.badlogic.gdx.scenes.scene2d.ui.CheckBox) return
        if (actor is TextButton) {
            if (actor.style.up == null && actor.style.down == null && actor.style.over == null) return
            if (actor.style is CompactButtonStyle) applyCompactStyle(actor)
            else applyActionStyle(actor)
            return
        }
        if (actor is com.badlogic.gdx.scenes.scene2d.Group)
            for (child in actor.children) applyButtons(child)
    }

    /** Маркер компактных действий: общий обход не заменяет их крупным стилем с ланцетами. */
    private class CompactButtonStyle(source: TextButton.TextButtonStyle, val inactive: Boolean) :
        TextButton.TextButtonStyle(source)

    /** Небольшая тканевая кнопка без боковых росчерков; общий BitmapFont не изменяется. */
    fun applyCompactStyle(button: TextButton) {
        val inactive = button.isDisabled || button.touchable == Touchable.disabled
        val previous = button.style
        if (previous is CompactButtonStyle && previous.inactive == inactive) return
        button.style = CompactButtonStyle(previous, inactive).apply {
            font = com.unciv.ui.utils.Fonts.font
            up = com.unciv.ui.utils.RoyalUi.actionBackground(BaseScreen.skin, inactive, cityStyle = true)
            disabled = com.unciv.ui.utils.RoyalUi.actionBackground(BaseScreen.skin, true, cityStyle = true)
            over = up
            down = up
            checked = up
            checkedOver = up
            pressedOffsetY = -2f
            fontColor = if (inactive) Color.valueOf("333333") else Color.valueOf("FFF0CB")
            overFontColor = fontColor.cpy()
            downFontColor = fontColor.cpy()
            checkedFontColor = fontColor.cpy()
            disabledFontColor = Color.valueOf("333333")
        }
        button.label.setFontScale(16f / com.unciv.ui.utils.Fonts.ORIGINAL_FONT_SIZE)
        button.label.setWrap(false)
        button.label.setEllipsis(true)
        button.labelCell.pad(0f)
        button.pad(4f, 8f, 4f, 8f)
    }
}
