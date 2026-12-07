package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.map.TileInfo
import com.unciv.models.stats.Stat
import com.unciv.ui.civilopedia.FormattedLine.IconDisplay
import com.unciv.ui.civilopedia.MarkupRenderer
import com.unciv.ui.tilegroups.TileGroup
import com.unciv.ui.tilegroups.TileSetStrings
import com.unciv.ui.utils.extensions.toLabel

/** Карточка разведанной клетки. Все строки рассчитываются по внутренней ширине колонки. */
internal class WorldLandCard(tile: TileInfo, civ: CivilizationInfo, available: Float, openLink: (String) -> Unit) : Table() {
    init {
        val ink = Color.valueOf("45594D")
        val width = (available - 12f).coerceAtLeast(60f)
        top().left()
        pad(5f)
        add("Selected tile".toLabel(Color.valueOf("786746"), 12)).left().row()
        val preview = TileGroup(tile, TileSetStrings(), 36f).apply {
            update(civ, showResourcesAndImprovements = true, showTileYields = false)
            unitLayerGroup.isVisible = false
            unitImageLayerGroup.isVisible = false
            pixelMilitaryUnitGroup.isVisible = false
            pixelCivilianUnitGroup.isVisible = false
            cityButtonLayerGroup.isVisible = false
            borderLayerGroup.isVisible = false
            touchable = Touchable.disabled
        }
        val title = tile.naturalWonder ?: tile.terrainFeatures.lastOrNull() ?: tile.baseTerrain
        val heading = Table().apply {
            add(preview).size(36f).padRight(6f)
            add(title.toLabel(ink, 18).apply { wrap = true }).width(width - 42f).left()
        }
        add(heading).width(width).left().row()
        val stats = tile.getTileStats(civ)
        val yields = Table()
        for ((stat, icon) in listOf(Stat.Food to "food", Stat.Production to "production", Stat.Gold to "gold", Stat.Science to "science")) {
            val entry = Table().apply {
                add(WorldDockArt.image("yield-$icon")).size(18f)
                add(stats[stat].toInt().toString().toLabel(ink, 14))
            }
            yields.add(entry).width(width / 4f)
        }
        add(yields).padTop(3f).padBottom(4f).row()
        add(MarkupRenderer.renderWithTextColor(tile.toMarkup(civ), ink, labelWidth = width, padding = 0f, iconDisplay = IconDisplay.None, linkAction = openLink)).width(width).left()
    }
}
