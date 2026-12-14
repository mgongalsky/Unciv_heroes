package com.unciv.logic

import com.badlogic.gdx.utils.JsonReader
import com.badlogic.gdx.utils.JsonValue
import com.badlogic.gdx.utils.JsonWriter

/** Последовательно обновляет JSON карты без создания игровых объектов или событий захвата. */
object MapFormatMigration {
    /** Версия 5 добавляет авторский сюжет; версия 4 ввела сценарных героев. */
    const val currentVersion = 5
    private const val legacyVersion = 0

    /** Будущий неизвестный формат отклоняется до чтения карты и её превью. */
    fun migrate(mapJson: String): String {
        val root = JsonReader().parse(mapJson)
        val parameters = root.get("mapParameters")
            ?: throw UncivShowableException("Invalid map: mapParameters are missing.")
        var version = parameters.get("mapFormatVersion")?.asInt() ?: legacyVersion
        if (version > currentVersion) {
            throw UncivShowableException(
                "This map uses format version [$version], but this game supports only up to [$currentVersion]."
            )
        }
        if (version == legacyVersion) migrateLegacyArmies(root)
        while (version < currentVersion) {
            when (version) {
                legacyVersion -> migrateLegacyToVersion1(parameters)
                1 -> migrateVersion1ToVersion2(root, parameters)
                2 -> migrateVersion2ToVersion3(root, parameters)
                3 -> migrateVersion3ToVersion4(root, parameters)
                4 -> migrateVersion4ToVersion5(root, parameters)
                else -> throw UncivShowableException("No map migration exists from format version [$version].")
            }
            version++
        }
        return root.toJson(JsonWriter.OutputType.json)
    }

    /** Старые карты получают пустые описания городов и слотов, а не игровые города. */
    private fun migrateVersion1ToVersion2(root: JsonValue, parameters: JsonValue) {
        if (root.get("scenarioCities") == null)
            root.addChild("scenarioCities", JsonValue(JsonValue.ValueType.array))
        if (root.get("scenarioPlayerSlots") == null)
            root.addChild("scenarioPlayerSlots", JsonValue(JsonValue.ValueType.array))
        parameters.remove("mapFormatVersion")
        parameters.addChild("mapFormatVersion", JsonValue(2L))
    }

    /** Отсутствие авторской политики сохраняет выбор побед игрока на старых картах. */
    private fun migrateVersion2ToVersion3(root: JsonValue, parameters: JsonValue) {
        if (root.get("scenarioVictorySettings") == null)
            root.addChild("scenarioVictorySettings", JsonValue(JsonValue.ValueType.nullValue))
        parameters.remove("mapFormatVersion")
        parameters.addChild("mapFormatVersion", JsonValue(3L))
    }

    /** Первый переход вводит только явный номер формата. */
    private fun migrateLegacyToVersion1(parameters: JsonValue) {
        parameters.remove("mapFormatVersion")
        parameters.addChild("mapFormatVersion", JsonValue(1L))
    }

    /** Старые карты не получают новых героев автоматически и сохраняют прежнюю расстановку. */
    private fun migrateVersion3ToVersion4(root: JsonValue, parameters: JsonValue) {
        if (root.get("scenarioHeroes") == null)
            root.addChild("scenarioHeroes", JsonValue(JsonValue.ValueType.array))
        parameters.remove("mapFormatVersion")
        parameters.addChild("mapFormatVersion", JsonValue(4L))
    }

    /** Отсутствие сюжета сохраняет прежнее поведение существующих карт. */
    private fun migrateVersion4ToVersion5(root: JsonValue, parameters: JsonValue) {
        if (root.get("story") == null)
            root.addChild("story", JsonValue(JsonValue.ValueType.nullValue))
        parameters.remove("mapFormatVersion")
        parameters.addChild("mapFormatVersion", JsonValue(5L))
    }

    /** В ранних картах войска хранились прямо у юнита. Переносим массив целиком вместе с пустыми слотами. */
    private fun migrateLegacyArmies(root: JsonValue) {
        val tiles = root.get("tileList") ?: return
        fun migrateUnit(unit: JsonValue?) {
            val troops = unit?.get("troops") ?: return
            if (!troops.isArray || unit.has("army")) return
            unit.remove("troops")
            // В старых версиях libGDX удалённый узел может сохранять ссылки на соседние поля юнита.
            troops.prev = null
            troops.next = null
            val army = JsonValue(JsonValue.ValueType.`object`)
            army.addChild("slots", troops)
            unit.addChild("army", army)
        }
        for (tile in tiles) {
            migrateUnit(tile.get("militaryUnit"))
            migrateUnit(tile.get("civilianUnit"))
            tile.get("airUnits")?.forEach { migrateUnit(it) }
        }
    }
}
