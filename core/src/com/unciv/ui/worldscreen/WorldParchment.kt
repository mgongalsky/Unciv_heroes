package com.unciv.ui.worldscreen

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.scenes.scene2d.utils.TiledDrawable
import com.unciv.ui.utils.BaseScreen

/** Пергамент мирового экрана. Рисунок повторяется с постоянным шагом при изменении ширины. */
internal fun worldParchment(): TiledDrawable {
    val path = "UI_bundles/HeroicCivs-LibGDX-Handoff/HeroicCivs-Handoff/skin/parchment.png"
    val skin = BaseScreen.skin
    if (!skin.has(path, Texture::class.java)) {
        val texture = Texture(Gdx.files.internal(path))
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        skin.add(path, texture, Texture::class.java)
    }
    return TiledDrawable(TextureRegion(skin.get(path, Texture::class.java))).apply {
        minWidth = 0f
        minHeight = 0f
    }
}
