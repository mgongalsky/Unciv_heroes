package com.unciv.ui.images

import com.badlogic.gdx.Application
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.LifecycleListener
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable
import com.unciv.UncivGame
import java.util.IdentityHashMap

/** Готовые иконки Minimal; текстуры принадлежат GL-приложению и не зависят от порядка создания Skin. */
internal object HeroicResourceIcons {
    private const val root = "UI_bundles/Heroic-Civs-LibGDX-Handoff/heroic-civs-libgdx-handoff/libgdx-ready/icons/resources/azure/"
    private val names = mapOf(
        "Food" to "food", "Production" to "production", "Gold" to "gold",
        "Science" to "science", "Culture" to "culture", "Population" to "person"
    )
    private val textures = IdentityHashMap<Application, MutableMap<String, TextureRegionDrawable>>()

    private fun asset(stat: String): com.badlogic.gdx.files.FileHandle? {
        if (!UncivGame.isCurrentInitialized() || UncivGame.Current.settings.skin != "Minimal") return null
        val path = if (stat == "Turn") {
            "UI_bundles/Heroic-Civs-LibGDX-Handoff/heroic-civs-libgdx-handoff/libgdx-ready/icons/ui/hourglass.png"
        } else {
            val name = names[stat] ?: return null
            root + name + ".png"
        }
        return Gdx.files.internal(path).takeIf { it.exists() }
    }

    /** Возвращает замену только известного показателя; отсутствующие изображения используют прежний путь. */
    fun drawable(stat: String): TextureRegionDrawable? {
        val file = asset(stat) ?: return null
        val application = Gdx.app
        val owned = textures.getOrPut(application) {
            application.addLifecycleListener(object : LifecycleListener {
                override fun pause() {}
                override fun resume() {}
                override fun dispose() {
                    textures.remove(application)?.values?.forEach { it.region.texture.dispose() }
                }
            })
            mutableMapOf()
        }
        return owned.getOrPut(stat) {
            val texture = Texture(file)
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            TextureRegionDrawable(com.badlogic.gdx.graphics.g2d.TextureRegion(texture))
        }
    }

    /** Вызывающий владеет Pixmap; размер символа остаётся прежним независимо от разрешения PNG. */
    fun glyph(stat: String): Pixmap? {
        val file = asset(stat) ?: return null
        val source = Pixmap(file)
        try {
            return Pixmap(50, 50, Pixmap.Format.RGBA8888).apply {
                setFilter(Pixmap.Filter.BiLinear)
                setBlending(Pixmap.Blending.None)
                drawPixmap(source, 0, 0, source.width, source.height, 0, 0, 50, 50)
            }
        } finally {
            source.dispose()
        }
    }
}
