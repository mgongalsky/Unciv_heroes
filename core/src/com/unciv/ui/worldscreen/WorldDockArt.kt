package com.unciv.ui.worldscreen

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.NinePatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable
import com.badlogic.gdx.utils.Scaling
import com.unciv.ui.utils.BaseScreen

/** Ресурсы правой панели из синего комплекта. Текстуры принадлежат текущему Skin. */
internal object WorldDockArt {
    private fun texture(name: String): Texture {
        val path = "UI_bundles/HeroicCivs-LibGDX-Handoff/HeroicCivs-Handoff/skin/$name.png"
        val skin = BaseScreen.skin
        if (!skin.has(path, Texture::class.java)) {
            val texture = Texture(Gdx.files.internal(path))
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            skin.add(path, texture, Texture::class.java)
        }
        return skin.get(path, Texture::class.java)
    }

    fun image(name: String) = Image(texture(name)).apply { setScaling(Scaling.fit) }

    fun action(disabled: Boolean): NinePatchDrawable {
        val name = if (disabled) "action-disabled.9" else "action-up.9"
        val key = "world-dock:$name"
        val skin = BaseScreen.skin
        if (!skin.has(key, NinePatchDrawable::class.java)) {
            val source = texture(name)
            val region = TextureRegion(source, 1, 1, source.width - 2, source.height - 2)
            val patch = NinePatch(region, 20, 20, 26, 25).apply { scale(0.6f, 0.6f) }
            skin.add(key, NinePatchDrawable(patch), NinePatchDrawable::class.java)
        }
        return skin.get(key, NinePatchDrawable::class.java)
    }
}
