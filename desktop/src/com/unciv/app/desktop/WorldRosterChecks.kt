package com.unciv.app.desktop

import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.Container
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.unciv.logic.map.MapUnit
import com.unciv.ui.cityscreen.CityScreen
import com.unciv.ui.images.IconTextButton
import com.unciv.ui.pickerscreens.TechPickerScreen
import com.unciv.ui.worldscreen.WorldScreen
import com.unciv.ui.worldscreen.status.NextTurnButton
import com.unciv.ui.worldscreen.unit.UnitActionsTable

/** Проверяет выбор героя после прокрутки и отдельные строки исследования и строительства. */
internal object WorldRosterChecks {
    /** Русская подпись занимает остаток ширины кнопки и сохраняет высоту короткой подписи. */
    private fun checkCaption(button: IconTextButton, caption: String) {
        val label = button.label
        val original = label.text.toString()
        try {
            label.setText("А")
            button.validate()
            label.validate()
            val oneLineHeight = label.glyphLayout.height
            label.setText(caption)
            button.validate()
            label.validate()
            check(!label.wrap && label.glyphLayout.height <= oneLineHeight + 1f)
            check(label.x + label.width >= button.width - button.padRight - 1f)
        } finally {
            label.setText(original)
        }
    }

    fun verify(world: WorldScreen, hero: MapUnit, dock: Group, click: (Actor) -> Unit) {
        val city = hero.civInfo.cities.single()
        val queue = city.cityConstructions.constructionQueue
        val savedQueue = queue.toList()
        val added = mutableListOf<MapUnit>()
        fun refresh() {
            world.shouldUpdate = true
            world.render(0f)
            world.stage.draw()
        }
        fun descendants(actor: Actor): Sequence<Actor> = sequence {
            yield(actor)
            if (actor is Group) for (child in actor.children) yieldAll(descendants(child))
        }
        try {
            repeat(8) { added += checkNotNull(hero.civInfo.placeUnitNearTile(city.location, "Scout")) }
            queue.clear()
            refresh()
            val units = hero.civInfo.getCivUnits().toList()
            val portraits = descendants(dock).filter { it.name == "worldHeroSelector" }.toList()
            check(portraits.size == units.size)
            val list = descendants(dock).filterIsInstance<ScrollPane>().single { portraits.last().isDescendantOf(it) }
            check(list.maxY > 0f)
            fun choose(unit: MapUnit) {
                val portrait = portraits[units.indexOf(unit)]
                val pos = portrait.localToAscendantCoordinates(list.actor, Vector2())
                list.scrollTo(pos.x, pos.y, portrait.width, portrait.height)
                list.updateVisualScroll()
                click(portrait)
                refresh()
                check(world.bottomUnitTable.selectedUnit === unit)
                val commands = descendants(dock).filterIsInstance<UnitActionsTable>().single()
                check(commands.isVisible && commands.children.size > 0)
            }
            choose(added.last())
            choose(hero)
            val construction = descendants(dock).filterIsInstance<NextTurnButton>().single()
            val research = descendants(dock).filterIsInstance<IconTextButton>().single { it !== construction && it.parent is Container<*> }
            val researchBottom = research.localToStageCoordinates(Vector2())
            val constructionTop = construction.localToStageCoordinates(Vector2(0f, construction.height))
            check(researchBottom.y >= constructionTop.y + 1f) { "Между кнопками должен быть видимый зазор" }
            check(research.width >= list.width - 1f && construction.width >= list.width - 1f) { "Каждой кнопке нужна отдельная широкая строка" }
            checkCaption(research, "Выбрать технологию")
            checkCaption(construction, "Выбрать строительство")
            click(research)
            check(world.game.screen is TechPickerScreen)
            world.game.popScreen()
            refresh()
            click(construction)
            check(world.game.screen is CityScreen)
            world.game.popScreen()
        } finally {
            queue.clear()
            queue.addAll(savedQueue)
            added.forEach { it.destroy() }
            world.bottomUnitTable.selectUnit(hero)
            world.shouldUpdate = true
        }
    }
}
