package com.unciv.app.desktop

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.Fonts
import com.unciv.ui.utils.NativeBitmapFont
import com.unciv.ui.utils.NativeBitmapFontData

/** Проверяет освобождение собственных страниц шрифта в настоящем GL-контексте. */
internal object NativeFontGoldenChecks {
    fun open(screen: BaseScreen) {
        val implementation = checkNotNull(screen.game.fontImplementation)
        repeat(2) {
            val data = NativeBitmapFontData(implementation)
            val font = NativeBitmapFont(data)
            try {
                val layout =
                        GlyphLayout(font, "Royal font lifecycle: Latin and Кириллица 0123456789")
                check(layout.width > 0f && layout.height > 0f)
                verifyIconColors(font, screen)
                verifyIconAlignment(font)
                val textures = data.regions.map { it.texture }.distinct()
                check(textures.isNotEmpty() && textures.all { it.textureObjectHandle != 0 })
                // PixmapPacker сохраняет Pixmap для восстановления текстуры после потери контекста.
                val pixmaps = textures.map { it.textureData.consumePixmap() }.distinct()
                check(pixmaps.none { it.isDisposed })
                font.dispose()
                check(textures.all { it.textureObjectHandle == 0 }) {
                    "Освобождение NativeBitmapFont оставило активные текстуры"
                }
                check(pixmaps.all { it.isDisposed }) {
                    "Освобождение NativeBitmapFont оставило Pixmap страниц"
                }
                font.dispose()
                check(textures.all { it.textureObjectHandle == 0 })
            } finally {
                font.dispose()
            }
        }
        verifySharedAtlas(screen)
        screen.stage.addActor(
            com.badlogic.gdx.scenes.scene2d.ui.Label(
                "Native font and shared Skin disposal checks passed", BaseScreen.skin
            ).apply { setPosition(24f, 24f) })
    }
    /** Проверяет цвет текста и спрайтов после окрашивания и при полупрозрачной отрисовке. */
    private fun verifyIconColors(font: NativeBitmapFont, screen: BaseScreen) {
        val icons = listOf(Fonts.food, Fonts.production, Fonts.turn, Fonts.population)
        val text = "A" + icons.joinToString("") + "B"
        val cache = font.newFontCache()
        cache.setText(text, 0f, 0f)
        val batch = screen.stage.batch
        for (alpha in listOf(1f, 0.5f)) {
            val ink = Color.valueOf("453925").apply { a = alpha }
            cache.tint(ink)
            batch.begin()
            try {
                cache.draw(batch)
            } finally {
                batch.end()
            }
            val offsets = IntArray(font.regions.size)
            for (ch in text) {
                val page = font.data.getGlyph(ch).page
                val expected = if (ch in icons) Color(1f, 1f, 1f, alpha) else ink
                val vertices = cache.getVertices(page)
                for (corner in 0 until 4) {
                    val actual = vertices[offsets[page] + corner * 5 + 2]
                    check(actual.toRawBits() == expected.toFloatBits().toRawBits()) {
                        "Неверный цвет символа $ch при прозрачности $alpha"
                    }
                }
                offsets[page] += 20
            }
        }
    }

    /** Сверяет середины видимых пикселей цифры и значков на их фактических координатах в строке. */
    private fun verifyIconAlignment(font: NativeBitmapFont) {
        val text = "6${Fonts.production}${Fonts.turn}${Fonts.food}${Fonts.population}"
        val cache = font.newFontCache()
        cache.setText(text, 0f, 0f)
        val offsets = IntArray(font.regions.size)
        val centers = text.map { ch ->
            val glyph = font.data.getGlyph(ch)
            // Pixmap принадлежит странице атласа и живёт до освобождения шрифта.
            val pixels = font.regions[glyph.page].texture.textureData.consumePixmap()
            val visibleRows = (0 until glyph.height).filter { y ->
                (0 until glyph.width).any { x ->
                    (pixels.getPixel(glyph.srcX + x, glyph.srcY + y) and 0xff) >= 32
                }
            }
            check(visibleRows.isNotEmpty()) { "Пустой рисунок символа $ch" }
            val vertices = cache.getVertices(glyph.page)
            val offset = offsets[glyph.page]
            offsets[glyph.page] += 20
            val bottom = vertices[offset + 1]
            val top = vertices[offset + 6]
            top - (visibleRows.first() + visibleRows.last() + 1) * 0.5f * (top - bottom) / glyph.height
        }
        for (i in 1 until centers.size) {
            check(kotlin.math.abs(centers[i] - centers.first()) <= 0.51f) {
                "Символ ${text[i]} смещён относительно цифры на ${centers[i] - centers.first()}"
            }
        }
    }

    private fun verifySharedAtlas(screen: BaseScreen) {
        val atlas = com.badlogic.gdx.graphics.g2d.TextureAtlas()
        val pixels = com.badlogic.gdx.graphics.Pixmap(
            2,
            2,
            com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888
        )
        val sharedTexture = try {
            com.badlogic.gdx.graphics.Texture(pixels)
        } finally {
            pixels.dispose()
        }
        atlas.addRegion("shared", com.badlogic.gdx.graphics.g2d.TextureRegion(sharedTexture))
        val first = com.unciv.ui.utils.SharedAtlasSkin(atlas)
        val second = com.unciv.ui.utils.SharedAtlasSkin(atlas)
        try {
            val font =
                    NativeBitmapFont(NativeBitmapFontData(checkNotNull(screen.game.fontImplementation)))
            first.add("Nativefont", font, com.badlogic.gdx.graphics.g2d.BitmapFont::class.java)
            first.add("button", font, com.badlogic.gdx.graphics.g2d.BitmapFont::class.java)
            GlyphLayout(font, "Shared Skin: Кириллица")
            val fontTextures = font.regions.map { it.texture }.distinct()
            val fontPixmaps = fontTextures.map { it.textureData.consumePixmap() }.distinct()
            com.unciv.ui.utils.RoyalPanelDrawable(first)
            com.unciv.ui.utils.RoyalRibbonDrawable(first) { null }
            com.unciv.ui.utils.RoyalPanelDrawable(second)
            val firstTextures =
                    first.getAll(com.badlogic.gdx.graphics.Texture::class.java).values().toList()
            val secondTextures =
                    second.getAll(com.badlogic.gdx.graphics.Texture::class.java).values().toList()
            check(firstTextures.isNotEmpty() && secondTextures.isNotEmpty())
            check((firstTextures + secondTextures + fontTextures).all { it.textureObjectHandle != 0 })
            val sharedHandle = sharedTexture.textureObjectHandle
            check(sharedHandle != 0)
            first.dispose()
            first.dispose()
            check(firstTextures.all { it.textureObjectHandle == 0 }) { "Skin оставил Royal-текстуры" }
            check(fontTextures.all { it.textureObjectHandle == 0 } && fontPixmaps.all { it.isDisposed })
            check(sharedTexture.textureObjectHandle == sharedHandle) { "Skin освободил общий атлас" }
            check(secondTextures.all { it.textureObjectHandle != 0 }) { "Повреждены ресурсы другого Skin" }
            check(second.getRegion("shared").texture === sharedTexture)
            second.dispose()
            second.dispose()
            check(secondTextures.all { it.textureObjectHandle == 0 })
            check(sharedTexture.textureObjectHandle == sharedHandle)
            atlas.dispose()
            check(sharedTexture.textureObjectHandle == 0)
            println("Shared Skin disposal checks passed: fonts, Royal textures and borrowed atlas")
        } finally {
            first.dispose()
            second.dispose()
            if (sharedTexture.textureObjectHandle != 0) atlas.dispose()
        }
    }
}
