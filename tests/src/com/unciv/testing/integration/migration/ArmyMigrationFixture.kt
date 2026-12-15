package com.unciv.testing.integration.migration

import com.badlogic.gdx.utils.JsonReader
import com.unciv.json.json
import com.unciv.logic.army.ArmyInfo
import com.unciv.logic.map.MapUnit
import com.unciv.models.ruleset.unit.BaseUnit
import com.unciv.pure.domain.troop.Troop
import com.unciv.testing.city.CityTestFixture

/** Читает снимок армии и применяет правила карты тем же путём, что и редактор. */
internal fun restoreSavedTroop(definition: BaseUnit, snapshot: String): Troop =
    CityTestFixture().use { fixture ->
        val tile = fixture.game.tileMap.values.first()
        val units = tile.ruleset.units
        val previous = units.put(definition.name, definition)
        try {
            val savedArmy = ArmyInfo(fixture.civilization, maxSlots = 1)
            savedArmy.read(json(), JsonReader().parse(snapshot))
            val unit = MapUnit().apply {
                name = "Warrior"
                civInfo = fixture.civilization
                owner = fixture.civilization.civName
                army = savedArmy
            }
            tile.militaryUnit = unit
            tile.setUnitTransients(unitCivTransients = false)
            requireNotNull(unit.army.getTroopAt(0))
        } finally {
            if (previous == null) units.remove(definition.name)
            else units[definition.name] = previous
        }
    }
