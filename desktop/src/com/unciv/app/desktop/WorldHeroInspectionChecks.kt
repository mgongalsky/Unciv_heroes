package com.unciv.app.desktop

import com.badlogic.gdx.Input
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.unciv.logic.map.MapUnit
import com.unciv.ui.heroscreen.HeroOverviewScreen
import com.unciv.ui.worldscreen.WorldScreen
import com.unciv.ui.worldscreen.bottombar.TileInfoTable
import com.unciv.ui.worldscreen.unit.UnitActionsTable

/** Проверяет осмотр на карте и два нажатия на портрет через ввод сцены. */
internal object WorldHeroInspectionChecks {
    fun verify(world: WorldScreen, hero: MapUnit) {
        val stage = world.stage
        val dock = checkNotNull(stage.root.findActor<Group>("worldCommandDock"))
        fun descendants(actor: Actor): Sequence<Actor> = sequence {
            yield(actor)
            if (actor is Group) for (child in actor.children) yieldAll(descendants(child))
        }
        fun click(actor: Actor) {
            stage.draw()
            val point = actor.localToStageCoordinates(Vector2(actor.width / 2f, actor.height / 2f))
            val hit = stage.hit(point.x, point.y, true)
            check(hit === actor || hit?.isDescendantOf(actor) == true) { "Элемент панели недоступен для нажатия" }
            stage.stageToScreenCoordinates(point)
            stage.touchDown(point.x.toInt(), point.y.toInt(), 0, Input.Buttons.LEFT)
            stage.touchUp(point.x.toInt(), point.y.toInt(), 0, Input.Buttons.LEFT)
        }
        world.mapHolder.onTileClicked(hero.getTile())
        world.render(0f)
        if (!dock.children.peek().isVisible) {
            click(dock.children.first())
            world.render(0f)
        }
        check(descendants(dock).none { it is TileInfoTable })
        world.bottomUnitTable.selectUnit(hero)
        val land = hero.getTile().neighbors.first { it.getUnits().none() && !it.isCityCenter() }
        world.mapHolder.onTileClicked(land)
        world.render(0f)
        check(descendants(dock).any { it is TileInfoTable })
        val selector = checkNotNull(dock.findActor<Actor>("worldHeroSelector"))
        // Выбираем противника на карте и проверяем доступность боевой команды после прокрутки.
        val gameInfo = world.gameInfo
        val barbarians = com.unciv.logic.civilization.CivilizationInfo().apply {
            civName = "Barbarians"
            nation = gameInfo.ruleSet.nations.getValue(civName)
            this.gameInfo = world.gameInfo
        }
        gameInfo.civilizations.add(barbarians)
        try {
            barbarians.setTransients()
            val enemy = checkNotNull(barbarians.placeUnitNearTile(land.position, "Warrior"))
            enemy.army = com.unciv.logic.army.ArmyInfo(barbarians, 7).apply {
                val source = com.unciv.pure.domain.troop.RulesetTroopDefinitionSource(gameInfo.ruleSet)
                for ((index, unit) in listOf("Warrior", "Spearman", "Archer", "Scout", "Swordsman").withIndex())
                    setTroopAt(index, com.unciv.pure.domain.troop.TroopFactory.create(unit, 10, source))
            }
            enemy.army.setTransients(barbarians, enemy)
            world.mapHolder.onTileClicked(enemy.getTile())
            world.render(0f)
            val battle = descendants(dock).filterIsInstance<com.unciv.ui.worldscreen.bottombar.BattleTable>().single()
            val scroll = battle.parent as com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
            scroll.validate()
            check(battle.prefWidth <= scroll.scrollWidth + 1f) { "Battle preview overflow: preferred=${battle.prefWidth}, inner=${scroll.scrollWidth}, viewport=${scroll.width}, cells=${battle.cells.map { it.actor?.width to it.prefWidth }}" }
            val attack = descendants(battle).filterIsInstance<com.badlogic.gdx.scenes.scene2d.ui.TextButton>().single()
            scroll.scrollY = scroll.maxY
            scroll.updateVisualScroll()
            stage.draw()
            val point = attack.localToStageCoordinates(Vector2(attack.width / 2f, attack.height / 2f))
            val hit = stage.hit(point.x, point.y, true)
            check(hit === attack || hit?.isDescendantOf(attack) == true) { "Кнопка атаки недоступна после прокрутки" }
            click(selector)
            world.render(0f)
            check(world.game.screen === world)
            check(descendants(dock).none { it is TileInfoTable })
            check(descendants(dock).filterIsInstance<UnitActionsTable>().single().let { it.isVisible && it.children.size > 0 })
            click(selector)
            check(world.game.screen is HeroOverviewScreen)
            world.game.popScreen()
        } finally {
            for (unit in barbarians.getCivUnits().toList()) unit.destroy()
            gameInfo.civilizations.remove(barbarians)
        }
        WorldRosterChecks.verify(world, hero, dock, ::click)
    }
}
