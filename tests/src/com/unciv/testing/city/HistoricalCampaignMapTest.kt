package com.unciv.testing.city

import com.badlogic.gdx.utils.JsonReader
import com.unciv.logic.MapFormatMigration
import com.unciv.logic.MapSaver
import com.unciv.ui.saves.Gzip
import org.junit.Assert.*
import org.junit.Test

/** Проверки исторической записи армии без зависимости от локального каталога карт. */
class HistoricalCampaignMapTest {
    // Запись юнита из Campaign01-04 в исходном формате libGDX.
    private val archers = """{troops:[{name:Troop,amount:25,unitName:Archer},{name:Troop,amount:25,unitName:Archer},{name:Troop,amount:25,unitName:Archer},{name:Troop,amount:25,unitName:Archer}],owner:Barbarians,name:Archer,id:0,promotions:{}}"""

    private fun mapWith(unit: String) =
        """{mapParameters:{name:Campaign01-04},tileList:[{militaryUnit:$unit,position:{},baseTerrain:Grassland}]}"""

    /** Четыре отряда лучников сохраняются при чтении обеих форм записи и повторном открытии копии. */
    @Test fun legacyArchersSurviveEditorRoundTrip() {
        CityTestFixture().use { fixture ->
            val original = mapWith(archers)
            for (text in listOf(original, Gzip.zip(original))) {
                assertEquals(MapFormatMigration.currentVersion, MapSaver.mapParametersFromSavedString(text).mapFormatVersion)
                fun open(saved: String) = MapSaver.mapFromSavedString(saved, false).apply {
                    setTransients(fixture.ruleset, false)
                    val unit = checkNotNull(values.single().militaryUnit)
                    assertEquals("Barbarians", unit.owner)
                    assertEquals("Archer", unit.name)
                    val troops = unit.army.getAllTroops().filterNotNull()
                    assertEquals(List(4) { "Archer" to 25 }, troops.map { it.unitName to it.currentAmount })
                    val health = fixture.ruleset.units.getValue("Archer").health
                    assertTrue(health > 0)
                    assertTrue(troops.all { it.maxHealth == health && it.currentHealth == health })
                }
                val map = open(text)
                val snapshot = map.clone().apply { setTransients(fixture.ruleset, false) }
                open(MapSaver.mapToSavedString(snapshot))
            }
        }
    }

    /** Пустые позиции, порядок и имена соседних полей переживают повторную миграцию. */
    @Test fun sparseSlotsKeepTheirPositions() {
        val source = mapWith("""{owner:Barbarians,troops:[null,{unitName:Archer,amount:8},null,{unitName:Spearman,amount:3}],name:Archer}""")
        val migrated = MapFormatMigration.migrate(source)
        val unit = JsonReader().parse(MapFormatMigration.migrate(migrated)).get("tileList").get(0).get("militaryUnit")
        assertFalse(unit.has("troops"))
        assertEquals("Barbarians", unit.getString("owner"))
        assertEquals("Archer", unit.getString("name"))
        val slots = unit.get("army").get("slots")
        assertEquals(4, slots.size)
        assertTrue(slots.get(0).isNull)
        assertEquals("Archer", slots.get(1).getString("unitName"))
        assertTrue(slots.get(2).isNull)
        assertEquals(3, slots.get(3).getInt("amount"))
    }

    /** При двух представлениях армии приоритет остаётся у явно записанных слотов. */
    @Test fun explicitArmyTakesPrecedence() {
        val source = mapWith("""{troops:[{unitName:Archer,amount:25}],army:{slots:[{unitName:Spearman,amount:5}]},owner:Barbarians,name:Spearman}""")
        CityTestFixture().use { fixture ->
            val map = MapSaver.mapFromSavedString(source, false)
            map.setTransients(fixture.ruleset, false)
            val troop = map.values.single().militaryUnit!!.army.getAllTroops().filterNotNull().single()
            assertEquals("Spearman", troop.unitName)
            assertEquals(5, troop.currentAmount)
        }
    }
}
