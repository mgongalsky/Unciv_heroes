package com.unciv.ui.cityscreen

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.toLabel

/** Младший свиток из handoff: фиксированные торцы, повторяемая бумага и выделение внутри её контура. */
internal class CityConstructionCategories(initial: String, onSelect: (String) -> Unit) : Table() {
    private val captions = listOf("Units", "Buildings", "Events")
    private var selected = captions.indexOf(initial).coerceAtLeast(0)
    private val labels = captions.map { caption ->
        caption.toLabel(fontSize = 14).apply {
            style = com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle(style).apply {
                val skin = BaseScreen.skin
                val type = com.badlogic.gdx.graphics.g2d.BitmapFont::class.java
                if (skin.has("royal-display", type)) font = skin.get("royal-display", type)
                fontColor = Color.WHITE
            }
            setFontScale(14f / com.unciv.ui.utils.Fonts.ORIGINAL_FONT_SIZE)
        }
    }

    init {
        val left = HeroicCityStyle.handoffRegion("junior-left")
        val right = HeroicCityStyle.handoffRegion("junior-right")
        val centre = HeroicCityStyle.handoffRegion("junior-paper")
        val selectedPaper = selectionRegion()
        val leftInset = scrollHeight * left.regionWidth / left.regionHeight
        val rightInset = scrollHeight * right.regionWidth / right.regionHeight
        background = object : BaseDrawable() {
            override fun draw(batch: Batch, x: Float, y: Float, width: Float, height: Float) {
                if (width <= 0f || height <= 0f) return
                val cap = minOf(leftInset, width / 2f)
                val rightCap = minOf(rightInset, width / 2f)
                val end = width - rightCap
                val tileWidth = height * centre.regionWidth / centre.regionHeight
                val tabWidth = (end - cap) / captions.size
                val selectedStart = cap + selected * tabWidth
                val selectedEnd = selectedStart + tabWidth
                fun slice(source: TextureRegion, tileX: Float, start: Float, finish: Float) {
                    if (finish <= start) return
                    val u1 = source.u + (source.u2 - source.u) * (start - tileX) / tileWidth
                    val u2 = source.u + (source.u2 - source.u) * (finish - tileX) / tileWidth
                    batch.draw(
                        source.texture, x + start, y, finish - start, height,
                        u1, source.v2, u2, source.v
                    )
                }

                var tileX = cap
                while (tileX < end) {
                    val tileEnd = minOf(tileX + tileWidth, end)
                    slice(centre, tileX, tileX, tileEnd)
                    slice(
                        selectedPaper,
                        tileX,
                        maxOf(tileX, selectedStart),
                        minOf(tileEnd, selectedEnd)
                    )
                    tileX += tileWidth
                }
                batch.draw(left, x, y, cap, height)
                batch.draw(right, x + end, y, rightCap, height)
            }
        }
        padLeft(leftInset).padRight(rightInset)
        captions.forEachIndexed { index, caption ->
            val target = Table()
            target.add(labels[index]).minWidth(0f).growX().padTop(4f)
            labels[index].setAlignment(com.badlogic.gdx.utils.Align.center)
            labels[index].setEllipsis(true)
            target.touchable = com.badlogic.gdx.scenes.scene2d.Touchable.enabled
            target.onClick {
                selected = index
                updateColors()
                onSelect(caption)
            }
            add(target).uniformX().growX().height(scrollHeight)
        }
        updateColors()
    }

    private fun updateColors() {
        labels.forEachIndexed { index, label ->
            label.color =
                    if (index == selected) Color.valueOf("FFF0CB") else Color.valueOf("453925")
        }
    }

    companion object {
        /** Высота младшего свитка и его области нажатия в логических единицах сцены. */
        private const val scrollHeight = 34f
        private const val root = "UI_bundles/HeroicCivs-LibGDX-Handoff/HeroicCivs-Handoff/skin/"

        /** Маска создаётся один раз по альфа-каналу бумаги, оставляя видимой её рисованную кромку. */
        private fun selectionRegion(): TextureRegion {
            val skin = BaseScreen.skin
            val key = "heroic-city-category:selection"
            if (skin.has(key, Texture::class.java)) return TextureRegion(skin.get(key, Texture::class.java))
            val paper = Pixmap(Gdx.files.internal(root + "junior-paper.png"))
            val cloth = Pixmap(Gdx.files.internal(root + "cloth-tab.png"))
            val mask = Pixmap(paper.width, paper.height, Pixmap.Format.RGBA8888)
            try {
                val inset = maxOf(1, (paper.height * 1.35f / 48f).toInt())
                mask.setBlending(Pixmap.Blending.None)
                for (x in 0 until paper.width) {
                    var first = -1
                    var last = -1
                    for (y in 0 until paper.height) {
                        if ((paper.getPixel(x, y) and 255) >= 192) {
                            if (first < 0) first = y
                            last = y
                        }
                    }
                    if (first < 0 || last - first <= 2 * inset) continue
                    for (y in first + inset..last - inset) {
                        if ((paper.getPixel(x, y) and 255) >= 192)
                            mask.drawPixel(x, y, cloth.getPixel(x % cloth.width, y % cloth.height))
                    }
                }
                val texture = Texture(mask).apply {
                    setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                }
                skin.add(key, texture, Texture::class.java)
                return TextureRegion(texture)
            } finally {
                mask.dispose()
                cloth.dispose()
                paper.dispose()
            }
        }
    }
}
