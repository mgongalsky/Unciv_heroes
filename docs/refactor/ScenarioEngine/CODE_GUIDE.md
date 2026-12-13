# ScenarioEngine — путеводитель по текущему коду

[План](Plan/PLAN.md) · [Этапы](Plan/STEPS.md) · [Исследование](Research/RESEARCH.md) · [Файлы](Plan/files.md)

## Текущее исполнение M1-A

Пути ниже относительно `core/src/com/unciv/`. Игровым миром владеет `logic/GameInfo.kt`. Новая сессия сценария описана в плане и ещё не реализована.

- `ui/worldscreen/WorldMapHolder.kt` рассчитывает цель и вызывает перемещение.
- `logic/map/UnitMovementAlgorithms.kt` в `moveToTile` определяет порядок подбора и размещения. На обычном пути сбор может отложить движение. Для сюжетного героя посещение обрабатывается на достигнутой клетке.
- `logic/map/MapUnit.kt` в `visitPlace` проверяет цивилизацию и наличие объекта. `logic/map/Visitable.kt` в `visit` устанавливает обработчик отложенного сбора.
- `logic/map/TileInfo.kt` хранит временный callback и флаги. `ui/tilegroups/TileGroupIcons.kt` вызывает его после исчезновения изображения. Именно здесь сейчас проходит граница между анимацией и изменением мира.

## Проверки через MaxVibes

Запустить BUILD, затем отдельные TESTS для каждого класса. В групповом отчёте исходных проверок счётчик расходился с числом методов.

- `com.unciv.testing.characterization.scenario.ResourceCollectionTest` — семь проверок наград. В этом файле также находятся `withResourceMap` и `placeResource`. Первая функция восстанавливает ввод и закрывает фикстуру, вторая устанавливает тип посещения после создания объекта.
- `com.unciv.testing.characterization.scenario.ResourceMovementTest` — три проверки положения героя, движения и наблюдаемого момента выдачи добычи.
- `com.unciv.testing.pure.logic.mapunit.MapUnitVisitPlaceTest` — две проверки запроса обновления UI, использующие Koin.
- `com.unciv.testing.story.StoryMovementTest` — восемь проверок сюжетных перемещений.
- `com.unciv.testing.city.NeutralCityMovementTest` — две проверки входа в нейтральный город.

Для новых характеристических тестов требуется доступ к игровым данным через `CityTestFixture`. Они вызывают callback вручную, без ожидания кадра. Чистые правила и независимые unit-тесты появятся при переносе в B. Форматы карты и сохранения в M1-A не менялись. Результаты и маршрут визуальной приёмки приведены в [M1](Plan/STEP_01_Collection.md).
