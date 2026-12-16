package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Cell
import com.badlogic.gdx.scenes.scene2d.ui.Container
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.utils.Align
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.models.ruleset.tile.ResourceType
import com.unciv.models.ruleset.tile.TileResource
import com.unciv.models.stats.Stats
import com.unciv.models.translations.tr
import com.unciv.ui.civilopedia.CivilopediaCategories
import com.unciv.ui.civilopedia.CivilopediaScreen
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.overviewscreen.EmpireOverviewScreen
import com.unciv.ui.pickerscreens.PolicyPickerScreen
import com.unciv.ui.pickerscreens.TechPickerScreen
import com.unciv.ui.popup.popups
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.Fonts
import com.unciv.ui.utils.MayaCalendar
import com.unciv.ui.utils.UncivTooltip.Companion.addTooltip
import com.unciv.ui.utils.extensions.colorFromRGB
import com.unciv.ui.utils.extensions.darken
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.setFontColor
import com.unciv.ui.utils.extensions.setFontSize
import com.unciv.ui.utils.extensions.toLabel
import com.unciv.ui.utils.extensions.toTextButton
import com.unciv.ui.victoryscreen.VictoryScreen
import com.unciv.ui.worldscreen.mainmenu.WorldScreenMenuPopup
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt


/**
 * Table consisting of the menu button, current civ, some stats and the overview button for the top of [WorldScreen]
 */
//region Fields
class WorldScreenTopBar(val worldScreen: WorldScreen) : Table() {

    private val turnsLabel = "Turns: 0/400".toLabel()
    private val goldLabel = "0".toLabel(colorFromRGB(225, 217, 71))
    private val scienceLabel = "0".toLabel(colorFromRGB(78, 140, 151))
    private val happinessLabel = "0".toLabel()
    private val cultureLabel = "0".toLabel(colorFromRGB(210, 94, 210))
    private val faithLabel = "0".toLabel(colorFromRGB(168, 196, 241))
    private data class ResourceActors(val resource: TileResource, val Label: Label, val icon: Group)
    private val resourceActors = ArrayList<ResourceActors>(12)
    private val happinessImage = Group()

    // These are all to improve performance IE reduce update time (was 150 ms on my phone, which is a lot!)
    private val malcontentColor = colorFromRGB(239,83,80) // Color.valueOf("ef5350")
    private val happinessColor = colorFromRGB(92, 194, 77) // Color.valueOf("8cc24d")
    private val malcontentGroup = ImageGetter.getStatIcon("Malcontent")
    private val happinessGroup = ImageGetter.getStatIcon("Happiness")

    private val statsTable = getStatsTable()
    private val resourcesWrapper = Table()
    private val resourceTable = getResourceTable()
    private val selectedCivTable = SelectedCivilizationTable(worldScreen)
    private val overviewButton = OverviewAndSupplyTable(worldScreen)
    private val leftFillerCell: Cell<BackgroundActor>
    private val rightFillerCell: Cell<BackgroundActor>

    //endregion

    init {
        val royal = worldScreen.game.settings.skin == "Minimal"
        val backColor = BaseScreen.skinStrings.skinConfig.baseColor.darken(0.5f)
        val paper = if (royal) worldParchment() else null
        background = paper
        statsTable.background = if (royal) null else BaseScreen.skinStrings.getUiBackground(
            "WorldScreen/TopBar/StatsTable",
            tintColor = backColor
        )
        resourceTable.background = if (royal) null else BaseScreen.skinStrings.getUiBackground(
            "WorldScreen/TopBar/ResourceTable",
            tintColor = backColor
        )
        add(statsTable).colspan(3).growX().row()
        add(resourceTable).colspan(3).growX().row()
        val left = paper ?: BaseScreen.skinStrings.getUiBackground(
            "WorldScreen/TopBar/LeftAttachment",
            BaseScreen.skinStrings.roundedEdgeRectangleShape,
            backColor
        )
        val right = paper ?: BaseScreen.skinStrings.getUiBackground(
            "WorldScreen/TopBar/RightAttachment",
            BaseScreen.skinStrings.roundedEdgeRectangleShape,
            backColor
        )
        leftFillerCell = add(BackgroundActor(left, Align.topLeft))
        add().growX()
        rightFillerCell = add(BackgroundActor(right, Align.topRight))
        if (royal) {
            val ink = Color.valueOf("453925")
            turnsLabel.setFontColor(ink)
            goldLabel.setFontColor(Color.valueOf("78561F"))
            scienceLabel.setFontColor(Color.valueOf("365D67"))
            cultureLabel.setFontColor(Color.valueOf("70516F"))
            faithLabel.setFontColor(Color.valueOf("485C83"))
            for (resource in resourceActors) resource.Label.setFontColor(ink)
            for (child in statsTable.children) if (child is Label && child !== goldLabel && child !== scienceLabel && child !== cultureLabel && child !== faithLabel) child.setFontColor(
                ink
            )
            for (child in selectedCivTable.children) if (child is Label) child.setFontColor(ink)
            selectedCivTable.children.first().color = ink
            malcontentColor.set(Color.valueOf("963E32"))
            happinessColor.set(Color.valueOf("426442"))
        }
        pack()
    }

    private fun getStatsTable(): Table {
        val statsTable = Table()
        statsTable.defaults().pad(8f, 3f, 3f, 3f)

        fun addStat(
            label: Label,
            icon: String,
            isLast: Boolean = false,
            screenFactory: () -> BaseScreen
        ) {
            val image = ImageGetter.getStatIcon(icon)
            val action = { worldScreen.game.pushScreen(screenFactory()) }
            label.onClick(action)
            image.onClick(action)
            statsTable.add(label)
            statsTable.add(image).padBottom(6f).size(20f).apply {
                if (!isLast) padRight(20f)
            }
        }

        fun addStat(label: Label, icon: String, overviewPage: String, isLast: Boolean = false) =
                addStat(label, icon, isLast) {
                    EmpireOverviewScreen(
                        worldScreen.selectedCiv,
                        overviewPage
                    )
                }

        addStat(goldLabel, "Gold", "Stats")
        addStat(scienceLabel, "Science") { TechPickerScreen(worldScreen.selectedCiv) }
        if (worldScreen.gameInfo.gameParameters.happinessEnabled) {
            statsTable.add(happinessImage).padBottom(6f).size(20f)
            statsTable.add(happinessLabel).padRight(20f)
            val invokeResourcesPage = {
                worldScreen.game.pushScreen(
                    EmpireOverviewScreen(
                        worldScreen.selectedCiv,
                        "Resources"
                    )
                )
            }
            happinessImage.onClick(invokeResourcesPage)
            happinessLabel.onClick(invokeResourcesPage)
        } else {
            happinessLabel.setText("")
            statsTable.add(happinessLabel).pad(0f)
        }
        addStat(cultureLabel, "Culture") {
            PolicyPickerScreen(
                worldScreen,
                worldScreen.selectedCiv
            )
        }
        if (worldScreen.gameInfo.isReligionEnabled()) {
            addStat(faithLabel, "Faith", "Religion", isLast = true)
        } else {
            statsTable.add("Religion: Off".toLabel())
        }
        statsTable.pack()
        return statsTable
    }

    private fun getResourceTable(): Table {
        // Since cells with invisible actors still occupy the full actor dimensions, we only prepare
        // the future contents for resourcesWrapper here, they're added to the Table in updateResourcesTable
        val resourceTable = Table()
        resourcesWrapper.defaults().pad(5f, 5f, 10f, 5f)
        resourcesWrapper.touchable = Touchable.enabled

        turnsLabel.onClick {
            if (worldScreen.selectedCiv.isLongCountDisplay()) {
                val gameInfo = worldScreen.selectedCiv.gameInfo
                MayaCalendar.openPopup(worldScreen, worldScreen.selectedCiv, gameInfo.getYear())
            } else {
                worldScreen.game.pushScreen(VictoryScreen(worldScreen))
            }
        }
        resourcesWrapper.onClick {
            worldScreen.game.pushScreen(EmpireOverviewScreen(worldScreen.selectedCiv, "Resources"))
        }

        // В некоторых наборах правил камень относится к бонусным ресурсам. Создаём один индикатор на ресурс.
        val stock = worldScreen.selectedCiv.constructionResources
        for (resource in worldScreen.gameInfo.ruleSet.tileResources.values) {
            if (resource.resourceType != ResourceType.Strategic && stock[resource.name] == null) continue
            val resourceImage = ImageGetter.getResourceImage(resource.name, 20f)
            val resourceLabel = "0".toLabel().apply { name = "world-resource-${resource.name}" }
            resourceActors += ResourceActors(resource, resourceLabel, resourceImage)
        }

        // in case the icons are configured higher than a label, we add a dummy - height will be measured once before it's updated
        if (resourceActors.isNotEmpty()) {
            resourcesWrapper.add(resourceActors[0].icon)
            resourceTable.add(resourcesWrapper)
        }

        resourceTable.add(turnsLabel).pad(5f, 5f, 10f, 5f)
        return resourceTable
    }

    private class OverviewAndSupplyTable(worldScreen: WorldScreen) : Table(BaseScreen.skin) {
        val unitSupplyImage = ImageGetter.getImage("OtherIcons/ExclamationMark")
            .apply { color = Color.FIREBRICK }
        val unitSupplyCell: Cell<Actor?>

        init {
            unitSupplyImage.onClick {
                worldScreen.game.pushScreen(EmpireOverviewScreen(worldScreen.selectedCiv, "Units"))
            }

            val overviewButton = "Overview".toTextButton()
            overviewButton.addTooltip('e')
            overviewButton.onClick { worldScreen.game.pushScreen(EmpireOverviewScreen(worldScreen.selectedCiv)) }

            unitSupplyCell = add()
            add(overviewButton).pad(10f)
            pack()
        }

        fun update(worldScreen: WorldScreen) {
            val visible = worldScreen.selectedCiv.stats().getUnitSupplyDeficit() > 0
            if (visible == unitSupplyCell.hasActor()) return
            if (visible) {
                val compact = worldScreen.game.settings.skin == "Minimal"
                unitSupplyCell.setActor(unitSupplyImage).size(if (compact) 24f else 50f)
                    .padLeft(if (compact) 4f else 10f)
            } else unitSupplyCell.setActor(null).size(0f).pad(0f)
            invalidate()
            pack()
        }

        /** Фон кнопки доходит до внешних краёв шапки, индикатор снабжения занимает место слева. */
        fun compact() {
            pad(0f)
            cells.peek().pad(0f).grow()
            invalidateHierarchy()
        }
    }

    private class SelectedCivilizationTable(worldScreen: WorldScreen) : Table(BaseScreen.skin) {
        private var selectedCiv = ""
        private val selectedCivLabel = "".toLabel()
        private val selectedCivIconHolder = Container<Actor>()
        private val menuButton = ImageGetter.getImage("OtherIcons/MenuIcon")

        init {
            left()
            defaults().pad(10f)

            menuButton.color = Color.WHITE
            menuButton.onClick {
                val worldScreenMenuPopup = worldScreen.popups.firstOrNull { it is WorldScreenMenuPopup }
                if (worldScreenMenuPopup != null) worldScreenMenuPopup.close()
                else WorldScreenMenuPopup(worldScreen).open(force = true)
            }

            selectedCivLabel.setFontSize(25)
            selectedCivLabel.onClick {
                val civilopediaScreen = CivilopediaScreen(
                    worldScreen.selectedCiv.gameInfo.ruleSet,
                    CivilopediaCategories.Nation,
                    worldScreen.selectedCiv.civName
                )
                worldScreen.game.pushScreen(civilopediaScreen)
            }

            selectedCivIconHolder.onClick {
                worldScreen.game.pushScreen(EmpireOverviewScreen(worldScreen.selectedCiv))
            }

            add(menuButton).size(50f).padRight(0f)
            add(selectedCivLabel).padRight(0f)
            add(selectedCivIconHolder).size(35f)
            pack()
        }

        fun update(worldScreen: WorldScreen) {
            val name = worldScreen.selectedCiv.civName
            if (selectedCiv == name) return
            selectedCiv = name
            selectedCivLabel.setText(name.tr())
            val nation = worldScreen.gameInfo.ruleSet.nations.getValue(name)
            val size = if (worldScreen.game.settings.skin == "Minimal") 26f else 35f
            selectedCivIconHolder.actor = ImageGetter.getNationIndicator(nation, size)
            invalidate()
            pack()
        }

        /** Компактные размеры меню, герба и названия для однострочной шапки. */
        fun compact() {
            getCell(menuButton).size(28f).pad(2f, 5f, 2f, 0f)
            getCell(selectedCivLabel).pad(2f, 6f, 2f, 0f)
            selectedCivLabel.setFontSize(20)
            getCell(selectedCivIconHolder).size(26f).pad(2f, 5f, 2f, 5f)
            invalidateHierarchy()
        }
    }

    private fun layoutButtons() {
        removeActor(selectedCivTable)
        removeActor(overviewButton)
        validate()

        val statsWidth = statsTable.minWidth
        val resourceWidth = resourceTable.minWidth
        val overviewWidth = overviewButton.minWidth
        val selectedCivWidth = selectedCivTable.minWidth
        val leftRightNeeded = max(selectedCivWidth, overviewWidth)
        val statsRowHeight = getRowHeight(0)
        val baseHeight = statsRowHeight + getRowHeight(1)

        // Check whether it gets cramped on narrow aspect ratios
        val fillerHeight: Float // Height of the background filler cells
        val buttonY: Float      // Vertical center of Civ+Overview buttons relative to this.y
        when {
            leftRightNeeded * 2f > stage.width - resourceWidth -> {
                // Need to shift buttons down to below both stats and resources
                fillerHeight = baseHeight +1
                buttonY = overviewButton.minHeight / 2f
            }
            leftRightNeeded * 2f > stage.width - statsWidth -> {
                // Shifting buttons down to below stats row is enough
                fillerHeight = statsRowHeight +1
                buttonY = overviewButton.minHeight / 2f
            }
            else -> {
                // Enough space to keep buttons to the left and right of stats and resources
                fillerHeight = 0f
                buttonY = baseHeight / 2f
            }
        }

        val leftFillerWidth = if (fillerHeight > 0f) selectedCivWidth else 0f
        val rightFillerWidth = if (fillerHeight > 0f) overviewWidth else 0f
        if (leftFillerCell.minHeight != fillerHeight
                || leftFillerCell.minWidth != leftFillerWidth
                || rightFillerCell.minWidth != rightFillerWidth) {
            // Gdx fail: containing Table isn't invalidated when setting Cell size
            leftFillerCell.width(leftFillerWidth).height(fillerHeight)
            rightFillerCell.width(rightFillerWidth).height(fillerHeight)
            invalidate()  // Without this all attempts to get a recalculated height are doomed
            pack()  // neither validate nor layout will include the new row height in height
        }

        width = stage.width
        setPosition(0f, stage.height, Align.topLeft)

        selectedCivTable.setPosition(1f, buttonY, Align.left)
        overviewButton.setPosition(stage.width, buttonY, Align.right)
        addActor(selectedCivTable) // needs to be after pack
        addActor(overviewButton)
    }

    internal fun update(civInfo: CivilizationInfo) {
        updateStatsTable(civInfo)
        updateResourcesTable(civInfo)
        selectedCivTable.update(worldScreen)
        overviewButton.update(worldScreen)
        if (worldScreen.game.settings.skin == "Minimal") {
            if (getCell(overviewButton) == null) installCompactRow()
            setSize(stage.width, prefHeight)
            setPosition(0f, stage.height, Align.topLeft)
            validate()
        } else layoutButtons()
    }

    private fun updateStatsTable(civInfo: CivilizationInfo) {
        val nextTurnStats = civInfo.statsForNextTurn
        val goldPerTurn =
                "(" + (if (nextTurnStats.gold > 0) "+" else "") + nextTurnStats.gold.roundToInt() + ")"
        goldLabel.setText(civInfo.gold.toString() + goldPerTurn)
        scienceLabel.setText("+" + nextTurnStats.science.roundToInt())

        if (civInfo.happinessEnabled) {
            happinessLabel.setText(getHappinessText(civInfo))
            val unhappy = civInfo.getHappiness() < 0
            happinessLabel.setFontColor(if (unhappy) malcontentColor else happinessColor)
            happinessImage.clearChildren()
            happinessImage.addActor(if (unhappy) malcontentGroup else happinessGroup)
        } else {
            val ages = civInfo.goldenAges
            happinessLabel.setText(
                if (ages.isGoldenAge())
                    "{GOLDEN AGE}(${ages.turnsLeftForCurrentGoldenAge})".tr() else ""
            )
        }
        cultureLabel.setText(getCultureText(civInfo, nextTurnStats))
        faithLabel.setText(civInfo.religionManager.storedFaith.toString() + "(+" + nextTurnStats.faith.roundToInt() + ")")
    }

    private fun updateResourcesTable(civInfo: CivilizationInfo) {
        val year = civInfo.gameInfo.getYear()
        val yearText = if (civInfo.isLongCountDisplay()) MayaCalendar.yearToMayaDate(year)
        else "[" + abs(year) + "] " + (if (year < 0) "BC" else "AD")
        turnsLabel.setText(Fonts.turn + "" + civInfo.gameInfo.turns + " | " + yearText.tr())

        resourcesWrapper.clearChildren()
        var firstPadLeft = 20f
        val civResources = civInfo.getCivResources()
        val income = civInfo.constructionIncome()
        for ((resource, label, icon) in resourceActors) {
            val stock = civInfo.constructionResources[resource.name]
            if (stock != null) {
                // До открытия месторождений виден сам запас, а скрытые клетки не входят в прогноз.
                label.setText("$stock (+${income[resource.name]})")
            } else {
                if (resource.revealedBy != null && !civInfo.tech.isResearched(resource.revealedBy!!)) continue
                label.setText(civResources.get(resource, "All")?.amount ?: 0)
            }
            resourcesWrapper.add(icon).padLeft(firstPadLeft).padRight(0f)
            firstPadLeft = 5f
            resourcesWrapper.add(label).padTop(8f)
        }
        resourceTable.pack()
    }

    private fun getCultureText(civInfo: CivilizationInfo, nextTurnStats: Stats): String {
        var cultureString = "+" + nextTurnStats.culture.roundToInt()
        if (nextTurnStats.culture == 0f) return cultureString // when you start the game, you're not producing any culture

        val turnsToNextPolicy = (civInfo.policies.getCultureNeededForNextPolicy() - civInfo.policies.storedCulture) / nextTurnStats.culture
        cultureString += if (turnsToNextPolicy <= 0f) " (!)"
            else " (" + ceil(turnsToNextPolicy).toInt() + ")"
        return cultureString
    }

    private fun getHappinessText(civInfo: CivilizationInfo): String {
        var happinessText = civInfo.getHappiness().toString()
        val goldenAges = civInfo.goldenAges
        happinessText +=
            if (goldenAges.isGoldenAge())
                "    {GOLDEN AGE}(${goldenAges.turnsLeftForCurrentGoldenAge})".tr()
            else
                " (${goldenAges.storedHappiness}/${goldenAges.happinessRequiredForNextGoldenAge()})"
        return happinessText
    }

    private fun installCompactRow() {
        clearChildren()
        pad(0f)
        selectedCivTable.compact()
        overviewButton.compact()
        for (cell in statsTable.cells) {
            cell.padTop(2f).padBottom(2f)
            (cell.actor as? Label)?.setFontSize(16)
        }
        for (resource in resourceActors) resource.Label.setFontSize(16)
        resourcesWrapper.defaults().padTop(2f).padBottom(2f)
        turnsLabel.setFontSize(16)
        resourceTable.getCell(turnsLabel).padTop(2f).padBottom(2f)
        val indicators = Table().apply {
            add(statsTable)
            add(resourceTable)
        }
        val strip = com.badlogic.gdx.scenes.scene2d.ui.ScrollPane(indicators).apply {
            setScrollingDisabled(false, true)
            setOverscroll(false, false)
        }
        add(selectedCivTable).left().minHeight(36f)
        add(strip).minWidth(0f).growX().fillY()
        add(overviewButton).right().growY()
    }
}
