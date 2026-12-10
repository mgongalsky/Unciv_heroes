package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.city.CityInfo
import com.unciv.ui.cityscreen.CityScreen
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.toLabel
import com.unciv.models.translations.tr

/** Строка городского списка показывает актуальную стройку и население города. */
internal class WorldCityRow(val city: CityInfo, screen: WorldScreen) : Table() {
    private val title = "".toLabel(Color.valueOf("405F69"), 17)
    private val project = "".toLabel(Color.valueOf("645C47"), 13)
    private val population = "".toLabel(Color.valueOf("79643B"), 17)

    init {
        background = worldParchment()
        touchable = Touchable.enabled
        pad(3f, 6f, 3f, 6f)
        add(WorldDockArt.image("item-townhall")).size(27f).padRight(5f)
        title.setEllipsis(true)
        project.setEllipsis(true)
        val description = Table().apply {
            add(title).minWidth(0f).growX().left().row()
            add(project).minWidth(0f).growX().left()
        }
        add(description).minWidth(0f).growX()
        add(population).padLeft(4f)
        onClick { screen.game.pushScreen(CityScreen(city)) }
    }

    fun refresh() {
        title.setText(city.name.tr())
        val current = city.cityConstructions.currentConstructionFromQueue
        project.setText((current.ifBlank { "Pick construction" }).tr())
        population.setText(city.population.population.toString())
    }
}
