package com.unciv.ui.utils

import kotlin.math.roundToInt
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.BitmapFont.BitmapFontData
import com.badlogic.gdx.graphics.g2d.BitmapFont.Glyph
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.PixmapPacker
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.utils.Array
import com.badlogic.gdx.utils.Disposable
import com.unciv.Constants
import com.unciv.UncivGame
import com.unciv.models.translations.tr
import com.unciv.ui.images.ImageGetter

interface NativeFontImplementation {
    fun getFontSize(): Int
    fun getCharPixmap(char: Char): Pixmap
    fun getAvailableFontFamilies(): Sequence<FontFamilyData>

    /** Загружает комплектную гарнитуру; неподдерживаемая платформа сохраняет текущий шрифт. */
    fun withBundledFont(assetPath: String): NativeFontImplementation = this
}

// If save in `GameSettings` need use invariantFamily.
// If show to user need use localName.
// If save localName in `GameSettings` may generate garbled characters by encoding.
class FontFamilyData(
    val localName: String,
    val invariantName: String = localName
) {
    // Implement kotlin equality contract such that _only_ the invariantName field is compared.
    override fun equals(other: Any?): Boolean {
        return if (other is FontFamilyData) invariantName == other.invariantName
        else super.equals(other)
    }

    override fun hashCode() = invariantName.hashCode()

    /** For SelectBox usage */
    override fun toString() = localName

    companion object {
        val default = FontFamilyData("Default Font".tr(), Fonts.DEFAULT_FONT_FAMILY)
    }
}

// This class is loosely based on libgdx's FreeTypeBitmapFontData
class NativeBitmapFontData(
    private val fontImplementation: NativeFontImplementation
) : BitmapFontData(), Disposable {

    val regions: Array<TextureRegion>

    private var dirty = false
    private val packer: PixmapPacker

    private val filter = Texture.TextureFilter.Linear

    init {
        // set general font data
        flipped = false
        lineHeight = fontImplementation.getFontSize().toFloat()
        capHeight = lineHeight
        ascent = -lineHeight
        down = -lineHeight

        // Create a packer.
        val size = 1024
        val packStrategy = PixmapPacker.GuillotineStrategy()
        packer = PixmapPacker(size, size, Pixmap.Format.RGBA8888, 1, false, packStrategy)
        packer.transparentColor = Color.WHITE
        packer.transparentColor.a = 0f

        // Generate texture regions.
        regions = Array()
        packer.updateTextureRegions(regions, filter, filter, false)

        // Set space glyph.
        val spaceGlyph = getGlyph(' ')
        spaceXadvance = spaceGlyph.xadvance.toFloat()
    }

    // Метрика зависит от выбранной гарнитуры и вычисляется один раз для её атласа.
    private val digitInkCenter by lazy {
        val digit = fontImplementation.getCharPixmap('6')
        try {
            digit.inkCenterFromBottom()
        } finally {
            digit.dispose()
        }
    }

    /** Середина видимых строк в координатах глифа, где ось Y направлена вверх. */
    private fun Pixmap.inkCenterFromBottom(): Float {
        fun hasInk(y: Int) = (0 until width).any { x -> (getPixel(x, y) and 0xff) >= 32 }
        val top = (0 until height).firstOrNull(::hasInk) ?: return height / 2f
        val bottom = (height - 1 downTo top).first(::hasInk)
        return height - (top + bottom + 1) / 2f
    }

    override fun getGlyph(ch: Char): Glyph {
        var glyph: Glyph? = super.getGlyph(ch)
        if (glyph == null) {
            val iconPixmap = getIconPixmap(ch)
            val charPixmap = iconPixmap ?: fontImplementation.getCharPixmap(ch)

            glyph = if (iconPixmap == null) Glyph() else SpriteGlyph()
            glyph.id = ch.code
            glyph.width = charPixmap.width
            glyph.height = charPixmap.height
            glyph.xadvance = glyph.width
            if (iconPixmap != null)
                glyph.yoffset = (digitInkCenter - iconPixmap.inkCenterFromBottom()).roundToInt()

            val rect = packer.pack(charPixmap)
            charPixmap.dispose()
            glyph.page = packer.pages.size - 1 // Glyph is always packed into the last page for now.
            glyph.srcX = rect.x.toInt()
            glyph.srcY = rect.y.toInt()

            // If a page was added, create a new texture region for the incrementally added glyph.
            if (regions.size <= glyph.page)
                packer.updateTextureRegions(regions, filter, filter, false)

            setGlyphRegion(glyph, regions.get(glyph.page))
            setGlyph(ch.code, glyph)
            dirty = true
        }
        return glyph
    }

    private fun getIconPixmap(ch: Char): Pixmap? {
        // Комплектные символы сохраняют размер 50×50 независимо от разрешения исходного PNG.
        val resource = when (ch) {
            Fonts.production -> "Production"
            Fonts.gold -> "Gold"
            Fonts.food -> "Food"
            Fonts.science -> "Science"
            Fonts.culture -> "Culture"
            Fonts.population -> "Population"
            Fonts.turn -> "Turn"
            else -> null
        }
        if (resource != null) {
            com.unciv.ui.images.HeroicResourceIcons.glyph(resource)?.let { return it }
        }
        val path = when (ch) {
            Fonts.strength -> "StatIcons/Strength"
            Fonts.rangedStrength -> "StatIcons/RangedStrength"
            Fonts.range -> "StatIcons/Range"
            Fonts.movement -> "StatIcons/Movement"
            Fonts.turn -> "EmojiIcons/Turn"
            Fonts.production -> "EmojiIcons/Production"
            Fonts.gold -> "EmojiIcons/Gold"
            Fonts.food -> "EmojiIcons/Food"
            Fonts.science -> "EmojiIcons/Science"
            Fonts.culture -> "EmojiIcons/Culture"
            Fonts.faith -> "EmojiIcons/Faith"
            Fonts.happiness -> "EmojiIcons/Happiness"
            Fonts.population -> "StatIcons/Population"
            Fonts.greatArtist -> "EmojiIcons/Great Artist"
            Fonts.greatEngineer -> "EmojiIcons/Great Engineer"
            Fonts.greatGeneral -> "EmojiIcons/Great General"
            Fonts.greatMerchant -> "EmojiIcons/Great Merchant"
            Fonts.greatScientist -> "EmojiIcons/Great Scientist"
            MayaCalendar.tun -> MayaCalendar.tunIcon
            MayaCalendar.katun -> MayaCalendar.katunIcon
            MayaCalendar.baktun -> MayaCalendar.baktunIcon
            in MayaCalendar.digits -> MayaCalendar.digitIcon(ch)
            else -> return null
        }
        val original = Fonts.extractPixmapFromTextureRegion(ImageGetter.getDrawable(path).region)
        if (ch != Fonts.population) return original
        // Прежняя иконка населения крупнее текстовых символов и также требует уменьшения.
        try {
            return Pixmap(50, 50, original.format).apply {
                drawPixmap(original, 0, 0, original.width, original.height, 0, 0, 50, 50)
            }
        } finally {
            original.dispose()
        }
    }

    override fun getGlyphs(run: GlyphLayout.GlyphRun, str: CharSequence, start: Int, end: Int, lastGlyph: Glyph?) {
        packer.packToTexture = true // All glyphs added after this are packed directly to the texture.
        super.getGlyphs(run, str, start, end, lastGlyph)
        if (dirty) {
            dirty = false
            packer.updateTextureRegions(regions, filter, filter, false)
        }
    }

    override fun dispose() {
        packer.dispose()
    }

}

object Fonts {

    /** All text is originally rendered in 50px (set in AndroidLauncher and DesktopLauncher), and then scaled to fit the size of the text we need now.
     * This has several advantages: It means we only render each character once (good for both runtime and RAM),
     * AND it means that our 'custom' emojis only need to be once size (50px) and they'll be rescaled for what's needed. */
    const val ORIGINAL_FONT_SIZE = 50f
    const val DEFAULT_FONT_FAMILY = ""

    lateinit var font: BitmapFont

    /** Создаёт шрифт для нового Skin; прежний шрифт остаётся у своего владельца. */
    fun resetFont() {
        val fontData = NativeBitmapFontData(UncivGame.Current.fontImplementation!!)
        font = NativeBitmapFont(fontData)
        font.data.setScale(Constants.defaultFontSize / ORIGINAL_FONT_SIZE)
    }

    /** This resets all cached font data and allows changing the font */
    fun resetFont(newFamily: String) {
        try {
            val fontImplementationClass = UncivGame.Current.fontImplementation!!::class.java
            val fontImplementationConstructor = fontImplementationClass.constructors.first()
            val newFontImpl = fontImplementationConstructor.newInstance((ORIGINAL_FONT_SIZE * UncivGame.Current.settings.fontSizeMultiplier).toInt(), newFamily)
            if (newFontImpl is NativeFontImplementation)
                UncivGame.Current.fontImplementation = newFontImpl
        } catch (ex: Exception) {}
        BaseScreen.setSkin()  // calls our resetFont() - needed - the Skin seems to cache glyphs
    }

    /** Reduce the font list returned by platform-specific code to font families (plain variant if possible) */
    fun getAvailableFontFamilyNames(): Sequence<FontFamilyData> {
        val fontImplementation = UncivGame.Current.fontImplementation
            ?: return emptySequence()
        return fontImplementation.getAvailableFontFamilies()
            .sortedWith(compareBy(UncivGame.Current.settings.getCollatorFromLocale()) { it.localName })
    }

    /**
     * Turn a TextureRegion into a Pixmap.
     *
     * .dispose() must be called on the returned Pixmap when it is no longer needed, or else it will leave a memory leak behind.
     *
     * @return New Pixmap with all the size and pixel data from this TextureRegion copied into it.
     */
    // From https://stackoverflow.com/questions/29451787/libgdx-textureregion-to-pixmap
    fun extractPixmapFromTextureRegion(textureRegion: TextureRegion): Pixmap {
        val textureData = textureRegion.texture.textureData
        if (!textureData.isPrepared) {
            textureData.prepare()
        }
        val pixmap = Pixmap(
            textureRegion.regionWidth,
            textureRegion.regionHeight,
            textureData.format
        )
        val textureDataPixmap = textureData.consumePixmap()
        pixmap.drawPixmap(
                textureDataPixmap, // The other Pixmap
                0, // The target x-coordinate (top left corner)
                0, // The target y-coordinate (top left corner)
                textureRegion.regionX, // The source x-coordinate (top left corner)
                textureRegion.regionY, // The source y-coordinate (top left corner)
                textureRegion.regionWidth, // The width of the area from the other Pixmap in pixels
                textureRegion.regionHeight // The height of the area from the other Pixmap in pixels
        )
        textureDataPixmap.dispose() // Prevent memory leak.
        return pixmap
    }

    const val turn = '⏳'               // U+23F3 'hourglass'
    const val strength = '†'            // U+2020 'dagger'
    const val rangedStrength = '‡'      // U+2021 'double dagger'
    const val movement = '➡'            // U+27A1 'black rightwards arrow'
    const val range = '…'               // U+2026 'horizontal ellipsis'
    const val production = '⚙'          // U+2699 'gear'
    const val gold = '¤'                // U+00A4 'currency sign'
    const val food = '⁂'                // U+2042 'asterism' (to avoid 🍏 U+1F34F 'green apple' needing 2 symbols in utf-16 and 4 in utf-8)
    const val science = '⍾'             // U+237E 'bell symbol' (🧪 U+1F9EA 'test tube', 🔬 U+1F52C 'microscope')
    const val culture = '♪'             // U+266A 'eighth note' (🎵 U+1F3B5 'musical note')
    const val happiness = '⌣'           // U+2323 'smile' (😀 U+1F600 'grinning face')
    const val faith = '☮'               // U+262E 'peace symbol' (🕊 U+1F54A 'dove of peace')
    const val population = '◉'          // U+25C9 'fisheye' placeholder mapped to StatIcons/Population
    const val greatArtist = '♬'          // U+266C 'sixteenth note'
    const val greatEngineer = '⚒'       // U+2692 'hammer'
    const val greatGeneral = '⛤'       // U+26E4 'pentagram'
    const val greatMerchant = '⚖'      // U+2696 'scale'
    const val greatScientist = '⚛'      // U+269B 'atom'
}
