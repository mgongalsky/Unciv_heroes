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

1. Обе перегрузки `GameStarter.startNewGame` в `logic/GameStarter.kt` создают `GameSessionFactory` на один запуск. Фабрика копирует `GameSetupInfo` и явно сохраняет `mapFile`. В тестах передавайте обработчик `saveSetup`, чтобы исключить запись настроек пользователя. Он получает отдельный снимок после вступлений.
2. `pure/application/scenario/SessionParticipants.kt` связывает слоты с выбранными нациями и определяет активного участника. `GameInfo.setTransients()` восстанавливает нации перед выбором. Сохранённый ход имеет приоритет, затем человек, затем крупный ИИ. Загрузка не запускает выдачу стартовых бонусов.
3. `RulesetCache.getComplexRuleset()` в `models/ruleset/Ruleset.kt` после слияния модов вызывает `BaseUnit.copyForRuleset` для каждого итогового определения. Редактор и `GameInfo.loadRulesetForMap()` получают собственные определения с привязкой к составному набору. Не изменяйте `ruleset` у объектов из общего кэша. Повторное открытие и замену юнита модом проверяет `com.unciv.testing.city.HistoricalCampaignMapTest`. При добавлении новых полей определения проверяйте их перенос. Снабжение регистрируется в `di/GameModule.kt`. Привязанные армии читают определения мира владельца или нейтрального города. В редакторе монстр получает правила клетки. Для автономных объектов остаются зависимости приложения.
4. `pure/domain/scenario/SessionIds.kt` хранит два последних выданных номера. Сопоставляйте числовой ID с конкретной партией. Временный юнит из `BaseUnit.getMapUnit` получает номер при первой регистрации в `MapUnit.assignOwner`. Сюжетные объекты получают номера при применении эффекта. Разделение и пополнение армий используют счётчик мира.
5. Для продолжения расчёта используйте `GameInfo.clone().apply { setTransients() }`. `GameInfo.restoreSessionIds()` учитывает сохранённые границы, юнитов, историю посещений и все активные армии. `ArmyInfo.restoreSlots()` дополняет старые записи после загрузки правил. `UncivFiles.gameInfoFromString` восстанавливает связи и для обычного, и для сжатого JSON.

### Проверки M2-B

В MaxVibes запустите BUILD и отдельные TESTS по полным именам. `CityTestFixture` требует свободного контекста Koin и закрывается через `use`. [Матрица, ограничения и ручная проверка](Plan/STEP_02_Startup.md) включают известный отказ арены.

- `com.unciv.testing.pure.application.scenario.SessionParticipantsTest`, `com.unciv.testing.pure.domain.scenario.SessionIdsTest`, `com.unciv.testing.pure.application.army.SessionArmyIdsTest` — участники и выдача номеров.
- `com.unciv.testing.city.ScenarioGameStarterTest` — реальная карта, смешанный состав, старт без человека, повторное использование запроса и раздельные правила.
- `com.unciv.testing.characterization.scenario.GameIsolationTest` — копирование, оба формата сохранения, история посещений, разделение отрядов и монстр редактора.
- `com.unciv.testing.city.CityGameMigrationTest`, `com.unciv.testing.city.CityGamePersistenceTest`, `com.unciv.testing.story.StoryWorldEffectsTest` — старые слоты, связи и выдача наград.
- `com.unciv.testing.pure.CityTestSuite`, `com.unciv.testing.city.ScenarioPlayerBindingsTest`, `com.unciv.testing.victory.ScenarioVictoryStartupTest` — правила, назначения и сценарные победы.

### Правила поля боя

`logic/battle/Battle.kt` открывает `ui/battlescreen/BattleScreen.kt` через `fromCombatants`. Экран использует `attacker.getCivInfo().gameInfo.ruleSet` для генератора поля и стоимости отрядов. У нейтрального города владелец может отсутствовать. Его поле создаёт `NeutralCityBattleSession` по правилам города. `forArena` и `forTesting` используют `ArenaBattleSetup.ruleset()`.

В MaxVibes запустите отдельно `com.unciv.testing.WorldBattleScreenTest` для боя из партии и `com.unciv.testing.BattleScreenThreadingTest` для автономного боя. Обе проверки требуют Desktop с графическим контекстом. [Повторная приёмка M2-B](Plan/STEP_02_Startup.md) охватывает кнопку атаки и возврат на карту.

### Чтение ранних армий карт

`logic/MapSaver.kt` передаёт JSON карты и превью в `logic/MapFormatMigration.kt`. Для версии 0, в том числе без номера, `migrateLegacyArmies` переносит массив `troops` в `army.slots` до создания `MapUnit`. Порядок и пустые позиции сохраняются. Уже заданная армия имеет приоритет. Характеристики коротких записей восстанавливает `ArmyInfo.restoreSlots` при привязке к правилам редактора или партии. Номер формата остаётся 5.

В MaxVibes запустить `com.unciv.testing.city.HistoricalCampaignMapTest` и `com.unciv.testing.city.ScenarioCityMapFormatTest`. Для `com.unciv.integration.maps.MapCompatibilityTests` нужны местные карты `Campaign01` и `ArmyTest` в каталоге `maps`. [Проверка кампании](Plan/STEP_02_Startup.md).

### Диагностика загрузки редактора

`ui/mapeditor/MapEditorLoadTab.kt` фиксирует файл перед подтверждением, читает его через `MapSaver` в `MapLoader` и передаёт карту в поток интерфейса. Этапы отчёта `Map file`, `Rulesets`, `Map Options` и `Map editor` обозначают чтение, подготовку правил, проверку совместимости и отображение. При исключении пользователь может скопировать контекст и стек из окна ошибки. Отсутствующие моды по-прежнему перечисляются отдельно.

В MaxVibes запустить `com.unciv.testing.MapEditorFileLoadTest` с графическим контекстом Desktop. [Приёмка на локальной карте](Plan/STEP_02_Startup.md).

### M3-B. Передача хода и симуляция

`WorldScreen.nextTurn()` получает `GameInfo.endTurnCommand()` до фонового копирования. На копии `GameInfo.nextTurn(command)` вызывает `GameTurnAdapter` и `pure/application/scenario/TurnSession.kt`. Команда проверяет индекс участника, раунд и фазу. Для обычного вызова без доступного человека после полного обхода возвращается `NO_HUMAN`. `HUMAN` означает передачу человеку, `VICTORY` — остановку на результате, `STORY` — блокировку сюжетом, `STALE` — устаревшую команду.

`GameInfo.simulateUntil(roundLimit)` принимает абсолютный номер раунда. `LIMIT` возвращается до начала следующего участника после обновления нейтральных городов. Состояние хранится в мире. `turnPhase` переносится в копию и JSON. `READY` ожидает начала, `ACTIVE` означает начатый ход, `AFTER_ACTIONS` позволяет завершить ход без повторной автоматизации. Правила чтения старых сохранений описаны в [этапе M3](Plan/STEP_03_Turns.md).

`pure/domain/scenario/TurnEconomy.kt` рассчитывает содержание, целые начисления и число расформирований по долгу. `CivInfoStats` выбирает применимые скидки, `CivilizationInfo` применяет изменения. `Simulation` копирует подготовленный сценарий и заново создаёт генерируемые карты. `SimulationStep` читает результат без повторной проверки победы. Для расчётов без экрана клавиатура проверяется только при запросе `KeyCharAndCode.keyboardAvailable`.

В MaxVibes запустить TESTS для `com.unciv.testing.pure.application.scenario.TurnSessionTest`, `com.unciv.testing.pure.domain.scenario.TurnEconomyTest`, `com.unciv.testing.characterization.scenario.TurnFlowTest` и `com.unciv.testing.city.ScenarioGameStarterTest`. Полный перечень проверок и ограничения приведены в [результатах M3-B](Plan/STEP_03_Turns.md).

### M4-A. Движение и сюжетные решения

`WorldMapHolder.moveGroup` вызывает `getTileToMoveToThisTurn` в фоне и применяет шаг через `moveToTile` после проверки `MovementRequests.finish`. Экран назначает дальнейшее движение, если цель ещё не достигнута и движение разрешено. `headTowards` объединяет расчёт и применение шага и возвращает фактическую клетку. При обязательном диалоге она может отличаться от рассчитанной. Для немодальной линейной реплики проверка `StoryRuntime.isMapActionBlocked` разрешает движение, а `isBlocked` удерживает передачу хода.

`StoryPresentation` передаёт владельца и данные показанного выбора в `StoryRuntime.respond`. `AdvanceStory` сверяет ревизию и номер эффекта. `GameInfo` сохраняет очередь, ожидающую атаку и признак отмены. После ответа `StoryBattleEvents.resume` проверяет владельца, отмену и актуальность цели. Эти вызовы пока координирует существующий код. Проектирование общего исполнителя относится к M4-B.

В MaxVibes для новых проверок запустить TESTS по классам `com.unciv.testing.characterization.scenario.WorldMovementTest`, `com.unciv.testing.story.StoryMovementTest` и `com.unciv.testing.story.StoryBattleEventsTest`. [Результаты и границы проверки](Plan/STEP_04_WorldCommands.md) · [Исследование](Research/RESEARCH.md).
