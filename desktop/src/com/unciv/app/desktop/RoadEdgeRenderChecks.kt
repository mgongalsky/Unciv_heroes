package com.unciv.app.desktop

import com.unciv.logic.Direction
import com.unciv.logic.HexMath
import com.unciv.logic.map.MapShape
import com.unciv.logic.map.MapSizeNew
import com.unciv.logic.map.RoadStatus
import com.unciv.logic.map.TileMap
import com.unciv.models.metadata.BaseRuleset
import com.unciv.models.ruleset.RulesetCache
import com.unciv.ui.tilegroups.TileGroup
import com.unciv.ui.tilegroups.TileSetStrings
import com.unciv.ui.utils.BaseScreen

/** Проверяет реальное обновление дорожного слоя у границы и через шов карты. */
internal object RoadEdgeRenderChecks {
    fun open(screen: BaseScreen) {
        // Выполняем проверку после создания экрана, вне корутины загрузки игры.
        com.badlogic.gdx.Gdx.app.postRunnable {
            val rules =
                    RulesetCache.getComplexRuleset(linkedSetOf(), BaseRuleset.Civ_V_GnK.fullName)
            val strings = TileSetStrings()
            for (wrap in listOf(false, true)) {
                val map = TileMap(12, 8, rules, wrap)
                map.mapParameters.apply {
                    shape = MapShape.rectangular
                    mapSize = MapSizeNew(12, 8)
                    worldWrap = wrap
                }
                val edge = map.values.firstOrNull { tile ->
                    val p = HexMath.oneStepTowards(tile.position, Direction.TopRight)
                    p !in map && (!wrap || map.getIfTileExistsOrNull(
                        p.x.toInt(),
                        p.y.toInt()
                    ) != null)
                } ?: error("Не найдена граничная клетка, замыкание=$wrap")
                val p = HexMath.oneStepTowards(edge.position, Direction.TopRight)
                val across = map.getIfTileExistsOrNull(p.x.toInt(), p.y.toInt())
                check((across != null) == wrap)
                val other = across ?: checkNotNull(edge.neighbors.firstOrNull()) {
                    "У граничной клетки ${edge.position} нет соседей"
                }
                val group = TileGroup(edge, strings)
                group.setPosition(if (wrap) 300f else 150f, 180f)
                screen.stage.addActor(group)
                fun verify(expected: Int) {
                    group.update(null, false, false)
                    val count =
                            group.terrainFeatureLayerGroup.children.count { it.name == "RoadImage" }
                    check(count == expected) {
                        "Граница ${edge.position}, замыкание=$wrap, дорожных спрайтов $count вместо $expected"
                    }
                }
                edge.roadStatus = RoadStatus.Road
                verify(0)
                other.roadStatus = RoadStatus.Road
                verify(1)
                verify(1)
                other.roadStatus = RoadStatus.None
                verify(0)
                other.roadStatus = RoadStatus.Road
                verify(1)
                edge.roadStatus = RoadStatus.None
                verify(0)
                edge.roadStatus = RoadStatus.Road
                verify(1)
            }
        }
    }
}
