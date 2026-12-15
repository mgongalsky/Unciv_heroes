# 02. Быстрая регрессия

[Этапы](STEPS.md) · [Файлы](files.md) · [Запуск](../CODE_GUIDE.md)

## Итоговый состав

`com.unciv.testing.suites.FastRegressionSuite` прошёл 703 проверки. Сверка классов с исходниками показала 137 вхождений без пропусков и повторов. Время последнего запуска через IDE составило 30 с, предыдущего — 9 с.

| Группа | Классов | Методов |
| --- | ---: | ---: |
| `pure` | 115 | 590 |
| `unit` | 22 | 113 |

`CityTestSuite` (66), `TerrainGenerationTestSuite` (45) и `UnitTestSuite` (113) подключены по одному разу. Эти числа уже входят в итоговые 703. Прямые запуски наборов прошли.

## Границы и переносы

- В `pure.application.battle.recruitment` перенесены три класса набора армии с 15 проверками. Исправлен пакет `CalculateDamageUseCaseCharTest`.
- В `CityStateTest` выделена независимость владельца снимка. Две проверки `CityOwnershipStateTest` сохранили зависимость от адаптера. `TerrainGenerationTestSuite` теперь включает шесть проверок `MountainZoneGeneratorTest`.
- В `ApplyFormationDamageUseCaseTest` перенесено поглощение 60 % урона с ограничением по остатку прочности. Остальные пять проверок `TroopFormationParametersTest` проходят в `integration.ruleset`.
- Из `BalanceExperimentConfigTest` выделены две проверки чтения источников в `integration.balance.BalanceUnitSourcesTest`. В `unit` остались расчёты баланса, поиск пути и изолированные проверки арены и боя. `BattleFieldPreparationTest` использует seed 42.
- После первых 678 проверок добавлены семь сценариев `IdHelperTests` без `GdxTestRunner`, 17 проверок диалога и видео в памяти и расчёт праздников по фиксированным годам. `HolidayByDateTest` изолирует свойство JVM `easterEgg` в интеграционном пакете.
- `pure.fakes` содержит `FakeArmy` и `FakeBattleRandom`. Подставные клетки и графы размещены в `unit.support`. Фикстуры с зависимостями от игры и Koin размещены в `integration.support`. После поиска ссылок удалены неиспользуемые `FakeGridBattleField` и `FakeCityInfo`.

## Интеграционные проверки

| Набор или группа | Прошло |
| --- | ---: |
| `MapUnitIntegrationSuite` | 28 |
| `ArmyIntegrationSuite` | 47 |
| `ArmyMigrationSuite` | 15 |
| `RulesetIntegrationSuite` | 25 |
| Три класса `integration.supply` | 16 |
| `BattleIntegrationSuite` | 202 |

В `ArmyInfoCharTest` исправлено расхождение пакета и каталога. `RulesetIntegrationSuite` включает шесть классов правил и `TroopFormationSerializationTest`. Отдельный `BasicTests` в него не входит.

При первом запуске `ArmyAntiCavalryMigrationTest` отсутствовавший в снимке признак кавалерии остался равным `false`. Пять классов миграции проверяли отряды сразу после `ArmyInfo.read()`, до применения правил карты. Теперь `ArmyMigrationFixture.kt` читает снимок и вызывает `TileInfo.setUnitTransients(false)` на карте `CityTestFixture`. Этот путь редактора вызывает `restoreSlots` и требует игровых ресурсов. Исходные ожидания сохранены. Все пять классов прошли вместе. Восстановление номеров всей партии проверяется отдельно в `CityGameMigrationTest`.
