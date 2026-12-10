package com.unciv.ui.utils

import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.BitmapFontCache
import com.badlogic.gdx.utils.IntArray as GdxIntArray

/** Владеет текстурами страниц и упаковщиком динамического нативного шрифта. */
class NativeBitmapFont(private val nativeData: NativeBitmapFontData) :
    BitmapFont(nativeData, nativeData.regions, false) {
    private var disposed = false

    init {
        setOwnsTexture(true)
    }

    override fun newFontCache(): BitmapFontCache = IconFontCache(this, usesIntegerPositions())

    override fun dispose() {
        if (disposed) return
        disposed = true
        try {
            // Текстуры PixmapPacker освобождают также связанные с ними Pixmap.
            super.dispose()
        } finally {
            // Освобождает страницы без текстур и запрещает дальнейшую упаковку.
            nativeData.dispose()
        }
    }
}

/** Помечает глиф, пиксели которого получены из цветного спрайта. */
internal class SpriteGlyph : BitmapFont.Glyph()

/** Сохраняет RGB спрайтов после окрашивания подписи, включая отрисовку части строки. */
private class IconFontCache(font: BitmapFont, integer: Boolean) : BitmapFontCache(font, integer) {
    private val iconOffsets = GdxIntArray()
    private var indexedLayouts = 0
    private var pageOffsets = IntArray(1)

    override fun clear() {
        super.clear()
        iconOffsets.clear()
        indexedLayouts = 0
        pageOffsets.fill(0)
    }

    private fun preserveIconColors() {
        if (pageOffsets.size < font.regions.size) pageOffsets = pageOffsets.copyOf(font.regions.size)
        while (indexedLayouts < layouts.size) {
            val layout = layouts[indexedLayouts++]
            for (run in layout.runs) for (glyph in run.glyphs) {
                val page = glyph.page
                // Вершины каждой страницы хранятся отдельно: четыре вершины по пять float на глиф.
                if (glyph is SpriteGlyph) iconOffsets.add(page, pageOffsets[page] + 2)
                pageOffsets[page] += 20
            }
        }
        var i = 0
        while (i < iconOffsets.size) {
            val vertices = getVertices(iconOffsets[i++])
            val offset = iconOffsets[i++]
            val white = Float.fromBits(vertices[offset].toRawBits() or 0x00ffffff)
            for (vertex in 0 until 4) vertices[offset + vertex * 5] = white
        }
    }

    override fun draw(spriteBatch: Batch) {
        preserveIconColors()
        super.draw(spriteBatch)
    }

    override fun draw(spriteBatch: Batch, start: Int, end: Int) {
        preserveIconColors()
        super.draw(spriteBatch, start, end)
    }
}
