package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.ui.cityscreen.CityScreen
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.toTextButton
import com.unciv.ui.utils.extensions.toLabel
import com.unciv.models.translations.tr

/** Правая колонка карты. Игровыми командами и выбором по-прежнему владеют переданные виджеты. */
internal class WorldCommandDock(
    private val screen: WorldScreen,
    private val minimap: Actor,
    research: Actor,
    private val selection: Actor,
    private val orders: Actor,
    turn: Actor,
    land: Actor
) : Table() {
    private val content = Table()
    private val cities = Table()
    private val cityList = ScrollPane(cities, BaseScreen.skin)
    private val cityToggle = Table().apply {
        background = worldParchment()
        touchable = Touchable.enabled
        pad(3f, 7f, 2f, 7f)
        add("Cities".toLabel(Color.valueOf("635438"), 13)).left().expandX()
        add("".toLabel(Color.valueOf("425F66"), 14))
    }
    private val handle = ">".toTextButton()
    private var collapsed = screen.stage.width < 760f
    private var citiesOpen = true
    private val rows = Table()
    private val scroll = ScrollPane(rows, BaseScreen.skin)
    private val contextScroll = ScrollPane(land, BaseScreen.skin)
    private val mapCell = content.add(WorldDockMinimap(minimap as Table))
    private val heroCard = WorldHeroCard(screen)
    private var detailsOpen = false
    private val detailsToggle = "Details".toLabel(Color.valueOf("496572"), 13).apply {
        touchable = Touchable.enabled
        onClick { detailsOpen = !detailsOpen; screen.shouldUpdate = true }
    }
    private val selectionCell: com.badlogic.gdx.scenes.scene2d.ui.Cell<Actor>
    private val ordersCell: com.badlogic.gdx.scenes.scene2d.ui.Cell<Actor>
    private val citiesCell: com.badlogic.gdx.scenes.scene2d.ui.Cell<ScrollPane>
    private var lastCities = emptyList<com.unciv.logic.city.CityInfo>()

    init {
        name = "worldCommandDock"
        touchable = Touchable.childrenOnly
        content.touchable = Touchable.enabled
        content.background = BaseScreen.skinStrings.getUiBackground(
            "WorldScreen/CommandDock",
            tintColor = Color.valueOf("354A3B")
        )
        content.pad(5f)
        rows.top()
        rows.background = worldParchment()
        rows.add(cityToggle).growX().row()
        citiesCell = rows.add(cityList).growX()
        rows.row()
        rows.add(heroCard).growX().row()
        rows.add(detailsToggle).growX().padLeft(6f).row()
        selectionCell = rows.add(selection)
        rows.row()
        ordersCell = rows.add(orders)
        rows.row()
        cityList.setScrollingDisabled(true, false)
        contextScroll.style = ScrollPane.ScrollPaneStyle(contextScroll.style)
            .apply { background = worldParchment() }
        contextScroll.setScrollingDisabled(true, false)
        content.row()
        content.add(research).minWidth(0f).growX().row()
        content.add(scroll).minWidth(0f).minHeight(0f).grow().row()
        val turnRow = Table().apply {
            background = worldParchment()
            add(turn).minWidth(0f).expandX().right().pad(2f)
        }
        content.add(turnRow).minWidth(0f).growX().padTop(2f).row()
        content.add(contextScroll).minWidth(0f).growX().padTop(2f).row()
        add(handle).width(30f).height(52f)
        add(content).grow()
        cityToggle.onClick { citiesOpen = !citiesOpen; screen.shouldUpdate = true }
        handle.onClick { collapsed = !collapsed; screen.shouldUpdate = true }
    }

    fun refresh() {
        val height = screen.topBar.y.coerceAtLeast(1f)
        val panelWidth = screen.commandPanelWidth()
        val innerWidth = (panelWidth - 12f).coerceAtLeast(1f)
        val width = if (collapsed) 30f else panelWidth + 30f
        content.isVisible = !collapsed
        getCell(content).width(if (collapsed) 0f else panelWidth).minWidth(0f)
        handle.setText(if (collapsed) "<" else ">")
        setBounds(screen.stage.width - width, 0f, width, height)
        if (!collapsed) {
            val entries = screen.viewingCiv.cities
            if (entries != lastCities) {
                lastCities = entries.toList()
                cities.clearChildren()
                for (city in entries) cities.add(WorldCityRow(city, screen)).minWidth(0f).growX()
                    .row()
            }
            for (row in cities.children) (row as WorldCityRow).refresh()
            val count = cityToggle.children.peek() as com.badlogic.gdx.scenes.scene2d.ui.Label
            count.setText("${entries.size}  ${if (citiesOpen) "▾" else "›"}")
            cityList.isVisible = citiesOpen && entries.isNotEmpty()
            citiesCell.width(innerWidth)
                .height(if (cityList.isVisible) minOf(cities.prefHeight, height * 0.15f) else 0f)
            rows.getCell(cityToggle).width(innerWidth)
            heroCard.update(screen.bottomUnitTable.selectedUnit, innerWidth)
            mapCell.size(if (minimap.isVisible) minOf(innerWidth, height * 0.22f) else 0f)
            mapCell.actor.invalidate()
            contextCell.width(innerWidth).height(minOf(innerWidth, height * 0.20f))
            val hasSelection =
                    screen.bottomUnitTable.selectedUnit != null || screen.bottomUnitTable.selectedCity != null
            detailsToggle.isVisible = hasSelection
            detailsToggle.setText("Details".tr() + if (detailsOpen) " ▾" else " ›")
            rows.getCell(detailsToggle).height(if (hasSelection) 20f else 0f)
            selection.isVisible = hasSelection && detailsOpen
            selectionCell.width(if (selection.isVisible) (selection as Table).prefWidth else 0f)
                .height(if (selection.isVisible) (selection as Table).prefHeight else 0f)
            ordersCell.height(if (orders.isVisible) (orders as Table).prefHeight else 0f)
            rows.invalidateHierarchy()
        }
        invalidate()
        validate()
    }

    val coveredWidth: Float get() = if (collapsed) 0f else width - 30f
    private val contextCell = checkNotNull(content.getCell(contextScroll))

    fun showContext(actor: Actor) {
        if (contextScroll.actor === actor && actor.parent === contextScroll) return
        contextScroll.actor = actor
        contextScroll.scrollY = 0f
        contextScroll.updateVisualScroll()
        if (actor.name == "story-chatter") collapsed = false
        refresh()
    }
}

/** Ширина правой колонки в логических единицах игрового экрана. */
internal fun WorldScreen.commandPanelWidth(): Float = if (stage.width < 760f)
    minOf(252f, stage.width * 0.70f)
else ((topBar.y - 60f) * 0.28f).coerceIn(220f, 300f)
