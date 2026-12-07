package com.unciv.ui.worldscreen

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.scenes.scene2d.utils.BaseDrawable
import com.unciv.ui.utils.BaseScreen
import kotlin.math.roundToInt

/** Лавровая кайма карты. Размеры задаются в координатах сцены, текстурами владеет игровой Skin. */
internal class WorldMapFrame(private val cornerSize: Float = 48f) : BaseDrawable() {
    private val ribbon = loadRegion("ribbon")
    private val bottomRibbon = reflected(ribbon, false, true)
    private val corner = loadRegion("corner-tl")
    private val upperRight = reflected(corner, true, false)
    private val lowerLeft = reflected(corner, false, true)
    private val lowerRight = reflected(corner, true, true)

    override fun draw(batch: Batch, x: Float, y: Float, width: Float, height: Float) {
        if (width <= 0f || height <= 0f) return
        val joint = minOf(cornerSize, width / 4f, height / 4f)
        val band = joint * 0.28f
        val motifLength = band * ribbon.regionWidth / ribbon.regionHeight
        val columns = (width / motifLength).roundToInt().coerceAtLeast(1)
        val rows = (height / motifLength).roundToInt().coerceAtLeast(1)
        val stepX = width / columns
        val stepY = height / rows
        for (column in 0 until columns) {
            val left = x + column * stepX
            batch.draw(ribbon, left, y + height - band, stepX, band)
            batch.draw(bottomRibbon, left, y, stepX, band)
        }
        for (row in 0 until rows) {
            val bottom = y + row * stepY
            batch.draw(ribbon, x, bottom, 0f, 0f, band, stepY, 1f, 1f, 0f, true)
            batch.draw(
                bottomRibbon,
                x + width - band,
                bottom,
                0f,
                0f,
                band,
                stepY,
                1f,
                1f,
                0f,
                true
            )
        }
        batch.draw(corner, x, y + height - joint, joint, joint)
        batch.draw(upperRight, x + width - joint, y + height - joint, joint, joint)
        batch.draw(lowerLeft, x, y, joint, joint)
        batch.draw(lowerRight, x + width - joint, y, joint, joint)
    }

    private fun reflected(source: TextureRegion, horizontal: Boolean, vertical: Boolean) =
        TextureRegion(source).apply { flip(horizontal, vertical) }

    private fun loadRegion(name: String): TextureRegion {
        val path = "UI_bundles/HeroicCivs-LibGDX-Handoff/HeroicCivs-Handoff/skin/$name.png"
        val skin = BaseScreen.skin
        if (!skin.has(path, Texture::class.java)) {
            val texture = Texture(Gdx.files.internal(path))
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            skin.add(path, texture, Texture::class.java)
        }
        return TextureRegion(skin.get(path, Texture::class.java))
    }
}
