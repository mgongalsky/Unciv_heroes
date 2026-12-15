package com.unciv.ui.worldscreen

import com.badlogic.gdx.Application
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Action
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.actions.Actions
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener
import com.badlogic.gdx.utils.Align
import com.unciv.Constants
import com.unciv.UncivGame
import com.unciv.logic.HexMath
import com.unciv.logic.automation.unit.BattleHelper
import com.unciv.logic.city.CityInfo
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.logic.map.TileMap
import com.unciv.models.AttackableTile
import com.unciv.models.UncivSound
import com.unciv.models.helpers.MapArrowType
import com.unciv.models.helpers.MiscArrowTypes
import com.unciv.ui.UncivStage
import com.unciv.ui.audio.SoundPlayer
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.map.TileGroupMap
import com.unciv.ui.tilegroups.TileGroup
import com.unciv.ui.tilegroups.TileSetStrings
import com.unciv.ui.tilegroups.WorldTileGroup
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.KeyCharAndCode
import com.unciv.ui.utils.UnitGroup
import com.unciv.ui.utils.ZoomableScrollPane
import com.unciv.ui.utils.extensions.center
import com.unciv.ui.utils.extensions.colorFromRGB
import com.unciv.ui.utils.extensions.darken
import com.unciv.ui.utils.extensions.keyShortcuts
import com.unciv.ui.utils.extensions.onActivation
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.surroundWithCircle
import com.unciv.ui.utils.extensions.toLabel
import com.unciv.utils.Log
import com.unciv.utils.concurrency.Concurrency
import com.unciv.utils.concurrency.launchOnGLThread


class WorldMapHolder(
    internal val worldScreen: WorldScreen,
    internal val tileMap: TileMap
) : ZoomableScrollPane(20f, 20f) {
    internal var selectedTile: TileInfo? = null
    val tileGroups = HashMap<TileInfo, List<WorldTileGroup>>()

    //allWorldTileGroups exists to easily access all WordTileGroups
    //since tileGroup is a HashMap of Lists and getting all WordTileGroups
    //would need a double for loop
    private val allWorldTileGroups = ArrayList<WorldTileGroup>()

    private val unitActionOverlays: ArrayList<Actor> = ArrayList()

    private val unitMovementPaths: HashMap<MapUnit, ArrayList<TileInfo>> = HashMap()

    private lateinit var tileGroupMap: TileGroupMap<WorldTileGroup>

    init {
        if (Gdx.app.type == Application.ApplicationType.Desktop) this.setFlingTime(0f)
        continuousScrollingX = tileMap.mapParameters.worldWrap
        reloadMaxZoom()
        disablePointerEventsAndActionsOnPan()
    }

    /**
     * When scrolling the world map, there are two unnecessary (at least currently) things happening that take a decent amount of time:
     *
     * 1. Checking which [Actor]'s bounds the pointer (mouse/finger) entered+exited and sending appropriate events to these actors
     * 2. Running all [Actor.act] methods of all child [Actor]s
     *
     * Disabling them while panning increases the frame rate while panning by approximately 100%.
     */
    private fun disablePointerEventsAndActionsOnPan() {
        onPanStartListener = {
            Log.debug("Disable pointer enter/exit events & TileGroupMap.act()")
            (stage as UncivStage).performPointerEnterExitEvents = false
            tileGroupMap.shouldAct = false
        }
        onPanStopListener = {
            Log.debug("Enable pointer enter/exit events & TileGroupMap.act()")
            (stage as UncivStage).performPointerEnterExitEvents = true
            tileGroupMap.shouldAct = true
        }
    }

    internal fun reloadMaxZoom() {
        maxZoom = UncivGame.Current.settings.maxWorldZoomOut
        minZoom = 1f / maxZoom
        if (scaleX < minZoom) zoom(1f)   // since normally min isn't reached exactly, only powers of 0.8
    }

    // Interface for classes that contain the data required to draw a button
    interface ButtonDto
    // Contains the data required to draw a "move here" button
    class MoveHereButtonDto(val unitToTurnsToDestination: HashMap<MapUnit, Int>, val tileInfo: TileInfo) : ButtonDto
    // Contains the data required to draw a "swap with" button
    class SwapWithButtonDto(val unit: MapUnit, val tileInfo: TileInfo) : ButtonDto

    internal fun addTiles() {
        val tileSetStrings = TileSetStrings()
        val daTileGroups = tileMap.values.map { WorldTileGroup(worldScreen, it, tileSetStrings) }
        tileGroupMap = TileGroupMap(
            daTileGroups,
            continuousScrollingX)
        val mirrorTileGroups = tileGroupMap.getMirrorTiles()

        for (tileGroup in daTileGroups) {
            if (continuousScrollingX) {
                val mirrorTileGroupLeft = mirrorTileGroups[tileGroup.tileInfo]!!.first
                val mirrorTileGroupRight = mirrorTileGroups[tileGroup.tileInfo]!!.second

                allWorldTileGroups.add(tileGroup)
                allWorldTileGroups.add(mirrorTileGroupLeft)
                allWorldTileGroups.add(mirrorTileGroupRight)

                tileGroups[tileGroup.tileInfo] = listOf(tileGroup, mirrorTileGroupLeft, mirrorTileGroupRight)
            } else {
                tileGroups[tileGroup.tileInfo] = listOf(tileGroup)
                allWorldTileGroups.add(tileGroup)
            }
        }

        for (tileGroup in allWorldTileGroups) {
            tileGroup.cityButtonLayerGroup.onClick(UncivSound.Silent) {
                onTileClicked(tileGroup.tileInfo)
            }
            tileGroup.onClick { onTileClicked(tileGroup.tileInfo) }

            // On 'droid two-finger tap is mapped to right click and dissent has been expressed
            if (Gdx.app.type == Application.ApplicationType.Android) continue

            // Right mouse click listener
            tileGroup.addListener(object : ClickListener() {
                init {
                    button = Input.Buttons.RIGHT
                }

                override fun clicked(event: InputEvent?, x: Float, y: Float) {
                    val unit = worldScreen.bottomUnitTable.selectedUnit
                        ?: return
                    Concurrency.run("WorldScreenClick") {
                        onTileRightClicked(unit, tileGroup.tileInfo)
                    }
                }
            })
        }

        actor = tileGroupMap

        setSize(worldScreen.stage.width, worldScreen.stage.height)

        layout() // Fit the scroll pane to the contents - otherwise, setScroll won't work!
    }

    /** Обновляет выбор и показывает доступные варианты перемещения или обмена местами. */
    fun onTileClicked(tileInfo: TileInfo) {
        if (!worldScreen.viewingCiv.hasExplored(tileInfo) &&
                tileInfo.neighbors.all { worldScreen.viewingCiv.hasExplored(it) }
        ) return
        removeUnitActionOverlay()
        selectedTile = tileInfo
        unitMovementPaths.clear()
        val unitTable = worldScreen.bottomUnitTable
        val previousUnits = unitTable.selectedUnits.toList()
        val swapping = unitTable.selectedUnitIsSwapping
        unitTable.tileSelected(tileInfo)
        worldScreen.inspectWorldTile(tileInfo)
        val canInteract =
                previousUnits.any { it.getTile() != tileInfo } && worldScreen.isPlayersTurn &&
                        if (swapping) previousUnits.first().movement.canUnitSwapTo(tileInfo)
                        else previousUnits.any { unit ->
                            (unit.movement.canMoveTo(tileInfo) ||
                                    unit.movement.isUnknownTileWeShouldAssumeToBePassable(tileInfo) && !unit.baseUnit.movesLikeAirUnits()) &&
                                    !tileInfo.hasEnemyProtector(unit.civInfo)
                        }
        when {
            !canInteract -> addTileOverlays(tileInfo)
            swapping -> addTileOverlaysWithUnitSwapping(previousUnits.first(), tileInfo)
            else -> addTileOverlaysWithUnitMovement(previousUnits, tileInfo)
        }
        worldScreen.shouldUpdate = true
    }

    /** Правая кнопка перемещает выбранного юнита или меняет его местами с союзником. */
    private fun onTileRightClicked(unit: MapUnit, tile: TileInfo) {
        if (UncivGame.Current.gameInfo!!.getCurrentPlayerCivilization().isSpectator()) return
        removeUnitActionOverlay()
        selectedTile = tile
        unitMovementPaths.clear()
        worldScreen.shouldUpdate = true
        if (worldScreen.bottomUnitTable.selectedUnitIsSwapping) {
            if (unit.movement.canUnitSwapTo(tile)) swapMoveUnitToTargetTile(unit, tile)
            return
        }
        if (unit.movement.canReach(tile) && !tile.hasEnemyProtector(unit.civInfo))
            moveUnitToTargetTile(listOf(unit), tile)
    }

    /** Фиксирует состав группы до первого фонового расчёта. Повторный ввод не меняет принятую команду. */
    private fun moveUnitToTargetTile(selectedUnits: List<MapUnit>, targetTile: TileInfo) {
        if (!worldScreen.canChangeState || selectedUnits.isEmpty()) return
        moveGroup(selectedUnits.toList(), targetTile)
    }

    /** Следующий участник группы рассчитывает путь по уже изменённой карте. Назначение маршрута выполняет команда. */
    private fun moveGroup(units: List<MapUnit>, target: TileInfo) {
        val unit = units.first()
        val requests = worldScreen.movementRequests
        val request = requests.begin(movementState(unit) ?: return) ?: return
        val adapter = com.unciv.logic.WorldCommandAdapter(worldScreen.gameInfo)
        val command = adapter.movement(unit, target)
        worldScreen.shouldUpdate = true
        Concurrency.run("TileToMoveTo") {
            val step = try {
                adapter.prepareMove(command)
            } catch (ex: Exception) {
                Log.error("Exception in getTileToMoveToThisTurn", ex)
                null
            }
            launchOnGLThread {
                val current = if (step == null) null else movementState(unit)
                val accepted = requests.finish(request, current)
                worldScreen.shouldUpdate = true
                if (!accepted || step == null) return@launchOnGLThread
                try {
                    val result = step.execute(worldScreen.viewingCiv.civName)
                    if (result == com.unciv.pure.application.scenario.WorldResult.APPLIED && !unit.isDestroyed) {
                        SoundPlayer.play(UncivSound.Whoosh)
                        if (unit.currentMovement > 0) worldScreen.bottomUnitTable.selectUnit(unit)
                    } else if (result != com.unciv.pure.application.scenario.WorldResult.INVALID) return@launchOnGLThread
                    // Первый герой мог занять цель. Остальные ещё могут сделать допустимый шаг.
                    if (units.size > 1 && worldScreen.canContinueMovement)
                        moveGroup(units.subList(1, units.size), target)
                    else removeUnitActionOverlay()
                    if (result == com.unciv.pure.application.scenario.WorldResult.APPLIED &&
                            UncivGame.Current.settings.autoUnitCycle && unit.currentMovement == 0f
                    )
                        worldScreen.switchToNextUnit()
                } catch (ex: Exception) {
                    Log.error("Exception in moveUnitToTargetTile", ex)
                }
            }
        }
    }

    /** Снимает состояние в GL-потоке до расчёта и перед применением. Сменившийся мир отклоняет результат. */
    private fun movementState(unit: MapUnit): MovementRequests.State? {
        val game = worldScreen.gameInfo
        if (UncivGame.Current.screen !== worldScreen || UncivGame.Current.gameInfo !== game ||
                game.tileMap !== tileMap || !worldScreen.canContinueMovement || unit.isDestroyed ||
                unit.civInfo !== worldScreen.viewingCiv || unit.currentMovement <= 0f
        ) return null
        val position = unit.currentTile.position
        return MovementRequests.State(
            game.turns, game.currentPlayer, unit.id, position.x, position.y,
            unit.currentMovement, unit.action
        )
    }

    private fun swapMoveUnitToTargetTile(selectedUnit: MapUnit, targetTile: TileInfo) {
        if (!worldScreen.canChangeState || movementState(selectedUnit) == null) return
        selectedUnit.movement.swapMoveToTile(targetTile)
        if (selectedUnit.isExploring() || selectedUnit.isMoving()) selectedUnit.action = null
        SoundPlayer.play(UncivSound.Swap)
        if (selectedUnit.currentMovement > 0) worldScreen.bottomUnitTable.selectUnit(selectedUnit)
        worldScreen.shouldUpdate = true
        removeUnitActionOverlay()
    }

    /** Показывает рассчитанный маршрут только для исходного выбора и неизменившейся партии. */
    private fun addTileOverlaysWithUnitMovement(selectedUnits: List<MapUnit>, tileInfo: TileInfo) {
        val requests = worldScreen.movementRequests
        val preview = requests.beginPreview()
        val adapter = com.unciv.logic.WorldCommandAdapter(worldScreen.gameInfo)
        val stamp = adapter.stamp
        val states = selectedUnits.associateWith { movementState(it) }
        Concurrency.run("TurnsToGetThere") {
            val paths = HashMap<MapUnit, ArrayList<TileInfo>>()
            val turns = HashMap<MapUnit, Int>()
            for (unit in selectedUnits) {
                if (unit.baseUnit.movesLikeAirUnits()) continue
                val path = ArrayList<TileInfo>()
                path.addAll(unit.movement.getShortestPath(tileInfo))
                paths[unit] = path
                if (path.isNotEmpty()) turns[unit] = path.size
            }
            launchOnGLThread {
                if (!requests.finishPreview(preview) || selectedTile !== tileInfo || adapter.stamp != stamp ||
                        UncivGame.Current.screen !== worldScreen || UncivGame.Current.gameInfo !== worldScreen.gameInfo ||
                        states.any { (unit, state) -> movementState(unit) != state }
                ) return@launchOnGLThread
                unitMovementPaths.putAll(paths)
                if (turns.isEmpty()) addTileOverlays(tileInfo)
                else if (UncivGame.Current.settings.singleTapMove && turns.values.maxOrNull() == 1) {
                    val movable = selectedUnits.filter { it in turns && states[it] != null }
                    moveUnitToTargetTile(movable, tileInfo)
                } else addTileOverlays(tileInfo, MoveHereButtonDto(turns, tileInfo))
                worldScreen.shouldUpdate = true
            }
        }
    }

    private fun addTileOverlaysWithUnitSwapping(selectedUnit: MapUnit, tileInfo: TileInfo) {
        if (!selectedUnit.movement.canUnitSwapTo(tileInfo)) { // give the regular tile overlays with no unit swapping
            addTileOverlays(tileInfo)
            worldScreen.shouldUpdate = true
            return
        }
        if (UncivGame.Current.settings.singleTapMove) {
            swapMoveUnitToTargetTile(selectedUnit, tileInfo)
        }
        else {
            // Add "swap with" button
            val swapWithButtonDto = SwapWithButtonDto(selectedUnit, tileInfo)
            addTileOverlays(tileInfo, swapWithButtonDto)
        }
        worldScreen.shouldUpdate = true
    }

    private fun addTileOverlays(tileInfo: TileInfo, buttonDto: ButtonDto? = null) {
        for (group in tileGroups[tileInfo]!!) {
            val table = Table().apply { defaults().pad(10f) }
            if (buttonDto != null && worldScreen.canChangeState)
                table.add(
                    when (buttonDto) {
                        is MoveHereButtonDto -> getMoveHereButton(buttonDto)
                        is SwapWithButtonDto -> getSwapWithButton(buttonDto)
                        else -> null
                    }
                )

            val unitList = ArrayList<MapUnit>()
            if (tileInfo.isCityCenter()
                    && (tileInfo.getOwner() == worldScreen.viewingCiv || worldScreen.viewingCiv.isSpectator())) {
                unitList.addAll(tileInfo.getCity()!!.getCenterTile().getUnits())
            } else if (tileInfo.airUnits.isNotEmpty()
                    && (tileInfo.airUnits.first().civInfo == worldScreen.viewingCiv || worldScreen.viewingCiv.isSpectator())) {
                unitList.addAll(tileInfo.getUnits())
            }

            for (unit in unitList) {
                val unitGroup = UnitGroup(unit, 60f).surroundWithCircle(80f)
                unitGroup.circle.color = Color.GRAY.cpy().apply { a = 0.5f }
                if (unit.currentMovement == 0f) unitGroup.color.a = 0.5f
                unitGroup.touchable = Touchable.enabled
                unitGroup.onClick {
                    worldScreen.bottomUnitTable.selectUnit(unit, Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT))
                    worldScreen.shouldUpdate = true
                    removeUnitActionOverlay()
                }
                table.add(unitGroup)
            }

            addOverlayOnTileGroup(group, table)
            table.moveBy(0f, 60f)
        }
    }

    val buttonSize = 60f
    val smallerCircleSizes = 25f

    private fun getMoveHereButton(dto: MoveHereButtonDto): Group {
        val moveHereButton = ImageGetter.getStatIcon("Movement")
            .apply { color = Color.BLACK; width = buttonSize / 2; height = buttonSize / 2 }
            .surroundWithCircle(buttonSize-2, false)
            .surroundWithCircle(buttonSize, false, Color.BLACK)


        val numberCircle = dto.unitToTurnsToDestination.values.maxOrNull()!!.toString().toLabel(fontSize = 14)
            .apply { setAlignment(Align.center) }
            .surroundWithCircle(smallerCircleSizes-2, color = BaseScreen.skinStrings.skinConfig.baseColor.darken(0.3f))
            .surroundWithCircle(smallerCircleSizes,false)

        moveHereButton.addActor(numberCircle)

        val firstUnit = dto.unitToTurnsToDestination.keys.first()
        val unitIcon = if (dto.unitToTurnsToDestination.size == 1) UnitGroup(firstUnit, smallerCircleSizes)
        else dto.unitToTurnsToDestination.size.toString().toLabel(fontColor = firstUnit.civInfo.nation.getInnerColor()).apply { setAlignment(Align.center) }
                .surroundWithCircle(smallerCircleSizes).apply { circle.color = firstUnit.civInfo.nation.getOuterColor() }
        unitIcon.y = buttonSize - unitIcon.height
        moveHereButton.addActor(unitIcon)

        val unitsThatCanMove = dto.unitToTurnsToDestination.keys.filter { it.currentMovement > 0 }
        if (unitsThatCanMove.isEmpty()) moveHereButton.color.a = 0.5f
        else {
            moveHereButton.onActivation(UncivSound.Silent) {
                UncivGame.Current.settings.addCompletedTutorialTask("Move unit")
                if (unitsThatCanMove.any { it.baseUnit.movesLikeAirUnits() })
                    UncivGame.Current.settings.addCompletedTutorialTask("Move an air unit")
                moveUnitToTargetTile(unitsThatCanMove, dto.tileInfo)
            }
            moveHereButton.keyShortcuts.add(KeyCharAndCode.TAB)
        }
        return moveHereButton
    }

    private fun getSwapWithButton(dto: SwapWithButtonDto): Group {
        val swapWithButton = Group().apply { width = buttonSize;height = buttonSize; }
        swapWithButton.addActor(ImageGetter.getCircle().apply { width = buttonSize; height = buttonSize })
        swapWithButton.addActor(
            ImageGetter.getImage("OtherIcons/Swap")
            .apply { color = Color.BLACK; width = buttonSize / 2; height = buttonSize / 2; center(swapWithButton) })

        val unitIcon = UnitGroup(dto.unit, smallerCircleSizes)
        unitIcon.y = buttonSize - unitIcon.height
        swapWithButton.addActor(unitIcon)

        swapWithButton.onActivation(UncivSound.Silent) {
            UncivGame.Current.settings.addCompletedTutorialTask("Move unit")
            if (dto.unit.baseUnit.movesLikeAirUnits())
                UncivGame.Current.settings.addCompletedTutorialTask("Move an air unit")
            swapMoveUnitToTargetTile(dto.unit, dto.tileInfo)
        }
        swapWithButton.keyShortcuts.add(KeyCharAndCode.TAB)

        return swapWithButton
    }


    private fun addOverlayOnTileGroup(group: TileGroup, actor: Actor) {

        actor.center(group)
        actor.x += group.x
        actor.y += group.y
        group.parent.addActor(actor) // Add the overlay to the TileGroupMap - it's what actually displays all the tiles
        actor.toFront()

        actor.y += actor.height
        unitActionOverlays.add(actor)

    }

    /** Returns true when the civ is a human player defeated in singleplayer game */
    private fun isMapRevealEnabled(viewingCiv: CivilizationInfo) = !viewingCiv.gameInfo.gameParameters.isOnlineMultiplayer
            && viewingCiv.isCurrentPlayer()
            && viewingCiv.isDefeated()

    /** Clear all arrows to be drawn on the next update. */
    fun resetArrows() {
        for (tile in tileGroups.values) {
            for (group in tile) {
                group.resetArrows()
            }
        } // Inefficient?
    }

    /** Add an arrow to draw on the next update. */
    fun addArrow(fromTile: TileInfo, toTile: TileInfo, arrowType: MapArrowType) {
        val tile = tileGroups[fromTile]
        if (tile != null) for (group in tile) {
            group.addArrow(toTile, arrowType)
        }
    }

    /**
     * Add arrows to show all past and planned movements and attacks, if the options setting to do so is enabled.
     *
     * @param pastVisibleUnits Sequence of [MapUnit]s for which the last turn's movement history can be displayed.
     * @param targetVisibleUnits Sequence of [MapUnit]s for which the active movement target can be displayed.
     * @param visibleAttacks Sequence of pairs of [Vector2] positions of the sources and the targets of all attacks that can be displayed.
     * */
    internal fun updateMovementOverlay(pastVisibleUnits: Sequence<MapUnit>, targetVisibleUnits: Sequence<MapUnit>, visibleAttacks: Sequence<Pair<Vector2, Vector2>>) {
        for (unit in pastVisibleUnits) {
            if (unit.movementMemories.isEmpty()) continue
            val stepIter = unit.movementMemories.iterator()
            var previous = stepIter.next()
            while (stepIter.hasNext()) {
                val next = stepIter.next()
                addArrow(tileMap[previous.position], tileMap[next.position], next.type)
                previous = next
            }
            addArrow(tileMap[previous.position], unit.getTile(),  unit.mostRecentMoveType)
        }
        for (unit in targetVisibleUnits) {
            if (!unit.isMoving())
                continue
            val toTile = unit.getMovementDestination()
            addArrow(unit.getTile(), toTile, MiscArrowTypes.UnitMoving)
        }
        for ((from, to) in visibleAttacks) {
            addArrow(tileMap[from], tileMap[to], MiscArrowTypes.UnitHasAttacked)
        }
    }

    /** Только прежний режим после поражения меняет разведку. Открытая карта влияет на отрисовку групп. */
    internal fun updateTiles(viewingCiv: CivilizationInfo) {
        val revealAfterDefeat = isMapRevealEnabled(viewingCiv)
        if (revealAfterDefeat && viewingCiv.exploredTiles.size != tileMap.values.size)
            viewingCiv.exploredTiles = tileMap.values.map { it.position }.toHashSet()
        val reveal =
            revealAfterDefeat || UncivGame.Current.viewEntireMapForDebug || worldScreen.mapVisualization.observingMap
        val playerViewableTilePositions = viewingCiv.viewableTiles.map { it.position }.toHashSet()
        for (tileGroup in allWorldTileGroups) {
            tileGroup.showEntireMap = reveal
            tileGroup.update(viewingCiv)
            if (tileGroup.getShownImprovement(viewingCiv) == Constants.barbarianEncampment &&
                (reveal || viewingCiv.hasExplored(tileGroup.tileInfo))
            ) tileGroup.showHighlight(Color.RED)
            val unitsInTile = tileGroup.tileInfo.getUnits()
            val canSeeEnemy =
                unitsInTile.any() && unitsInTile.first().civInfo.isAtWarWith(viewingCiv) &&
                        tileGroup.showMilitaryUnit(viewingCiv)
            if (tileGroup.isViewable(viewingCiv) && canSeeEnemy) tileGroup.showHighlight(Color.RED)
        }
        val unitTable = worldScreen.bottomUnitTable
        if (unitTable.selectedUnit != null) {
            for (unit in unitTable.selectedUnits) {
                updateTilegroupsForSelectedUnit(unit, playerViewableTilePositions)
            }
        } else if (unitActionOverlays.isNotEmpty()) removeUnitActionOverlay()
        tileGroups[selectedTile]?.forEach { it.showHighlight(Color.WHITE) }
        zoom(scaleX)
    }

    /** Подсвечивает доступные клетки, текущий маршрут и видимые цели тактического боя. */
    private fun updateTilegroupsForSelectedUnit(
        unit: MapUnit,
        playerViewableTilePositions: HashSet<Vector2>
    ) {
        val selectedGroups = tileGroups[unit.getTile()] ?: return
        for (group in selectedGroups) group.selectUnit(unit)
        val fadeout = if (unit.isCivilian()) 1f else 0.5f
        for (tile in allWorldTileGroups) {
            tile.icons.populationIcon?.color?.a = fadeout
            val improvement = unit.civInfo.lastSeenImprovement[tile.tileInfo.position]
            if (improvement != null && improvement != Constants.barbarianEncampment &&
                    unit.civInfo.gameInfo.ruleSet.tileImprovements[improvement]?.isAncientRuinsEquivalent() == true
            )
                tile.icons.improvementIcon?.color?.a = fadeout
            tile.resourceImage?.color?.a = fadeout
        }
        if (unit.baseUnit.movesLikeAirUnits()) return
        val opacity = if (UncivGame.Current.settings.singleTapMove) 0.7f else 0.3f
        if (worldScreen.bottomUnitTable.selectedUnitIsSwapping) {
            for (tile in unit.movement.getUnitSwappableTiles()) {
                tileGroups[tile]?.forEach { it.showHighlight(Color.PURPLE, opacity) }
            }
            return
        }
        for (tile in unit.movement.getReachableTilesInCurrentTurn()) {
            if (unit.movement.canMoveTo(tile) || unit.movement.isUnknownTileWeShouldAssumeToBePassable(
                        tile
                    )
            )
                tileGroups[tile]?.forEach { it.showHighlight(Color.WHITE, opacity) }
        }
        unitMovementPaths[unit]?.forEach { tile ->
            tileGroups[tile]?.forEach { it.showHighlight(Color.SKY, 0.8f) }
        }
        if (unit.isMoving()) tileGroups[unit.getMovementDestination()]?.forEach {
            it.showHighlight(
                Color.WHITE,
                0.7f
            )
        }
        if (unit.isCivilian()) return
        val targets = BattleHelper.getAttackableEnemies(unit, unit.movement.getDistanceToTiles())
            .map { it.tileToAttack }.distinct()
        for (target in targets) {
            if (target.position !in playerViewableTilePositions) continue
            tileGroups[target]?.forEach { it.showHighlight(colorFromRGB(237, 41, 57)) }
        }
    }

    var blinkAction: Action? = null

    /** Scrolls the world map to specified coordinates.
     * @param vector Position to center on
     * @param immediately Do so without animation
     * @param selectUnit Select a unit at the destination
     * @return `true` if scroll position was changed, `false` otherwise
     */
    fun setCenterPosition(vector: Vector2, immediately: Boolean = false, selectUnit: Boolean = true, forceSelectUnit: MapUnit? = null): Boolean {
        val tileGroup = allWorldTileGroups.firstOrNull { it.tileInfo.position == vector } ?: return false
        selectedTile = tileGroup.tileInfo
        if (selectUnit || forceSelectUnit != null)
            worldScreen.bottomUnitTable.tileSelected(selectedTile!!, forceSelectUnit)

        // The Y axis of [scrollY] is inverted - when at 0 we're at the top, not bottom - so we invert it back.
        if (!scrollTo(tileGroup.x + tileGroup.width / 2, maxY - (tileGroup.y + tileGroup.width / 2), immediately))
            return false

        removeAction(blinkAction) // so we don't have multiple blinks at once
        blinkAction = Actions.repeat(3, Actions.sequence(
                Actions.run { tileGroup.highlightImage.isVisible = false },
                Actions.delay(.3f),
                Actions.run { tileGroup.highlightImage.isVisible = true },
                Actions.delay(.3f)
        ))
        addAction(blinkAction) // Don't set it on the group because it's an actionless group

        worldScreen.shouldUpdate = true
        return true
    }

    override fun zoom(zoomScale: Float) {
        super.zoom(zoomScale)

        clampCityButtonSize()
    }

    /** We don't want the city buttons becoming too large when zooming out */
    private fun clampCityButtonSize() {
        // use scaleX instead of zoomScale itself, because zoomScale might have been outside minZoom..maxZoom and thus not applied
        val clampedCityButtonZoom = 1 / scaleX
        if (clampedCityButtonZoom >= 1) {
            for (tileGroup in allWorldTileGroups) {
                tileGroup.cityButtonLayerGroup.isTransform = false // to save on rendering time to improve framerate
            }
        }
        if (clampedCityButtonZoom < 1 && clampedCityButtonZoom >= minZoom) {
            for (tileGroup in allWorldTileGroups) {
                // ONLY set those groups that have active city buttons as transformable!
                // This is massively framerate-improving!
                if (tileGroup.cityButtonLayerGroup.hasChildren())
                    tileGroup.cityButtonLayerGroup.isTransform = true
                tileGroup.cityButtonLayerGroup.setScale(clampedCityButtonZoom)
            }
        }
    }

    fun removeUnitActionOverlay() {
        worldScreen.movementRequests.cancelPreview()
        for (overlay in unitActionOverlays)
            overlay.remove()
        unitActionOverlays.clear()
    }

    // For debugging purposes
    override fun draw(batch: Batch?, parentAlpha: Float) = super.draw(batch, parentAlpha)

    override fun act(delta: Float) = super.act(delta)

    override fun clear() {
        super.clear()
    }
}
