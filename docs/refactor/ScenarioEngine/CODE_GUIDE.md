# ScenarioEngine — путеводитель по текущему коду

[План](Plan/PLAN.md) · [Этапы](Plan/STEPS.md) · [Исследование исходной версии](Research/RESEARCH.md) · [Файлы](Plan/files.md)

## Исполнение после исправления подбора

Пути ниже относительно `core/src/com/unciv/`. Миром владеет `logic/GameInfo.kt`. Отдельная сессия сценария пока в плане.

- `logic/map/TileInfo.kt` в `setTerrainTransients` связывает `Visitable` с клеткой, назначает название и вычисляет тип. При загрузке используется имеющийся объект с историей посещений. Для добычи используется `improvement`, постоянный `resource` клетки не затрагивается.
- `ui/worldscreen/WorldMapHolder.kt` рассчитывает цель и вызывает перемещение. `logic/map/UnitMovementAlgorithms.kt` размещает героя. В обычной ветке учитывается фактическое достижение цели. Сюжетная ветка публикует `ObjectVisited` на достигнутой клетке до удаления объекта.
- `logic/map/MapUnit.kt` в `visitPlace` проверяет цивилизацию и наличие объекта. `logic/map/Visitable.kt` проверяет актуальность ссылки, название и положение живого героя. `collectTakeableItem` выдаёт награду. Сразу очищаются улучшение, `visitable` и запись в памяти владельца. Повторный вход безопасен.
- `ui/tilegroups/TileGroup.kt` показывает текущее состояние. `TileGroupIcons.kt` запоминает имя видимой добычи. При её исчезновении под военным юнитом проигрывает секундное затухание при наличии изображения. Пропуск кадра, скрытые улучшения и закрытие экрана не задерживают выдачу.

Формат сохранений не менялся. Удалены только временные флаги и обработчик. При загрузке старой партии сам факт присутствия героя на клетке не выдаёт награду. Для подбора требуется вход.

## Проверки через MaxVibes

Запустить BUILD и отдельные TESTS по каждому классу. Общий счётчик группового запуска IDE ранее расходился с числом методов.

- `com.unciv.testing.characterization.scenario.ResourcePickupRegressionTest` — распознавание пяти видов добычи, подбор без экрана и возврат.
- `com.unciv.testing.characterization.scenario.ResourceCollectionTest` — семь проверок наград. `withResourceMap` восстанавливает ввод и закрывает `CityTestFixture`. `placeResource` вызывает реальную подготовку клетки.
- `com.unciv.testing.characterization.scenario.ResourceMovementTest` — обычная карта, сюжет, остановка на диалоге и сохранение до и после подбора.
- `com.unciv.testing.pure.logic.mapunit.MapUnitVisitPlaceTest` — запросы обновления UI с Koin.
- `com.unciv.testing.story.StoryMovementTest` — восемь проверок сюжетных перемещений.
- `com.unciv.testing.city.NeutralCityMovementTest` — две проверки входа в нейтральный город.

Проверки подбора используют реальные игровые данные и выполняются без GL. Правила наград пока находятся в legacy. Ограничения и маршрут визуальной приёмки приведены в [M1](Plan/STEP_01_Collection.md).
