# Файлы реорганизации

[План](PLAN.md) · [Этапы](STEPS.md) · [Запуск](../CODE_GUIDE.md) · [Аудит](../Research/RESEARCH.md)

## Запуск и анализ покрытия

- [`.claude/skills/run-tests/SKILL.md`](../../../../.claude/skills/run-tests/SKILL.md) — единая инструкция для MaxVibes и разработчика.
- [`docs/refactor/TestOrganization/CODE_GUIDE.md`](../CODE_GUIDE.md) — ссылка на скилл, размещение новых тестов и настройки запуска.
- [`docs/refactor/TestOrganization/Plan/STEP_05_Coverage.md`](STEP_05_Coverage.md) — карта проверок, зависимости и приоритеты стабилизации.
- [`docs/refactor/TestOrganization/Plan/STEP_06_Discovery.md`](STEP_06_Discovery.md) — автоматический поиск и сверка результатов. В `Plan/PLAN.md`, `Plan/STEPS.md` и `Plan/files.md` обновлена навигация.

## Основные точки входа

Пути приведены относительно `tests/src/com/unciv/testing`.

- `suites/PackageTestSuite.kt` — поиск классов JUnit 4. `suites/FastRegressionSuite.kt` и `suites/UnitTestSuite.kt` задают пакеты. `pure/CityTestSuite.kt` и `pure/TerrainGenerationTestSuite.kt` остаются тематическими наборами.
- `pure/application/supply/FoodDistributionTest.kt` и `unit/discovery/DiscoveryChecks.java` — пять новых проверок, найденных без регистрации.
- `pure/application/battle/recruitment/BattleArmyDraftTest.kt`, `BattleArmySelectionTest.kt`, `BattleArmyTemplatesTest.kt` — набор армии. `pure/application/battle/CalculateDamageUseCaseCharTest.kt` получил объявление пакета.
- `pure/domain/city/CityStateTest.kt` — проверка владельца снимка из `city/CityOwnershipStateTest.kt`.
- `unit/calendar/HolidayDatesTest.kt`, `integration/calendar/HolidayByDateTest.kt`, `unit/identifiers/IdHelperTests.kt` — календарь и идентификаторы.
- `unit/story/StoryDialogueGraphStateTest.kt`, `StoryVideoSessionReasonsTest.kt`, `StoryVideoFilePreparationTest.java`, `StoryVideoSessionTest.java` — данные в памяти. `graphics/video/StoryVideoPlaybackTest.kt` использует реальный декодер.
- `suites/BattleIntegrationSuite.kt`, `BattleSessionIntegrationSuite.kt`, `MapUnitIntegrationSuite.kt`, `ArmyIntegrationSuite.kt`, `ArmyMigrationSuite.kt`, `RulesetIntegrationSuite.kt` — интеграции. `integration/migration/ArmyMigrationFixture.kt` восстанавливает связи с правилами карты.
- `integration/support/GdxTestRunner.java` — обновлены импорты в 12 классах, включая `tests/src/com/unciv/logic` и `tests/src/com/unciv/uniques`.
- `graphics/golden/UiGoldenTest.kt`, `graphics/render/UiRenderTest.kt`, `graphics/render/CitySandboxInteractionTest.java`, `manual/golden/UiGoldenUpdateTest.kt` — сравнение, захват и запись. Остальные графические классы перечислены в [этапе 03](STEP_03_Groups.md).
- `manual/support/ManualRunRule.kt`, `integration/support/ManualRunRuleTest.kt`, `manual/city/NeutralCityManualSaveTest.kt`, `simulations/arena/ArenaRealBattleTest.kt` — защита ручных операций.

## Конфигурация

- [Gradle](../../../../tests/build.gradle.kts) и [Fast regression](../../../../.github/workflows/fast-regression.yml) — задачи и проверка отчётов CI.
- [UI golden tests](../../../../tests/golden/README.md) и [инструкция по сценариям](../../../../.claude/skills/ui-golden-tests/SKILL.md) — запуск графических проверок и утверждение эталонов.
- `graphics/desktop/DesktopFullscreenTest.kt` был локальным файлом до переноса. Три локальных PNG Windows 11 и ресурсы совместимости карт не добавлялись в состав изменений автоматически.
