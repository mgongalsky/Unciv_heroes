package com.unciv.ui.cityscreen

import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.utils.Align
import com.unciv.UncivGame
import com.unciv.logic.army.ArmyManager
import com.unciv.logic.automation.Automation
import com.unciv.logic.city.CityInfo
import com.unciv.logic.city.IConstruction
import com.unciv.logic.army.TroopInfo
import com.unciv.logic.map.TileInfo
import com.unciv.models.UncivSound
import com.unciv.models.ruleset.Building
import com.unciv.models.ruleset.tile.TileImprovement
import com.unciv.models.ruleset.unique.LocalUniqueCache
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.models.stats.Stat
import com.unciv.ui.army.ArmyView
import com.unciv.ui.army.TroopArmyView
import com.unciv.ui.audio.CityAmbiencePlayer
import com.unciv.ui.audio.SoundPlayer
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.map.TileGroupMap
import com.unciv.ui.popup.ToastPopup
import com.unciv.ui.tilegroups.TileSetStrings
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.KeyCharAndCode
import com.unciv.ui.utils.RecreateOnResize
import com.unciv.ui.utils.ZoomableScrollPane
import com.unciv.ui.utils.extensions.disable
import com.unciv.ui.utils.extensions.keyShortcuts
import com.unciv.ui.utils.extensions.onActivation
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.packIfNeeded
import com.unciv.ui.utils.extensions.toTextButton
import com.unciv.ui.worldscreen.WorldScreen
import com.unciv.ui.utils.extensions.toLabel

class CityScreen(
    internal val city: CityInfo,
    initSelectedConstruction: IConstruction? = null,
    initSelectedTile: TileInfo? = null,
    internal val context: CityScreenContext = CityScreenContext.fromWorld()
): BaseScreen(), RecreateOnResize {
    private var heroPageArmyView: ArmyView? = null
    private var heroDetailsTable: com.unciv.ui.heroscreen.HeroDetailsTable? = null
    private var heroSupplyTable: CityHeroSupplyTable? = null
    private val heroSupplyAdapter by lazy { CityHeroSupplyAdapter(this) }
    private var buildingsTable: CityBuildingsTable? = null
    private var compactHeader: CityCompactHeader? = null
    private var compactRoot: Table? = null
    private var compactPager: com.unciv.ui.utils.TabbedPager? = null

    companion object {
        /** Distance from stage edges to floating widgets */
        const val posFromEdge = 5f

        /** Size of the decoration icons shown besides the raze button */
        const val wltkIconSize = 40f
    }

    /** Сохраняет прежний снимок разрешения при открытии, не требуя мирового экрана. */
    val canChangeState = context.canChangeState()

    /** Проверки хода в дочерних панелях используют тот же источник, что и сам экран. */
    val isPlayersTurn: Boolean
        get() = context.isPlayersTurn()

    // Clockwise from the top-left

    /** Displays current production, production queue and available productions list
     *  Not a widget, but manages two: construction queue, info toggle button, buy buttons
     *  in a Table holder on upper LEFT, and available constructions in a ScrollPane lower LEFT.
     */
    internal var constructionsTable = CityConstructionsTable(this)

    /** Displays raze city button - sits on TOP CENTER */
    private var razeCityButtonHolder = Table()

    /** Displays city stats info */
    private var cityStatsTable = CityStatsTable(this)

    /** Displays tile info, alternate with selectedConstructionTable - sits on BOTTOM RIGHT */
    private var tileTable = CityScreenTileTable(this)

    /** Displays selected construction info, alternate with tileTable - sits on BOTTOM RIGHT */
    private var selectedConstructionTable = ConstructionInfoTable(this)


    /** Displays visiting hero information, mainly his army - sits on BOTTOM RIGHT */
    internal var visitingHeroTable = VisitingHeroTable(this)
    // TODO: we need to move this to model level. probably recheck after each move of unit
    internal val visitingHero = city.getVisitingHero()


    /** View class handler for city garrison */
    internal var armyManager = ArmyManager(city.garrisonInfo, visitingHero?.army) // Create ArmyManager with the city's garrisonInfo
    internal var garrisonView = ArmyView(city.garrisonInfo, armyManager, this) // Pass the ArmyManager to the ArmyView

        //  val visitingArmyView: ArmyView?
  //      get() = visitingHero?.let { ArmyView(it.army, armyManager) }
    private val visitingArmyView = ArmyView(visitingHero?.army, armyManager, this)

    /** Currently selected troop no matter in garrison or visiting hero */
    internal var currTroop : TroopInfo? = null

    /** Flag showing if current selected troop in the garrison (true) or in visiting hero army (false) */
    internal var isGarrisonSelected: Boolean = false


    /** Displays city name, allows switching between cities - sits on BOTTOM CENTER */
    private var cityPickerTable = CityScreenCityPickerTable(this)

    /** Button for exiting the city - sits on BOTTOM CENTER */
    private val exitCityButton = "Exit city".toTextButton().apply {
        labelCell.pad(10f)
        keyShortcuts.add(KeyCharAndCode.BACK)
        onActivation {
            exit()
        }
    }


    /** Holds City tiles group*/
    private var tileGroups = ArrayList<CityTileGroup>()

    /** The ScrollPane for the background map view of the city surroundings */
    private val mapScrollPane = ZoomableScrollPane()

    /** Support for [UniqueType.CreatesOneImprovement] - need user to pick a tile */
    class PickTileForImprovementData (
        val building: Building,
        val improvement: TileImprovement,
        val isBuying: Boolean,
        val buyStat: Stat
    )

    // The following fields control what the user selects
    var selectedConstruction: IConstruction? = initSelectedConstruction
        private set
    var selectedTile: TileInfo? = initSelectedTile
        private set
    /** If set, we are waiting for the user to pick a tile for [UniqueType.CreatesOneImprovement] */
    var pickTileData: PickTileForImprovementData? = null
    /** A [Building] with [UniqueType.CreatesOneImprovement] has been selected _in the queue_: show the tile it will place the improvement on */
    private var selectedQueueEntryTargetTile: TileInfo? = null
    /** Cached city.expansion.chooseNewTileToOwn() */
    // val should be OK as buying tiles is what changes this, which would re-create the whole CityScreen
    private val nextTileToOwn = city.expansion.chooseNewTileToOwn()

    private val cityAmbiencePlayer = CityAmbiencePlayer(city)

    init {
        if (visitingArmyView.isHero()) {
            garrisonView.setExchangeArmyView(visitingArmyView)
            visitingArmyView.setExchangeArmyView(garrisonView)
        }
        if (city.isWeLoveTheKingDayActive() && UncivGame.Current.settings.citySoundsVolume > 0)
            SoundPlayer.play(UncivSound("WLTK"))
        if (context.recordTutorialTasks)
            UncivGame.Current.settings.addCompletedTutorialTask("Enter city screen")

        addTiles()
        stage.addActor(cityStatsTable)
        constructionsTable.addActorsToStage()
        garrisonView.bottom().left()
        stage.addActor(garrisonView)
        visitingArmyView.setPosition(posFromEdge, posFromEdge, Align.bottomLeft)
        stage.addActor(selectedConstructionTable)
        stage.addActor(tileTable)
        if (visitingArmyView.isHero()) stage.addActor(visitingArmyView)
        stage.addActor(cityPickerTable)
        stage.addActor(exitCityButton)
        // Оба входа используют один экран и те же экземпляры игровых панелей.
        if (game.settings.skin == "Minimal") createCompactLayout()
        update()
        globalShortcuts.add(Input.Keys.LEFT) { page(-1) }
        globalShortcuts.add(Input.Keys.RIGHT) { page(1) }
    }

    internal fun update(triggeredByArmyView: Boolean = false) {
        // Recalculate Stats
        city.cityStats.update()
        if (compactPager == null && game.settings.skin == "Minimal" && stage.width < 900f)
            createCompactLayout()
        if (compactPager != null) {
            updateCompactLayout(triggeredByArmyView)
            return
        }

        constructionsTable.isVisible = true
        constructionsTable.update(selectedConstruction)

        // Bottom right: Tile or selected construction info
        tileTable.update(selectedTile)
        tileTable.setPosition(stage.width - posFromEdge, posFromEdge, Align.bottomRight)
        selectedConstructionTable.update(selectedConstruction)
        selectedConstructionTable.setPosition(stage.width - posFromEdge, posFromEdge, Align.bottomRight)
        //visitingHeroTable.update()
        //visitingHeroTable.setPosition(stage.width - posFromEdge, posFromEdge, Align.bottomRight)

        if(!triggeredByArmyView) {
            if (visitingArmyView.isHero()) {
                visitingArmyView.isVisible = true
                visitingArmyView.updateView()
                // Position visiting army view in center horizontally, same level as garrison (bottom)
                val armyViewWidth = visitingArmyView.packIfNeeded().width
                val centerX = stage.width / 2
                visitingArmyView.setPosition(
                    centerX - armyViewWidth / 2,
                    posFromEdge,  // Same bottom level as garrison
                    Align.bottomLeft
                )
            } else
                visitingArmyView.isVisible = false
        }

        // In portrait mode only: calculate already occupied horizontal space
        val rightMargin = when {
            !isPortrait() -> 0f
            selectedTile != null -> tileTable.packIfNeeded().width
            selectedConstruction != null -> selectedConstructionTable.packIfNeeded().width
            else -> posFromEdge
        }
        val leftMargin = when {
            !isPortrait() -> 0f
            else -> constructionsTable.getLowerWidth()
        }

        // Bottom center: Name, paging, exit city button
        val centeredX = (stage.width - leftMargin - rightMargin) / 2 + leftMargin
        // Raise buttons to avoid overlap with visiting army view (which is now at bottom level)
        val bottomOffset = if (visitingArmyView.isHero()) {
            val armyHeight = visitingArmyView.packIfNeeded().height
            armyHeight + 20f  // Army height plus some padding
        } else 10f
        exitCityButton.setPosition(centeredX, bottomOffset, Align.bottom)
        cityPickerTable.update()
        cityPickerTable.setPosition(centeredX, exitCityButton.top + 10f, Align.bottom)

        updateCityStatsTable()

        // Top center: Annex/Raze button
        updateAnnexAndRazeCityButton()

        // Rest of screen: Map of surroundings
        updateTileGroups()
        if (isPortrait()) mapScrollPane.apply {
            // center scrolling so city center sits more to the bottom right
            scrollX = (maxX - constructionsTable.getLowerWidth() - posFromEdge) / 2
            scrollY = (maxY - cityStatsTable.packIfNeeded().height - posFromEdge + cityPickerTable.top) / 2
            updateVisualScroll()
        }
    }

    fun updateCityStatsTable() {
        compactPager?.let { pager ->
            val availableHeight = (pager.height - pager.minHeight - 24f).coerceAtLeast(100f)
            cityStatsTable.update(availableHeight)
            cityStatsTable.constrainPanelHeight(availableHeight)
            compactRoot?.invalidateHierarchy()
            return
        }
        var statsHeight = stage.height - posFromEdge * 2
        if (selectedTile != null)
            statsHeight -= tileTable.height + 10f
        if (selectedConstruction != null)
            statsHeight -= selectedConstructionTable.height + 10f
        cityStatsTable.update(statsHeight)
        cityStatsTable.constrainPanelHeight(statsHeight)
        cityStatsTable.setPosition(
            stage.width - posFromEdge,
            stage.height - posFromEdge,
            Align.topRight
        )
    }

    fun canCityBeChanged(): Boolean {
        return canChangeState && !city.isPuppet
    }

    private fun updateTileGroups() {
        val cityUniqueCache = LocalUniqueCache()
        fun isExistingImprovementValuable(tileInfo: TileInfo, improvementToPlace: TileImprovement): Boolean {
            if (tileInfo.improvement == null) return false
            val civInfo = city.civInfo
            val existingStats = tileInfo.getImprovementStats(
                tileInfo.getUnpillagedTileImprovement()!!,
                civInfo,
                city,
                cityUniqueCache
            )
            val replacingStats = tileInfo.getImprovementStats(
                improvementToPlace,
                civInfo,
                city,
                cityUniqueCache
            )
            return Automation.rankStatsValue(existingStats, civInfo) > Automation.rankStatsValue(replacingStats, civInfo)
        }

        fun getPickImprovementColor(tileInfo: TileInfo): Pair<Color, Float> {
            val improvementToPlace = pickTileData!!.improvement
            return when {
                tileInfo.isMarkedForCreatesOneImprovement() -> Color.BROWN to 0.7f
                !tileInfo.canBuildImprovement(improvementToPlace, city.civInfo) -> Color.RED to 0.4f
                isExistingImprovementValuable(tileInfo, improvementToPlace) -> Color.ORANGE to 0.5f
                tileInfo.improvement != null -> Color.YELLOW to 0.6f
                tileInfo.turnsToImprovement > 0 -> Color.YELLOW to 0.6f
                else -> Color.GREEN to 0.5f
            }
        }
        for (tileGroup in tileGroups) {
            tileGroup.update()
            tileGroup.hideHighlight()
            when {
                tileGroup.tileInfo == selectedTile && pickTileData == null ->
                    tileGroup.showHighlight(Color.valueOf("E8D59A"), 0.65f)
                tileGroup.tileInfo == nextTileToOwn -> {
                    tileGroup.showHighlight(Color.PURPLE)
                    tileGroup.setColor(0f, 0f, 0f, 0.7f)
                }
                /** Support for [UniqueType.CreatesOneImprovement] */
                tileGroup.tileInfo == selectedQueueEntryTargetTile ->
                    tileGroup.showHighlight(Color.BROWN, 0.7f)
                pickTileData != null && city.tiles.contains(tileGroup.tileInfo.position) ->
                    getPickImprovementColor(tileGroup.tileInfo).run { tileGroup.showHighlight(first, second) }
            }
        }
    }

    private fun updateAnnexAndRazeCityButton() {
        razeCityButtonHolder.clear()

        fun addWltkIcon(name: String, apply: Image.() -> Unit = {}) =
                razeCityButtonHolder.add(ImageGetter.getImage(name).apply(apply)).size(wltkIconSize)

        if (city.isWeLoveTheKingDayActive()) {
            addWltkIcon("OtherIcons/WLTK LR") { color = Color.GOLD }
            addWltkIcon("OtherIcons/WLTK 1") { color = Color.FIREBRICK }.padRight(10f)
        }

        if (city.isPuppet) {
            val annexCityButton = "Annex city".toTextButton()
            annexCityButton.labelCell.pad(10f)
            annexCityButton.onClick {
                city.annexCity()
                update()
            }
            if (!canChangeState) annexCityButton.disable()
            razeCityButtonHolder.add(annexCityButton) //.colspan(cityPickerTable.columns)
        } else if (!city.isBeingRazed) {
            val razeCityButton = "Raze city".toTextButton()
            razeCityButton.labelCell.pad(10f)
            razeCityButton.onClick { city.isBeingRazed = true; update() }
            if (!canChangeState || !city.canBeDestroyed())
                razeCityButton.disable()

            razeCityButtonHolder.add(razeCityButton) //.colspan(cityPickerTable.columns)
        } else {
            val stopRazingCityButton = "Stop razing city".toTextButton()
            stopRazingCityButton.labelCell.pad(10f)
            stopRazingCityButton.onClick { city.isBeingRazed = false; update() }
            if (!canChangeState) stopRazingCityButton.disable()
            razeCityButtonHolder.add(stopRazingCityButton) //.colspan(cityPickerTable.columns)
        }

        if (city.isWeLoveTheKingDayActive()) {
            addWltkIcon("OtherIcons/WLTK 2") { color = Color.FIREBRICK }.padLeft(10f)
            addWltkIcon("OtherIcons/WLTK LR") {
                color = Color.GOLD
                scaleX = -scaleX
                originX = wltkIconSize * 0.5f
            }
        }

        razeCityButtonHolder.pack()
        val centerX = if (!isPortrait()) stage.width / 2
        else constructionsTable.getUpperWidth()
            .let { it + (stage.width - cityStatsTable.width - it) / 2 }
        razeCityButtonHolder.setPosition(centerX, stage.height - 20f, Align.top)
        if (compactPager == null) stage.addActor(razeCityButtonHolder)
        else razeCityButtonHolder.invalidateHierarchy()
    }

    private fun addTiles() {
        val cityInfo = city

        val tileSetStrings = TileSetStrings()
        val cityTileGroups = cityInfo.getCenterTile().getTilesInDistance(5)
                .filter { cityInfo.civInfo.hasExplored(it) }
                .map { CityTileGroup(cityInfo, it, tileSetStrings) }

        for (tileGroup in cityTileGroups) {
            tileGroup.onClick {
                tileGroupOnClick(tileGroup, cityInfo)
            }
            tileGroups.add(tileGroup)
        }

        val tilesToUnwrap = mutableSetOf<CityTileGroup>()
        for (tileGroup in tileGroups) {
            val xDifference = cityInfo.getCenterTile().position.x - tileGroup.tileInfo.position.x
            val yDifference = cityInfo.getCenterTile().position.y - tileGroup.tileInfo.position.y
            //if difference is bigger than 5 the tileGroup we are looking for is on the other side of the map
            if (xDifference > 5 || xDifference < -5 || yDifference > 5 || yDifference < -5) {
                //so we want to unwrap its position
                tilesToUnwrap.add(tileGroup)
            }
        }

        val tileMapGroup = TileGroupMap(tileGroups, tileGroupsToUnwrap = tilesToUnwrap)
        mapScrollPane.actor = tileMapGroup
        mapScrollPane.setSize(stage.width, stage.height)
        stage.addActor(mapScrollPane)

        mapScrollPane.layout() // center scrolling
        mapScrollPane.scrollPercentX = 0.5f
        mapScrollPane.scrollPercentY = 0.5f
        mapScrollPane.updateVisualScroll()
    }

    private fun tileGroupOnClick(tileGroup: CityTileGroup, cityInfo: CityInfo) {
        if (cityInfo.isPuppet) return
        val tileInfo = tileGroup.tileInfo

        /** [UniqueType.CreatesOneImprovement] support - select tile for improvement */
        if (pickTileData != null) {
            val pickTileData = this.pickTileData!!
            this.pickTileData = null
            val improvement = pickTileData.improvement
            if (tileInfo.canBuildImprovement(improvement, cityInfo.civInfo)) {
                if (pickTileData.isBuying) {
                    constructionsTable.askToBuyConstruction(pickTileData.building, pickTileData.buyStat, tileInfo)
                } else {
                    // This way to store where the improvement a CreatesOneImprovement Building will create goes
                    // might get a bit fragile if several buildings constructing the same improvement type
                    // were to be allowed in the queue - or a little nontransparent to the user why they
                    // won't reorder - maybe one day redesign to have the target tiles attached to queue entries.
                    tileInfo.markForCreatesOneImprovement(improvement.name)
                    cityInfo.cityConstructions.addToQueue(pickTileData.building.name)
                }
            }
            update()
            return
        }

        selectTile(tileInfo)
        if (tileGroup.isWorkable && canChangeState) {
            if (!tileInfo.providesYield() && cityInfo.population.getFreePopulation() > 0) {
                cityInfo.workedTiles.add(tileInfo.position)
                cityInfo.lockedTiles.add(tileInfo.position)
                if (context.recordTutorialTasks)
                    game.settings.addCompletedTutorialTask("Reassign worked tiles")
            } else if (tileInfo.isWorked()) {
                cityInfo.workedTiles.remove(tileInfo.position)
                cityInfo.lockedTiles.remove(tileInfo.position)
            }
            cityInfo.cityStats.update()
        }
        update()
    }

    fun selectConstruction(name: String) {
        selectConstruction(city.cityConstructions.getConstruction(name))
    }
    fun selectConstruction(newConstruction: IConstruction) {
        selectedConstruction = newConstruction
        if (newConstruction is Building && newConstruction.hasCreateOneImprovementUnique()) {
            val improvement = newConstruction.getImprovementToCreate(city.getRuleset())
            selectedQueueEntryTargetTile = if (improvement == null) null
                else city.cityConstructions.getTileForImprovement(improvement.name)
        } else {
            selectedQueueEntryTargetTile = null
            pickTileData = null
        }
        selectedTile = null
    }
    private fun selectTile(newTile: TileInfo?) {
        selectedConstruction = null
        selectedQueueEntryTargetTile = null
        pickTileData = null
        selectedTile = newTile
        if (newTile != null) compactPager?.selectPage("Tile")
    }
    fun clearSelection() = selectTile(null)

    fun startPickTileForCreatesOneImprovement(
        construction: Building,
        stat: Stat,
        isBuying: Boolean
    ) {
        val improvement = construction.getImprovementToCreate(city.getRuleset()) ?: return
        pickTileData = PickTileForImprovementData(construction, improvement, isBuying, stat)
        // На широкой сцене карта уже видна; выбор отсутствующей страницы очистил бы панель.
        compactPager?.let { if (it.getPageIndex("Map") >= 0) it.selectPage("Map") }
        updateTileGroups()
        ToastPopup("Please select a tile for this building's [${improvement.name}]", this)
    }
    fun stopPickTileForCreatesOneImprovement() {
        if (pickTileData == null) return
        pickTileData = null
        updateTileGroups()
    }

    fun exit() {
        val newScreen = game.popScreen()
        if (newScreen is WorldScreen) {
            newScreen.mapHolder.setCenterPosition(city.location, immediately = true)
            newScreen.bottomUnitTable.selectUnit()
        }
    }

    /** Общий путь пересоздания сохраняет источник разрешений в игре и в песочнице. */
    fun createCityScreen(
        targetCity: CityInfo = city,
        initSelectedTile: TileInfo? = null
    ): CityScreen = CityScreen(targetCity, initSelectedTile = initSelectedTile, context = context)

    fun page(delta: Int) {
        val civInfo = city.civInfo
        val numCities = civInfo.cities.size
        if (numCities == 0) return
        val indexOfCity = civInfo.cities.indexOf(city)
        val indexOfNextCity = (indexOfCity + delta + numCities) % numCities
        val newCityScreen = createCityScreen(civInfo.cities[indexOfNextCity])
        newCityScreen.update()
        game.replaceCurrentScreen(newCityScreen)
    }

    /** Сохраняет выбранную вкладку при изменении размера или посетителя, если она ещё существует. */
    override fun recreate(): BaseScreen {
        val pager = compactPager
        val caption = pager?.takeIf { it.activePage >= 0 }?.let {
            it.getPageButton(it.activePage).name
        }
        val replacement = CityScreen(city, selectedConstruction, selectedTile, context)
        replacement.pickTileData = pickTileData
        val replacementPager = replacement.compactPager
        if (replacementPager != null) {
            if (caption != null && replacementPager.getPageIndex(caption) >= 0) {
                replacementPager.selectPage(caption)
            } else if (caption == "Hero") {
                replacementPager.selectPage("Army")
            }
        }
        return replacement
    }

    override fun dispose() {
        cityAmbiencePlayer.dispose()
        super.dispose()
    }

    /** Доступная ширина страниц внутри рамки панели города. */
    internal var compactPageWidth = 0f
        private set

    private fun createCompactLayout() {
        val minimumPanelWidth = 300f
        val wide = stage.width > stage.height && stage.width > minimumPanelWidth
        val mapSide = if (wide) minOf(stage.height, stage.width - minimumPanelWidth) else 0f
        val controlsWidth = stage.width - mapSide
        val contentWidth = (controlsWidth - if (wide) 48f else 12f).coerceAtLeast(1f)
        compactPageWidth = contentWidth
        cityPickerTable.remove()
        val header = CityCompactHeader(this, exitCityButton, contentWidth)
        compactHeader = header
        header.update()
        val frameInsets = if (wide) 60f else 12f
        val pagerHeight = (stage.height - frameInsets - header.prefHeight).coerceAtLeast(1f)
        val pager = com.unciv.ui.utils.TabbedPager(
            minimumWidth = contentWidth, maximumWidth = contentWidth, maximumHeight = pagerHeight
        )
        pager.background = null
        compactPager = pager
        pager.name = "cityCompactPager"
        fun page(ownScroll: Boolean = false) =
                object : Table(), com.unciv.ui.utils.TabbedPager.IPageExtensions {
                    override fun activated(
                        index: Int,
                        caption: String,
                        pager: com.unciv.ui.utils.TabbedPager
                    ) {
                        pager.setScrollDisabled(ownScroll)
                    }
                }.apply { top() }
        if (!wide) pager.addPage("Map", page(ownScroll = true).apply {
            name = "cityCompactMap"
            // Сторона карты определяется доступным местом после раскладки вкладок.
            val mapPage = this
            val side = object : com.badlogic.gdx.scenes.scene2d.ui.Value() {
                override fun get(context: com.badlogic.gdx.scenes.scene2d.Actor?): Float =
                    minOf(mapPage.width, mapPage.height)
            }
            add(mapScrollPane).size(side).minSize(0f).expand().center()
        })
        val constructionPage = page(ownScroll = true)
        pager.addPage("Construction", constructionPage)
        val tileContentWidth = (contentWidth - 24f).coerceAtLeast(1f)
        pager.addPage("Tile", page().apply {
            name = "cityTilePage"
            add(tileTable.embeddedContent(tileContentWidth)).width(tileContentWidth).pad(8f).top()
                .row()
        })
        pager.addPage("Stats", page().apply {
            add(cityStatsTable).top().row()
            add(razeCityButtonHolder).padTop(5f).row()
        })
        pager.addPage("Army", createArmyContent(contentWidth))
        addHeroPage(contentWidth)
        tileTable.remove()
        selectedConstructionTable.remove()
        addBuildingsPage(pager, contentWidth)
        pager.useCompactCityHeader { selection -> CityTabsDrawable(selection) }
        val pageHeight = (pagerHeight - pager.minHeight).coerceAtLeast(1f)
        constructionPage.add(constructionsTable.asCompactContent(contentWidth, pageHeight))
            .width(contentWidth).height(pageHeight).row()
        val controls = Table().apply {
            background = HeroicCityStyle.panel()
            if (!wide) pad(6f)
            add(header).width(contentWidth).top().row()
            add(pager).width(contentWidth).height(pagerHeight).top().row()
        }
        val root = Table().apply {
            name = "cityCompactRoot"
            setFillParent(true)
            add(controls).width(controlsWidth).height(this@CityScreen.stage.height)
        }
        if (wide) {
            val mapFrame = com.badlogic.gdx.scenes.scene2d.ui.Stack().apply {
                add(mapScrollPane)
                add(Image(HeroicCityStyle.mapOverlay()).apply {
                    setScaling(com.badlogic.gdx.utils.Scaling.stretch)
                    touchable = com.badlogic.gdx.scenes.scene2d.Touchable.disabled
                })
            }
            root.add(mapFrame).size(mapSide).top()
        }
        compactRoot = root
        stage.addActor(root)
        pager.selectPage(if (selectedTile != null) "Tile" else if (wide || selectedConstruction != null) "Construction" else "Map")
        root.validate()
        mapScrollPane.layout()
        mapScrollPane.scrollPercentX = 0.5f
        mapScrollPane.scrollPercentY = 0.5f
        mapScrollPane.updateVisualScroll()
    }

    /** Обе вкладки перечитывают одну модель после операций армии и снабжения. */
    private fun updateCompactLayout(triggeredByArmyView: Boolean) {
        val pager = checkNotNull(compactPager)
        if (triggeredByArmyView) {
            garrisonView.deselectAllTroops()
            visitingArmyView.deselectAllTroops()
            heroPageArmyView?.deselectAllTroops()
        }
        garrisonView.updateView(initialized = false)
        visitingArmyView.updateView(initialized = false)
        heroPageArmyView?.updateView(initialized = false)
        constructionsTable.isVisible = true
        constructionsTable.update(selectedConstruction)
        tileTable.update(selectedTile)
        selectedConstructionTable.update(selectedConstruction)
        compactHeader?.update()
        updateBuildingsPage()
        val width = (pager.width - 24f).coerceAtLeast(1f)
        heroSupplyTable?.let { supply ->
            val snapshot = heroSupplyAdapter.read()
            supply.update(snapshot, width)
            city.getVisitingHero()?.let { hero ->
                heroDetailsTable?.update(
                    com.unciv.ui.heroscreen.HeroOverviewSnapshotAdapter.read(
                        hero,
                        snapshot.enabled
                    ), width
                )
            }
        }
        val statsHeight = (pager.height - pager.minHeight - 24f).coerceAtLeast(100f)
        cityStatsTable.update(statsHeight)
        cityStatsTable.constrainPanelHeight(statsHeight)
        updateAnnexAndRazeCityButton()
        updateTileGroups()
        compactRoot?.invalidateHierarchy()
        compactRoot?.validate()
    }

    /** При смене посетителя пересоздаёт связанные представления; оформление остаётся локальным городу. */
    override fun render(delta: Float) {
        if (compactPager != null && city.getVisitingHero() !== visitingHero) {
            game.replaceCurrentScreen(recreate())
            return
        }
        if (game.settings.skin != "Minimal") {
            super.render(delta)
            return
        }
        com.badlogic.gdx.Gdx.gl.glClearColor(234f / 255f, 223f / 255f, 189f / 255f, 1f)
        com.badlogic.gdx.Gdx.gl.glClear(com.badlogic.gdx.graphics.GL20.GL_COLOR_BUFFER_BIT)
        stage.act()
        compactRoot?.let { HeroicCityStyle.applyButtons(it) }
        stage.draw()
    }

    /** Открывает страницу строительства при выборе описания из шапки или очереди. */
    internal fun showConstructionPage() {
        compactPager?.selectPage("Construction")
    }

    /** Отдельная страница построек; виджет получает только снимок и обработчики действий. */
    private fun addBuildingsPage(pager: com.unciv.ui.utils.TabbedPager, contentWidth: Float) {
        val table = CityBuildingsTable(
            onInspect = { link ->
                game.pushScreen(
                    com.unciv.ui.civilopedia.CivilopediaScreen(
                        city.getRuleset(),
                        link = link
                    )
                )
            },
            onSell = { name -> confirmBuildingSale(name) }
        )
        buildingsTable = table
        val width = (contentWidth - 24f).coerceAtLeast(1f)
        table.update(CityBuildingsSnapshotAdapter.read(city, canChangeState, isPlayersTurn), width)
        val page = object : Table(), com.unciv.ui.utils.TabbedPager.IPageExtensions {
            override fun activated(
                index: Int,
                caption: String,
                pager: com.unciv.ui.utils.TabbedPager
            ) {
                pager.setScrollDisabled(false)
            }
        }.apply {
            name = "cityBuildingsPage"
            top().left()
            add(table).width(width).pad(8f).top().row()
        }
        pager.addPage("Buildings", page)
    }

    /** Продажа использует прежние игровые последствия и повторную проверку после подтверждения. */
    private fun confirmBuildingSale(name: String) {
        fun allowed() =
                CityBuildingsSnapshotAdapter.canSell(city, name, canChangeState, isPlayersTurn)
        if (!allowed()) {
            update()
            return
        }
        val amount = city.getGoldForSellingBuilding(name)
        com.unciv.ui.popup.ConfirmPopup(
            this,
            "Are you sure you want to sell this [$name]?",
            "Sell [$amount] " + com.unciv.ui.utils.Fonts.gold,
            restoreDefault = { update() }
        ) {
            if (allowed() && city.getGoldForSellingBuilding(name) == amount) {
                city.sellBuilding(name)
                clearSelection()
            }
            update()
        }.open()
    }

    /** Обновляет DTO после штатного пересчёта города, не меняя выбранную страницу. */
    private fun updateBuildingsPage() {
        val table = buildingsTable ?: return
        val pager = compactPager ?: return
        table.update(
            CityBuildingsSnapshotAdapter.read(city, canChangeState, isPlayersTurn),
            (pager.width - 24f).coerceAtLeast(1f)
        )
    }

    /** Создаёт связанные страницы до оформления ленты; Army сохраняет обе стороны обмена. */
    private fun createArmyContent(contentWidth: Float): Table {
        val supply = CityHeroSupplyTable(
            onTransfer = heroSupplyAdapter::transfer,
            onMaximum = heroSupplyAdapter::supplyMaximum,
            onToggle = heroSupplyAdapter::toggleAutomatic,
            onChanged = { update(triggeredByArmyView = true) }
        )
        heroSupplyTable = supply
        val innerWidth = (contentWidth - 24f).coerceAtLeast(1f)
        return object : Table(), com.unciv.ui.utils.TabbedPager.IPageExtensions {
            override fun activated(
                index: Int,
                caption: String,
                pager: com.unciv.ui.utils.TabbedPager
            ) {
                pager.setScrollDisabled(false)
            }

            override fun deactivated(
                index: Int,
                caption: String,
                pager: com.unciv.ui.utils.TabbedPager
            ) {
                garrisonView.deselectAllTroops()
                visitingArmyView.deselectAllTroops()
            }
        }.apply {
            name = "cityArmyPage"
            top().left()
            add("Garrison".toLabel(fontColor = Color.valueOf("355A80"))).left().pad(8f).row()
            garrisonView.name = "cityGarrisonSlots"
            add(garrisonView).left().padLeft(8f).padRight(8f).row()
            if (visitingArmyView.isHero()) {
                add("Visiting hero".toLabel(fontColor = Color.valueOf("355A80"))).left().pad(8f)
                    .row()
                visitingArmyView.name = "cityHeroSlots"
                add(visitingArmyView).left().padLeft(8f).padRight(8f).row()
            }
            add(supply).width(innerWidth).left().pad(8f).padTop(16f).row()
        }
    }

    /** Для пустого города показывается подпись. Армия посетителя использует отдельный Actor. */
    private fun addHeroPage(contentWidth: Float) {
        val pager = checkNotNull(compactPager)
        val hero = visitingHero
        if (hero == null) {
            val emptyPage = Table().apply {
                name = "cityHeroPage"
                top().left()
                add("No visiting hero".toLabel(fontColor = Color.valueOf("453925"))).left().pad(8f)
            }
            pager.addPage("Hero", emptyPage)
            return
        }
        val innerWidth = (contentWidth - 24f).coerceAtLeast(1f)
        val details = com.unciv.ui.heroscreen.HeroDetailsTable(true).apply {
            name = "cityHeroDetails"
        }
        heroDetailsTable = details
        val army = ArmyView(hero.army, ArmyManager(hero.army), this).apply {
            name = "cityHeroOverviewSlots"
        }
        heroPageArmyView = army
        val snapshot = heroSupplyAdapter.read()
        details.update(
            com.unciv.ui.heroscreen.HeroOverviewSnapshotAdapter.read(
                hero,
                snapshot.enabled
            ), innerWidth
        )

        val page = object : Table(), com.unciv.ui.utils.TabbedPager.IPageExtensions {
            override fun activated(
                index: Int,
                caption: String,
                pager: com.unciv.ui.utils.TabbedPager
            ) {
                pager.setScrollDisabled(false)
                update(triggeredByArmyView = false)
            }

            override fun deactivated(
                index: Int,
                caption: String,
                pager: com.unciv.ui.utils.TabbedPager
            ) {
                army.deselectAllTroops()
            }
        }.apply {
            name = "cityHeroPage"
            top().left()
            add(details).width(innerWidth).left().pad(8f).row()
            add("Army".toLabel(fontColor = Color.valueOf("355A80"))).left().pad(8f).row()
            add(army).left().padLeft(8f).padRight(8f).row()

        }
        pager.addPage("Hero", page)
    }
}
