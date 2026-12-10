package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.ui.heroscreen.HeroOverviewScreen
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.toTextButton
import com.unciv.ui.utils.extensions.toLabel

/** Правая колонка карты. Игровыми командами и выбором по-прежнему владеют переданные виджеты. */
internal class WorldCommandDock(
    private val screen: WorldScreen,
    private val minimap: Actor,
    research: Actor,
    selection: Actor,
    private val orders: Actor,
    turn: Actor,
    private val land: Actor
) : Table() {
    private val content = Table()
    private val cities = Table()
    private val heroes = Table()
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
    private val sectionInset = 5f
    private val sectionFrame = minimalSectionFrame()
    /** У Minimal свои углы и прямые планки; их экранная толщина постоянна для всех трёх секций. */
    private fun minimalSectionFrame(): com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable {
        val skin = BaseScreen.skin
        val path = com.unciv.ui.utils.RoyalUi.assetRoot + "ui/frames/minimal/border.png"
        val key = "world-command-minimal-frame"
        val type = com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable::class.java
        if (skin.has(key, type)) return skin.get(key, type)
        val textureType = com.badlogic.gdx.graphics.Texture::class.java
        val texture = if (skin.has(path, textureType)) skin.get(path, textureType) else {
            com.badlogic.gdx.graphics.Texture(com.badlogic.gdx.Gdx.files.internal(path)).also {
                it.setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Linear, com.badlogic.gdx.graphics.Texture.TextureFilter.Linear)
                skin.add(path, it, textureType)
            }
        }
        val patch = com.badlogic.gdx.graphics.g2d.NinePatch(texture, 52, 52, 50, 50).apply { scale(0.12f, 0.12f) }
        return com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable(patch).also { skin.add(key, it, type) }
    }

    private val mapView = WorldDockMinimap(minimap as Table)
    private val mapSection = framedSection(mapView)
    private val mapCell = content.add(mapSection)
    private val contextSection = framedSection(contextScroll)

    /** Кант закреплён вокруг виджета и остаётся на месте при прокрутке содержимого. */
    private fun framedSection(actor: Actor) = Table().apply {
        background = sectionFrame
        pad(sectionInset)
        touchable = Touchable.childrenOnly
        add(actor).minSize(0f).grow()
    }
    private val researchRow = research as TechPolicyDiplomacyButtons
    private val commandRow: Table
    private val heroCard = WorldHeroCard(screen)
    private val heroContext = Table().apply {
        top().left()
        add(heroCard).growX().row()
        add(orders).left().row()
    }
    private var inspectedHero: MapUnit? = null
    private var portraitSelected = false
    private val heroRows = linkedMapOf<MapUnit, WorldHeroSelector>()

    private fun selectHero(hero: MapUnit) {
        if (hero !in screen.viewingCiv.getCivUnits()) return
        val units = screen.bottomUnitTable
        if (units.selectedUnit !== hero || units.selectedUnits.size != 1) {
            screen.mapHolder.removeUnitActionOverlay()
            units.selectUnit(hero)
            units.selectedUnitHasChanged = true
            screen.mapHolder.setCenterPosition(hero.currentTile.position, immediately = false, selectUnit = false)
        }
        portraitSelected = true
        inspectHero(hero)
    }

    /** Сохраняет строки между обновлениями, чтобы прокрутка и двойной клик переживали выбор героя. */
    private fun refreshHeroes(width: Float) {
        val units = screen.viewingCiv.getCivUnits().toList()
        if (heroRows.keys.toList() != units) {
            val previous = heroRows.toMap()
            heroes.clearChildren()
            heroRows.clear()
            for (unit in units) {
                val item = previous[unit] ?: WorldHeroSelector(::selectHero) { hero ->
                    if (screen.canChangeState && hero === screen.bottomUnitTable.selectedUnit)
                        screen.game.pushScreen(HeroOverviewScreen(hero))
                }
                heroRows[unit] = item
                heroes.add(item).minWidth(0f).growX().row()
            }
        }
        for ((unit, item) in heroRows) item.update(unit, width)
    }
    private fun inspectHero(hero: MapUnit?) {
        if (inspectedHero !== hero) contextScroll.scrollY = 0f
        inspectedHero = hero
        screen.shouldUpdate = true
    }

    /** Осмотр клетки учитывает героя в городе при сохранении обычного выбора для приказов. */
    fun inspectTile(tile: TileInfo) {
        portraitSelected = false
        val selected = screen.bottomUnitTable.selectedUnit
        val hero = selected?.takeIf { it.currentTile === tile }
            ?: tile.getUnits().firstOrNull { it.civInfo === screen.viewingCiv || screen.viewingCiv.isSpectator() }
        inspectHero(hero)
    }

    private val citiesCell: com.badlogic.gdx.scenes.scene2d.ui.Cell<Table>
    private var lastCities = emptyList<com.unciv.logic.city.CityInfo>()

    init {
        // WorldScreen хранит текущий выбор в этой таблице даже после снятия виджета со сцены.
        selection.remove()
        name = "worldCommandDock"
        touchable = Touchable.childrenOnly
        content.touchable = Touchable.enabled
        content.background = (com.unciv.ui.images.ImageGetter.getWhiteDot().drawable as com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable).tint(Color.valueOf("A38B5A"))
        content.pad(1f)
        scroll.style = ScrollPane.ScrollPaneStyle(scroll.style).apply { background = null }
        scroll.setScrollingDisabled(true, false)
        scroll.setScrollbarsOnTop(true)
        rows.top()
        rows.background = worldParchment()
        rows.add(cityToggle).growX().row()
        citiesCell = rows.add(cities).growX()
        rows.row()
        rows.add(heroes).growX().row()

        contextScroll.style = ScrollPane.ScrollPaneStyle(contextScroll.style)
            .apply { background = worldParchment() }
        contextScroll.setScrollingDisabled(true, false)
        (research as Table).background = worldParchment()
        content.row()
        content.add(research).minWidth(0f).growX().row()

        commandRow = Table().apply {
            background = worldParchment()
            add(researchRow.dockResearchButton).minWidth(0f).growX().spaceBottom(3f).row()
            add(turn).minWidth(0f).growX().row()
        }
        content.add(commandRow).minWidth(0f).growX().padTop(1f).row()
        content.add(framedSection(scroll)).minWidth(0f).minHeight(0f).grow().row()
        content.add(contextSection).minWidth(0f).growX().row()
        add(handle).width(30f).height(52f)
        add(content).grow()
        cityToggle.onClick { citiesOpen = !citiesOpen; screen.shouldUpdate = true }
        handle.onClick { collapsed = !collapsed; screen.shouldUpdate = true }
    }

    fun refresh() {
        val height = screen.topBar.y.coerceAtLeast(1f)
        val panelWidth = screen.commandPanelWidth()
        val innerWidth = (panelWidth - content.padLeft - content.padRight).coerceAtLeast(1f)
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
            cityListUpdate@ run {
                cities.isVisible = citiesOpen && entries.isNotEmpty()
                citiesCell.minWidth(0f).growX().height(if (cities.isVisible) cities.prefHeight else 0f)
            }
            rows.getCell(cityToggle).minWidth(0f).growX()
            val sectionWidth = (innerWidth - 2f * sectionInset).coerceAtLeast(1f)
            refreshHeroes(sectionWidth)
            val hero = inspectedHero?.takeIf {
                (it.civInfo === screen.viewingCiv || screen.viewingCiv.isSpectator()) && it in it.getTile().getUnits()
            }
            inspectedHero = hero
            heroCard.update(hero, sectionWidth)
            orders.isVisible = hero != null && hero === screen.bottomUnitTable.selectedUnit && screen.canChangeState
            heroContext.getCell(orders).height(if (orders.isVisible) (orders as Table).prefHeight else 0f)
            mapSection.isVisible = minimap.isVisible
            val mapHeight = if (mapSection.isVisible)
                minOf(mapView.heightForWidth(sectionWidth) + 2f * sectionInset, height * 0.34f)
            else 0f
            mapCell.width(innerWidth).height(mapHeight)
            mapView.invalidate()
            val contextHeight = if (contextScroll.actor?.name != "story-chatter") {
                val wanted = contextScroll.prefHeight + 2f * sectionInset
                val fixed = mapHeight + researchRow.prefHeight + commandRow.prefHeight
                val budget = (height - fixed - minOf(72f, height * 0.15f) - 6f).coerceAtLeast(1f)
                minOf(wanted, budget)
            } else minOf(innerWidth, height * 0.20f)
            contextCell.width(innerWidth).height(contextHeight)
            rows.invalidateHierarchy()
        }
        invalidate()
        validate()
    }

    val coveredWidth: Float get() = if (collapsed) 0f else width - 30f
    private val contextCell = checkNotNull(content.getCell(contextSection))

    fun showContext(requested: Actor, battle: Actor) {
        val actor = when {
            requested !== land -> requested
            battle.isVisible && !(portraitSelected && inspectedHero === screen.bottomUnitTable.selectedUnit && inspectedHero != null) -> battle
            inspectedHero != null -> heroContext
            else -> land
        }
        if (contextScroll.actor === actor && actor.parent === contextScroll) return
        contextScroll.actor = actor
        contextScroll.scrollY = 0f
        contextScroll.updateVisualScroll()
        if (actor.name == "story-chatter" || actor === battle) collapsed = false
        refresh()
        val selector = heroRows[screen.bottomUnitTable.selectedUnit]
        if (actor === battle && selector != null) {
            // Длинная сводка сужает видимую часть списка. Оставляем портрет доступным для возврата к герою.
            scroll.validate()
            rows.validate()
            scroll.scrollTo(heroes.x + selector.x, heroes.y + selector.y, selector.width, selector.height)
            scroll.updateVisualScroll()
        }
    }
}

/** Ширина правой колонки в логических единицах игрового экрана. */
internal fun WorldScreen.commandPanelWidth(): Float = if (stage.width < 760f)
    minOf(252f, stage.width * 0.70f)
else ((topBar.y - 60f) * 0.28f).coerceIn(220f, 300f)
