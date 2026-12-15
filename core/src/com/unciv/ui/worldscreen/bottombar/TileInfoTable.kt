package com.unciv.ui.worldscreen.bottombar

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.utils.Align
import com.unciv.UncivGame
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.map.TileInfo
import com.unciv.ui.civilopedia.CivilopediaScreen
import com.unciv.ui.civilopedia.FormattedLine.IconDisplay
import com.unciv.ui.civilopedia.MarkupRenderer
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.extensions.addBorderAllowOpacity
import com.unciv.ui.utils.extensions.darken
import com.unciv.ui.utils.extensions.toLabel
import com.unciv.ui.worldscreen.commandPanelWidth

class TileInfoTable(private val viewingCiv :CivilizationInfo) : Table(BaseScreen.skin) {
    init {
        background = BaseScreen.skinStrings.getUiBackground(
            "WorldScreen/TileInfoTable",
            tintColor = BaseScreen.skinStrings.skinConfig.baseColor.darken(0.5f)
        )
    }

    /** Даёт осмотреть клетку за пределами разведки только при включённом полном обзоре. */
    internal fun updateTileTable(tile: TileInfo?) {
        clearChildren()
        val game = UncivGame.Current
        val world = game.worldScreen
        val observe = world?.mapVisualization?.observingMap == true
        val visible =
            tile != null && (observe || game.viewEntireMapForDebug || viewingCiv.hasExplored(tile))
        val openLink: (String) -> Unit = { link ->
            game.pushScreen(CivilopediaScreen(viewingCiv.gameInfo.ruleSet, link = link))
        }
        if (game.settings.skin == "Minimal" && world != null) {
            background = com.unciv.ui.worldscreen.worldParchment()
            top().left()
            val available = (world.commandPanelWidth() - 24f).coerceAtLeast(72f)
            if (tile != null && visible) {
                add(
                    com.unciv.ui.worldscreen.WorldLandCard(
                        tile,
                        viewingCiv,
                        available,
                        openLink
                    )
                ).width(available).row()
                if (game.viewEntireMapForDebug) add(tile.position.run { "(${x.toInt()},${y.toInt()})" }
                    .toLabel(Color.DARK_GRAY, 12)).left()
            } else add("Select a tile".toLabel(Color.valueOf("625B45"), 15).apply { wrap = true })
                .width(available).pad(4f)
            pack()
            return
        }
        if (tile != null && visible) {
            add(getStatsTable(tile))
            val viewer = if (observe && tile.getOwner() !== viewingCiv) null else viewingCiv
            add(
                MarkupRenderer.render(
                    tile.toMarkup(viewer), padding = 0f,
                    iconDisplay = IconDisplay.None, linkAction = openLink
                )
            ).pad(5f).row()
            if (game.viewEntireMapForDebug) add(tile.position.run { "(${x.toInt()},${y.toInt()})" }
                .toLabel()).colspan(2).pad(5f)
        }
        pack()
        addBorderAllowOpacity(1f, Color.WHITE)
    }

    fun getStatsTable(tile: TileInfo): Table {
        val table = Table()
        table.defaults().pad(2f)

        // padLeft = padRight + 5: for symmetry. An extra 5 for the distance yield number to
        // tile text comes from the pad up there in updateTileTable
        for ((key, value) in tile.getTileStats(viewingCiv)) {
            table.add(ImageGetter.getStatIcon(key.name))
                .size(20f).align(Align.right).padLeft(10f)
            table.add(value.toInt().toLabel())
                .align(Align.left).padRight(5f)
            table.row()
        }
        return table
    }
}
