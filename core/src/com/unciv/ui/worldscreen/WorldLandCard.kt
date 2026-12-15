package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.utils.Align
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.map.MapVisualization
import com.unciv.logic.map.TileInfo
import com.unciv.models.stats.Stat
import com.unciv.ui.civilopedia.FormattedLine.IconDisplay
import com.unciv.ui.civilopedia.MarkupRenderer
import com.unciv.ui.tilegroups.TileGroup
import com.unciv.ui.tilegroups.TileSetStrings
import com.unciv.ui.utils.extensions.toLabel

/** Сводка выбранной клетки с тем же режимом обзора, что и на мировой карте. */
internal class WorldLandCard(tile: TileInfo, civ: CivilizationInfo, available: Float, openLink: (String) -> Unit) : Table() {
    init {
        val observe = MapVisualization(civ.gameInfo, civ).observingMap
        val ink = Color.valueOf("45594D")
        val contentWidth = (available - 10f).coerceAtLeast(1f)
        val previewWidth = contentWidth * 0.46f
        val infoWidth = (contentWidth - previewWidth - 4f).coerceAtLeast(1f)
        val tileSize = minOf(60f, previewWidth * 0.66f)
        val title = tile.naturalWonder ?: tile.terrainFeatures.lastOrNull() ?: tile.baseTerrain
        top().left()
        pad(5f)
        val preview = TileGroup(tile, TileSetStrings(), tileSize).apply {
            if (observe) showEntireMap = true
            update(civ, showResourcesAndImprovements = true, showTileYields = false)
            unitLayerGroup.isVisible = false
            unitImageLayerGroup.isVisible = false
            pixelMilitaryUnitGroup.isVisible = false
            pixelCivilianUnitGroup.isVisible = false
            cityButtonLayerGroup.isVisible = false
            borderLayerGroup.isVisible = false
            touchable = Touchable.disabled
        }
        // Основание гекса смещено вниз и вправо: башни выступают вверх, индикаторы — влево.
        val illustration = Table().apply {
            setClip(true)
            touchable = Touchable.disabled
            add(preview).size(tileSize).expand().bottom().right().padRight(3f).padBottom(5f)
        }
        val info = Table().apply {
            val terrain = title.toLabel(ink, 18).apply {
                wrap = true
                setAlignment(Align.center)
            }
            add("Selected tile".toLabel(Color.valueOf("786746"), 12).apply {
                wrap = true
                setAlignment(Align.center)
            }).width(infoWidth).colspan(2).row()
            add(terrain).width(infoWidth).colspan(2).padBottom(3f).row()
            val stats = tile.getTileStats(civ)
            val yields = listOf(Stat.Food to "food", Stat.Production to "production", Stat.Gold to "gold", Stat.Science to "science")
            for ((index, yield) in yields.withIndex()) {
                val (stat, icon) = yield
                val entry = Table().apply {
                    add(WorldDockArt.image("yield-$icon")).size(15f).padRight(2f)
                    add(stats[stat].toInt().toString().toLabel(ink, 14))
                }
                add(entry).width(infoWidth / 2f)
                if (index % 2 == 1) row()
            }
        }
        add(illustration).width(previewWidth).minHeight(tileSize * 1.6f).fillY()
        add(info).width(infoWidth).padLeft(4f).row()
        val viewer = if (observe && tile.getOwner() !== civ) null else civ
        add(MarkupRenderer.renderWithTextColor(tile.toMarkup(viewer), ink, labelWidth = contentWidth, padding = 0f, iconDisplay = IconDisplay.None, linkAction = openLink))
            .colspan(2).width(contentWidth).padTop(3f).left()
    }
}
