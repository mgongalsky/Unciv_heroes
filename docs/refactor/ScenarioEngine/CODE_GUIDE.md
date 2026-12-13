# ScenarioEngine — путеводитель по текущему коду

[План](Plan/PLAN.md) · [Этапы](Plan/STEPS.md) · [Исследование](Research/RESEARCH.md) · [Файлы](Plan/files.md)

## Подбор ресурса

Пути ниже относительно `core/src/com/unciv/`. Владельцем мира остаётся `logic/GameInfo.kt`.

1. `logic/map/TileInfo.kt` в `setTerrainTransients` связывает `Visitable` с клеткой и восстанавливает тип. Добыча хранится в `improvement`. Постоянный `resource` клетки не затрагивается.
2. `logic/map/UnitMovementAlgorithms.kt` размещает героя. Сюжет публикует `ObjectVisited` до удаления объекта. `MapUnit.visitPlace` проверяет цивилизацию и наличие объекта. Ветка `Visitability.takeable` в `Visitable.visit` вызывает `PickupAdapter.collect`.
3. `pure/domain/visitable/PickupRules.kt` содержит `PickupKind`, значения награды и правила. `pure/application/visitable/CollectPickupUseCase.kt` получает снимок фактов и функцию выбора индекса города. Отказ возвращает `null`. Пустая награда при успешном решении всё равно означает удаление объекта.
4. `logic/map/PickupAdapter.kt` передаёт индекс из `Random(position.toString().hashCode())` с прежним порядком городов. Результат применяется в текущем вызове без ожидания UI. Адаптер отвечает за уведомления, включая старое расхождение Science, очистку объекта и публикацию `PickupCollected` после изменений.
5. `GameInfo.observePickups` подключает один экран и возвращает закрываемую подписку. Подписчик не сериализуется и не копируется. Без него игрок, автоматические действия и тесты исполняют тот же путь.

## Ввод и показ

`ui/worldscreen/WorldScreen.kt` подключает `PickupPresentation` при показе, отключает при скрытии и освобождении. Каждая подписка имеет собственную `PickupPresentationQueue`. События ставятся в потокобезопасную очередь. Создание и удаление изображений выполняется в потоке интерфейса. Копии клетки на зацикленной карте используют один интервал затухания в одну секунду. При скрытой клетке, отсутствии текстуры или отмене игровой результат сохраняется. `TileGroupIcons` рисует обычный значок.

`WorldMapHolder` передаёт фоновому расчёту одноразовый запрос `MovementRequests`. Его завершение сверяет право движения, идентичность мира, активный экран и снимок героя. `canChangeState` блокирует новые команды на время расчёта и очереди. `canContinueMovement` позволяет уже принятой группе продолжать последовательные расчёты при сохранении права хода. Фоновый расчёт всё ещё читает существующую карту. Полная версионность состояния относится к последующим этапам.

## Проверки через MaxVibes

Запустить BUILD и отдельные TESTS по полным именам классов. Групповой счётчик IDE ранее расходился с числом методов.

- `com.unciv.testing.pure.domain.visitable.PickupRulesTest` — классификация, величины и доступность получателей.
- `com.unciv.testing.pure.application.visitable.CollectPickupUseCaseTest` — отказы, выбор города и результат.
- `com.unciv.testing.worldscreen.PickupPresentationQueueTest` — очередь, отмена и видимость без GL.
- `com.unciv.testing.worldscreen.MovementRequestsTest` — устаревшие ответы и повторный ввод.
- `com.unciv.testing.characterization.scenario.ResourcePickupRegressionTest` — подготовка клеток и повторный вход.
- `com.unciv.testing.characterization.scenario.ResourceCollectionTest` — размеры наград и сообщения, общая фикстура `withResourceMap`.
- `com.unciv.testing.characterization.scenario.ResourceMovementTest` — движение, сюжет, сохранения, события, копия партии и отсутствие глобального запроса UI для добычи.
- `com.unciv.testing.pure.logic.mapunit.MapUnitVisitPlaceTest` — обычные посещения с Koin.
- `com.unciv.testing.story.StoryMovementTest` — сюжетное движение.
- `com.unciv.testing.city.NeutralCityMovementTest` — вход в нейтральный город.

Проверки модели используют тестовый мир. Анимацию в игровом окне и ввод проверяем по [сценарию M1](Plan/STEP_01_Collection.md).

## Запуск и восстановление мира

1. `logic/GameStarter.kt` принимает `GameSetupInfo`. Для теста используйте перегрузку с `saveSetup`, чтобы не писать настройки. Для файловой карты передайте `mapFile` явно. Простое копирование `GameSetupInfo` не переносит файл и сохраняет ссылки на отдельных игроков.
2. `GameStarter` готовит правила, загружает или генерирует карту, проверяет сценарий и связывает участников. `logic/GameInfo.kt` восстанавливает связи в `setTransients`. При отсутствии текущего игрока требуется хотя бы один человек. Затем создаются города и герои, выдаются бонусы и запускается вступление.
3. `GameInfo.clone().apply { setTransients() }` используется для продолжения расчёта. У копии есть общие с оригиналом изменяемые данные, включая армию героя. Нельзя считать такую копию безопасной для независимых экспериментов. При чтении через `UncivFiles.gameInfoFromString` связи восстанавливаются из сериализованных данных без повторной выдачи стартовых бонусов.
4. `di/GameModule.kt`, `CivilizationInfo.initialize` и `GameInfo.loadRulesetForMap` используют глобальные зависимости. В тестах с `CityTestFixture` требуется свободный контекст Koin. Фикстуру закрывайте через `use`.

### Повторение проверок M2-A

В MaxVibes выполнить BUILD и отдельные TESTS для следующих классов. [Результаты и ручной сценарий](Plan/STEP_02_Startup.md) уточняют, какие ожидания изменятся в M2-B.

- `com.unciv.testing.city.ScenarioGameStarterTest` — запуск реальной карты, смешанный состав, отказ без человека и повторные запуски.
- `com.unciv.testing.characterization.scenario.GameIsolationTest` — мутации копии, связи армий и загрузка обоих форматов.
- `com.unciv.testing.pure.CityTestSuite`, `com.unciv.testing.city.ScenarioPlayerBindingsTest`, `com.unciv.testing.victory.ScenarioVictoryStartupTest` — правила, назначения и сценарные победы.
- `com.unciv.testing.city.CityGamePersistenceTest`, `com.unciv.testing.city.CityGameMigrationTest`, `com.unciv.testing.story.StoryPersistenceTest`, `com.unciv.testing.characterization.scenario.ResourceMovementTest` — сохранения, миграция, сюжет и движение.
