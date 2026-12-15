# Аудит тестов

[План](../Plan/PLAN.md) · [Этапы](../Plan/STEPS.md)

## Исходное состояние

Ветка `refactor/test-organization` создана от `feature/strategic-ai`. В рабочем дереве уже были локальный `DesktopFullscreenTest.kt`, ресурсы совместимости карт, три эталона Windows и посторонние правки. Их нельзя включать в коммит автоматически.

В `tests/src` найдено 378 исходников Kotlin и Java. Текстовый поиск дал 1 643 совпадения с `@Test` в 345 файлах. Это ориентир для сверки исходников. Число реально исполненных проверок определяет JUnit с учётом наборов, повторов и пропусков.

`tests/build.gradle.kts` подключает весь `src` и запускает `test` из `android/assets`. В `buildAndDeploy.yml` после `check` запрошен `tests:test` без фильтра. Выбор пакета `com.unciv.testing` в IDE пропускает `com.unciv.logic`, `com.unciv.integration.maps`, `com.unciv.uniques` и пять методов `CalculateDamageUseCaseCharTest` без объявления пакета. В `com.unciv.dev` есть ручной запуск UI. У `battle-protocol`, `battle-server` и `devtools` собственные тестовые исходники. Desktop содержит реализацию графического запуска.

## Проверенные зависимости

- `BattleManagerCharTest` запускает Koin и меняет `GameConstants`. `FakeTileInfo` получает правила из Koin. `TestModule.kt` объявляет модуль DI.
- `TroopSupportParametersTest` читает поставляемый `Units.json` и проверяет сериализацию. `BattleClientControllerTest` использует `IOException` для имитации отказа в памяти. В `PrepareScenarioCitiesUseCaseTest` GameInfo упомянут только в комментарии.
- `BattleArmyDraftTest`, `BattleArmySelectionTest`, `BattleArmyTemplatesTest` используют ядро набора армии. У `CityOwnershipStateTest` один метод работает только с `CityState`, остальные зависят от `CityInfo` и JSON.
- `CityTestSuite` перечисляет 18 классов. `TerrainGenerationTestSuite` перечисляет восемь, без `MountainZoneGeneratorTest`. `VictoryRegressionSuite` связывает пять интеграционных классов городов.
- `UiGoldenTest` смешивает сравнение эталонов и захват кадров. Все 19 методов `UiGoldenUpdateTest` передают `--update` и доступны обычному обнаружению JUnit. Запуск этого класса может перезаписать эталоны.
- В `simulations` соседствуют проверки вычислений, запуск процессов и генераторы отчётов. Gradle ссылается на три точки входа по полному имени.

## Ограничения аудита

Импорты и маркеры проверены по всему модулю. Для спорных случаев нужны тела методов и фикстуры. Присутствие слова в комментарии, имя класса и расположение сами по себе не определяют категорию. Происхождение старых проверок и их актуальность нужно оценивать по контрактам. Удаление по возрасту не предусмотрено.
